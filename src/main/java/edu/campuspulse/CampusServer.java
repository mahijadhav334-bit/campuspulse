package edu.campuspulse;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class CampusServer {
    private static final Logger LOG = Logger.getLogger(CampusServer.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_REQUEST_BYTES = 1_048_576;
    private static final String SESSION_COOKIE = "CAMPUSPULSE_SESSION";
    private static final String SESSION_COOKIE_MAX_AGE = "28800";
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final CampusStore store;
    private final AuthService auth;

    private CampusServer(CampusStore store, AuthService auth) {
        this.store = store;
        this.auth = auth;
    }

    public static void main(String[] args) throws IOException, SQLException {
        int port = args.length == 0
                ? Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"))
                : Integer.parseInt(args[0]);
        String host = System.getenv().getOrDefault("HOST", "127.0.0.1");
        if (host.isBlank()) {
            throw new IllegalStateException("HOST must be a non-empty bind address.");
        }
        AuthService auth = AuthService.fromEnvironment();
        CampusStore store = new CampusStore();
        HttpServer server = createServer(store, auth, new InetSocketAddress(host, port));
        server.start();
        System.out.println("CampusPulse is ready at http://" + host + ":" + port);
        System.out.println("Database: " + System.getenv().getOrDefault("CAMPUS_DB", "data/campuspulse.db"));
    }

    static HttpServer createServer(CampusStore store, AuthService auth, InetSocketAddress address)
            throws IOException {
        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/", new CampusServer(store, auth)::handle);
        server.setExecutor(Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors()),
                runnable -> {
                    Thread thread = new Thread(runnable, "campuspulse-http");
                    thread.setDaemon(true);
                    return thread;
                }));
        return server;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            addSecurityHeaders(exchange);
            String path = exchange.getRequestURI().getPath();
            if ((path.equals("/") || path.equals("/index.html"))
                    && (exchange.getRequestMethod().equals("GET") || exchange.getRequestMethod().equals("HEAD"))
                    && !isAuthenticated(exchange)) {
                exchange.getResponseHeaders().set("Location", "/login.html");
                exchange.sendResponseHeaders(303, -1);
                return;
            }
            if (path.startsWith("/api/")) {
                handleApi(exchange, path.substring("/api/".length()));
            } else {
                serveStatic(exchange, path);
            }
        } catch (BookingConflictException exception) {
            sendJson(exchange, 409, error(exception.getMessage()));
        } catch (RecordNotFoundException exception) {
            sendJson(exchange, 404, error(exception.getMessage()));
        } catch (ResourceInUseException exception) {
            sendJson(exchange, 409, error(exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, error(exception.getMessage()));
        } catch (Exception exception) {
            LOG.log(Level.SEVERE, "Request failed: " + exchange.getRequestURI(), exception);
            sendJson(exchange, 500, error("The request could not be completed. Please try again."));
        } finally {
            exchange.close();
        }
    }

    private void handleApi(HttpExchange exchange, String route) throws IOException, SQLException {
        if (route.equals("health")) {
            if (!exchange.getRequestMethod().equals("GET")) {
                sendJson(exchange, 405, error("The health endpoint only supports GET."));
                return;
            }
            sendJson(exchange, 200, Map.of("status", "ok", "application", "CampusPulse", "time", Instant.now().toString()));
            return;
        }
        if (route.equals("auth/login")) {
            if (!exchange.getRequestMethod().equals("POST")) {
                sendJson(exchange, 405, error("The login endpoint only supports POST."));
                return;
            }
            login(exchange);
            return;
        }
        if (route.equals("auth/session")) {
            if (!exchange.getRequestMethod().equals("GET")) {
                sendJson(exchange, 405, error("The session endpoint only supports GET."));
                return;
            }
            String username = auth.usernameForSession(sessionCookie(exchange));
            if (username == null) {
                sendJson(exchange, 401, error("Sign in to continue."));
                return;
            }
            sendJson(exchange, 200, Map.of("username", username));
            return;
        }
        if (route.equals("auth/logout")) {
            if (!exchange.getRequestMethod().equals("POST")) {
                sendJson(exchange, 405, error("The logout endpoint only supports POST."));
                return;
            }
            if (!requireSameOrigin(exchange)) {
                return;
            }
            auth.revokeSession(sessionCookie(exchange));
            setSessionCookie(exchange, "", 0);
            sendJson(exchange, 200, Map.of("ok", true));
            return;
        }
        if (!isAuthenticated(exchange)) {
            sendJson(exchange, 401, error("Sign in to continue."));
            return;
        }
        if (!requireSameOriginForMutation(exchange)) {
            return;
        }
        String[] parts = route.split("/", -1);
        if (parts.length < 1 || parts.length > 2 || parts[0].isBlank()) {
            sendJson(exchange, 404, error("Campus API route not found."));
            return;
        }
        String collection = parts[0];
        String id = parts.length == 2 ? decode(parts[1]) : null;
        String method = exchange.getRequestMethod();

        if (method.equals("GET") && id == null) {
            sendJson(exchange, 200, store.list(collection));
            return;
        }
        if (method.equals("GET") && id != null) {
            var record = store.list(collection).stream()
                    .filter(item -> id.equals(item.get("id")))
                    .findFirst()
                    .orElseThrow(() -> new RecordNotFoundException("That campus record no longer exists."));
            sendJson(exchange, 200, record);
            return;
        }
        if (method.equals("POST") && id == null) {
            sendJson(exchange, 201, store.create(collection, readBody(exchange)));
            return;
        }
        if ((method.equals("PUT") || method.equals("PATCH")) && id != null) {
            sendJson(exchange, 200, store.update(collection, id, readBody(exchange)));
            return;
        }
        if (method.equals("DELETE") && id != null) {
            if (!store.delete(collection, id)) {
                throw new RecordNotFoundException("That campus record no longer exists.");
            }
            sendJson(exchange, 200, Map.of("ok", true));
            return;
        }
        sendJson(exchange, 405, error("That method is not supported for this route."));
    }

    private void login(HttpExchange exchange) throws IOException {
        if (!requireSameOrigin(exchange)) {
            return;
        }
        String clientId = exchange.getRemoteAddress().getAddress().getHostAddress();
        if (!auth.loginAllowed(clientId)) {
            sendJson(exchange, 429, error("Too many sign-in attempts. Try again in 15 minutes."));
            return;
        }

        Map<String, Object> body = readBody(exchange);
        String username = String.valueOf(body.getOrDefault("username", ""));
        String password = String.valueOf(body.getOrDefault("password", ""));
        if (!auth.verifyCredentials(username, password)) {
            auth.recordFailedLogin(clientId);
            sendJson(exchange, 401, error("The username or password is incorrect."));
            return;
        }

        auth.clearFailedLogins(clientId);
        setSessionCookie(exchange, auth.createSession(), Integer.parseInt(SESSION_COOKIE_MAX_AGE));
        sendJson(exchange, 200, Map.of("username", username));
    }

    private boolean isAuthenticated(HttpExchange exchange) {
        return auth.usernameForSession(sessionCookie(exchange)) != null;
    }

    private static String sessionCookie(HttpExchange exchange) {
        List<String> cookieHeaders = exchange.getRequestHeaders().get("Cookie");
        if (cookieHeaders == null) {
            return null;
        }
        for (String cookieHeader : cookieHeaders) {
            for (String cookie : cookieHeader.split(";")) {
                String[] pair = cookie.trim().split("=", 2);
                if (pair.length == 2 && pair[0].equals(SESSION_COOKIE)) {
                    return pair[1];
                }
            }
        }
        return null;
    }

    private static void setSessionCookie(HttpExchange exchange, String value, int maxAge) {
        String cookie = SESSION_COOKIE + "=" + value + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAge;
        if ("https".equalsIgnoreCase(exchange.getRequestHeaders().getFirst("X-Forwarded-Proto"))) {
            cookie += "; Secure";
        }
        exchange.getResponseHeaders().add("Set-Cookie", cookie);
    }

    private static boolean requireSameOriginForMutation(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        return !(method.equals("POST") || method.equals("PUT") || method.equals("PATCH") || method.equals("DELETE"))
                || requireSameOrigin(exchange);
    }

    private static boolean requireSameOrigin(HttpExchange exchange) throws IOException {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin == null) {
            return true;
        }
        String host = exchange.getRequestHeaders().getFirst("Host");
        String forwardedProto = exchange.getRequestHeaders().getFirst("X-Forwarded-Proto");
        String scheme = forwardedProto == null ? "http" : forwardedProto.split(",", 2)[0].trim();
        try {
            URI originUri = URI.create(origin);
            boolean sameOrigin = host != null
                    && originUri.getHost() != null
                    && originUri.getRawUserInfo() == null
                    && originUri.getHost().equalsIgnoreCase(hostname(host))
                    && effectivePort(originUri) == effectivePort(scheme, host);
            if (sameOrigin) {
                return true;
            }
        } catch (IllegalArgumentException exception) {
            LOG.fine("Rejected an invalid request origin.");
        }
        sendJson(exchange, 403, error("Cross-origin requests are not allowed."));
        return false;
    }

    private static String hostname(String hostHeader) {
        try {
            return URI.create("http://" + hostHeader).getHost();
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private static int effectivePort(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static int effectivePort(String scheme, String hostHeader) {
        return effectivePort(URI.create(scheme + "://" + hostHeader));
    }

    private static void addSecurityHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; connect-src 'self'; form-action 'self'; "
                        + "base-uri 'self'; frame-ancestors 'none'; object-src 'none'");
    }

    private Map<String, Object> readBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            throw new IllegalArgumentException("Request is too large.");
        }
        try {
            Map<String, Object> body = JSON.readValue(bytes, MAP_TYPE);
            if (body == null) {
                throw new IllegalArgumentException("Request body must be a JSON object.");
            }
            return body;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Request body must be valid JSON.");
        }
    }

    private void serveStatic(HttpExchange exchange, String path) throws IOException {
        if (!exchange.getRequestMethod().equals("GET") && !exchange.getRequestMethod().equals("HEAD")) {
            sendJson(exchange, 405, error("Only GET is supported for website files."));
            return;
        }
        String relative = path.equals("/") ? "index.html" : path.substring(1);
        if (relative.contains("..") || relative.contains("\\")) {
            sendJson(exchange, 404, error("Website file not found."));
            return;
        }
        try (InputStream stream = CampusServer.class.getResourceAsStream("/public/" + relative)) {
            if (stream == null) {
                sendJson(exchange, 404, error("Website file not found."));
                return;
            }
            byte[] content = stream.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", contentType(relative));
            if (exchange.getRequestMethod().equals("HEAD")) {
                exchange.sendResponseHeaders(200, -1);
            } else {
                exchange.sendResponseHeaders(200, content.length);
                exchange.getResponseBody().write(content);
            }
        }
    }

    private static void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private static Map<String, Object> error(String message) {
        return Map.of("error", message);
    }

    private static String decode(String segment) {
        return URLDecoder.decode(segment, StandardCharsets.UTF_8);
    }

    private static String contentType(String path) {
        if (path.endsWith(".css")) return "text/css; charset=utf-8";
        if (path.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".png")) return "image/png";
        return "text/html; charset=utf-8";
    }
}

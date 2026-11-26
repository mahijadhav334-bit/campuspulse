package edu.campuspulse;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CampusServerAuthTest {
    private static final String PASSWORD = "correct horse battery staple!";

    @TempDir
    Path temporaryDirectory;

    @Test
    void protectsCampusDataAndAllowsOnlySameOriginChanges() throws Exception {
        CampusStore store = new CampusStore(temporaryDirectory.resolve("authenticated-campus.db"));
        AuthService auth = new AuthService("campus-admin", PASSWORD.toCharArray());
        var server = CampusServer.createServer(store, auth, new InetSocketAddress("127.0.0.1", 0));
        server.start();

        try {
            URI origin = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

            HttpResponse<String> redirect = send(client, request(origin.resolve("/"))
                    .GET()
                    .build());
            assertEquals(303, redirect.statusCode());
            assertEquals("/login.html", redirect.headers().firstValue("Location").orElseThrow());

            HttpResponse<String> forbiddenData = send(client, request(origin.resolve("/api/students"))
                    .GET()
                    .build());
            assertEquals(401, forbiddenData.statusCode());

            HttpResponse<String> wrongPassword = send(client, jsonRequest(
                    origin.resolve("/api/auth/login"),
                    "POST",
                    Map.of("username", "campus-admin", "password", "incorrect password"),
                    origin));
            assertEquals(401, wrongPassword.statusCode());

            HttpResponse<String> login = send(client, jsonRequest(
                    origin.resolve("/api/auth/login"),
                    "POST",
                    Map.of("username", "campus-admin", "password", PASSWORD),
                    origin));
            assertEquals(200, login.statusCode());
            assertTrue(login.headers().firstValue("Set-Cookie").orElseThrow().contains("HttpOnly"));
            assertTrue(login.headers().firstValue("Set-Cookie").orElseThrow().contains("SameSite=Strict"));
            String sessionCookie = login.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];

            HttpResponse<String> authorizedData = send(client, request(origin.resolve("/api/students"))
                    .header("Cookie", sessionCookie)
                    .GET()
                    .build());
            assertEquals(200, authorizedData.statusCode());

            HttpResponse<String> crossOriginWrite = send(client, jsonRequest(
                    origin.resolve("/api/students"), "POST", Map.of("name", "Cross-origin write"),
                    URI.create("http://attacker.example"), sessionCookie));
            assertEquals(403, crossOriginWrite.statusCode());

            HttpResponse<String> logout = send(client, request(origin.resolve("/api/auth/logout"))
                    .header("Origin", origin.toString())
                    .header("Cookie", sessionCookie)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build());
            assertEquals(200, logout.statusCode());

            HttpResponse<String> expiredSession = send(client, request(origin.resolve("/api/students"))
                    .GET()
                    .build());
            assertEquals(401, expiredSession.statusCode());
        } finally {
            server.stop(0);
        }
    }

    private static HttpRequest.Builder request(URI uri) {
        return HttpRequest.newBuilder(uri);
    }

    private static HttpRequest jsonRequest(URI uri, String method, Map<String, Object> body, URI origin)
            throws Exception {
        return jsonRequest(uri, method, body, origin, null);
    }

    private static HttpRequest jsonRequest(
            URI uri, String method, Map<String, Object> body, URI origin, String sessionCookie)
            throws Exception {
        String payload = new ObjectMapper().writeValueAsString(new LinkedHashMap<>(body));
        HttpRequest.Builder builder = request(uri)
                .header("Origin", origin.toString())
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(payload));
        if (sessionCookie != null) {
            builder.header("Cookie", sessionCookie);
        }
        return builder.build();
    }

    private static HttpResponse<String> send(HttpClient client, HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}

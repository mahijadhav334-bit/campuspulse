package edu.campuspulse;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class AuthService {
    private static final int PASSWORD_ITERATIONS = 310_000;
    private static final int PASSWORD_BITS = 256;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int MAX_TRACKED_CLIENTS = 2_048;
    private static final int MAX_ACTIVE_SESSIONS = 1_024;
    private static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(15);
    private static final Duration SESSION_DURATION = Duration.ofHours(8);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String username;
    private final byte[] usernameBytes;
    private final byte[] salt = new byte[32];
    private final byte[] passwordHash;
    private final ConcurrentMap<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, LoginWindow> loginWindows = new HashMap<>();

    AuthService(String username, char[] password) {
        if (username == null || username.isBlank() || username.length() > 80) {
            throw new IllegalArgumentException("The administrator username must contain between 1 and 80 characters.");
        }
        if (password == null || password.length < 16 || password.length > 256) {
            throw new IllegalArgumentException("The administrator password must contain between 16 and 256 characters.");
        }
        this.username = username;
        usernameBytes = username.getBytes(StandardCharsets.UTF_8);
        RANDOM.nextBytes(salt);
        try {
            passwordHash = hashPassword(password);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    static AuthService fromEnvironment() {
        String username = System.getenv("CAMPUS_ADMIN_USERNAME");
        String password = System.getenv("CAMPUS_ADMIN_PASSWORD");
        if (username == null || password == null) {
            throw new IllegalStateException(
                    "Set CAMPUS_ADMIN_USERNAME and CAMPUS_ADMIN_PASSWORD before starting CampusPulse.");
        }
        if (password.length() < 16 || password.length() > 256) {
            throw new IllegalStateException("CAMPUS_ADMIN_PASSWORD must contain between 16 and 256 characters.");
        }
        return new AuthService(username, password.toCharArray());
    }

    boolean verifyCredentials(String suppliedUsername, String suppliedPassword) {
        boolean usernameLengthValid = suppliedUsername != null && suppliedUsername.length() <= 80;
        boolean passwordLengthValid = suppliedPassword != null
                && suppliedPassword.length() >= 16
                && suppliedPassword.length() <= 256;
        byte[] candidateUsername = usernameLengthValid
                ? suppliedUsername.getBytes(StandardCharsets.UTF_8)
                : new byte[0];
        char[] candidatePassword = passwordLengthValid ? suppliedPassword.toCharArray() : new char[16];
        try {
            boolean usernameMatches = MessageDigest.isEqual(usernameBytes, candidateUsername);
            boolean passwordMatches = MessageDigest.isEqual(passwordHash, hashPassword(candidatePassword));
            return usernameLengthValid & passwordLengthValid & usernameMatches & passwordMatches;
        } finally {
            java.util.Arrays.fill(candidatePassword, '\0');
        }
    }

    String createSession() {
        byte[] token = new byte[32];
        removeExpiredSessions();
        if (sessions.size() >= MAX_ACTIVE_SESSIONS) {
            throw new IllegalStateException("Too many active administrator sessions. Try again later.");
        }
        RANDOM.nextBytes(token);
        String sessionId = Base64.getUrlEncoder().withoutPadding().encodeToString(token);
        sessions.put(sessionId, new Session(username, Instant.now().plus(SESSION_DURATION)));
        return sessionId;
    }

    String usernameForSession(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        Session session = sessions.get(sessionId);
        if (session == null) {
            return null;
        }
        if (!session.expiresAt().isAfter(Instant.now())) {
            sessions.remove(sessionId, session);
            return null;
        }
        return session.username();
    }

    void revokeSession(String sessionId) {
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

    synchronized boolean loginAllowed(String clientId) {
        Instant now = Instant.now();
        LoginWindow window = loginWindows.get(clientId);
        if (window == null) {
            return loginWindows.size() < MAX_TRACKED_CLIENTS;
        }
        if (!window.resetAt().isAfter(now)) {
            loginWindows.remove(clientId);
            return true;
        }
        return window.failedAttempts() < MAX_FAILED_ATTEMPTS;
    }

    synchronized void recordFailedLogin(String clientId) {
        Instant now = Instant.now();
        LoginWindow current = loginWindows.get(clientId);
        if (current == null || !current.resetAt().isAfter(now)) {
            pruneLoginWindows(now);
            loginWindows.put(clientId, new LoginWindow(1, now.plus(ATTEMPT_WINDOW)));
            return;
        }
        loginWindows.put(clientId, new LoginWindow(current.failedAttempts() + 1, current.resetAt()));
    }

    synchronized void clearFailedLogins(String clientId) {
        loginWindows.remove(clientId);
    }

    private byte[] hashPassword(char[] password) {
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, PASSWORD_ITERATIONS, PASSWORD_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec)
                    .getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("The configured password hash algorithm is unavailable.", exception);
        } finally {
            keySpec.clearPassword();
        }
    }

    private void removeExpiredSessions() {
        Instant now = Instant.now();
        sessions.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    }

    private void pruneLoginWindows(Instant now) {
        loginWindows.entrySet().removeIf(entry -> !entry.getValue().resetAt().isAfter(now));
    }

    private record Session(String username, Instant expiresAt) {}

    private record LoginWindow(int failedAttempts, Instant resetAt) {}
}

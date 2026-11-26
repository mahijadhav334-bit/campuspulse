package edu.campuspulse;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {
    @Test
    void verifiesPasswordsAndRevokesExpiringSessionTokens() {
        char[] configuredPassword = "correct horse battery staple!".toCharArray();
        AuthService auth = new AuthService("campus-admin", configuredPassword);

        assertTrue(java.util.Arrays.equals(new char[configuredPassword.length], configuredPassword));
        assertTrue(auth.verifyCredentials("campus-admin", "correct horse battery staple!"));
        assertFalse(auth.verifyCredentials("campus-admin", "incorrect password"));
        assertFalse(auth.verifyCredentials("different-user", "correct horse battery staple!"));

        String firstSession = auth.createSession();
        String secondSession = auth.createSession();
        assertNotEquals(firstSession, secondSession);
        assertEquals("campus-admin", auth.usernameForSession(firstSession));

        auth.revokeSession(firstSession);
        assertNull(auth.usernameForSession(firstSession));
        assertEquals("campus-admin", auth.usernameForSession(secondSession));
    }

    @Test
    void rateLimitsRepeatedFailedLoginsAndClearsTheLimitAfterSuccess() {
        AuthService auth = new AuthService("campus-admin", "correct horse battery staple!".toCharArray());

        assertTrue(auth.loginAllowed("127.0.0.1"));
        for (int attempt = 0; attempt < 5; attempt++) {
            auth.recordFailedLogin("127.0.0.1");
        }
        assertFalse(auth.loginAllowed("127.0.0.1"));

        auth.clearFailedLogins("127.0.0.1");
        assertTrue(auth.loginAllowed("127.0.0.1"));
    }
}

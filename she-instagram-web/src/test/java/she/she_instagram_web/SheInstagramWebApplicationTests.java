package she.she_instagram_web;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "SHE_RUN_DB_TESTS", matches = "true")
class SheInstagramWebApplicationTests {
    @LocalServerPort
    int port;

    @Test
    void healthChecksTheApplicationSchema() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/health")).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("\"status\":\"ok\""));
        }
    }
    @Autowired JdbcTemplate db;
    @Autowired EmailVerification verification;
    @Autowired Accounts accounts;
    @Autowired Verification verificationStatus;

    @Test
    void expiredCodesAndReplayedCodesAreRejectedWithoutSendingEmail() {
        String token = Accounts.token();
        String key = accounts.digest("otp-test-fixture", token);
        long now = System.currentTimeMillis();
        String code = "867530";
        String digest = accounts.digest("email-otp", token + ":" + code);
        var ticket = new EmailVerification.Ticket(key, "test@example.invalid", null, token, 0);
        db.update("INSERT INTO web_email_challenges VALUES (?,?,?,?,?,?,1,0)", key, token, digest, now - 1, 0, now);
        try {
            assertNull(verification.verify(ticket, code));
            db.update("UPDATE web_email_challenges SET expires_ms=? WHERE mailbox_key=?", now + 60_000, key);
            assertTrue(verification.verify(ticket, code).verifiedUntil() > now);
            assertNull(verification.verify(ticket, code));
        } finally {
            db.update("DELETE FROM web_email_challenges WHERE mailbox_key=?", key);
        }
    }
    @Test
    void anExistingAccountCanSignInWithoutBeingMarkedVerified() {
        String suffix = java.util.UUID.randomUUID().toString().replace("-", "");
        String username = "legacy_" + suffix.substring(0, 12);
        String email = username + "@example.invalid";
        String password = Accounts.token();
        db.update("""
            INSERT INTO web_users(username,full_name,email,password_hash,cnic_digest,recovery_digest)
            VALUES (?,?,?,?,?,?)
            """, username, "Existing fixture", email, service.PasswordUtil.hashPassword(password),
                accounts.digest("fixture-cnic", suffix), accounts.digest("fixture-recovery", suffix));
        try {
            assertEquals(username, accounts.login(new Accounts.Login(username, password)).username());
            assertEquals("Unverified", verificationStatus.status(username).status());
            assertTrue(!verificationStatus.status(username).emailVerified());
        } finally {
            db.update("DELETE FROM web_users WHERE username=?", username);
        }
    }
}

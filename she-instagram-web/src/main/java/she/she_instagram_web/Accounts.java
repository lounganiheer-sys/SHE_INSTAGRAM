package she.she_instagram_web;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import service.PasswordUtil;
import service.UserService;

@Service
class Accounts {
    record Credentials(String username, String hash, int version) {}
    record Account(String username, int version) implements java.io.Serializable {}
    record Registration(Account account, String recoveryKey) {}
    record Signup(String fullName, String username, String email, String cnic, String password) {}
    record Login(String identifier, String password) {}
    record Recovery(String email, String cnic, String recoveryKey, String password) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate db;
    private final SecretKeySpec key;
    private final UserService desktopRules = new UserService();
    private final String dummyHash = PasswordUtil.hashPassword(token());

    Accounts(JdbcTemplate db, @Value("${SHE_IDENTITY_KEY}") String key) {
        this.db = db;
        if (key.length() < 32) throw new IllegalArgumentException("SHE_IDENTITY_KEY must be at least 32 characters");
        this.key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Transactional
    public Registration signup(Signup signup, Verification.Evidence evidence, Verification verification) {
        String name = Checks.text(signup.fullName(), 1, 120, "Full name");
        String username = Checks.text(signup.username(), 3, 30, "Username").toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9_]+")) throw Checks.bad("Use only letters, numbers, and underscores in the username.");
        String email = email(signup.email());
        String formattedCnic = Checks.text(signup.cnic(), 13, 15, "CNIC Number");
        if (!formattedCnic.matches("[0-9]{13}|[0-9]{5}-[0-9]{7}-[0-9]")
                || !desktopRules.isValidFemaleCnic(formattedCnic)) {
            throw Checks.bad("Enter a valid CNIC number.");
        }
        String cnic = formattedCnic.replace("-", "");
        String recovery = token();
        try {
            db.update("""
                INSERT INTO web_users(username,full_name,email,cnic_digest,password_hash,recovery_digest)
                VALUES (?,?,?,?,?,?)
                """, username, name, email, digest("cnic", cnic), PasswordUtil.hashPassword(password(signup.password())),
                digest("recovery", recovery));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username, email, or CNIC is already registered.");
        }
        db.update("INSERT INTO web_account_state(username,email_verified) VALUES (?,TRUE)", username);
        verification.submit(username, evidence);
        return new Registration(new Account(username, 0), recovery);
    }

    Account login(Login input) {
        String id = Checks.text(input.identifier(), 1, 160, "Username, email, or CNIC").toLowerCase(Locale.ROOT);
        String candidate = input.password();
        if (candidate == null || candidate.length() > 128) throw unauthorized();
        String digits = id.replace("-", "");
        String column = digits.matches("[0-9]{13}") ? "cnic_digest" : id.contains("@") ? "email" : "username";
        String lookup = column.equals("cnic_digest") ? digest("cnic", digits) : id;
        // A numeric username can also be entered as its email address.
        Credentials found = db.query("SELECT username,password_hash,auth_version FROM web_users u WHERE " + column
                        + "=? AND NOT EXISTS (SELECT 1 FROM web_account_state s WHERE s.username=u.username AND s.suspended)",
                (rs, row) -> new Credentials(rs.getString(1), rs.getString(2), rs.getInt(3)), lookup)
                .stream().findFirst().orElse(null);
        boolean verified = PasswordUtil.verifyPassword(candidate, found == null ? dummyHash : found.hash());
        if (found == null || !verified) throw unauthorized();
        return new Account(found.username(), found.version());
    }

    @Transactional
    String recover(Recovery input) {
        String cnic = Checks.text(input.cnic(), 13, 16, "CNIC").replace("-", "");
        String recovery = token();
        String hash = PasswordUtil.hashPassword(password(input.password()));
        int changed = db.update("""
            UPDATE web_users SET password_hash=?, recovery_digest=?, auth_version=auth_version+1
            WHERE email=? AND cnic_digest=? AND recovery_digest=?
            """, hash, digest("recovery", recovery), email(input.email()), digest("cnic", cnic),
            digest("recovery", Checks.text(input.recoveryKey(), 30, 80, "Recovery key")));
        if (changed == 0) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Recovery details could not be verified.");
        return recovery;
    }

    boolean valid(Account account) {
        return account != null && db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM web_users u WHERE username=? AND auth_version=?
              AND NOT EXISTS(SELECT 1 FROM web_account_state s WHERE s.username=u.username AND s.suspended))
            """, Boolean.class, account.username(), account.version());
    }

    void confirm(Account account, String password) {
        String hash = db.query("SELECT password_hash FROM web_users WHERE username=? AND auth_version=?",
                (rs, row) -> rs.getString(1), account.username(), account.version()).stream().findFirst().orElse(dummyHash);
        if (password == null || password.length() > 128 || !PasswordUtil.verifyPassword(password, hash)) throw unauthorized();
    }

    @Transactional
    public Account changeEmail(Account account, String verifiedEmail) {
        try {
            if (db.update("UPDATE web_users SET email=?,auth_version=auth_version+1 WHERE username=? AND auth_version=?",
                    verifiedEmail, account.username(), account.version()) != 1) throw unauthorized();
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That email address is already registered.");
        }
        db.update("""
            INSERT INTO web_account_state(username,email_verified) VALUES (?,TRUE)
            ON DUPLICATE KEY UPDATE email_verified=TRUE
            """, account.username());
        return new Account(account.username(), account.version()+1);
    }

    void delete(Account account, String password) {
        confirm(account, password);
        if (db.update("DELETE FROM web_users WHERE username=? AND auth_version=?", account.username(), account.version()) == 0) {
            throw unauthorized();
        }
    }

    static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String password(String password) {
        if (password == null || password.length() < 8 || password.length() > 128 || password.isBlank()) {
            throw Checks.bad("Use a password with 8 to 128 characters.");
        }
        return password;
    }

    static String email(String raw) {
        String email = Checks.text(raw, 3, 160, "Email").toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw Checks.bad("Enter a valid email address.");
        return email;
    }

    String digest(String purpose, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal((purpose + ":" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with valid credentials.");
    }
}

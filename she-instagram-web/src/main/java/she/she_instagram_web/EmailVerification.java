package she.she_instagram_web;

import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Locale;
import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class EmailVerification {
    private static final long LIFETIME_MS = 600_000;
    private static final long RESEND_MS = 60_000;
    private static final long WINDOW_MS = 3_600_000;
    private static final int ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    record Ticket(String mailbox, String email, String owner, String token, long verifiedUntil) {}
    record Challenge(String ticket, String hash, long expiry, long resend, long window, int sends, int attempts) {}

    private final JdbcTemplate db;
    private final Accounts accounts;
    private final JavaMailSenderImpl sender = new JavaMailSenderImpl();
    private final Clock clock = Clock.systemUTC();
    private final String from;

    EmailVerification(JdbcTemplate db, Accounts accounts,
                      @Value("${she.mail.host}") String host, @Value("${she.mail.port}") int port,
                      @Value("${she.mail.username}") String username, @Value("${she.mail.password}") String password,
                      @Value("${she.mail.from}") String from, @Value("${she.mail.starttls}") boolean starttls) {
        this.db = db;
        this.accounts = accounts;
        this.from = from;
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(username);
        sender.setPassword(password);
        Properties settings = sender.getJavaMailProperties();
        settings.setProperty("mail.smtp.auth", Boolean.toString(!username.isBlank()));
        settings.setProperty("mail.smtp.starttls.enable", Boolean.toString(starttls));
        settings.setProperty("mail.smtp.starttls.required", Boolean.toString(starttls));
        settings.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        settings.setProperty("mail.smtp.connectiontimeout", "5000");
        settings.setProperty("mail.smtp.timeout", "5000");
        settings.setProperty("mail.smtp.writetimeout", "5000");
        if (!starttls && !host.isBlank() && !host.matches("localhost|127\\.0\\.0\\.1|::1")) {
            throw new IllegalArgumentException("SMTP without STARTTLS is allowed only for a loopback test server");
        }
    }

    @Transactional
    public Ticket issue(String rawEmail, String owner, String address) {
        String email = Accounts.email(rawEmail);
        if (sender.getHost().isBlank() || from.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Verification email is not configured.");
        }
        long now = clock.millis();
        String addressKey = accounts.digest("otp-address", address);
        db.update("INSERT IGNORE INTO web_otp_send_limits VALUES (?,?,0)", addressKey, now);
        var limit = db.queryForMap("SELECT window_ms,sends FROM web_otp_send_limits WHERE address_key=? FOR UPDATE", addressKey);
        long start = ((Number) limit.get("window_ms")).longValue();
        int addressSends = now - start >= WINDOW_MS ? 0 : ((Number) limit.get("sends")).intValue();
        if (addressSends >= 20) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many email requests. Try again later.");
        db.update("UPDATE web_otp_send_limits SET window_ms=?,sends=? WHERE address_key=?",
                addressSends == 0 ? now : start, addressSends+1, addressKey);
        String mailbox = accounts.digest("otp-mailbox", email);
        db.update("INSERT IGNORE INTO web_email_challenges VALUES (?, '', '', 0, 0, ?, 0, 0)", mailbox, now);
        Challenge current = locked(mailbox);
        int sends = now - current.window() >= WINDOW_MS ? 0 : current.sends();
        if (current.resend() > now || sends >= 5) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    sends >= 5 ? "Too many emails were requested. Try again later." : "Wait 60 seconds before resending.");
        }
        String ticket = Accounts.token();
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        db.update("""
            UPDATE web_email_challenges SET ticket=?,code_digest=?,expires_ms=?,resend_ms=?,window_ms=?,sends=?,attempts=0
            WHERE mailbox_key=?
            """, ticket, hash(ticket, code), now + LIFETIME_MS, now + RESEND_MS,
                sends == 0 ? now : current.window(), sends + 1, mailbox);
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Your She Instagram verification code");
        message.setText("Your verification code is " + code + ". It expires in 10 minutes. If you didn't request this, ignore this email.");
        try {
            sender.send(message);
        } catch (MailException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The verification email could not be sent. Try again later.");
        }
        return new Ticket(mailbox, email, owner, ticket, 0);
    }

    @Transactional
    public Ticket verify(Ticket ticket, String code) {
        if (ticket == null || code == null || !code.matches("[0-9]{6}")) return null;
        Challenge current = locked(ticket.mailbox());
        long now = clock.millis();
        if (!current.ticket().equals(ticket.token()) || current.expiry() <= now || current.attempts() >= ATTEMPTS) {
            return null;
        }
        if (!MessageDigest.isEqual(current.hash().getBytes(StandardCharsets.US_ASCII),
                hash(ticket.token(), code).getBytes(StandardCharsets.US_ASCII))) {
            db.update("UPDATE web_email_challenges SET attempts=attempts+1 WHERE mailbox_key=?", ticket.mailbox());
            return null;
        }
        db.update("UPDATE web_email_challenges SET expires_ms=0,code_digest='' WHERE mailbox_key=?", ticket.mailbox());
        return new Ticket(ticket.mailbox(), ticket.email(), ticket.owner(), ticket.token(), now + 30 * 60_000);
    }

    Ticket current(HttpSession session, String owner) {
        Ticket ticket = (Ticket) session.getAttribute("emailTicket");
        return ticket != null && java.util.Objects.equals(ticket.owner(), owner) ? ticket : null;
    }

    boolean hasVerifiedEmail(HttpSession session, String owner) {
        Ticket ticket = current(session, owner);
        return ticket != null && ticket.verifiedUntil() > clock.millis();
    }

    String verified(HttpSession session, String owner, String email) {
        Ticket ticket = current(session, owner);
        if (ticket == null || ticket.verifiedUntil() <= clock.millis() || !ticket.email().equals(Accounts.email(email))) {
            throw Checks.bad("Verify this email address before continuing.");
        }
        return ticket.email();
    }

    private Challenge locked(String mailbox) {
        return db.queryForObject("""
            SELECT ticket,code_digest,expires_ms,resend_ms,window_ms,sends,attempts
            FROM web_email_challenges WHERE mailbox_key=? FOR UPDATE
            """, (rs, row) -> new Challenge(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getLong(4),
                rs.getLong(5), rs.getInt(6), rs.getInt(7)), mailbox);
    }

    private String hash(String ticket, String code) {
        return accounts.digest("email-otp", ticket + ":" + code);
    }
}

package she.she_instagram_web.admin;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import service.PasswordUtil;
import she.she_instagram_web.KycDocuments;

@RestController
@RequestMapping("/api/admin")
class AdminApi {
    record Login(String username, String password) {}
    record Choice(boolean value) {}
    record Decision(String status, String reason) {}
    record Confirmation(String username) {}
    record Principal(String username, String role, long deadline) {}
    record User(String username, String email, boolean verified, boolean suspended) {}
    record Case(String id, String username, String status, boolean selfie, boolean cnic, String reason, boolean real, boolean documentsAvailable) {}
    record Post(String id, String username, String caption) {}
    record Comment(long id, String username, String body) {}
    record Audit(String administrator, String action, String target, String time) {}

    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final KycDocuments documents;
    private final String dummyHash = PasswordUtil.hashPassword(UUID.randomUUID().toString());

    AdminApi(JdbcTemplate db, TransactionTemplate tx, KycDocuments documents) {
        this.db = db;
        this.tx = tx;
        this.documents = documents;
    }

    @GetMapping("/session")
    Map<String, Object> session(HttpSession session) {
        if (session.getAttribute("csrf") == null) session.setAttribute("csrf", UUID.randomUUID().toString());
        Principal principal = (Principal) session.getAttribute("administrator");
        boolean active = principal != null && principal.deadline() > System.currentTimeMillis();
        return Map.of("csrf", session.getAttribute("csrf"), "username", active ? principal.username() : "",
                "role", active ? principal.role() : "");
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void login(@RequestBody Login input, HttpServletRequest request) {
        String bucket = ipHash(request.getRemoteAddr());
        long now = System.currentTimeMillis();
        Integer attempts = tx.execute(status -> {
            db.update("INSERT IGNORE INTO web_admin_attempts VALUES (?,?,0)", bucket, now);
            var row = db.queryForMap("SELECT window_ms,attempts FROM web_admin_attempts WHERE bucket=? FOR UPDATE", bucket);
            boolean reset = now - ((Number) row.get("window_ms")).longValue() > 600_000;
            int count = reset ? 0 : ((Number) row.get("attempts")).intValue();
            if (count < 10) {
                db.update("UPDATE web_admin_attempts SET window_ms=?,attempts=? WHERE bucket=?",
                        reset ? now : row.get("window_ms"), count + 1, bucket);
            }
            return count;
        });
        if (attempts == null || attempts >= 10) throw error(HttpStatus.TOO_MANY_REQUESTS, "Try again later.");
        if (!validName(input.username()) || input.password() == null || input.password().length() > 128) {
            throw error(HttpStatus.UNAUTHORIZED, "Administrator credentials were not accepted.");
        }
        var found = db.query("SELECT password_hash,role FROM web_admins WHERE username=?",
                (rs, row) -> Map.entry(rs.getString(1), rs.getString(2)), input.username()).stream().findFirst().orElse(null);
        if (!PasswordUtil.verifyPassword(input.password(), found == null ? dummyHash : found.getKey()) || found == null) {
            throw error(HttpStatus.UNAUTHORIZED, "Administrator credentials were not accepted.");
        }
        audit(input.username(), "LOGIN", input.username());
        db.update("DELETE FROM web_admin_attempts WHERE bucket=?", bucket);
        request.changeSessionId();
        var session = request.getSession();
        session.removeAttribute("account");
        session.removeAttribute("emailTicket");
        session.removeAttribute("kycDraft");
        session.setAttribute("administrator", new Principal(input.username(), found.getValue(), now + 1_800_000));
        session.setAttribute("csrf", UUID.randomUUID().toString());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpSession session) {
        require(session, false);
        session.invalidate();
    }

    @GetMapping("/users")
    List<User> users(HttpSession session, @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int offset) {
        require(session, true);
        return db.query("""
            SELECT u.username,u.email,COALESCE(s.email_verified,FALSE),COALESCE(s.suspended,FALSE)
            FROM web_users u LEFT JOIN web_account_state s ON s.username=u.username
            WHERE LOCATE(?,u.username)>0 OR LOCATE(?,u.email)>0 ORDER BY u.username LIMIT 30 OFFSET ?
            """, (rs, row) -> new User(rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4)),
                input(q, 160), input(q, 160), Math.max(0, offset));
    }

    @PutMapping("/users/{username}/suspension")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void suspend(HttpSession session, @PathVariable String username, @RequestBody Choice choice) {
        Principal admin = require(session, true);
        tx.executeWithoutResult(status -> {
            check(db.update("UPDATE web_users SET auth_version=auth_version+1 WHERE username=?", username));
            db.update("""
                INSERT INTO web_account_state(username,suspended) VALUES (?,?)
                ON DUPLICATE KEY UPDATE suspended=VALUES(suspended)
                """, username, choice.value());
            audit(admin.username(), choice.value() ? "SUSPEND_USER" : "RESTORE_USER", username);
        });
    }

    @DeleteMapping("/users/{username}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteUser(HttpSession session, @PathVariable String username, @RequestBody Confirmation confirmation) {
        Principal admin = require(session, true);
        if (!username.equals(confirmation.username())) throw error(HttpStatus.BAD_REQUEST, "Type the username to confirm.");
        tx.executeWithoutResult(status -> {
            check(db.update("DELETE FROM web_users WHERE username=?", username));
            audit(admin.username(), "DELETE_USER", username);
        });
    }

    @GetMapping("/kyc")
    List<Case> cases(HttpSession session, @RequestParam(defaultValue = "0") int offset, HttpServletRequest http) {
        Principal admin = require(session, false);
        return db.query("""
            SELECT k.id,k.username,k.status,k.selfie,k.cnic_pair,k.reason,s.request_id IS NOT NULL,
                   s.request_id IS NOT NULL AND s.erased_at IS NULL AND s.expires_at>CURRENT_TIMESTAMP(3)
            FROM web_kyc_requests k LEFT JOIN web_kyc_document_sets s ON s.request_id=k.id
            WHERE s.request_id IS NULL OR ?
            ORDER BY (k.status='Pending') DESC,k.submitted_at DESC,k.id DESC LIMIT 30 OFFSET ?
            """, (rs, row) -> new Case(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBoolean(4),
                rs.getBoolean(5), rs.getString(6), rs.getBoolean(7), rs.getBoolean(8)),
                http.isSecure() && documents.reviewer(admin.username()), Math.max(0, offset));
    }

    @GetMapping("/kyc/{id}/evidence/{sample}")
    ResponseEntity<?> evidence(HttpSession session, @PathVariable UUID id, @PathVariable String sample,
            HttpServletRequest http) {
        Principal admin = require(session, false);
        Case request = db.query("""
                SELECT k.username,k.status,k.selfie,k.cnic_pair,k.reason,s.request_id IS NOT NULL
                FROM web_kyc_requests k LEFT JOIN web_kyc_document_sets s ON s.request_id=k.id WHERE k.id=?
                """, (rs, row) -> new Case(id.toString(), rs.getString(1), rs.getString(2), rs.getBoolean(3),
                    rs.getBoolean(4), rs.getString(5), rs.getBoolean(6), false), id.toString())
                .stream().findFirst().orElseThrow(AdminApi::missing);
        boolean included = switch (sample) {
            case "selfie" -> request.selfie();
            case "cnic-front", "cnic-back" -> request.cnic();
            default -> false;
        };
        if (!included) throw missing();
        if (request.real()) {
            String slot = sample.replace("cnic-", "");
            byte[] proof = documents.view(id.toString(), slot, admin.username(), http);
            audit(admin.username(), "VIEW_KYC_DOCUMENT", id.toString());
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).header("Cache-Control", "no-store").body(proof);
        }
        audit(admin.username(), "VIEW_KYC_SAMPLE", id.toString());
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(new ClassPathResource("static/samples/" + sample + ".png"));
    }

    @DeleteMapping("/kyc/{id}/documents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void eraseDocuments(HttpSession session, @PathVariable UUID id, HttpServletRequest http) {
        Principal admin = require(session, false);
        documents.requireHttps(http);
        if (!documents.reviewer(admin.username())) throw error(HttpStatus.FORBIDDEN, "Real-document access is restricted.");
        tx.executeWithoutResult(status -> {
            documents.erase(id.toString());
            audit(admin.username(), "ERASE_KYC_DOCUMENTS", id.toString());
        });
    }

    @PutMapping("/kyc/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(HttpSession session, @PathVariable UUID id, @RequestBody Decision decision, HttpServletRequest http) {
        Principal admin = require(session, false);
        if (!"Approved".equals(decision.status()) && !"Rejected".equals(decision.status())) {
            throw error(HttpStatus.BAD_REQUEST, "Choose Approved or Rejected.");
        }
        String reason = input(decision.reason(), 300);
        if (decision.status().equals("Rejected") && reason.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "Add a reason so the user can resubmit.");
        }
        tx.executeWithoutResult(status -> {
            if (db.queryForList("SELECT id FROM web_kyc_requests WHERE id=? FOR UPDATE", String.class, id.toString()).isEmpty()) throw missing();
            var real = db.query("""
                SELECT erased_at IS NULL AND expires_at>CURRENT_TIMESTAMP(3)
                FROM web_kyc_document_sets WHERE request_id=?
                """, (rs, row) -> rs.getBoolean(1), id.toString());
            if (!real.isEmpty()) {
                documents.requireHttps(http);
                if (!documents.reviewer(admin.username())) throw error(HttpStatus.FORBIDDEN, "Real-document access is restricted.");
                if (!real.getFirst()) throw missing();
            }
            check(db.update("""
                UPDATE web_kyc_requests SET status=?,reason=?,reviewer=?,reviewed_at=CURRENT_TIMESTAMP(3)
                WHERE id=? AND status='Pending'
                """, decision.status(), reason, admin.username(), id.toString()));
            audit(admin.username(), "KYC_" + decision.status().toUpperCase(java.util.Locale.ROOT), id.toString());
        });
    }

    @GetMapping("/posts")
    List<Post> posts(HttpSession session, @RequestParam String username, @RequestParam(defaultValue = "0") int offset) {
        require(session, true);
        return db.query("SELECT id,username,caption FROM web_posts WHERE username=? ORDER BY created_at DESC,id DESC LIMIT 30 OFFSET ?",
                (rs, row) -> new Post(rs.getString(1), rs.getString(2), rs.getString(3)), username, Math.max(0, offset));
    }

    @GetMapping("/comments")
    List<Comment> comments(HttpSession session, @RequestParam String username, @RequestParam(defaultValue = "0") int offset) {
        require(session, true);
        return db.query("SELECT id,username,body FROM web_comments WHERE username=? ORDER BY id DESC LIMIT 30 OFFSET ?",
                (rs, row) -> new Comment(rs.getLong(1), rs.getString(2), rs.getString(3)), username, Math.max(0, offset));
    }

    @DeleteMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removePost(HttpSession session, @PathVariable UUID id) {
        Principal admin = require(session, true);
        tx.executeWithoutResult(status -> {
            check(db.update("DELETE FROM web_posts WHERE id=?", id.toString()));
            audit(admin.username(), "DELETE_POST", id.toString());
        });
    }

    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeComment(HttpSession session, @PathVariable long id) {
        Principal admin = require(session, true);
        tx.executeWithoutResult(status -> {
            check(db.update("DELETE FROM web_comments WHERE id=?", id));
            audit(admin.username(), "DELETE_COMMENT", Long.toString(id));
        });
    }

    @GetMapping("/audit")
    List<Audit> auditLog(HttpSession session, @RequestParam(defaultValue = "0") int offset) {
        require(session, true);
        return db.query("SELECT administrator,action,target,occurred_at FROM web_admin_audit ORDER BY occurred_at DESC,id DESC LIMIT 30 OFFSET ?",
                (rs, row) -> new Audit(rs.getString(1), rs.getString(2), rs.getString(3),
                    rs.getTimestamp(4).toInstant().toString()), Math.max(0, offset));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> onError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    private Principal require(HttpSession session, boolean adminOnly) {
        Principal principal = (Principal) session.getAttribute("administrator");
        if (principal == null || principal.deadline() <= System.currentTimeMillis()) {
            throw error(HttpStatus.UNAUTHORIZED, "Sign in as an administrator.");
        }
        if (!"ADMIN".equals(principal.role()) && (adminOnly || !"REVIEWER".equals(principal.role()))) {
            throw error(HttpStatus.FORBIDDEN, "Your role cannot perform this action.");
        }
        return principal;
    }

    private void audit(String admin, String action, String target) {
        db.update("INSERT INTO web_admin_audit(id,administrator,action,target) VALUES (?,?,?,?)",
                UUID.randomUUID().toString(), admin, action, target);
    }

    private static String input(String value, int max) {
        String result = value == null ? "" : value.strip();
        if (result.length() > max) throw error(HttpStatus.BAD_REQUEST, "The supplied value is too long.");
        return result;
    }

    private static void check(int changed) {
        if (changed != 1) throw missing();
    }

    private static ResponseStatusException missing() {
        return error(HttpStatus.NOT_FOUND, "The item is unavailable or has already changed.");
    }

    static boolean validName(String name) {
        return name != null && name.matches("[a-z0-9_]{3,30}");
    }

    private static String ipHash(String address) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(address.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}

@Component
@Order(10)
class AdminBootstrap implements ApplicationRunner {
    private final JdbcTemplate db;
    private final String admin;
    private final String adminPassword;
    private final String reviewer;
    private final String reviewerPassword;

    AdminBootstrap(JdbcTemplate db, @Value("${she.admin.username}") String admin,
                   @Value("${she.admin.password}") String adminPassword,
                   @Value("${SHE_REVIEWER_USERNAME:}") String reviewer, @Value("${SHE_REVIEWER_PASSWORD:}") String reviewerPassword) {
        this.db = db;
        this.admin = admin;
        this.adminPassword = adminPassword;
        this.reviewer = reviewer;
        this.reviewerPassword = reviewerPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        provision(admin, adminPassword, "ADMIN");
        provision(reviewer, reviewerPassword, "REVIEWER");
    }

    private void provision(String username, String password, String role) {
        if (username.isBlank() && password.isBlank()) return;
        if (!AdminApi.validName(username) || password.length() < 16 || password.length() > 128 || password.isBlank()) {
            throw new IllegalArgumentException("Administrator and reviewer passwords must be 16–128 characters; use a lowercase username.");
        }
        db.update("INSERT IGNORE INTO web_admins(username,password_hash,role) VALUES (?,?,?)",
                username, PasswordUtil.hashPassword(password), role);
    }
}

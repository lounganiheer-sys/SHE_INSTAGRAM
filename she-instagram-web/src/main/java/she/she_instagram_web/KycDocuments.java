package she.she_instagram_web;

import jakarta.servlet.http.HttpServletRequest;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class KycDocuments {
    private static final int LIMIT = 2 * 1024 * 1024;
    private static final Set<String> SLOTS = Set.of("selfie", "front", "back");
    private static final String CONSENT = "manual-v1";
    private static final SecureRandom RANDOM = new SecureRandom();

    record Sealed(byte[] nonce, byte[] ciphertext) {}
    record Draft(String id, String owner, Instant created, Map<String, Sealed> files) {}

    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final SecretKeySpec key;
    private final Set<String> reviewers;

    KycDocuments(JdbcTemplate db, TransactionTemplate tx, @Value("${she.kyc.mode}") String mode,
            @Value("${she.kyc.document-key}") String base64, @Value("${she.kyc.reviewers}") String usernames,
            @Value("${server.servlet.session.cookie.secure:true}") boolean secureCookie) {
        this.db = db;
        this.tx = tx;
        reviewers = java.util.Arrays.stream(usernames.split(",")).map(String::strip)
                .filter(name -> !name.isEmpty()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        if ("synthetic".equals(mode)) {
            key = null;
        } else if ("real".equals(mode)) {
            byte[] bytes = Base64.getDecoder().decode(base64);
            if (bytes.length != 32 || reviewers.isEmpty() || !secureCookie) {
                throw new IllegalArgumentException("Real KYC requires secure cookies, a 32-byte Base64 document key, and an explicit reviewer allowlist.");
            }
            key = new SecretKeySpec(bytes, "AES");
        } else {
            throw new IllegalArgumentException("SHE_KYC_MODE must be synthetic or real.");
        }
    }

    boolean real() {
        return key != null;
    }

    String consentVersion() {
        return CONSENT;
    }

    public boolean reviewer(String username) {
        return real() && reviewers.contains(username);
    }

    public void requireHttps(HttpServletRequest request) {
        if (!request.isSecure()) throw forbidden("Real identity documents require HTTPS.");
    }

    void draftUpload(HttpServletRequest request, String owner, String slot, String consent) throws IOException {
        requireHttps(request);
        if (!real() || !CONSENT.equals(consent)) throw forbidden("Real-document uploads require explicit consent.");
        if (!SLOTS.contains(slot)) throw Checks.bad("Choose a valid identity field.");
        if (request.getContentLengthLong() > LIMIT) throw Checks.bad("Each image must be at most 2 MB.");
        byte[] bytes = request.getInputStream().readNBytes(LIMIT + 1);
        if (bytes.length == 0 || bytes.length > LIMIT) throw Checks.bad("Each image must be at most 2 MB.");
        var session = request.getSession();
        Draft draft = (Draft) session.getAttribute("kycDraft");
        if (!current(draft, owner)) {
            draft = new Draft(UUID.randomUUID().toString(), owner, Instant.now(), new ConcurrentHashMap<>());
            session.setAttribute("kycDraft", draft);
        }
        draft.files().put(slot, encrypt(draft.id(), slot, sanitize(bytes)));
    }

    Draft submission(HttpServletRequest request, String owner, String consent) {
        requireHttps(request);
        if (!real() || !CONSENT.equals(consent)) throw forbidden("Confirm consent before submitting identity documents.");
        Draft draft = (Draft) request.getSession().getAttribute("kycDraft");
        if (!current(draft, owner)) throw Checks.bad("Upload your identity evidence again.");
        return new Draft(draft.id(), owner, draft.created(), Map.copyOf(draft.files()));
    }

    private boolean current(Draft draft, String owner) {
        return draft != null && java.util.Objects.equals(draft.owner(), owner)
                && draft.created().plus(15, ChronoUnit.MINUTES).isAfter(Instant.now());
    }

    void persist(Draft draft) {
        db.update("INSERT INTO web_kyc_document_sets(request_id,consent_version,expires_at) VALUES (?,?,?)",
                draft.id(), CONSENT, Timestamp.from(Instant.now().plus(7, ChronoUnit.DAYS)));
        draft.files().forEach((slot, file) -> db.update(
                "INSERT INTO web_kyc_documents(request_id,slot,nonce,ciphertext) VALUES (?,?,?,?)",
                draft.id(), slot, file.nonce(), file.ciphertext()));
    }

    public byte[] view(String id, String slot, String reviewer, HttpServletRequest request) {
        requireHttps(request);
        if (!reviewer(reviewer)) throw forbidden("You are not an authorized real-document reviewer.");
        return db.query("""
            SELECT d.nonce,d.ciphertext FROM web_kyc_documents d JOIN web_kyc_document_sets s ON s.request_id=d.request_id
            WHERE d.request_id=? AND d.slot=? AND s.erased_at IS NULL AND s.expires_at>CURRENT_TIMESTAMP(3)
            """, (rs, row) -> decrypt(id, slot, rs.getBytes(1), rs.getBytes(2)), id, slot)
                .stream().findFirst().orElseThrow(Checks::missing);
    }

    @Transactional
    public void erase(String id) {
        if (db.queryForList("SELECT id FROM web_kyc_requests WHERE id=? FOR UPDATE", String.class, id).isEmpty()) return;
        if (db.update("UPDATE web_kyc_document_sets SET erased_at=CURRENT_TIMESTAMP(3) WHERE request_id=? AND erased_at IS NULL",
                id) == 0) return;
        db.update("DELETE FROM web_kyc_documents WHERE request_id=?", id);
        db.update("""
            UPDATE web_kyc_requests SET status='Rejected',reason='Documents were deleted or expired. Submit again if you wish.'
            WHERE id=? AND status='Pending'
            """, id);
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 300_000)
    void eraseExpired() {
        try {
            db.queryForList("""
                SELECT request_id FROM web_kyc_document_sets
                WHERE erased_at IS NULL AND expires_at<=CURRENT_TIMESTAMP(3) LIMIT 100
                """, String.class).forEach(id -> tx.executeWithoutResult(status -> erase(id)));
        } catch (DataAccessException failure) {
            org.slf4j.LoggerFactory.getLogger(KycDocuments.class).warn("Identity document retention cleanup could not reach the migrated database.");
        }
    }

    private Sealed encrypt(String id, String slot, byte[] bytes) {
        byte[] nonce = new byte[12];
        RANDOM.nextBytes(nonce);
        return new Sealed(nonce, crypt(Cipher.ENCRYPT_MODE, id, slot, nonce, bytes));
    }

    private byte[] decrypt(String id, String slot, byte[] nonce, byte[] bytes) {
        return crypt(Cipher.DECRYPT_MODE, id, slot, nonce, bytes);
    }

    private byte[] crypt(int mode, String id, String slot, byte[] nonce, byte[] bytes) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD((id + "/" + slot).getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(bytes);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Identity document could not be processed", e);
        }
    }

    private static byte[] sanitize(byte[] bytes) {
        try (var stream = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw Checks.bad("Use one JPEG or PNG image per field.");
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!Set.of("jpeg", "png").contains(format) || (long) width * height > 12_000_000) {
                    throw Checks.bad("Use a JPEG or PNG image up to 12 megapixels.");
                }
                double scale = Math.min(1, 2000.0 / Math.max(width, height));
                var clean = new BufferedImage(Math.max(1, (int)(width * scale)),
                        Math.max(1, (int)(height * scale)), BufferedImage.TYPE_INT_RGB);
                var canvas = clean.createGraphics();
                try {
                    canvas.setColor(Color.WHITE);
                    canvas.fillRect(0, 0, clean.getWidth(), clean.getHeight());
                    canvas.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    canvas.drawImage(reader.read(0), 0, 0, clean.getWidth(), clean.getHeight(), null);
                } finally {
                    canvas.dispose();
                }
                var out = new ByteArrayOutputStream();
                ImageIO.write(clean, "jpeg", out);
                if (out.size() > LIMIT) throw Checks.bad("The processed image exceeds the 2 MB limit.");
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw Checks.bad("The identity image could not be read.");
        }
    }

    private static ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }
}

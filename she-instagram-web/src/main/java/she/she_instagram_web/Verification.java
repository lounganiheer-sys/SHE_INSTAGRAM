package she.she_instagram_web;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
class Verification {
    record Evidence(boolean selfie, boolean cnicPair, KycDocuments.Draft draft) {}
    record Status(String email, boolean emailVerified, String status, String reason, Instant submittedAt, boolean documentsAvailable) {}
    private final JdbcTemplate db;
    private final ProfileAccess access;
    private final KycDocuments documents;

    Verification(JdbcTemplate db, ProfileAccess access, KycDocuments documents) {
        this.db = db;
        this.access = access;
        this.documents = documents;
    }

    Evidence check(MultipartFile selfie, MultipartFile front, MultipartFile back) {
        boolean hasSelfie = sample(selfie, "selfie");
        boolean hasFront = sample(front, "cnic-front");
        boolean hasBack = sample(back, "cnic-back");
        if (hasFront != hasBack || !hasSelfie && !hasFront) {
            throw Checks.bad("Choose the sample selfie, both sides of the sample CNIC, or all three files.");
        }
        return new Evidence(hasSelfie, hasFront, null);
    }

    Evidence realEvidence(KycDocuments.Draft draft) {
        var files = draft.files();
        boolean selfie = files.containsKey("selfie");
        boolean front = files.containsKey("front");
        boolean back = files.containsKey("back");
        if (front != back || !selfie && !front) throw Checks.bad("Provide a selfie, both sides of the CNIC, or all three.");
        return new Evidence(selfie, front, draft);
    }

    @Transactional
    public void eraseOwnedDocuments(String username) {
        access.lockPair(username, username);
        db.queryForList("""
            SELECT d.request_id FROM web_kyc_document_sets d JOIN web_kyc_requests k ON k.id=d.request_id
            WHERE k.username=? AND d.erased_at IS NULL
            """, String.class, username).forEach(documents::erase);
    }

    @Transactional
    public void submit(String username, Evidence evidence) {
        access.lockPair(username, username);
        Status current = status(username);
        if (!current.emailVerified()) throw Checks.bad("Verify your email before submitting evidence.");
        if (!current.status().equals("Unverified") && !current.status().equals("Rejected")) {
            throw Checks.bad("This account already has a pending or approved request.");
        }
        String requestId = evidence.draft() == null ? UUID.randomUUID().toString() : evidence.draft().id();
        db.update("""
            INSERT INTO web_kyc_requests(id,username,status,selfie,cnic_pair) VALUES (?,?,'Pending',?,?)
            """, requestId, username, evidence.selfie(), evidence.cnicPair());
        if (evidence.draft() != null) documents.persist(evidence.draft());
    }

    Status status(String username) {
        return db.queryForObject("""
            SELECT u.email,COALESCE(s.email_verified,FALSE),COALESCE(k.status,'Unverified'),COALESCE(k.reason,''),k.submitted_at,
                   EXISTS(SELECT 1 FROM web_kyc_requests r JOIN web_kyc_document_sets d ON d.request_id=r.id
                       WHERE r.username=u.username AND d.erased_at IS NULL AND d.expires_at>CURRENT_TIMESTAMP(3))
            FROM web_users u LEFT JOIN web_account_state s ON s.username=u.username
            LEFT JOIN (SELECT username,status,reason,submitted_at FROM web_kyc_requests
                WHERE username=? ORDER BY submitted_at DESC,id DESC LIMIT 1) k ON k.username=u.username
            WHERE u.username=?
            """, (rs, row) -> new Status(rs.getString(1), rs.getBoolean(2), rs.getString(3), rs.getString(4),
                rs.getTimestamp(5) == null ? null : rs.getTimestamp(5).toInstant(), rs.getBoolean(6)), username, username);
    }

    private boolean sample(MultipartFile file, String name) {
        if (file == null || file.isEmpty()) return false;
        try (var approved = new ClassPathResource("static/samples/" + name + ".png").getInputStream()) {
            if (file.getSize() > 64_000 || !Arrays.equals(approved.readAllBytes(), file.getBytes())) {
                throw Checks.bad("Use only the supplied test images. Real identity documents and selfies are rejected.");
            }
        } catch (IOException e) {
            throw Checks.bad("The sample could not be read.");
        }
        return true;
    }
}

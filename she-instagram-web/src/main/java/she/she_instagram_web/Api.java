package she.she_instagram_web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import model.Post;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class Api {
    record Session(String csrf, String username) {}
    record Choice(boolean value) {}
    record Text(String text) {}
    record Password(String password) {}
    record Report(Long commentId) {}
    record Email(String email, String password) {}
    record Code(String code) {}
    record Reply(String text, Long parentId) {}
    private final Accounts accounts;
    private final Profiles profiles;
    private final Posts posts;
    private final Activity activity;
    private final PhotoRenderer photos;
    private final JdbcTemplate db;
    private final EmailVerification emailVerification;
    private final Verification verification;
    private final KycDocuments documents;
    private final Videos videos;

    Api(Accounts accounts, Profiles profiles, Posts posts, Activity activity, PhotoRenderer photos, JdbcTemplate db,
        EmailVerification emailVerification, Verification verification, KycDocuments documents, Videos videos) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.posts = posts;
        this.activity = activity;
        this.photos = photos;
        this.db = db;
        this.emailVerification = emailVerification;
        this.verification = verification;
        this.documents = documents;
        this.videos = videos;
    }

    @GetMapping("/health")
    Map<String, String> health() {
        try {
            db.queryForObject("SELECT COUNT(*) FROM (SELECT username FROM web_users LIMIT 1) AS probe", Integer.class);
            if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM web_schema_migrations WHERE version=2)", Boolean.class))) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Apply the verification migration.");
            }
        } catch (DataAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The application database is unavailable.");
        }
        return Map.of("status", "ok");
    }

    @GetMapping("/session")
    Session session(HttpServletRequest request) {
        HttpSession session = request.getSession();
        String token;
        synchronized (session) {
            token = (String) session.getAttribute("csrf");
            if (token == null) {
                token = Accounts.token();
                session.setAttribute("csrf", token);
            }
        }
        Accounts.Account account = (Accounts.Account) session.getAttribute("account");
        if (!accounts.valid(account)) {
            session.removeAttribute("account");
            return new Session(token, null);
        }
        return new Session(token, account.username());
    }

    @PostMapping("/email/start")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void emailStart(@RequestBody Email input, HttpSession session, HttpServletRequest request) {
        Accounts.Account account = (Accounts.Account) session.getAttribute("account");
        if (account != null) {
            account(session);
            accounts.confirm(account, input.password());
            var status = verification.status(account.username());
            if (status.emailVerified() && status.email().equals(Accounts.email(input.email()))) {
                throw Checks.bad("This email is already verified.");
            }
        }
        session.setAttribute("emailTicket", emailVerification.issue(input.email(), account == null ? null : account.username(), request.getRemoteAddr()));
    }

    @PostMapping("/email/verify")
    Map<String, String> emailVerify(@RequestBody Code input, HttpSession session) {
        Accounts.Account account = (Accounts.Account) session.getAttribute("account");
        if (account != null) account(session);
        EmailVerification.Ticket ticket = emailVerification.verify(
                emailVerification.current(session, account == null ? null : account.username()), input.code());
        if (ticket == null) throw Checks.bad("The code was incorrect, expired, or out of attempts. Request a new code if needed.");
        session.setAttribute("emailTicket", ticket);
        return Map.of("email", ticket.email());
    }

    @PostMapping("/account/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeEmail(@RequestBody Email input, HttpServletRequest request) {
        HttpSession session = request.getSession();
        Accounts.Account account = account(session);
        accounts.confirm(account, input.password());
        signIn(request, accounts.changeEmail(account, emailVerification.verified(session, account.username(), input.email())));
    }

    @GetMapping("/verification")
    Verification.Status verification(HttpSession session) {
        return verification.status(viewer(session));
    }

    @PostMapping(value = "/verification", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    void submitVerification(HttpSession session, @RequestPart(required = false) MultipartFile selfie,
            @RequestPart(required = false) MultipartFile front, @RequestPart(required = false) MultipartFile back,
            @RequestParam(required = false) String consent, HttpServletRequest request) {
        String owner = viewer(session);
        verification.submit(owner, evidence(request, owner, consent, selfie, front, back));
        session.removeAttribute("kycDraft");
    }

    @GetMapping("/verification/config")
    Map<String, Object> verificationConfig() {
        return Map.of("real", documents.real(), "consent", documents.consentVersion());
    }

    @PutMapping(value = "/verification/draft/{slot}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void uploadDocument(HttpSession session, HttpServletRequest request, @PathVariable String slot,
            @RequestHeader("X-KYC-Consent") String consent) throws java.io.IOException {
        Accounts.Account signedIn = (Accounts.Account) session.getAttribute("account");
        String owner = signedIn == null ? null : viewer(session);
        if (owner == null ? !emailVerification.hasVerifiedEmail(session, null) : !verification.status(owner).emailVerified()) {
            throw Checks.forbidden();
        }
        documents.draftUpload(request, owner, slot, consent);
    }

    @DeleteMapping("/verification/draft")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clearDraft(HttpSession session) {
        session.removeAttribute("kycDraft");
    }

    @DeleteMapping("/verification/documents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void eraseDocuments(HttpSession session, HttpServletRequest request, @RequestBody Password input) {
        documents.requireHttps(request);
        var account = account(session);
        accounts.confirm(account, input.password());
        verification.eraseOwnedDocuments(account.username());
    }

    private Verification.Evidence evidence(HttpServletRequest request, String owner, String consent,
            MultipartFile selfie, MultipartFile front, MultipartFile back) {
        if (request instanceof org.springframework.web.multipart.MultipartHttpServletRequest multipart) {
            for (String slot : List.of("selfie", "front", "back")) {
                if (multipart.getFiles(slot).size() > 1) throw Checks.bad("Choose one image per identity field.");
            }
        }
        if (documents.real()) {
            if (selfie != null || front != null || back != null) throw Checks.bad("Use the protected identity upload.");
            return verification.realEvidence(documents.submission(request, owner, consent));
        }
        return verification.check(selfie, front, back);
    }

    @PostMapping(value = "/signup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, String> signup(@RequestParam String fullName, @RequestParam String username, @RequestParam String email,
            @RequestParam String cnic, @RequestParam String password, @RequestPart(required = false) MultipartFile selfie,
            @RequestPart(required = false) MultipartFile front, @RequestPart(required = false) MultipartFile back,
            @RequestParam(required = false) String consent, HttpServletRequest request) {
        HttpSession session = request.getSession();
        if (session.getAttribute("account") != null) throw Checks.bad("Sign out before signing up.");
        emailVerification.verified(session, null, email);
        Accounts.Registration result = accounts.signup(new Accounts.Signup(fullName, username, email, cnic, password),
                evidence(request, null, consent, selfie, front, back), verification);
        signIn(request, result.account());
        return Map.of("username", result.account().username(), "recoveryKey", result.recoveryKey());
    }

    @PostMapping("/login")
    Map<String, String> login(@RequestBody Accounts.Login input, HttpServletRequest request) {
        Accounts.Account account = accounts.login(input);
        signIn(request, account);
        return Map.of("username", account.username());
    }

    @PostMapping("/recover")
    Map<String, String> recover(@RequestBody Accounts.Recovery input, HttpSession session) {
        String key = accounts.recover(input);
        session.invalidate();
        return Map.of("recoveryKey", key);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpSession session) {
        session.invalidate();
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(@RequestBody Password input, HttpSession session) {
        accounts.delete(account(session), input.password());
        session.invalidate();
    }

    @GetMapping("/users")
    List<Profiles.Person> users(HttpSession session, @RequestParam(defaultValue = "") String q,
                                @RequestParam(defaultValue = "0") int offset) {
        return profiles.search(viewer(session), q, offset(offset));
    }

    @GetMapping("/profiles/{username}")
    Profiles.Profile profile(HttpSession session, @PathVariable String username) {
        return profiles.get(viewer(session), Profiles.handle(username));
    }

    @PostMapping(value = "/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(HttpSession session, @RequestParam String name, @RequestParam(defaultValue = "") String bio,
              @RequestParam(defaultValue = "false") boolean isPrivate,
              @RequestParam(defaultValue = "false") boolean removeAvatar,
              @RequestPart(required = false) MultipartFile avatar) {
        String owner = viewer(session);
        byte[] image = avatar == null || avatar.isEmpty() ? null :
                photos.render(avatar, photos.model("", owner, "", 1, false, "None"), 400);
        profiles.edit(owner, name, bio, isPrivate, image, removeAvatar);
    }

    @GetMapping(value = "/profiles/{username}/avatar", produces = MediaType.IMAGE_PNG_VALUE)
    byte[] avatar(HttpSession session, @PathVariable String username) {
        return profiles.avatar(viewer(session), Profiles.handle(username));
    }

    @PutMapping("/profiles/{username}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void follow(HttpSession session, @PathVariable String username, @RequestBody Choice input) {
        profiles.follow(viewer(session), Profiles.handle(username), input.value());
    }

    @PutMapping("/profiles/{username}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(HttpSession session, @PathVariable String username, @RequestBody Choice input) {
        profiles.block(viewer(session), Profiles.handle(username), input.value());
    }

    @GetMapping("/blocks")
    List<String> blocks(HttpSession session) {
        return profiles.blocked(viewer(session));
    }

    @GetMapping("/requests")
    List<Profiles.Person> requests(HttpSession session, @RequestParam(defaultValue = "0") int offset) {
        return profiles.requests(viewer(session), offset(offset));
    }

    @PutMapping("/requests/{username}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void request(HttpSession session, @PathVariable String username, @RequestBody Choice input) {
        profiles.resolve(viewer(session), Profiles.handle(username), input.value());
    }

    @GetMapping("/notifications")
    List<Activity.Notice> notifications(HttpSession session, @RequestParam(defaultValue = "0") int offset) {
        return activity.list(viewer(session), offset(offset));
    }

    @GetMapping("/feed")
    List<Posts.Card> feed(HttpSession session, @RequestParam(defaultValue = "0") int offset) {
        return posts.feed(viewer(session), offset(offset));
    }

    @GetMapping("/profiles/{username}/posts")
    List<Posts.Card> userPosts(HttpSession session, @PathVariable String username, @RequestParam(defaultValue = "0") int offset) {
        return posts.profile(viewer(session), Profiles.handle(username), offset(offset));
    }

    @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, String> post(HttpSession session, @RequestParam(defaultValue = "") String caption, @RequestPart(required = false) List<MultipartFile> images, @RequestPart(required = false) MultipartFile video,
                             @RequestParam(defaultValue = "false") boolean sepia,
                             @RequestParam(defaultValue = "None") String sticker) {
        String owner = viewer(session);
        if (video != null && !video.isEmpty()) {
            if (images != null && images.stream().anyMatch(file -> !file.isEmpty())) {
                throw Checks.bad("Choose photos or one video.");
            }
            return Map.of("id", videos.create(owner, Checks.text(caption, 0, 1000, "Caption"), video));
        }
        if (images == null || images.isEmpty() || images.size() > 8) throw Checks.bad("Choose between one and eight photos.");
        Post post = photos.model(UUID.randomUUID().toString(), owner, Checks.text(caption, 0, 1000, "Caption"),
                images.size(), sepia, sticker);
        List<byte[]> rendered = new ArrayList<>();
        for (MultipartFile image : images) rendered.add(photos.render(image, post, 1200));
        posts.create(post, rendered, rendered.stream().map(photos::thumbnail).toList());
        return Map.of("id", post.getId());
    }

    @GetMapping(value = "/posts/{id}/photos/{index}", produces = MediaType.IMAGE_PNG_VALUE)
    byte[] photo(HttpSession session, @PathVariable UUID id, @PathVariable int index) {
        return posts.image(viewer(session), id.toString(), index);
    }

    @GetMapping("/posts/{id}/previews/{index}")
    ResponseEntity<byte[]> preview(HttpSession session, @PathVariable UUID id, @PathVariable int index) {
        byte[] bytes = posts.preview(viewer(session), id.toString(), index);
        return ResponseEntity.ok().contentType(bytes[0] == (byte) 0xff ? MediaType.IMAGE_JPEG : MediaType.IMAGE_PNG).body(bytes);
    }

    @GetMapping("/posts/{id}/video")
    ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> video(
            HttpSession session, @PathVariable UUID id, @RequestHeader(value = "Range", required = false) String range) {
        return videos.stream(viewer(session), id.toString(), range);
    }

    @PutMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editPost(HttpSession session, @PathVariable UUID id, @RequestBody Text input) {
        posts.edit(viewer(session), id.toString(), input.text());
    }

    @PutMapping("/posts/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void like(HttpSession session, @PathVariable UUID id, @RequestBody Choice input) {
        posts.like(viewer(session), id.toString(), input.value());
    }

    @GetMapping("/posts/{id}/comments")
    List<Posts.Comment> comments(HttpSession session, @PathVariable UUID id,
                                 @RequestParam(defaultValue = "0") long after) {
        return posts.comments(viewer(session), id.toString(), Math.max(0, after));
    }

    @PostMapping("/posts/{id}/comments")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void comment(HttpSession session, @PathVariable UUID id, @RequestBody Reply input) {
        posts.comment(viewer(session), id.toString(), input.text(), input.parentId());
    }

    @DeleteMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(HttpSession session, @PathVariable UUID id) {
        posts.delete(viewer(session), id.toString());
    }

    @PostMapping("/posts/{id}/reports")
    Map<String, String> report(HttpSession session, @PathVariable UUID id, @RequestBody Report input) {
        return Map.of("message", posts.report(viewer(session), id.toString(), input.commentId()));
    }

    @GetMapping("/reports")
    List<model.ModerationReport> reports(HttpSession session, @RequestParam(defaultValue = "0") int offset) {
        return posts.reports(viewer(session), offset(offset));
    }

    @PutMapping("/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(HttpSession session, @PathVariable long id, @RequestBody Choice input) {
        posts.resolve(viewer(session), id, input.value());
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> status(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> tooLarge() {
        return ResponseEntity.status(413).body(Map.of("message", "The upload exceeds the request size limit."));
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Map<String, String>> concurrentWrite() {
        return ResponseEntity.status(409).body(Map.of("message", "This changed at the same time. Refresh and try again."));
    }

    private Accounts.Account account(HttpSession session) {
        Accounts.Account account = (Accounts.Account) session.getAttribute("account");
        if (!accounts.valid(account)) throw Accounts.unauthorized();
        return account;
    }

    private String viewer(HttpSession session) {
        return account(session).username();
    }

    private void signIn(HttpServletRequest request, Accounts.Account account) {
        request.changeSessionId();
        request.getSession().removeAttribute("emailTicket");
        request.getSession().removeAttribute("kycDraft");
        request.getSession().removeAttribute("administrator");
        request.getSession().setAttribute("account", account);
    }

    private static int offset(int value) {
        return Math.max(0, value);
    }
}

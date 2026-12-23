# SHE_INSTAGRAM

A women-focused social media and privacy application developed for a university Software Engineering semester project. The original Java desktop project evolved into a responsive Spring Boot web application with a cloud database.

**Live website:** [https://she-instagram-at0q.onrender.com](https://she-instagram-at0q.onrender.com)  
**Final web source:** [`final-web-version`](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/final-web-version)  
**Deployed application revision (23 December 2026):** [`0377e11`](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/0377e11fd5963dc00d606245b5e628446aaf94cf)

Open the live website on a phone or computer. No IntelliJ IDEA, Java installation or local server is needed to use the hosted application. The [separate admin portal](https://she-instagram-at0q.onrender.com/admin.html) requires authorized administrator credentials.

> The repository's default `main` branch contains the earlier web implementation. For the current application, technical setup and enhanced schema, use `final-web-version`. Documentation-only commits do not change the deployed application code.

## Technology stack

| Layer | Technology |
| --- | --- |
| Frontend | HTML, CSS, JavaScript (responsive browser interface) |
| Backend | Java 21, Spring Boot 4.2.1, Spring MVC and Spring JDBC |
| Database | TiDB Cloud (MySQL-compatible SQL), MySQL Connector/J, HikariCP |
| Email verification | Brevo SMTP with STARTTLS in the deployed setup |
| Media processing | Java image rendering; FFmpeg and FFprobe for video |
| Build and hosting | Maven, Docker, Render (HTTPS) |

**Architecture:** Browser → Spring Boot on Render → TiDB Cloud. The backend uses Brevo to send verification codes. Accounts, social activity and media are stored in the cloud database rather than on Render's temporary filesystem.

## Final features

- Email OTP verification, signup, CNIC format validation, login/logout, password recovery and account settings.
- Manual identity review (KYC): consented selfie or both sides of a CNIC, or all three. Synthetic mode is available for safe demonstrations.
- Public/private profiles, profile editing, user search, follow requests, approval, blocking and personalized feed.
- Single-photo and carousel posts, sepia effects, stickers and short video posts.
- Likes, comments, replies, mentions and activity notifications.
- Reporting, automatic banned-word/spam moderation and review of flagged content by the post owner.
- Separate administrator dashboard for authorized account/content management, KYC decisions and audit records.
- Responsive interface for phones and desktops. Direct messaging has been removed from the final web application.

## Registration and privacy

Signup verifies the email address before identity evidence is submitted. In real-evidence mode, accepted images are JPEG or PNG, up to 2 MB per field, with consent required. Upload a selfie alone or a matched CNIC front/back pair (or all three). Submitted KYC requests remain pending until manual review; the project does **not** perform official government identity or gender verification.

A recovery key is issued at signup. Store it securely: recovery requires the registered email, matching CNIC and recovery key and returns a replacement key. Password hashes, keyed digests and identity document encryption are used as described in the [technical application README](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/blob/final-web-version/she-instagram-web/README.md). Real documents are encrypted, access is restricted to allowlisted reviewers and audited, and documents expire after seven days. Scheduled cleanup runs when the application is active.

**Academic demonstration:** Use fictional details and supplied synthetic evidence in an isolated test environment. Avoid uploading actual CNIC documents to a public demonstration. Never publish credentials, identity keys, document keys, recovery keys or real personal data.

## Design patterns

| Pattern | Purpose | Implementation |
| --- | --- | --- |
| Observer | Trigger persisted notifications from social activity. | `Activity`, `Posts`, `Profiles`, `Notification`, `LikeNotification`, `FollowNotification` |
| Decorator | Apply filters and stickers without modifying base post types. | `Post`, `PostDecorator`, `PhotoPost`, `CarouselPost`, `SepiaFilter`, `StickerDecorator`, `PhotoRenderer` |
| Protection Proxy (conceptual) | Centralized checks protect private profiles and content. | `ProfileAccess`, `Profiles`, `Posts`, `Api` |
| Chain of Responsibility | Process reported content through successive moderation checks. | `ModerationHandler`, `BannedWordsHandler`, `SpamCheckHandler`, `AdminReviewHandler`, `Posts` |

The implementation uses abstraction, encapsulation, inheritance and polymorphism. `ProfileAccess` provides proxy-like protection rather than a separate GoF proxy class.

## Project structure

Use the [final web module](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/final-web-version/she-instagram-web).

- `src/main/java/model/` — post and notification types and decorators.
- `src/main/java/service/` — validation, password utilities and moderation chain.
- `src/main/java/she/she_instagram_web/` — Spring Boot REST API, accounts, profiles, posts, activity, email verification, KYC, video and access control.
- `src/main/java/she/she_instagram_web/admin/` — separate administrator API and bootstrap.
- `src/main/resources/static/` — frontend and admin interface.
- `src/main/resources/schema.sql` and `migrations/` — baseline schema and versioned enhancements.
- `src/test/` and `test/` — Java tests and browser smoke tests.
- `pom.xml`, `Dockerfile` — Maven build and container deployment.

## Deployment and technical setup

The final web application was deployed to Render using Docker and TiDB Cloud. The deployment database connection was repaired by adjusting connection timeouts. The service uses HTTPS, and OTP email uses Brevo. The public site and account creation were confirmed after deployment; individual features should still be exercised in a controlled demo. Render's free instance can take time to wake after inactivity.

For IntelliJ setup, environment-variable names, database migrations, media limits and testing instructions, see the [final application README](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/blob/final-web-version/she-instagram-web/README.md). Keep secrets in the hosting service, not in this repository.

## Database demo queries

Run these **read-only** examples in the TiDB Cloud SQL Editor after selecting the correct database. They use counts rather than emails, CNIC data, private content or credential fields. Use the isolated demonstration database; the advanced tables require migrations 001 and 002.

### Tables and stored records

```sql
SHOW TABLES;
SELECT COUNT(*) AS total_users FROM web_users;
SELECT COUNT(*) AS total_posts FROM web_posts;
SELECT COUNT(*) AS total_photos FROM web_photos;
SELECT COUNT(*) AS total_videos FROM web_videos;
SELECT COUNT(*) AS total_likes FROM web_likes;
SELECT COUNT(*) AS total_comments FROM web_comments;
```

### Follow requests, notifications and verification

```sql
SELECT CASE WHEN accepted THEN 'Approved' ELSE 'Pending' END AS status,
       COUNT(*) AS total
FROM web_follows
GROUP BY accepted;

SELECT COUNT(*) AS total_notifications FROM web_notifications;

SELECT status, COUNT(*) AS total
FROM web_kyc_requests
GROUP BY status;
```

These examples demonstrate persistent database records without returning users' identity details or media.

## Team contributions

Responsibilities are allocated by the project team.

| Member | Contribution |
| --- | --- |
| **Heer** | Core project development and feature integration, filters/stickers, notifications and owner moderation, local database and Spring Boot testing, TiDB migration/integration, complete Render deployment and troubleshooting, Brevo SMTP setup, final documentation, UML references and pattern justification. |
| **Azkaa (Group Leader)** | Group coordination, original GUI improvements and MySQL integration, initial Spring Boot web setup and baseline schema, handwritten Use Case Diagram. |
| **Almas** | Photo/carousel model responsibilities: `Post.java`, `PhotoPost.java`, `CarouselPost.java`; Decorator pattern explanation; Sequence Diagram and Class Diagram preparation. |
| **Danish** | Notification model responsibilities: `Notification.java`, `LikeNotification.java`, `FollowNotification.java`; inheritance and polymorphic message generation. |
| **Hani** | Moderation handler responsibilities: `BannedWordsHandler.java`, `SpamCheckHandler.java`; Chain of Responsibility explanation and application review/testing. |


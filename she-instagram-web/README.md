# SHE_INSTAGRAM — Final Web Application

**Live website:** [https://she-instagram-at0q.onrender.com](https://she-instagram-at0q.onrender.com)  
**Final source branch:** [`final-web-version`](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/final-web-version)  
**Deployed application revision:** [`0377e11`](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/0377e11fd5963dc00d606245b5e628446aaf94cf)

The final web application runs on Render with TiDB Cloud. It is an academic prototype using manual identity review. The [administrator portal](https://she-instagram-at0q.onrender.com/admin.html) is separate from ordinary user login and requires authorized credentials. Do not upload real identity documents for an ordinary public demo; use fictional evidence in an isolated synthetic-mode environment.

## Architecture

Browser (HTML, CSS, JavaScript) → Render (Java 21, Spring Boot 4.2.1, Spring MVC) → TiDB Cloud (Spring JDBC, MySQL-compatible SQL).

The frontend and backend are served by the same application. The repository includes a Dockerfile for packaging the web service, and TiDB Cloud stores the records and uploaded images independently of the web container.

## Implemented functionality

- Email OTP signup, CNIC format validation, authentication, password recovery and account settings.
- Manual KYC with consent-based protected evidence and an independent admin dashboard with audit records.
- Public/private profiles, profile editing, follow requests, approval, blocking and user search.
- Photo and carousel posts, sepia filters, stickers, short videos, likes, comments, replies, mentions and notifications.
- Reporting, automatic moderation and post-owner review.
- Responsive browser interface for desktop and mobile.

## Security and account recovery

At registration, the application issues a private recovery key. Users must save it securely. Password recovery requires the registered email, CNIC and recovery key; a successful reset rotates the recovery key and invalidates older sessions.

Passwords are stored as hashes, and CNIC and recovery values are stored as keyed digests. CNIC validation checks the project-specific format (13 digits and an even final digit); it does not verify government identity. Access to private posts, comments and images is enforced on the server.

## Cloud configuration

Runtime secrets are configured privately in the hosting service and never committed to GitHub.

| Environment variable | Purpose |
| --- | --- |
| `SHE_DB_USER` | TiDB Cloud database username |
| `SHE_DB_PASS` | TiDB Cloud database password |
| `SHE_IDENTITY_KEY` | Stable application secret; preserve it across deployments |
| `SHE_SECURE_COOKIE` | Enable secure session cookies for public HTTPS (default: true) |
| `SHE_DB_INIT_MODE` | Schema initialization mode; normally `never` once tables exist |

The default TiDB connection uses TLS hostname verification. The `web_*` tables persist data across deployments, and the initializer creates missing tables without deleting existing records. Keep the identity key unchanged so existing account recovery works. The application uses in-memory login sessions, so users sign in again after an application restart.

## Project files and testing

The Maven project includes the Spring Boot application, REST API, database-backed services, models, reusable design-pattern components, static web interface and SQL schema. It includes Java tests and a browser smoke-test suite for registration, recovery, privacy, posts, interactions, moderation, notifications, blocking and mobile rendering. Run destructive or account-creating tests against a disposable test database, not the public production database.

For the full feature overview, project structure and design-pattern justification, see the [main project README](../README.md).

## Final verification and administration

The `final-web-version` branch is the source of the deployed final application, including OTP registration, controlled manual KYC, the independent admin dashboard, video, replies and mentions. The messaging interface and endpoints have been removed. The legacy conversation tables remain in TiDB without a destructive migration. Existing user deletion rules still apply when an account is deliberately deleted.

### Configure and run in IntelliJ IDEA

1. Open this folder's `pom.xml` as a Maven project. Select JDK 21 for the project
   and Maven runner. Install FFmpeg and FFprobe on the host and put both on `PATH`
   if you want to upload videos.
2. Duplicate **She Instagram Web** in **Run → Edit Configurations** and leave
   **Store as project file** off. Supply secrets through your local environment,
   a secret manager, or this personal IntelliJ configuration.
3. Set the database, mail and admin settings below. During local HTTP development
   set `SHE_SECURE_COOKIE=false`. Keep TLS hostname verification enabled for TiDB.
4. Run `SheInstagramWebApplication`. Check `/api/health`, open the app on port
   3000, and use `/admin.html` for the independent administrator sign-in.

| Environment variable | Purpose |
| --- | --- |
| `SHE_DB_USER`, `SHE_DB_PASS` | TiDB account credentials |
| `SHE_TIDB_HOST`, `SHE_TIDB_PORT`, `SHE_DB_NAME` | TiDB host, port, and database; set the values for your own TiDB instance |
| `SHE_IDENTITY_KEY` | Keep the same private key for an existing deployment; it protects CNIC and recovery-key lookup and OTP digests |
| `SHE_SMTP_HOST`, `SHE_SMTP_PORT` | SMTP server and STARTTLS port, default 587 |
| `SHE_SMTP_USER`, `SHE_SMTP_PASS` | SMTP credentials from your email provider |
| `SHE_SMTP_FROM` | Sender address authorized by the SMTP provider |
| `SHE_ADMIN_USERNAME`, `SHE_ADMIN_PASSWORD` | Initial independent administrator; use a unique lower-case handle and a 16–128 character password |
| `SHE_REVIEWER_USERNAME`, `SHE_REVIEWER_PASSWORD` | Optional account restricted to KYC review |
| `SHE_DB_MIGRATE` | Enable the enhancement migration for a controlled maintenance run |
| `SHE_DB_INIT_MODE` | Set to `always` only to create baseline tables in an empty database |

The deployed setup uses Brevo SMTP: `smtp-relay.brevo.com`, port `2525`, with STARTTLS enabled. Use your provider-authorized login and sender address and keep the SMTP key private. Set up a compatible real SMTP provider to deliver OTPs beyond the isolated test environment.
The service requires STARTTLS and validates the server identity. The
`SHE_SMTP_STARTTLS=false` override is restricted to a loopback test sink.

Admin passwords are write-once bootstrap inputs. On later startups the existing
hash is retained. Administrator accounts live outside the normal users table;
ordinary user deletion cannot remove an administrator. The dashboard has no
administrator-deletion operation. Keep administrative credentials private.

### Database upgrade and fresh-database option

Back up TiDB and its application identity key before a production migration.
Run the pending migrations once from a single instance with
`SHE_DB_MIGRATE=true` after confirming that the baseline tables exist. The
versioned SQL is in `src/main/resources/migrations/`. Migration 002 adds document storage and leaves prior accounts, KYC submissions and message tables in place. The
runner records completions in `web_schema_migrations` and can rerun an interrupted
step because each table uses `CREATE TABLE IF NOT EXISTS`. Turn the flag off
after verifying `/api/health`. The migration creates new tables and leaves baseline
rows intact. Accounts without an email verification record are considered
unverified and can verify or change email after confirming their password.

For a fresh start, create a **new empty database** in TiDB Cloud and point
`SHE_DB_NAME` at it. Enable `SHE_DB_INIT_MODE=always` and `SHE_DB_MIGRATE=true`
for its first start. Check health, then turn both flags off for regular starts.
The existing database can remain in place.

### Identity evidence and email settings

**Synthetic mode is the default.** Use the test-image buttons on the identity step. The server accepts only its supplied synthetic samples. Sign-up still checks the female CNIC format. Use fictional account details in tests.

Enable real documents only in a controlled HTTPS deployment after agreeing on consent, access, and retention with the project owner. Set `SHE_KYC_MODE=real`, a separate Base64-encoded 32-byte `SHE_KYC_DOCUMENT_KEY` (generate it with `openssl rand -base64 32`), and `SHE_KYC_REVIEWERS` to a comma-separated allowlist of existing administrators or reviewers. Keep secure cookies enabled. Provide HTTPS through the app or a trusted reverse proxy. The application requires consent and accepts one JPEG or PNG per field, up to 2 MB each. A selfie alone or both sides of the CNIC (or all three) is sufficient. Incomplete CNIC pairs are rejected. For the signup wizard, verify email first, choose valid images, tick the consent checkbox, select **Review submission**, then **Create account and submit**.

Uploads are processed in memory, re-encoded without uploaded metadata, and stored encrypted in TiDB. Access to real images is limited to allowlisted administrative users and audited. Owners can delete their images from **Verification** after confirming their password. Allowlisted reviewers can also erase them. Documents expire after seven days and are purged by the running application. If images are erased while a review is pending, the applicant can submit again. If you operate database backups, apply an appropriate separate retention policy to their encrypted copies. Preserve the document key securely while unexpired images still need review.

The review is manual. The application makes no NADRA verification claim, and a selfie alone does not establish government identity. Verified users see their email status on **Verification**. To change an email, open **Account settings**, confirm the current password, and verify the new address with OTP. Use the existing `SHE_SMTP_*` variables for Brevo or another compatible STARTTLS provider.

### Runtime and tests

Docker includes FFmpeg and FFprobe. The application reads `PORT` from the hosting environment (3000 is the local default; Render provided 10000 in deployment). Render terminates HTTPS. The deployment used a 30-second Hikari connection timeout and 30-second JDBC connection / 60-second socket timeouts, preserving TLS identity verification; after baseline and enhancement migrations were prepared, initialization and migration were disabled for ordinary starts.
Photos accept JPEG, PNG or GIF, up to 6 MB per image and eight images per post. Short videos accept MP4 or WebM, up to 24 MB and 90 seconds. Videos are transcoded to streaming MP4 and stored in bounded TiDB chunks.
Media endpoints enforce the same access rules as photos, including byte-range
requests. New photos include smaller feed previews and preserve the full
rendered original; legacy photos still work. Private account access rules continue to protect posts and media.

Run `./mvnw verify` for Java tests. The JDBC integration tests require
`SHE_RUN_DB_TESTS=true` and an isolated TiDB database. The browser suite
requires Playwright, FFmpeg, the running test app, and a loopback SMTP sink
that saves each delivered verification code as a file named by recipient.
Set `SHE_TEST_MAIL_DIR` to that directory and provide the disposable admin and
reviewer passwords as `SHE_TEST_ADMIN_PASS` and `SHE_TEST_REVIEWER_PASS`.
Never point these tests at the deployed TiDB database.

```sh
# In a separate terminal, start the local sink on 127.0.0.1:2525.
python3 test/smtp-sink.py /path/to/private-test-mail

# Point the running test app at it with SHE_SMTP_HOST=127.0.0.1,
# SHE_SMTP_PORT=2525, SHE_SMTP_FROM=verification@example.invalid,
# and SHE_SMTP_STARTTLS=false.
npm install --no-save --package-lock=false playwright
npx playwright install chromium
node test/browser-smoke.cjs
```

For a real-mode regression on an isolated test database, start the app with a
locally trusted HTTPS certificate, secure cookies, and the test reviewer on the
real-document allowlist. Set `SHE_TEST_HTTPS_URL` and `SHE_TEST_CA` (the path to the
test CA certificate), then run `python3 test/real-kyc-smoke.py` with the same test
mail directory and administrator/reviewer credentials. This script uploads only
the supplied fictional fixtures.

## Deployment validation

The public site and account creation were confirmed following the 23 December 2026 deployment. Test all remaining flows (OTP delivery, media, privacy, recovery, moderation and reviewer access) in a controlled environment before accepting real identity documents. Do not expose or reuse credentials shown in screenshots. Team responsibilities and the current live link are in the [repository README](../README.md).

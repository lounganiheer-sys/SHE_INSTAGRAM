# SHE_INSTAGRAM — Final Web Application

**Existing production website:** [https://she-instagram.onrender.com/](https://she-instagram.onrender.com/)

This branch implements enhancements for the women-focused web application. The existing Render service remains on its deployed version.

## Architecture

Browser (HTML, CSS, JavaScript) → Render (Java 21, Spring Boot 4.2.1, Spring MVC) → TiDB Cloud (Spring JDBC, MySQL-compatible SQL).

The frontend and backend are served by the same application. The repository includes a Dockerfile for packaging the web service, and TiDB Cloud stores the records and uploaded images independently of the web container.

## Implemented functionality

- Account registration, CNIC format validation, authentication and password recovery.
- Public/private profiles, profile editing, follow requests, approval, blocking and user search.
- Photo and carousel posts, sepia filters, stickers, likes, comments and notifications.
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

## Enhanced verification and administration

The `enhanced-web-version` branch adds email OTP, demo KYC, an independent admin
dashboard, caption editing, compressed video, comment replies and mentions, and
private messages. It keeps the TiDB profile and the original pink theme.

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
| `SHE_TIDB_HOST`, `SHE_TIDB_PORT`, `SHE_DB_NAME` | TiDB host, port, and database; the existing defaults are kept |
| `SHE_IDENTITY_KEY` | Keep the same private key for an existing deployment; it protects CNIC and recovery-key lookup and OTP digests |
| `SHE_SMTP_HOST`, `SHE_SMTP_PORT` | SMTP server and STARTTLS port, default 587 |
| `SHE_SMTP_USER`, `SHE_SMTP_PASS` | SMTP credentials from your email provider |
| `SHE_SMTP_FROM` | Sender address authorized by the SMTP provider |
| `SHE_ADMIN_USERNAME`, `SHE_ADMIN_PASSWORD` | Initial independent administrator; use a unique lower-case handle and a 16–128 character password |
| `SHE_REVIEWER_USERNAME`, `SHE_REVIEWER_PASSWORD` | Optional account restricted to KYC review |
| `SHE_DB_MIGRATE` | Enable the enhancement migration for a controlled maintenance run |
| `SHE_DB_INIT_MODE` | Set to `always` only to create baseline tables in an empty database |

Set up a real SMTP provider to deliver OTPs beyond the isolated test environment.
The service requires STARTTLS and validates the server identity. The
`SHE_SMTP_STARTTLS=false` override is restricted to a loopback test sink.

Admin passwords are write-once bootstrap inputs. On later startups the existing
hash is retained. Administrator accounts live outside the normal users table;
ordinary user deletion cannot remove an administrator. The dashboard has no
administrator-deletion operation. Keep administrative credentials private.

### Database upgrade and fresh-database option

Back up TiDB and its application identity key before a production migration.
Run the enhancement migration once from a single instance with
`SHE_DB_MIGRATE=true` after confirming that the baseline tables exist. The
versioned SQL is in `src/main/resources/migrations/001-enhancements.sql`. The
runner records completions in `web_schema_migrations` and can rerun an interrupted
step because each table uses `CREATE TABLE IF NOT EXISTS`. Turn the flag off
after verifying `/api/health`. The migration creates new tables and leaves baseline
rows intact. Accounts without an email verification record are considered
unverified and can verify or change email after confirming their password.

For a fresh start, create a **new empty database** in TiDB Cloud and point
`SHE_DB_NAME` at it. Enable `SHE_DB_INIT_MODE=always` and `SHE_DB_MIGRATE=true`
for its first start. Check health, then turn both flags off for regular starts.
The existing database can remain in place.

The demo verification flow accepts only the exact downloadable synthetic
samples. A request stores sample identifiers, status and review notes. Actual
CNIC or selfie images are rejected. Approval records a demo review only; a
selfie-only submission does not establish government identity. Rejected
accounts can submit again from **Verification** after verifying email.

### Runtime and tests

Docker includes FFmpeg and serves the app on port 3000 behind an HTTPS proxy.
Videos are transcoded to streaming MP4 and stored in bounded TiDB chunks.
Media endpoints enforce the same access rules as photos, including byte-range
requests. New photos include smaller feed previews and preserve the full
rendered original; legacy photos still work. Message threads are accessible
only to their participants. Sending to a private account requires an accepted
follow. Blocking hides the thread from both participants.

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

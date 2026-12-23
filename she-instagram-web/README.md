# SHE_INSTAGRAM — Earlier Web Application (main branch)

**Current public website:** [https://she-instagram-at0q.onrender.com](https://she-instagram-at0q.onrender.com)

**Important:** This folder on the default `main` branch preserves an earlier Spring Boot web implementation. The final deployed application uses [`final-web-version`](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/tree/final-web-version/she-instagram-web), with email OTP, controlled KYC, an independent admin interface, video and threaded replies. For current setup, use the [final application README](https://github.com/lounganiheer-sys/SHE_INSTAGRAM/blob/final-web-version/she-instagram-web/README.md). Do not deploy the earlier version or use its schema to overwrite the final database.

The information below describes the earlier web implementation.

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

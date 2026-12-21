# SHE_INSTAGRAM

A women-focused photo-sharing web application developed as a university Software Engineering semester project, with privacy, account recovery and content moderation features.

**Live website:** [https://she-instagram.onrender.com/](https://she-instagram.onrender.com/)

## Technology stack

| Layer | Technology |
| --- | --- |
| Frontend | HTML, CSS and JavaScript (responsive web interface) |
| Backend | Java 21, Spring Boot 4.2.1, Spring MVC and Spring JDBC |
| Database | TiDB Cloud (MySQL-compatible SQL database) |
| Build | Maven |
| Cloud hosting | Render (Docker, HTTPS) |

## Features

- Sign up with CNIC format validation (13 digits and even final digit), log in, log out and recover an account.
- Edit profile, bio and photo; switch between public and private accounts.
- Search users, follow/unfollow, review follow requests and block/unblock users.
- Create single-photo and carousel posts with captions, sepia filters and stickers.
- View a feed, like posts, comment and receive activity notifications.
- Report posts and comments; automatically moderate banned/spam content and review flagged content as the post owner.
- Save application records and uploaded images in the cloud database.

The CNIC rule is a project-level format check, not government identity verification. Save the private recovery key shown at signup: password recovery requires the email, CNIC and recovery key. A successful password reset issues a new recovery key.

## Design patterns

| Pattern | Purpose | Implemented in |
| --- | --- | --- |
| Observer | Spring events trigger persistent notifications for posts, likes, follows and comments. | `Activity`, `Posts`, `Profiles`, `Notification`, `LikeNotification`, `FollowNotification` |
| Decorator | Apply filters and stickers without changing base post models. | `Post`, `PostDecorator`, `PhotoPost`, `CarouselPost`, `SepiaFilter`, `StickerDecorator`, `PhotoRenderer` |
| Protection Proxy | Enforce access to private profiles and content and block unauthorized users. | `ProfileAccess`, `Profiles`, `Posts`, `Api` |
| Chain of Responsibility | Process reported content through banned-word, spam and owner-review handlers. | `ModerationHandler`, `BannedWordsHandler`, `SpamCheckHandler`, `AdminReviewHandler`, `Posts` |

## Project structure

The current Spring Boot application is in [`she-instagram-web/`](she-instagram-web/).

- `src/main/java/model/` — post and notification models, decorators.
- `src/main/java/service/` — reusable validation, password and moderation components.
- `src/main/java/she/she_instagram_web/` — Spring Boot application, REST API, database-backed services, access control.
- `src/main/resources/static/` — browser interface.
- `src/main/resources/schema.sql` — database schema.
- `src/test/` and `test/` — Java tests and browser smoke tests.
- `pom.xml` and `Dockerfile` — Maven build and deployment.

## Run locally

1. Open `she-instagram-web/pom.xml` as a Maven project in IntelliJ IDEA; select JDK 21.
2. Configure the runtime environment variables `SHE_DB_USER`, `SHE_DB_PASS`, and a stable `SHE_IDENTITY_KEY` through a private run configuration. Set `SHE_SECURE_COOKIE=false` only for local HTTP.
3. Run `SheInstagramWebApplication` or use `mvnw.cmd spring-boot:run` on Windows from the application folder.
4. Open [http://localhost:3000/](http://localhost:3000/) and check [http://localhost:3000/api/health](http://localhost:3000/api/health).

See the [application README](she-instagram-web/README.md) for detailed TiDB setup, environment variables, database initialization, testing and deployment. The hosted application uses HTTPS and server-side database connectivity; no local Java installation is required to use the public website.

Never commit database credentials, identity secrets, recovery keys or real personal data.

## Source version

The default `main` branch contains the final Spring Boot + TiDB application. Earlier desktop and local web versions remain in Git history and legacy branches. The deployed source branch is retained until the hosting configuration has been verified.

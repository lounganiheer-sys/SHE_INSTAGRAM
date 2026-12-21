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

## Access the deployed website

Open [https://she-instagram.onrender.com/](https://she-instagram.onrender.com/) from a desktop or mobile browser. No IntelliJ IDEA, Java installation or personal server is needed to use the hosted application.

Render runs the Spring Boot application, which serves the responsive frontend and REST API. TiDB Cloud stores account data, posts, images, follows and notifications. 

**System flow:** Browser → Render (Spring Boot) → TiDB Cloud

For technical configuration, security and testing details, see the [application README](she-instagram-web/README.md). Never commit database credentials, identity secrets, recovery keys or real personal data.

## Source version

The default `main` branch contains the final Spring Boot + TiDB web application.

## Team Contributions

- **HEER:** Core project development, feature improvements, TiDB Cloud integration, Spring Boot configuration, application testing, UML diagram references, project documentation, and pattern justification.

<!-- Add your own entry using: - **Name (@GitHubUsername)** — actual work completed, files or deliverables. -->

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

## Database Demo Queries

Open the TiDB Cloud SQL Editor for the project's database connection. Run these read-only SQL queries to demonstrate that the application stores and retrieves records from the cloud database. Use test accounts only during the demonstration; do not expose real users' emails or private data.

### 1. Display the database tables

This selects the application's database and lists all of its tables, including users, posts, photos, follows, likes, comments, notifications and reports.

```sql
USE she_instagram_web;
SHOW TABLES;
```

### 2. Display registered users, emails and their posts

This shows each username, full name, email, post caption and photo count. Users without posts also appear, with empty post values.

```sql
SELECT u.username, u.full_name, u.email,
       p.caption, p.photo_count
FROM web_users u
LEFT JOIN web_posts p ON u.username = p.username;
```

### 3. Display posts and engagement counts

This shows the post author's username, caption, number of uploaded photos, total likes and total comments for each post.

```sql
SELECT p.username, p.caption, p.photo_count,
       (SELECT COUNT(*) FROM web_likes l
        WHERE l.post_id = p.id) AS likes,
       (SELECT COUNT(*) FROM web_comments c
        WHERE c.post_id = p.id) AS comments
FROM web_posts p;
```

### 4. Display followers and follow requests

This identifies who follows whom and whether the follow is approved or still pending.

```sql
SELECT follower, followed,
       CASE WHEN accepted = TRUE THEN 'Approved'
            ELSE 'Pending' END AS status
FROM web_follows;
```

### 5. Display notifications

This shows the notification recipient, the user who triggered the event, the notification message and its creation time.

```sql
SELECT recipient, actor, message, created_at
FROM web_notifications;
```

These queries do not modify, insert or delete any records. Password hashes, CNIC digests, recovery digests and database credentials are deliberately excluded.

## Team Contributions

- **HEER:** Core project development, feature improvements, TiDB Cloud integration, Spring Boot configuration, application testing, UML diagram references, project documentation, and pattern justification.
  
- **AZKAA:** GUI design improvements, MySQL database integration, Render cloud deployment, public hosting configuration, and handwritten Use Case Diagram.

- **ALMAS:** Photo and carousel post module responsibilities (Post.java, PhotoPost.java, CarouselPost.java), Sequence Diagram and Class Diagram preparation.

- - **DANISH:** Notification module responsibilities (Notification.java, LikeNotification.java, FollowNotification.java), including inheritance and notification behavior.

## Final web branch

The project on `final-web-version` includes email verification, synthetic and opt-in real-document KYC, independent administration, video, and nested comments. The messaging routes and UI have been removed. See the [web project guide](she-instagram-web/README.md) for IntelliJ setup, identity document settings and the non-destructive TiDB migrations.

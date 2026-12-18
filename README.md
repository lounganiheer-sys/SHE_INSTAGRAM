# SHE_INSTAGRAM (Java Swing + MySQL)

A women-focused photo-sharing social app (Instagram-style) with a modern web-inspired Java Swing GUI, privacy & safety controls, and MySQL database support.

## Features
- **Sign-up & Profile**: Bio, profile photo, public or private account (`LoginFrame`, `SignupFrame`, `ProfileFrame`, `EditProfileFrame`).
- **Create Posts**: `PhotoPost` and `CarouselPost` with captions, filters (`SepiaFilter`), and stickers (`StickerDecorator`).
- **Follow / Unfollow**: Public accounts follow immediately; private accounts require follow-request approval (`SearchUserFrame`, `NotificationsFrame`).
- **Home Feed**: Centered web-style feed of followed users' posts (newest first) with likes, comments, and reporting (`HomeFrame`).
- **Safety Controls**: Block users, automatically hide comments with banned words, and report abusive content through a moderation chain.
- **Notifications**: Follow requests and activity notifications.

## Pattern Justification Table

| Pattern | Problem Solved | Participating Classes | File / Location |
|---|---|---|---|
| **Observer** | Automatically notifies followers on new posts and notifies post owners on likes/comments/follows. | `NotificationService`, `Notification`, `FollowNotification`, `LikeNotification` | `src/service/NotificationService.java`, `src/model/Notification.java` |
| **Decorator** | Dynamically stacks filters and stickers onto a `Post` without modifying `PhotoPost` or `CarouselPost`. | `Post`, `PostDecorator`, `SepiaFilter`, `StickerDecorator` | `src/model/PostDecorator.java`, `src/model/SepiaFilter.java`, `src/model/StickerDecorator.java` |
| **Proxy (Protection)** | Blocks unauthorized viewers and non-followers from viewing private profile posts. | `ProfileProxy`, `ProfileService` | `src/service/ProfileProxy.java` |
| **Chain of Responsibility** | Passes reported content through sequential moderation stages (`BannedWords` → `SpamCheck` → `AdminReview`). | `ModerationHandler`, `BannedWordsHandler`, `SpamCheckHandler`, `AdminReviewHandler` | `src/service/ModerationHandler.java` |

## How to Run the GUI

From `E:\Old PC Data\My\She\SHE_INSTAGRAM`:
```powershell
javac -d out\production\SHE_INSTAGRAM src\Main.java src\gui\*.java src\model\*.java src\service\*.java
java -cp out\production\SHE_INSTAGRAM Main
```

## MySQL Database Setup & Data Import

1. Start MySQL on port `3306` (database: `mydb`, user: `root`). Configure the connection with `SHE_DB_URL`, `SHE_DB_USER`, and `SHE_DB_PASS` as environment variables.
2. Ensure `mysql-connector-j-8.4.0.jar` is in `lib\`.
3. Import existing `.txt` data into MySQL:
   ```powershell
   javac -d out\production\SHE_INSTAGRAM src\service\DatabaseConfig.java src\service\DataImporter.java
   java -cp "out\production\SHE_INSTAGRAM;lib\*" service.DataImporter
   ```

## GitHub Guide: How to Push This Project

1. Open PowerShell in `E:\Old PC Data\My\She\SHE_INSTAGRAM`:
   ```powershell
   cd "E:\Old PC Data\My\She\SHE_INSTAGRAM"
   ```
2. Initialize Git and commit your files:
   ```powershell
   git init
   git add .
   git commit -m "Initial commit: SHE_INSTAGRAM Java Swing GUI + MySQL"
   ```
3. Create a new repository on [GitHub](https://github.com/new) (do **not** initialize with a README), then link and push:
   ```powershell
   git branch -M main
   git remote add origin https://github.com/<your-username>/<your-repo-name>.git
   git push -u origin main
   ```
4. For future updates:
   ```powershell
   git add .
   git commit -m "Describe your change"
   git push
   ```

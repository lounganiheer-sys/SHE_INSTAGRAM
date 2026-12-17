# She Instagram Web

The browser version lives in this directory on the `web-version` branch. The Swing entry point, source tree, bundled connector, legacy importer, and desktop SQL schema are still available at the repository root.

## Run locally

Use Docker Engine with Compose, or Java 21, Maven, and MySQL 8.4. End users only need a browser.

```sh
cd web-version
cp .env.example .env
```

Set `SHE_DB_PASS`, `MYSQL_ROOT_PASSWORD`, and `SHE_IDENTITY_KEY` in the ignored `.env` file. Generate three distinct values with `openssl rand -hex 32`. Keep the identity key stable and backed up with the database. It protects CNIC lookup and recovery-key digests.

```sh
docker compose up --build -d
docker compose ps
```

Docker's default build downloads Maven dependencies from Central. For a restricted builder, populate a clean Maven cache with `mvn -Dmaven.repo.local=/path/to/m2 verify` on a trusted machine and pass that cache as the named `maven_repository` build context:

```sh
# From the repository root
docker build --build-context maven_repository=/path/to/m2 \
  -f web-version/Dockerfile -t she-instagram-web:1.0.0 .
cd web-version
docker compose up --no-build -d
```

Open http://localhost:3000/ on the machine running Compose. To run directly, supply `SHE_DB_URL`, `SHE_DB_USER`, `SHE_DB_PASS`, and `SHE_IDENTITY_KEY` through the shell or runtime secret manager, then run `mvn package` and `java -Djava.awt.headless=true -jar target/she-instagram-web-1.0.0.jar`. Set `PORT` if needed. Use an existing empty MySQL database and a database account with access to create the web tables. The boot initializer is safe to rerun with the current schema.

## Host the website

On a Linux host, deploy the Compose stack with a persistent Docker volume and point an HTTPS reverse proxy or hosting platform at port 3000. Configure the public DNS name and TLS on that proxy, set `SHE_SECURE_COOKIE=true`, and expose only the HTTPS service. Trust forwarded headers only from the proxy. Compose keeps MySQL internal. For managed MySQL, deploy the Dockerfile from the repository root and supply the externally provisioned database URL, user, and password through the host's secret manager. Enable and verify TLS for that database connection. Keep the database and identity key across redeploys, and back both up. Photos and profile images are stored in MySQL, so the app container does not need a separate upload volume. The app currently uses one web replica with in-memory login sessions. A web restart requires users to sign in again.

## Desktop and web mapping

| Swing area | Browser and backend |
| --- | --- |
| `Main`, `Theme`, `LoginFrame`, `SignupFrame`, `UserService`, `User`, `PasswordUtil` | The web entry point launches Spring Boot. The browser keeps the desktop rose/purple theme. Signup uses the original even-final-digit CNIC rule and password hashing. Login supports username, email, or CNIC. Account deletion requires the current password. |
| `ProfileFrame`, `EditProfileFrame`, `SearchUserFrame`, `ProfileService`, `ProfileProxy`, `UserProfile` | The web profile service and protection proxy enforce private accounts, bidirectional blocks, public follows, pending requests, and approvals. Profile photos are uploaded. Follow and block rows replace delimited lists. |
| `HomeFrame`, `CreatePostFrame`, `PostService`, `Post`, `PhotoPost`, `CarouselPost`, `PostDecorator`, `SepiaFilter`, `StickerDecorator` | The web feed shows your posts and accepted follows. It reuses the original photo models and decorator stack to render photos on the server. Browsers navigate a carousel and can like, comment, or report. Post bodies, photos, likes, and comments use relational rows. |
| `NotificationsFrame`, `NotificationService`, `Notification`, `FollowNotification`, `LikeNotification` | Spring event listeners observe post and relationship changes, reuse the original follow and like notification models, and save activity in the same database transaction. |
| `ModerationReviewFrame`, `ModerationReviewService`, `ModerationReport`, `ModerationHandler`, `BannedWordsHandler`, `SpamCheckHandler`, `AdminReviewHandler` | The browser implements the original report chain and owner review. Banned comments are rejected on submission. Reports can remove content automatically or go to the owner's review queue. Reviewers can dismiss reports or remove the reported content. |
| `DatabaseConfig`, `DataImporter`, `database/schema.sql` | The web backend uses pooled JDBC and a separate `web_*` SQL schema. The original schema stores lists in text fields and uses local image paths. Existing desktop accounts and data are outside the web database workflow. |

The original CNIC parity check is an input rule and cannot verify that the number belongs to a real person. Public password recovery adds a randomly generated recovery key. A completed reset rotates that key and invalidates previous login sessions. CNICs and recovery keys are stored as keyed digests instead of raw values.

## Verification

Run the browser smoke test against a local test database. It creates two temporary accounts and removes them after the run.

```sh
npm install --no-save --package-lock=false playwright
npx playwright install chromium
node test/browser-smoke.cjs
```

Set `SHE_TEST_URL` to target another test instance, or `SHE_CHROMIUM_PATH` to use an installed browser. Keep CNICs used for demos and tests fictional.

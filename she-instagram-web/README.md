# She Instagram Web

This is the final browser-based version of SHE_INSTAGRAM. The public application is hosted at https://she-instagram.onrender.com/. It uses Java 21, Spring Boot 4.2.1, Spring MVC, Spring JDBC, MySQL Connector/J, and a responsive HTML, CSS, and JavaScript frontend.

## Run in IntelliJ IDEA

1. Open this folder's `pom.xml` as a Maven project and select JDK 21 for the project and the Maven runner.
2. Open the included **She Instagram Web** run configuration for `she.she_instagram_web.SheInstagramWebApplication`. Set the following variables in that run configuration or your runtime secret manager.

   | Variable | Value |
   | --- | --- |
   | `SHE_DB_USER` | The full database username from TiDB Cloud's **Connect** panel, including any prefix |
   | `SHE_DB_PASS` | The database user's password |
   | `SHE_IDENTITY_KEY` | A stable random application secret of at least 32 characters. Generate it once with `openssl rand -hex 32`. |
   | `SHE_SECURE_COOKIE` | Set to `false` for local HTTP in IntelliJ. Keep the default `true` on public HTTPS. |
   | `SHE_DB_INIT_MODE` | Set to `always` once if the application tables do not exist and this database user can create them. The default `never` runs with existing tables. |

3. Run `SheInstagramWebApplication` and open http://localhost:3000/. Visit `/api/health` to check JDBC connectivity and access to the application schema. A `503` means the connection or schema needs attention.

The default `tidb` profile connects to `gateway01.us-east-1.prod.aws.tidbcloud.com:4000/she_instagram_web` with `sslMode=VERIFY_IDENTITY`. The Java trust store must trust the issuing certificate, and the network must permit outbound TCP to the database and satisfy any TiDB Cloud access rules. Use the hostname from the Connect panel to preserve TLS hostname verification. You can override the hostname and port with `SHE_TIDB_HOST` and `SHE_TIDB_PORT`.

For a shell run, set the same environment variables securely, then use `./mvnw spring-boot:run` on macOS/Linux, or `mvnw.cmd spring-boot:run` on Windows. Spring Boot does not load the example environment file automatically.

## Database and existing records

The application uses its own `web_*` tables. The optional initializer contains only `CREATE TABLE IF NOT EXISTS` statements, so rerunning it leaves existing tables and rows in place. In regular use, the JDBC account needs read and write permissions on the app tables. Grant create permissions only when initializing a fresh schema. If a previous application used different tables or a different identity key, keep those records and keys for a separate migration. The initializer never imports or updates legacy records.

Keep the identity key stable across restarts and deploys so existing CNIC and password-recovery lookups keep working. The site checks the original CNIC format and even final digit. That rule does not verify ownership of a government identity. Password recovery requires the email address, CNIC, and the private recovery key shown at signup. A successful reset rotates the key and invalidates older login sessions.

## Reused Java code

The earlier desktop application remains available in Git history. This project carries the original CNIC and password routines, photo and carousel models, sepia and sticker decorators, notification models, and moderation handlers so it can open in IntelliJ independently. Browser profile access follows the desktop protection proxy pattern. Spring events persist notifications alongside account, relationship, and post changes. The REST API replaces the Swing screens and authorizes access to private posts, comments, and photo files on the server.

## Test

Run `./mvnw verify` to compile and exercise the Java rules. To run the JDBC health integration test, set `SHE_RUN_DB_TESTS=true` and supply valid database settings. Use a disposable TiDB database for the browser suite, which creates and removes its own temporary accounts. Run the app, then install and launch the browser tests:

```sh
npm install --no-save --package-lock=false playwright
npx playwright install chromium
node test/browser-smoke.cjs
```

The suite covers registration and login, recovery, mobile rendering, privacy, follows, notifications, posting, carousel effects, interactions, moderation, and blocking. Use `SHE_TEST_URL` for a different test server. The `local` Spring profile also accepts a complete `SHE_DB_URL` for local database testing.

## Deploy

The Dockerfile builds the application image from this folder. Deploy that image behind the host's HTTPS proxy and set the database credentials and identity key through the hosting platform's secret manager. The container listens on port `3000` unless `PORT` is set. Keep secure cookies enabled and restrict direct access to the container so forwarded headers come from your proxy. Uploaded images are stored in TiDB along with the records, so the web container requires no upload volume. Run one replica with the current in-memory session store. Users sign in again after an app restart.

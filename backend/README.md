# Shaftoli backend

The REST API and MySQL database behind the Shaftoli Android app. It is plain PHP with no runtime
libraries, so it runs on ordinary shared hosting as well as on a VPS.

It covers:

- accounts for job seekers and recruiters, with email confirmation and password reset
- profiles, vacancies with search, and saved (favorite) vacancies
- applications that move through **Applied → Reviewed → Interview → Offer** (or **Not selected**)
- chat between an applicant and the recruiter, one conversation per application
- a resume PDF on each job seeker's profile, readable by recruiters they applied to
- saved searches with **job alerts** for new matching vacancies
- **push notifications** for new applicants, status changes, new messages and job alerts

Push notifications on Android always go through Google's Firebase Cloud Messaging (FCM), so that is
the one part of Firebase the project still uses. Accounts and all data live in MySQL.

## Requirements

- PHP 8.2 or newer with the `pdo_mysql`, `openssl`, `curl`, `mbstring` and `fileinfo` extensions
- MySQL 8.0 or newer (MariaDB 10.6 or newer also works)
- Composer, only to run the tests

## Set up

1. Create a database and a user:

   ```sql
   CREATE DATABASE shaftoli CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'shaftoli'@'localhost' IDENTIFIED BY 'choose-a-password';
   GRANT ALL ON shaftoli.* TO 'shaftoli'@'localhost';
   ```

2. Copy `.env.example` to `.env` and fill it in (database, `APP_URL`, email, FCM).

3. Create the tables:

   ```sh
   php cli/migrate.php
   ```

   Run it again after each update; it only applies new files from `database/migrations/`.

4. Serve the `public/` folder.
   - **Trying it out:** `php -S 0.0.0.0:8080 -t public public/index.php`. The Android emulator reaches
     it at `http://10.0.2.2:8080/api/v1/`, which is the app's default address.
   - **Apache:** point the document root at `public/`. The included `.htaccess` routes requests and
     keeps the `Authorization` header.
   - **Nginx:** point `root` at `public/` and use `try_files $uri /index.php?$query_string;` with PHP-FPM.

   Use HTTPS in production. The app only allows plain HTTP to your own computer during development.

5. Make `storage/` writable by the web server. It holds uploaded resumes, logs and a cached FCM token,
   and must not be reachable from the web (it is outside `public/`).

6. Add a cron job that retries push notifications that could not be sent straight away:

   ```
   * * * * * php /path/to/backend/cli/send-push.php
   ```

### Email

With `MAIL_DRIVER=log`, emails (confirmation and password-reset links) are written to
`storage/logs/mail.log` instead of being sent, which is handy during development. For real use set
`MAIL_DRIVER=smtp` and the `MAIL_*` settings of your mail provider.

### Push notifications (FCM)

1. In the Firebase console, open the project that the app's `google-services.json` belongs to.
2. Go to **Project settings → Service accounts → Generate new private key** and save the JSON file
   on the server, outside `public/`.
3. Set `FCM_SERVICE_ACCOUNT_FILE` in `.env` to that file's path.

Without it, pushes are written to `storage/logs/push.log` instead.

## Tests

The tests run every endpoint against a real MySQL database, which they empty first, so give them
their own database:

```sh
composer install
mysql -u root -e "CREATE DATABASE shaftoli_test; GRANT ALL ON shaftoli_test.* TO 'shaftoli'@'localhost';"
TEST_DB_PASSWORD=your-password vendor/bin/phpunit
```

`TEST_DB_HOST`, `TEST_DB_PORT`, `TEST_DB_NAME` and `TEST_DB_USER` can be set the same way.

## API

All endpoints are under `/api/v1`, take and return JSON, and need the header
`Authorization: Bearer <token>` except where marked *public*. Errors look like
`{"error": {"code": "validation_failed", "message": "...", "fields": {"email": "..."}}}`.

| Method and path | Who | What it does |
| --- | --- | --- |
| `POST /auth/register` | public | Create an account: `email`, `password`, `role` (`job_hunter` or `recruiter`), `name`, `gender` (job seekers). Sends a confirmation email. |
| `POST /auth/login` | public | `email`, `password` → `token`, `user`, `profile`. |
| `POST /auth/logout` | anyone | Ends this session; pass `fcm_token` to stop pushes to this phone. |
| `POST /auth/resend-verification` | public | Sends the confirmation email again. |
| `POST /auth/password-reset` | public | Emails a link to choose a new password. |
| `GET /me` | anyone | The signed-in `user` and `profile`. |
| `PUT /me/profile` | anyone | Changes the profile fields that are sent. |
| `POST /me/devices` · `DELETE /me/devices` | anyone | Register or remove this phone's FCM `token`. |
| `GET /jobs` | anyone | Vacancies. Filters: `q`, `field`, `education`, `country`, `state`, `salary_min`, `salary_max`, `mine=1`; `sort=date\|salary`, `order=desc\|asc`. |
| `GET /jobs/{id}` | anyone | One vacancy. |
| `POST /jobs` | recruiter | Post a vacancy. Sends job alerts to matching saved searches. |
| `GET /me/favorites` · `PUT/DELETE /me/favorites/{jobId}` | job seeker | Saved vacancies. |
| `POST /jobs/{id}/applications` | job seeker | Apply (once per vacancy). Notifies the recruiter. |
| `GET /applications` | anyone | A job seeker's applications, or those sent to a recruiter. Includes `unread_count`. |
| `GET /applications/{id}` | both sides | The application, its status `history`, and both profiles. |
| `PATCH /applications/{id}` | recruiter | `{"status": "reviewed"}`. Moves forward only; `rejected` is allowed before an offer. Notifies the applicant. |
| `GET /applications/{id}/messages?after_id=` | both sides | Chat messages (marks them read). |
| `POST /applications/{id}/messages` | both sides | Send `{"body": "..."}`. Notifies the other side. |
| `GET /conversations` | anyone | Applications that have messages, newest first. |
| `POST /me/resume` · `DELETE /me/resume` | job seeker | Upload (multipart field `resume`, PDF, 5 MB) or remove the resume. |
| `GET /users/{id}/resume` | owner, or a recruiter they applied to | The PDF. |
| `GET/POST /me/saved-searches` · `PATCH/DELETE /me/saved-searches/{id}` | job seeker | Saved searches; `notify` turns job alerts on or off. |
| `GET /health` | public | `{"status": "ok"}`. |

Push messages are FCM data messages with `type` (`new_application`, `status_changed`,
`new_message`, `job_alert`), `title`, `body`, and `application_id` or `job_id`.

## Security notes

- Passwords are hashed with PHP's `password_hash`. Sign-in tokens and email links are stored only as
  SHA-256 hashes.
- Failed sign-ins are limited per email and per network address, and email requests per address.
- Each application, its chat and the applicant's resume are visible only to the applicant and the
  recruiter they applied to.
- Uploaded resumes are checked to be real PDFs and are stored under random names outside `public/`.

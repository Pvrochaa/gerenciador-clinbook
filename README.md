# ClinicBook

Appointment scheduling and email reminders for clinics. Each clinic gets a public booking page, its own services, professionals and working hours. Clients book without logging in and cancel through a link.

> The user interface, API error messages and emails are in Brazilian Portuguese.

## Scope

**In:** clinic registration, services, professionals and working hours, public booking page, cancellation by link, and email reminders.

**Out (for now):** payments, SMS and medical records.

## Personal data and privacy

The system **does not handle health data**, on purpose. It only stores:

| Data | Where |
|---|---|
| Client name, email and phone | `clients` |
| Appointment time (start and end), service and professional | `appointments` |
| Email and password hash of the people operating the clinic | `users` |

What this means for anyone extending the project:

- **Do not add** fields for complaints, symptoms, diagnosis, clinical notes, attachments or medical history. That requires a different level of protection (LGPD, sensitive data) and is out of scope.
- The **service name** appears in the appointment and in the email. Avoid names that reveal a health condition (prefer "Consultation" over "Treatment for X"), because emails travel through third parties.
- The reminder email contains the client's name, service, professional, time and the cancellation link. The link is a random 256-bit token: **anyone who has the link can cancel the appointment**, so it must not be shared.
- Passwords are stored with BCrypt. No personal data is written to logs.

## Stack

Java 21, Spring Boot 3.4, Spring Security with JWT (jjwt), Spring Data JPA, PostgreSQL 16, Flyway, springdoc (Swagger), Spring Mail, JUnit 5, Mockito and Testcontainers. Runs with Docker Compose.

## Running it

```bash
cp .env.example .env        # fill in JWT_SECRET, DB_PASSWORD and your Mailtrap credentials
docker compose up --build
```

- **Clinic dashboard:** <http://localhost:8080/painel> (register a clinic on the first screen, or sign in with the owner account)
- API: <http://localhost:8080>
- Swagger: <http://localhost:8080/swagger-ui.html>
- A clinic's public page: `http://localhost:8080/c/{slug}`

To run only the database in Docker and the application through Maven:

```bash
docker compose up -d db
./mvnw spring-boot:run
```

### Email (Mailtrap)

In `.env`, use the SMTP credentials of your Mailtrap sandbox inbox (`MAIL_USERNAME` and `MAIL_PASSWORD`). Nothing is delivered for real: everything lands in the Mailtrap inbox. To switch to a real email service later, just change `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` and `MAIL_FROM`; no code changes are needed.

The automated tests do **not** use Mailtrap: `JavaMailSender` is replaced by a mock.

## Tests

```bash
./mvnw test
```

- Unit tests (JUnit 5 + Mockito): availability calculation, status transitions, JWT and rate limiting.
- `BookingFlowTest` starts a real PostgreSQL with Testcontainers and covers: booking, slot conflicts, concurrent bookings, cancellation by link, reminder delivery, isolation between clinics, attendant management, time off and authentication. It **requires Docker**; without Docker it is skipped. CI runs it on every push.

## Clinic dashboard

A web interface at `/painel` (static files in `src/main/resources/static/painel.*`, plain JavaScript, no build step):

- **Agenda** by day, filterable by professional; cancel an appointment or mark it as completed or no-show.
- **Services** and **Professionals** (owner): create, edit, remove, and a per-weekday working-hours editor.
- **Time off and blocks**, with a warning when a block covers appointments that are already booked.
- **Team** (owner): create and remove attendants.

Times are shown in the clinic's time zone (the API itself stays in UTC). The JWT is kept in `sessionStorage` (cleared when the tab closes) and all text coming from the API is inserted as text, never as HTML. Hiding buttons by role is only a convenience: the server does the authorization.

## Data model

Every table carries `clinic_id`. Instants (`start_at`, `end_at`, `send_at`, ...) are `timestamptz`, stored in UTC. **Working hours** are the clinic's local wall-clock time (`working_hours.start_time`/`end_time`, with ISO `day_of_week`: 1 = Monday ... 7 = Sunday) and are converted to UTC using `clinics.timezone`, which keeps the schedule correct across daylight-saving changes.

Tables: `clinics`, `users`, `services`, `professionals`, `working_hours`, `time_off`, `clients`, `appointments`, `reminders`. Migrations are in [src/main/resources/db/migration](src/main/resources/db/migration).

A professional never has two overlapping `SCHEDULED` appointments: besides checking availability, the database enforces it with an *exclusion constraint* (`btree_gist`), so simultaneous bookings of the same slot result in one success and `409` for the rest.

## API

Dashboard (header `Authorization: Bearer <jwt>`; `clinic_id` comes from the token, never from the request):

| Method | Route | Role |
|---|---|---|
| POST | `/api/auth/register-clinic` | public |
| POST | `/api/auth/login` | public |
| GET | `/api/clinic` | any |
| GET/POST/PUT/DELETE | `/api/services`, `/api/services/{id}` | read: any; write: owner |
| GET/POST/PUT/DELETE | `/api/professionals`, `/api/professionals/{id}` | read: any; write: owner |
| PUT | `/api/professionals/{id}/working-hours` | owner |
| GET | `/api/appointments?from=&to=` (ISO-8601 UTC, max 93 days) | owner, attendant |
| PATCH | `/api/appointments/{id}/status` | owner, attendant |
| GET/POST | `/api/time-off` (`GET` requires `from` and `to`; `professionalId` optional) | owner, attendant |
| DELETE | `/api/time-off/{id}` | owner, attendant |
| GET/POST | `/api/users` (POST creates an attendant: `email` and `password`) | owner |
| DELETE | `/api/users/{id}` (attendants only) | owner |

Public (no login):

| Method | Route |
|---|---|
| GET | `/api/public/{slug}` and `/api/public/{slug}/services` |
| GET | `/api/public/{slug}/professionals` |
| GET | `/api/public/{slug}/availability?serviceId=&professionalId=&date=YYYY-MM-DD` |
| POST | `/api/public/{slug}/appointments` |
| DELETE | `/api/public/appointments/{cancelToken}` |

Rules:

- `DELETE` on a service or professional is a soft delete (`active = false`), so appointment history is preserved.
- Status: `SCHEDULED` can move to `CANCELLED`, `COMPLETED` or `NO_SHOW`; the others are final. `COMPLETED` and `NO_SHOW` are only allowed after the appointment has started.
- Availability: the day's working windows in 15-minute steps, minus booked appointments and time off (`time_off`), with a 60-minute minimum notice and up to 180 days ahead (`app.booking.*` in `application.yml`).
- Any professional can perform any service (there is no service-professional link yet).
- Cancelling through the link is idempotent and cancels pending reminders.

## Abuse protection

- **Per-IP rate limit** (Bucket4j, in memory) on the routes that need no login, in independent categories: booking (10/hour), cancelling (20/hour), browsing (120/min) and `/api/auth` (10/min). When exceeded: `429` with `Retry-After`. Tune it in `app.rate-limit.*`.
- **Behind a proxy** (nginx, load balancer), every request arrives with the proxy's IP. Set `RATE_LIMIT_TRUST_FORWARDED_FOR=true` **only** if the proxy is trusted and overwrites `X-Forwarded-For`; otherwise any client can forge the header and escape the limit.
- The limiter state lives in each instance's memory: with several instances, the effective limit is multiplied by the number of instances.
- **Per-client limit:** each email can have at most 3 future scheduled appointments per clinic (`app.booking.max-active-per-client`), which prevents filling up a clinic's agenda even when switching IPs. When exceeded: `429`.
- Time off created over already-booked appointments does **not** cancel them; the response reports `conflictingAppointments` so the clinic can handle it.

## Reminders

When an appointment is booked, two rows are created in `reminders`: `CONFIRMATION` (sent right away) and `REMINDER_24H` (24h before, if there is still time). A job runs every 30 s and sends the ones that are due. Each batch is locked with `FOR UPDATE SKIP LOCKED`, so running several instances does not duplicate emails. If sending fails, it retries with increasing delay (5, 10 min) and marks the reminder `FAILED` on the 3rd failure. A cancelled or already-started appointment gets no reminder.

## Known limitations

- The JWT is stateless: removing an attendant prevents new logins, but a token that was already issued stays valid until it expires (`JWT_EXPIRATION_MINUTES`, default 480). Lower it if this is a risk for you.
- No CAPTCHA on the public endpoints.
- The cancellation link points to a page (`/cancelar.html`) that asks for confirmation and then calls `DELETE`.
- No password recovery.
- The dashboard has no automated UI tests; it was checked manually in a browser (Chrome) and the JS is not linted.

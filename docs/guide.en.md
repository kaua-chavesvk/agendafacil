# AgendaFácil technical guide

[Overview](../README.en.md) · [Português](guia.md)

## Booking on mobile

In **Profissionais**, search by name or specialty, select a service, and check availability in the professional’s time zone. In **Minhas reservas**, reschedule, cancel before the deadline, or download an iCalendar file. Import the file again after a schedule change.

<img src="reserva-celular.png" width="390" alt="Rescheduled appointment on mobile with a calendar download button">

**Minha conta → Avisos da agenda** lists recent changes. Filter reservations by name, local appointment date, and status. Each booking has its own history. The history starts when the feature was deployed and includes earlier payments still marked as received.

In **Área profissional**, add a profile photo and introduction. The browser crops the image and the server re-encodes the thumbnail without the original metadata. After a completed appointment, the client can rate it from one to five stars in **Minhas reservas → Histórico**. Editing a rating replaces the previous score. The directory shows the average and count.

## Scheduling and payments

Professionals set prices, service durations, and availability. They can manually record or reverse receipt of the full amount for completed appointments. **Minha conta** shows monthly totals, outstanding balances, and a CSV export. The appointment month determines the reporting period.

![Monthly payments in a demo professional account](resumo-mensal.png)

## Architecture

| Layer | Tools |
|---|---|
| Web | React, TypeScript, Material UI, TanStack Query |
| API | Java 21, Spring Boot, Spring Security, JWT |
| Storage | PostgreSQL, JPA, Flyway |
| Tests and CI | MockMvc, Testcontainers, Vitest, Playwright, GitHub Actions |

## Deploy on Vercel

The root `vercel.json` routes `/api/*` to Java and all other paths, including direct page links, to React. Use a single HTTPS origin and serve `index.html` for client-side routes.

The Java service uses the `prod` profile. Configure persistent PostgreSQL with `DATABASE_URL` (JDBC with TLS), `DATABASE_USER`, and `DATABASE_PASSWORD`. Set `JWT_SECRET` to at least 32 random bytes encoded as Base64. Flyway applies migrations at startup.

Alternatively, connect Neon to Production using the `AGENDA` prefix. The app reads `AGENDA_PGHOST`, `AGENDA_PGDATABASE`, `AGENDA_PGUSER`, and `AGENDA_PGPASSWORD` with TLS. Supply the JWT secret separately.

## Local setup

Run from the repository root with Docker and Docker Compose installed.

```sh
export JWT_SECRET="$(openssl rand -base64 32)"
docker compose config --quiet
docker compose up --build -d --wait --wait-timeout 90
docker compose ps
```

| Service | Default address |
|---|---|
| Full application | [localhost:8081](http://127.0.0.1:8081) |
| PostgreSQL | `127.0.0.1:5432` |
| Mailpit SMTP | `127.0.0.1:1025` |
| Mailpit inbox | [localhost:8025](http://127.0.0.1:8025) |

The default database and user are both `agendafacil`. The development password is `agendafacil_dev`. To change defaults, copy `.env.example` to `.env` before the first startup.

## Verify the environment

```sh
docker compose exec postgres psql -U agendafacil -d agendafacil -c "SELECT 1;"
curl.exe --fail http://127.0.0.1:8025/api/v1/messages
```

On Linux or macOS use `curl`. Expect SQL to return 1 and Mailpit to return JSON. Adjust the commands for custom settings. Run `docker compose down` to stop services and retain PostgreSQL data.

CI builds both images, tests the API through Nginx, and verifies Spring email delivery to Mailpit. After three successful jobs, GitHub Actions deploys the main commit using the `production` environment, a project-scoped `VERCEL_TOKEN` secret, and `VERCEL_ORG_ID` and `VERCEL_PROJECT_ID` variables.

## Run the services separately

Use Java 21, Maven, Node.js 24 LTS, and running database and SMTP services. Start the API in PowerShell.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
mvn -f backend/pom.xml spring-boot:run
```

In Bash, set `export SPRING_PROFILES_ACTIVE=dev` and `export JWT_SECRET="$(openssl rand -base64 32)"` before running Maven. Supply the database variables above if needed.

In another terminal, start from the repository root.

```sh
cd frontend
npm ci
npm run dev
```

Open [localhost:5173](http://localhost:5173), register as a client or professional, and sign in. Vite proxies API calls to port 8080. For local HTTP use the `dev` profile, as Compose does. Keep the API and UI on the same origin when accessing the site over a LAN.

### Authentication and tests

| Request | Behavior |
|---|---|
| `POST /api/auth/registro` | Supply `nome`, `email`, `senha`, and `perfil` (`CLIENTE` or `PROFISSIONAL`). Valid requests return 202 even for existing addresses. |
| `POST /api/auth/login` | Supply `email` and `senha`. Success returns 204 with an HttpOnly, SameSite=Strict cookie, also Secure in production. Invalid input returns 400 and invalid credentials return 401. |
| `GET /api/auth/me` | Returns the signed-in profile or 401. The UI checks this before opening the account. |
| `POST /api/auth/logout` | **Sair** revokes the session and expires the cookie. |

Send `X-Agenda-Request: 1` on writes. Login allows ten failures per email/source pair and 100 per source within 15 minutes. Successful logins release the attempt. Registration and recovery also have email and source limits. HTTP 429 includes `Retry-After` in seconds.

**Password recovery.** Use **Esqueci minha senha** to request a code. Each new code replaces the previous one and expires in 30 minutes. Enter it under **Já recebi o código** or follow the email link. Set `APP_URL_PUBLICA` to the public HTTPS origin and configure the sender and SMTP settings below. Recovery works independently of reminder scheduling. With Vite, use `APP_URL_PUBLICA=http://localhost:5173` on the backend and point SMTP to Mailpit. Compose configures both automatically.

Resetting a password ends all sessions. **Minha conta → Sessões ativas** lists sessions and lets users revoke them together. **Continuar sessão** appears five minutes before expiry. The default JWT lifetime is one hour. Set `JWT_TTL` to an ISO 8601 duration such as `PT30M`. BCrypt defaults to cost 12. Measure latency before adjusting `APP_BCRYPT_CUSTO`. Password rules apply at registration and reset. Existing passwords remain valid.

Run `mvn -f backend/pom.xml verify` at the root for API tests with disposable PostgreSQL via Testcontainers. In `frontend`, run `npm test`, `npm run lint`, `npm run format:check`, and `npm run build`. CI runs these checks too.

## Directory and professional settings

Publish a specialty and optional introduction in **Área profissional**. Signed-in users can browse published profiles and services. Open appointments prevent profile removal. Removing a profile with booking history hides it and preserves reservations. An unused profile can be deleted. The login account remains available.

Set each service’s name, duration in minutes, and price in Brazilian reais. In **Disponibilidade semanal**, enter working periods in the profile’s IANA zone (default `America/Sao_Paulo`) and select **Salvar semana**. Adjacent periods are allowed. Overlaps fail and preserve the old schedule. An end time of 00:00 means the following midnight. Use blocks for dated exceptions in the same zone.

| Methods | Path under `/api/profissionais` | Purpose |
|---|---|---|
| GET | root, `/{id}`, `/{id}/servicos` | Browse profiles and services. Search with `?busca=...`. |
| GET, PUT, DELETE | `/me` | Read, publish, edit, or remove your profile. An empty profile returns 204. |
| POST | `/me/servicos` | Create with `nome`, `duracaoMinutos`, and `preco`. |
| PUT, DELETE | `/me/servicos/{id}` | Edit or remove your service. Disable booked services to preserve history. |
| GET, PUT | `/me/disponibilidades` | Read or replace the week. Each entry in `faixas` has `diaSemana` (Monday 1 through Sunday 7), `horaInicio`, and `horaFim`. An empty list clears the week. |
| GET, POST | `/me/bloqueios` | List or create blocks with zoned ISO 8601 `inicio` and `fim`, plus `motivo`. |
| PUT, DELETE | `/me/bloqueios/{id}` | Edit or remove a block. |

Lists accept zero-based `page` and `size` up to 100. Management under `/me` requires the professional role. Errors include 400 for invalid input, 401 for invalid sessions, 403 for insufficient permissions, and 404 for missing resources or another owner’s records.

### Availability and booking

Choose **Ver serviços → Ver horários livres** and a local date. The API divides free periods into service-length slots starting at opening time or the end of an occupied period. It excludes past times, blocks, and active bookings.

Authenticated `GET /api/profissionais/{id}/horarios-disponiveis?data=2030-01-06&servicoId=1` accepts pagination and returns UTC `inicio` and `fim`.

- **Reservar** sends `profissionalId`, `servicoId`, and `inicio` to `POST /api/agendamentos`. Simultaneous requests for one slot produce one confirmation (201) and a conflict (409).
- List bookings with `GET /api/agendamentos/meus`. Release a slot with `PATCH /api/agendamentos/{id}/cancelar?versao={versao}`. The default deadline is two hours before the start. Configure `CANCELAMENTO_ANTECEDENCIA`, for example `PT4H`.
- Before that deadline, **Reagendar** sends UTC `inicio` and the current `versao` to `PATCH /api/agendamentos/{id}/reagendar`. The API checks the new slot before releasing the old one, preserves service, price, and duration, uses the current profile zone, and resets reminders. Conflicts return 409.
- Since migration V8, bookings store the agreed price and time zone. Older records retain the zone at migration and have an unknown price.

### Professional calendar

![Daily schedule showing an appointment and a break](agenda.png)

In **Minha agenda**, switch between **Dia** and **Semana**. The calendar highlights working hours, blocks, and appointments in the profile zone. Select a booking for client and service details. The calendar refreshes every minute and on focus.

- `GET /api/profissionais/me/agenda?inicio=2030-01-06T00:00:00Z&fim=2030-01-13T00:00:00Z` returns overlapping events in a start-inclusive, end-exclusive interval and omits cancellations.
- After the appointment ends, **Concluir atendimento** calls `PATCH /api/agendamentos/{id}/concluir`. Success and repeats return 204. Clients receive 403, other owners receive 404, and future or canceled appointments return 409.

### Email reminders

Booking is available before email verification. To receive reminders, request and enter a verification code in **Minha conta**. Codes last 20 minutes and can be requested again after 15 minutes.

Compose uses [Mailpit](http://localhost:8025). For external delivery configure an authorized `LEMBRETES_REMETENTE`, `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, and provider TLS settings.

Enable reminders with `LEMBRETES_ATIVOS=true`. The default is off. A continuously running local process checks every 15 minutes. On Vercel set `LEMBRETES_MODO=externo` and share the same private `LEMBRETES_CHAVE` between production and GitHub Actions. After deploying, set the repository variable `LEMBRETES_ATIVOS=true`. The workflow runs every 15 minutes and supports manual runs.

The worker records an attempt and releases the row before contacting SMTP. If the client reschedules during delivery, the outgoing message can show the previous time. The final update checks the attempt ID so the new booking time retains its own reminder.

Holding the row lock until SMTP replies would make a concurrent reschedule wait for the send to finish. The application releases the lock so clients can change a booking even when the email provider is slow. The client dashboard shows the current time for the booking.

Each run processes up to 100 confirmed bookings in the next 24 hours. Messages use the booking zone. PostgreSQL tracks attempts across workers. The sent count reflects SMTP acceptance. If delivery is uncertain, review the provider logs before clearing the pending attempt in the database.

### End-to-end test

With Compose running, execute these commands in `frontend`.

```sh
npm ci
npx playwright install chromium
npm run test:e2e
```

Two independent browser sessions create test accounts, book a slot, inspect the professional calendar, reschedule, download the calendar file, and verify that cancellation releases the slot. Override `http://127.0.0.1:8081` with `AGENDA_E2E_URL`.

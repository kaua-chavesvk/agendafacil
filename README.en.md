# AgendaFácil

[Português](README.md) · **English**

Clients find professionals, book appointments, and reschedule on mobile. Professionals manage their calendars, block time off, and track payments.

[Live site](https://agendafacil-blush.vercel.app) · [Technical guide](docs/guide.en.md) · [Tests and deployment](https://github.com/kaua-chavesvk/agendafacil/actions/workflows/ci.yml)

## Architecture

```mermaid
flowchart LR
    UI["React + TypeScript"] -->|HTTPS /api| API["Spring Boot · Java 21"]
    API -->|JPA + JDBC| DB[(PostgreSQL)]
    API -->|SMTP| Mail["Mailpit / SMTP"]
    Actions["GitHub Actions"] -->|POST| API
```

## Three engineering decisions

1. **Enforce availability in the database.** Two requests can see the same opening. A transaction validates the slot and a [PostgreSQL exclusion constraint](backend/src/main/resources/db/migration/V4__agendamento.sql) prevents overlapping appointments for the same professional.
2. **Use JPA for the catalog and JDBC for bookings.** The catalog uses Spring Data JPA repositories for profiles and services. [ReservaService](backend/src/main/java/br/com/agendafacil/agendamento/ReservaService.java) decides who can change a booking and when. The [JDBC repository](backend/src/main/java/br/com/agendafacil/agendamento/jdbc/ReservaJdbcRepository.java) runs queries and acquires locks in PostgreSQL.
3. **Keep the agreed terms.** A booking records the price, duration, and time zone. Rescheduling verifies the new slot before releasing the old one, preserves price and duration, and uses the professional’s current time zone.

## Two-minute setup

Install Docker Compose and OpenSSL, then run these commands in Bash from the repository root. The first image download may take longer.

```sh
export JWT_SECRET="$(openssl rand -base64 32)"
docker compose up --build -d --wait --wait-timeout 90
```

Open the [local app](http://127.0.0.1:8081) and [test inbox](http://127.0.0.1:8025). Register a professional, publish a service, and set working hours. In a private window, sign in as a client and book a slot.

## Verify concurrent booking

[CI runs](https://github.com/kaua-chavesvk/agendafacil/actions/workflows/ci.yml) publish Java and TypeScript coverage as artifacts. With Compose running, open [Swagger UI](http://127.0.0.1:8081/api/docs) and the [health endpoint](http://127.0.0.1:8081/api/health).

The [concurrency test](backend/src/test/java/br/com/agendafacil/profissional/ReservaIntegrationTest.java) synchronizes two threads at a barrier. Two clients request the same slot. The test requires **one HTTP 201, one HTTP 409, and exactly one booking in PostgreSQL**. The suite also covers cancellation, rescheduling, completion, and payments.

Run the suite with Java 21, Maven, and Docker.

```sh
mvn -f backend/pom.xml -Dtest=ReservaIntegrationTest verify
```

The [available slots component tests](frontend/src/features/disponibilidade/HorariosLivres.test.tsx) check that the client sees the booking confirmation and that a slot disappears if another client takes it first. Run `npm ci` and then `npm test -- HorariosLivres` from the `frontend` directory.

## Product preview

Reminders release the database lock before contacting SMTP. If a booking is rescheduled during delivery, the email can show the previous time. The attempt token preserves the reminder for the new time in the database. Holding the lock until SMTP replies would make rescheduling wait for the provider. The dashboard shows the current booking time. [Operational details](docs/guide.en.md).

![Professional calendar showing an appointment and a break](docs/agenda.png)

[Mobile booking](docs/reserva-celular.png) · [Payments dashboard](docs/resumo-mensal.png) · [API, security, and operations](docs/guide.en.md)

Domain names use Portuguese to match the language of Brazilian users. Infrastructure, libraries, and pagination fields follow English conventions from the underlying tools.

## License

[MIT](LICENSE) © 2026 kaua-chavesvk.

# RoomScanner Provider Portal

Milestone 2 development scaffold for Squad Unicorn's Provider Portal. The backend is
one modular monolith; frontend and backend run as separate applications.

## Start locally

Install Docker Desktop and JDK 21. For native frontend development, select Node 24.21.0:

```sh
nvm install
nvm use
```

Start Docker Desktop, then run from this directory:

```sh
./scripts/dev.sh
```

Open **http://127.0.0.1:8081**, register a hotel, open the link in the email and log in
(see "Log in" in [docs/development.md](docs/development.md)). The script prepares an ignored
local .env if needed. Existing .env files and database volumes are preserved.

```sh
./scripts/smoke.sh
docker compose ps
docker compose down
```

## What is ready

- Java 21, Spring Boot 3.5.16, Spring Modulith 1.4.14; executable Maven 3.9.11 wrapper.
- React/Vite with JavaScript, Node 24.21.0, routing, feature folders and shared API client.
- Nine business module boundaries, controller/service layering checks and a working
  Property reference-data example.
- Three PostgreSQL databases with independent migrations, plus separate login/cache Redis.
- Dockerfiles, local Compose, environment examples, health checks and CI verification.
- Loading, error, retry and responsive shell states; existing HTML mockups preserved.

Every hotel page needs a login. Only register, activate, log in, health and the country and
city lists are open. Everything else is closed by default. The board shows what is still to build.

## Build and test

With Node 24 selected and Docker Desktop running:

```sh
./scripts/check.sh
```

See [Development guide](docs/development.md) for native editing, database/Redis wiring,
module ownership, migration rules and troubleshooting. The [baseline decision](docs/decisions/scaffold-baseline.md)
records the dependency choices. Follow [team workflow](docs/team-workflow.md) for review
and [M1 design](docs/design-report-rewrite.md) for the architecture being implemented.

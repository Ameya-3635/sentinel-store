# sentinel-store

Sentinel's database, workflow, export, report and archive component. The container is a Spring Boot JDBC application backed by PostgreSQL and exposes its HTTP port for runtime supervision, but it does not publish an application API unless a controller is added.

See [docs/tables.md](docs/tables.md) for the complete production, metadata, view and test table inventory.

## Prerequisites

- Docker Desktop or Docker Engine with Compose v2
- JDK 17 and Maven 3.9 for host-side builds/tests
- No use of existing shared database credentials or data

## Run with Docker Compose

From `sentinel-store`:

```powershell
# Build and start the isolated PostgreSQL and sentinel-store containers
docker compose up --build -d

# Follow application logs
docker compose logs -f sentinel-store

# Check container status
docker compose ps

# Stop containers without removing volumes
docker compose stop

# Start stopped containers
docker compose start

# Remove this project's containers and network; do not add -v unless volume deletion is approved
docker compose down
```

The default PostgreSQL URL is `jdbc:postgresql://postgres:5432/sentinel_store` and the default database password is `sentinel_store`. The store listens on host port `8080`. PostgreSQL is exposed on host port `5432` only when the compose service publishes it; remove or change that mapping for a shared host.

Persistent data:

- `sentinel-store-postgres-data` contains PostgreSQL data.
- `sentinel-store-archive` contains archive files.

Liquibase applies `src/main/resources/db/changelog/db.changelog-master.xml` when the store starts.

## Configuration

Override values in `.env` or inline environment variables. Never commit secrets.

```dotenv
SENTINEL_STORE_DB_URL=jdbc:postgresql://postgres:5432/sentinel_store
SENTINEL_STORE_DB_USERNAME=sentinel_store
SENTINEL_STORE_DB_PASSWORD=change-me
SENTINEL_STORE_POOL_SIZE=4
SENTINEL_STORE_CONNECTION_TIMEOUT_MS=30000
SENTINEL_STORE_QUERY_TIMEOUT_SECONDS=30
SENTINEL_STORE_ARCHIVE_ROOT=/archive
SENTINEL_STORE_EXPORT_SCHEMA=public
SENTINEL_STORE_DIRECTORY_BATCH_SIZE=250
SENTINEL_STORE_ORACLE_UNIQUE_CONFLICT_RETRIES=2
STORE_HTTP_PORT=8080
POSTGRES_HOST_PORT=5432
```

For an external PostgreSQL or Oracle database, set `SENTINEL_STORE_DB_URL` and credentials. Oracle JDBC is included in the image. The bundled PostgreSQL service may remain stopped or unused when using a directly-run external database container.

To use external database settings instead of the bundled PostgreSQL service, run the store container directly and omit Compose's PostgreSQL dependency:

```powershell
docker compose build sentinel-store
docker run --rm `
  --name sentinel-store `
  -p 8080:8080 `
  -e SENTINEL_STORE_DB_URL="jdbc:postgresql://host.docker.internal:5432/sentinel_store" `
  -e SENTINEL_STORE_DB_USERNAME="sentinel_store" `
  -e SENTINEL_STORE_DB_PASSWORD="change-me" `
  -e SENTINEL_STORE_ARCHIVE_ROOT="/archive" `
  -v sentinel-store-archive:/archive `
  sentinel-store-sentinel-store:latest
```

The image name may differ if Compose prefixes it from a parent directory. Confirm it with `docker compose images`.

## Build and test without Docker

```powershell
mvn -f pom.xml test
mvn -f pom.xml verify
```

A deliberate database-test skip is not a real-engine pass. Set `SENTINEL_STORE_TEST_URL`, `SENTINEL_STORE_TEST_USERNAME`, and `SENTINEL_STORE_TEST_PASSWORD` only for an approved disposable database.

## Build the image directly

```powershell
docker build -t sentinel-store:local .
docker run --rm `
  -p 8080:8080 `
  -e SENTINEL_STORE_DB_URL="jdbc:postgresql://host.docker.internal:5432/sentinel_store" `
  -e SENTINEL_STORE_DB_USERNAME="sentinel_store" `
  -e SENTINEL_STORE_DB_PASSWORD="change-me" `
  -e SENTINEL_STORE_ARCHIVE_ROOT="/archive" `
  -v sentinel-store-archive:/archive `
  sentinel-store:local
```

For a direct container, provide the database URL and credentials as environment variables.

## Approval-gated cleanup

Do not remove containers, volumes or database data until explicitly approved for that specific resource.

```powershell
# Remove only this stack's containers and network
docker compose down

# Remove the named volumes only after separate approval
docker compose down -v
```

# SpendLens

Bank statement analysis with Java 21, Spring Boot and PostgreSQL 16.

With Docker running, run `./mvnw verify` in backend (PowerShell uses `./mvnw.cmd verify`). Testcontainers creates a disposable database.

For local development copy .env.example to .env, set POSTGRES_PASSWORD and export the same value in your shell. Run `docker compose up -d postgres` from the root, then `./mvnw spring-boot:run` in backend. The health route is GET /api/health.

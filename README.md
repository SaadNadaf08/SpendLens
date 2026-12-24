# SpendLens

Bank statement analysis with Java 21, Spring Boot and PostgreSQL 16.

With Docker running, run `./mvnw verify` in backend (PowerShell uses `./mvnw.cmd verify`). Testcontainers creates a disposable database.

For local development copy .env.example to .env, set POSTGRES_PASSWORD and export the same value in your shell. Run `docker compose up -d postgres` from the root, then `./mvnw spring-boot:run` in backend. The health route is GET /api/health.

Export JWT_SECRET (at least 32 random bytes) before starting the backend. POST JSON with email and password to /api/auth/register or /api/auth/login. Use the returned token as Authorization: Bearer <token> for all other requests. FRONTEND_ORIGIN defaults to http://localhost:5173.

Statement CSVs use UTF-8 and one record per line. Include a date, description and either debit/credit columns or amount and type. Use double quotes around grouped amounts. Sanitize personal details and account numbers in free text.

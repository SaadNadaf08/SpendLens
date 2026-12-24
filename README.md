# SpendLens

Bank statement analysis with Java 21, Spring Boot and PostgreSQL 16.

With Docker running, run `./mvnw verify` in backend (PowerShell uses `./mvnw.cmd verify`). Testcontainers creates a disposable database.

For local development copy .env.example to .env, set POSTGRES_PASSWORD and export the same value in your shell. Run `docker compose up -d postgres` from the root, then `./mvnw spring-boot:run` in backend. The health route is GET /api/health.

Export JWT_SECRET (at least 32 random bytes) before starting the backend. POST JSON with email and password to /api/auth/register or /api/auth/login. Use the returned token as Authorization: Bearer <token> for all other requests. FRONTEND_ORIGIN defaults to http://localhost:5173.

Statement CSVs use UTF-8 and one record per line. Include a date, description and either debit/credit columns or amount and type. Use double quotes around grouped amounts. Sanitize personal details and account numbers in free text.

POST /api/uploads accepts a multipart file field named file (text/csv, up to 5 MiB and 20,000 data rows). Try sample-data/six-months.csv, a synthetic January–June 2025 statement with 390 transactions and three intentionally invalid rows. From backend run `java src/test/java/dev/spendlens/SyntheticStatementGenerator.java` to regenerate it.

Re-uploading a file adds no transactions. **Partially overlapping statements deduplicate reliably only when the bank provides a balance column.** Without a balance, the occurrence number of identical purchases can shift.

M3 MockMvc ingestion of 20,000 generated rows took 2,439 ms locally with PostgreSQL 16 in Docker and JaCoCo enabled. The test includes parsing and commit and excludes registration and CSV generation.

GET /api/categories returns category IDs and names. GET /api/transactions accepts optional month (YYYY-MM), categoryId, q, page and size.

The rules evaluation reads sample-data/labeled-transactions.csv. **Replace or extend these synthetic examples with independently hand-labeled, sanitized rows before quoting any accuracy figure.** Use `./mvnw verify -Daccuracy.threshold=0.70` to set the minimum.

PATCH /api/transactions/{id}/category with {"categoryId":3} remembers a merchant correction. POST /api/uploads/{id}/recategorize retries unmatched merchants.

Ollama is optional. Set CATEGORIZER_LLM_ENABLED=true, CATEGORIZER_LLM_BASEURL=http://localhost:11434 and CATEGORIZER_LLM_MODEL=llama3.2:1b with that model available. Only the normalized merchant goes into the fixed prompt. Up to 50 sequential calls can add up to 250 seconds. Run `./mvnw test -Dgroups=llm -DexcludedGroups=none` for the optional live evaluation.

Under /api/insights use monthly?from=2025-01&to=2025-06, categories?month=2025-06, top-merchants?month=2025-06&limit=5 and recurring. Spending excludes transfers and investments by default. Add includeTransfers=true to include both.

GET /api/anomalies shows open flags. POST /api/anomalies/{id}/dismiss moves one to the dismissed=true list. Thresholds compare against earlier calendar dates. Same-day rows lack bank timestamps, so the selected duplicate is determined by upload time then transaction ID.

Run `npm ci`, `npm test`, `npm run build` and `npm run dev` in frontend. Open http://localhost:5173. The API uses port 18081 and local Postgres uses 15432. The dashboard opens on your latest transaction month.

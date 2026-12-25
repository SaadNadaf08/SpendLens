# SpendLens

Import a bank statement CSV to review monthly income and spending, correct merchant categories, spot monthly payments and investigate unusual charges. All sample files are synthetic.

## Run with Docker Compose

1. Copy `.env.example` to `.env` in the repository root. Set a private PostgreSQL password and an independent, random JWT secret of at least 32 bytes. Keep this file out of Git. The database password is initialized on first use of the data volume.
2. Run `docker compose up --build -d`. Subsequent starts can use `docker compose up`. The first build downloads Java, Node, Maven and npm dependencies. Check startup with `docker compose ps` and `docker compose logs backend`.
3. Open [SpendLens](http://localhost:5173), register and choose [six-months.csv](sample-data/six-months.csv). The dashboard selects the latest statement month. The frontend uses Vite preview for local use.
4. Run `docker compose down` to stop the stack. The PostgreSQL volume retains data.

The UI uses port 5173, the API uses 18081 and PostgreSQL uses 15432 on the host. Ports bind to loopback. CORS allows only FRONTEND_ORIGIN. Tokens expire in one hour.

## Demo and financial assistant

Choose **Explore demo** on login or registration for a read-only tour of 390 synthetic transactions from January through June 2025. Browse months, search transactions and try the assistant. **Exit demo** returns to login. The shared sample uses rules only and cannot be edited.

On the dashboard, open **Ask SpendLens** beside the month picker. Ask about spending, income, top merchants, categories, peak days, monthly changes or recurring payments. Questions use the selected month except for recurring payments, which span all statements. Close the panel with Escape or the close button. Reopening it restores the last five exchanges until you change months or leave the dashboard.

With local Ollama enabled, SpendLens sends the question and fixed instructions to the model to identify the topic. Keep personal details out of questions. The dashboard supplies all figures. The source label shows when local rules handle a question, including when Ollama is disabled or misses its five-second deadline.

## Dashboard analysis

Choose **Dark mode** or **Light mode** in the header. SpendLens remembers the choice on this browser. Expand the rows under the insights for the heatmap and comparison, merchants and recurring payments, or transactions to review.

Select a month to see the spending change, the category with the largest absolute change and the highest spending day. These observations work with Ollama disabled. The comparison uses recorded transactions from the previous calendar month. Incomplete statements can distort changes. New means the previous amount was zero.

Hover over a heatmap date, tap it or move keyboard focus to read its exact total. The scale runs from lower to higher spending relative to the peak day that month. The authenticated GET /api/insights/daily?month=2025-06 endpoint aggregates eligible debits by date and accepts includeTransfers=true.

## Architecture

```mermaid
flowchart TD
  UI[React dashboard] -->|JWT and multipart CSV| API[Spring Security and Web]
  API --> Parse[CSV parser and validation]
  Parse -->|Rejected rows| DB[(PostgreSQL 16)]
  Parse --> Normalize[Normalize merchant and fingerprint]
  Normalize --> Batch[JDBC batch with conflict ignore]
  Batch --> DB
  Batch -->|New rows| Categorize[Overrides, rules, cache, optional model]
  Categorize -. Normalized merchant only .-> Ollama[Ollama]
  API -. Assistant question only .-> Ollama
  Categorize --> Detect[Anomaly rules]
  Detect --> DB
  API --> Read[Transactions, insights and recurring payments]
  Read --> DB
```

Flyway creates the schema and seeds the fixed categories. Amounts are positive integer paise. Direction distinguishes credits from debits. Balances may be negative. Only the UI formats rupees.

## Local development and tests

Use Java 21, Node 22 and a running Docker engine. Run commands from the specified directory. In Windows PowerShell replace `./mvnw` with `./mvnw.cmd`.

| Directory | Command | Purpose |
| --- | --- | --- |
| Root | `docker compose up -d postgres` | Local database |
| backend | `./mvnw verify` | Unit tests, MockMvc, disposable PostgreSQL and JaCoCo |
| backend | `./mvnw spring-boot:run` | API with POSTGRES_PASSWORD and JWT_SECRET exported in the shell |
| frontend | `npm ci` | Install locked dependencies |
| frontend | `npm test` | Vitest |
| frontend | `npm run build` | Type check and build |
| frontend | `npm run dev` | Development server |
| backend | `java src/main/java/dev/spendlens/SyntheticStatementGenerator.java` | Regenerate the six-month fixture |

The local API reads environment variables from the shell. Compose loads the root .env. Stop the corresponding Compose services before using development servers on the same ports. GitHub Actions runs backend verification and frontend tests and build.

## Results

| Check | Local result |
| --- | --- |
| Maven verification | 79 passed, 0 failed, 0 skipped |
| Frontend | 15 Vitest tests passed and production build succeeded |
| Rules only | 195 of 210 synthetic labels correct (92.86%) |
| Rules plus Qwen 2.5 0.5B | 197 of 210 synthetic labels correct (93.81%) |
| 20,000-row ingestion | 3,585 ms with the low-memory JVM settings below |
| JaCoCo line coverage | 651/671 overall (97.02%) |
| Ingestion | 184/188 (97.87%) |
| Categorization | 139/145 (95.86%) |
| Anomalies | 82/82 (100%) |
| Insights | 50/50 (100%) |

The ingestion benchmark is sensitive to machine load. On this 8 GB Windows machine two earlier runs took 9,015 and 9,983 ms, failing the five-second assertion. The following PowerShell settings in backend reduce memory use. Keep Docker available for Testcontainers. The test and its time limit were unchanged.

```powershell
$env:JAVA_TOOL_OPTIONS='-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xmx320m'
./mvnw.cmd verify
Remove-Item Env:JAVA_TOOL_OPTIONS
```

The ingestion timer covers a MockMvc multipart request through parsing, JDBC inserts, rules, anomaly detection and commit with JaCoCo and PostgreSQL 16 in Docker. It excludes registration, input generation, application startup and network transfer. The fixed benchmark uses one date, one normalized merchant and 20,000 distinct references with Ollama disabled. It checks the five-second limit on every run. M3 measured 2,439 ms before categorization and anomaly detection.

**Replace or extend [the synthetic labels](sample-data/labeled-transactions.csv) with independently hand-labeled, sanitized data before quoting any accuracy figure.** The rules and examples were developed together. The evaluation prints correct and total counts by category. Run `./mvnw verify -Daccuracy.threshold=0.70` to set the minimum. Each of the four core packages must reach 80% line coverage. Open `backend/target/site/jacoco/index.html` for details.

## Optional Ollama

The default is off. To enable it locally in Compose, run the following from the root.

```sh
docker compose --profile llm up -d ollama
docker compose exec ollama ollama pull qwen2.5:0.5b
```

Set `CATEGORIZER_LLM_ENABLED=true` in .env, set `CATEGORIZER_LLM_MODEL=qwen2.5:0.5b` if upgrading an existing .env, and run `docker compose --profile llm up -d --build`. The backend calls http://ollama:11434 inside Compose. Outside Compose use CATEGORIZER_LLM_BASEURL (default http://localhost:11434) and CATEGORIZER_LLM_MODEL (default qwen2.5:0.5b). For the optional real-model evaluation from backend run `./mvnw test -Dgroups=llm -DexcludedGroups=none` with Ollama listening on localhost.

When enabled, the API starts a background load without a prompt or transaction data. This startup step allows up to three minutes for Ollama to load the weights. The API stays available. It then warms the fixed prompt with an empty merchant and discards one token. All predictions retain the five-second deadline. Ollama keeps the model in memory for 30 minutes after use. A cold start, long idle period or resource contention can still cause a timeout. Check `docker compose logs ollama` for successful requests. The timeout is per model call, separate from the rules-only ingestion benchmark.

### Qwen 2.5 0.5B checks

The CPU-only Docker runner took 55.83 seconds to load from cold in the background. With the model loaded, four separate synthetic uploads produced these stored results through the real API. Each row was accepted and had `categorySource=LLM` when read back. Ollama logged four successful generation requests.

| Merchant | Returned category | Model request | Whole upload |
| --- | --- | ---: | ---: |
| Starbucks | Food & Dining | 4,680 ms | 5,581 ms |
| City Dentist | Health | 964 ms | 1,043 ms |
| Taco Bell India | Food & Dining | 796 ms | 941 ms |
| Local Books Pune | Shopping | 637 ms | 685 ms |

### Full-stack evaluation

PostgreSQL, the Spring API, the Vite frontend and Ollama stayed running for both runs. The same 210 synthetic rows were used with a fresh mock cache each time. Rules handled 193 rows. The remaining 17 merchants each received one live request, with no retries. The client measured each call through response validation.

| Run | Accuracy | Usable predictions | Timeouts | Median | Maximum |
| --- | ---: | ---: | ---: | ---: | ---: |
| Rules only | 195/210 (92.86%) | — | — | — | — |
| Previous full stack | 196/210 (93.33%) | 14/17 | 2 | — | — |
| Updated full stack | 197/210 (93.81%) | 16/17 | 0 | 685 ms | 4,558 ms |
| Repeat full stack | 197/210 (93.81%) | 16/17 | 0 | 561 ms | 1,004 ms |

All 34 calls finished within the unchanged five-second deadline. Each run had one response without a usable category. Neither had any request errors. Accuracy increased by two correct rows over rules alone. The model often guessed Transport. These measurements describe this machine and fixture. They do not guarantee latency under other loads.

The live test now runs the same model load and fixed-prefix warm-up as the API before the first merchant. This used no statement data and took 1,065 ms and 1,084 ms respectively with Qwen already resident. These setup times are separate from the prediction timings. The test fails on startup errors, any request failure, any measured prediction taking five seconds or more, or zero usable predictions. Production still falls back to Uncategorized on errors.

The Compose API uses a 320 MB JVM heap limit, Serial GC and two active processors to reduce pressure on this 8 GB host. To reproduce the live runs from backend with the enabled stack running, use the following settings in a fresh PowerShell session.

```powershell
$env:JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xmx320m"
$env:MAVEN_OPTS="-Xmx160m"
./mvnw.cmd test -B -ntp "-Dgroups=llm" "-DexcludedGroups=none"
```

User corrections take priority over whole-word rules, then cached predictions, then new calls. The only statement field in the prompt is the normalized merchant. A timeout or invalid response leaves the merchant Uncategorized. Calls are sequential with a five-second timeout and a 50-merchant limit per upload, so a slow model can add up to 250 seconds. Retry unmatched rows with the recategorize endpoint. To disable, set the flag to false and recreate the backend. Existing cached results remain available.

## API guide

POST JSON with email and password to `/api/auth/register` or `/api/auth/login`. Send `Authorization: Bearer <token>` on every other request, including `GET /api/health`. All paths below start with `/api`.

| Method | Path |
| --- | --- |
| POST | `/uploads` with multipart field `file` of type `text/csv` |
| GET | `/uploads`, `/uploads/{id}`, `/categories` |
| POST | `/uploads/{id}/recategorize` |
| GET | `/transactions?month=2025-06&categoryId=3&q=uber&page=0&size=25` |
| PATCH | `/transactions/{id}/category` with `{"categoryId":3}` |
| GET | `/insights/monthly?from=2025-01&to=2025-06`, `/insights/categories?month=2025-06` |
| GET | `/insights/top-merchants?month=2025-06&limit=5`, `/insights/recurring` |
| GET | `/anomalies?dismissed=false` |
| POST | `/anomalies/{id}/dismiss` |

Spending excludes Transfers and Investments by default. Append `includeTransfers=true` to monthly, category or merchant requests to include both. Recurring payments and flags span the full user history.

## Manual smoke checklist

- [ ] Register with a fresh email and verify login in a new browser session.
- [ ] Upload six-months.csv. Expect 390 accepted, 0 duplicates and 3 rejected. Expand the reasons for rows 392–394.
- [ ] Repeat the upload. Expect 0 accepted, 390 duplicates and 3 rejected.
- [ ] Open June 2025. Check ₹80,000.00 income and ₹32,265.30 spending, the category donut, six monthly bars, top merchants and three recurring payments.
- [ ] Compare June with May. Expect a ₹7,282.18 increase (29.1%) and ₹6,238.76 on June 28. Check February has 28 dates and January shows December data is missing.
- [ ] Find the Swiggy duplicate, Uber spike and large New Outlet payment. Dismiss a flag and reload. The initial rent payment may also be flagged.
- [ ] Search for New Outlet in Transactions, change it to Shopping and check the June dashboard. Confirm a second account has no access.
- [ ] With Ollama enabled, try a new unknown merchant. Check categorySource in the transactions response. With Ollama unavailable verify the upload still completes.

## Known limitations

Use UTF-8, one CSV record per line, at most 5 MiB and 20,000 data rows. Include date, description and separate debit/credit columns or amount and type. Quote grouped amounts. Sanitize sensitive free text before importing. Account columns are ignored and long digit sequences are masked. The first valid date fixes the format.

**Partially overlapping statements deduplicate reliably only when the bank provides a balance column.** Without a balance, the occurrence number of identical purchases can shift. Re-uploading the identical statement preserves the transaction count and adds an upload summary.

Merchant keys use up to three distinct tokens. A correction applies to all past and future rows with the same key for that user. Rules can produce false positives. Thresholds use earlier calendar dates. When timestamps are unavailable, upload time then transaction ID break same-day ties. The six-month example produces one extra rent flag. Very long histories, many distinct merchants and model calls can cost more than the benchmark.

See [SPEC.md](SPEC.md) and [DECISIONS.md](DECISIONS.md) for the full rules and implementation choices.

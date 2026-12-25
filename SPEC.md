# SpendLens: Build Specification

Prepared for Sad Salim Nadaf, 24 December 2026. Reader: Codex (AI coding agent). Treat this document as the single source of truth.

## 1. Goal

Build SpendLens, a bank statement analyzer. A user uploads a bank statement CSV. The system parses it into transactions, categorizes each one (rules first, LLM as fallback, user corrections remembered), shows spending insights, detects recurring payments, and flags suspicious transactions.

Correctness of money handling and idempotent ingestion matter more than features or visuals. Success means: re-uploading the same file changes nothing; every amount is exact to the paisa; every rule in this document has an automated test; categorization accuracy on a labeled set is measured and printed.

## 2. Scope

In scope (v1): register/login, CSV upload and parsing, idempotent ingestion, categorization (rules, LLM fallback, user feedback), monthly insights, smart financial insights, a spending heatmap, month-over-month comparisons, recurring payment detection, rule-based anomaly flags, a React dashboard, a local financial assistant and read-only demo mode.

Out of scope. Do not build any of these: PDF parsing, live bank connections or Account Aggregator, payments, budgets and goals, multi-currency, mobile app, admin panel, email or notifications, machine-learning models for anomalies.

## 3. Tech stack (fixed)

- Backend: Java 21, Spring Boot 3.x, Maven wrapper, Spring Web, Spring Security (stateless JWT), Spring Data JPA, Flyway, PostgreSQL 16, Bean Validation.
- Frontend: React, Vite, TypeScript, React Router, Recharts, plain CSS.
- Tests: JUnit 5, Mockito, AssertJ, MockMvc, Testcontainers (PostgreSQL), JaCoCo, Vitest, React Testing Library.
- Tooling: docker-compose (Postgres, optional Ollama), backend Dockerfile, .env.example, GitHub Actions workflow running backend and frontend tests.
- LLM: Ollama over HTTP by default, always behind an interface so it can be swapped or disabled.

Repository layout: `backend/`, `frontend/`, `sample-data/`, `docker-compose.yml`, `README.md`, `SPEC.md` (this document), `DECISIONS.md`.

Backend packages by feature: `auth`, `ingest`, `transactions`, `categorization`, `insights`, `anomalies`, `common` (money, dates, errors).

## 4. Processing flow

Upload file, then CsvParser (rows or rejected rows), then MerchantNormalizer, then Fingerprinter, then bulk insert with conflict ignore (dedupe), then CategorizationPipeline for newly inserted rows, then AnomalyDetector for newly inserted rows. Recurring detection and insights are computed on read from stored transactions.

## 5. Money and date rules (strict)

- Money is stored and transmitted as integer paise (`long`). Parse with `BigDecimal` from the raw string. Never use `float` or `double` anywhere in money code.
- Accept Indian grouping (`1,23,456.78`), parentheses for negatives, trailing `Dr` or `Cr`, and a currency symbol. Reject values with more than 2 decimal places, empty values where an amount is required, and zero amounts.
- Every transaction has a direction: DEBIT or CREDIT. Amount is always positive; direction carries the sign.
- Dates are `LocalDate`. Support `dd/MM/yyyy`, `dd-MM-yyyy`, `dd/MM/yy`, `yyyy-MM-dd`, `dd MMM yyyy`. Detect the format once per file; if rows disagree with the detected format, reject those rows with a reason.
- The API returns `amountPaise` as an integer. Only the frontend formats it as rupees with Indian digit grouping.

## 6. Ingestion

**Header detection** (case-insensitive aliases, skip any preamble lines before the header and any trailing summary rows):

- date: date, txn date, transaction date, value date
- description: narration, description, particulars, remarks
- debit: debit, withdrawal, withdrawal amt, dr
- credit: credit, deposit, deposit amt, cr
- amount (single signed column) plus a type column containing Dr/Cr or Debit/Credit
- balance: balance, closing balance (optional)
- Ignore any column that looks like an account number. Never store account numbers.

**Limits:** 5 MB and 20,000 rows per file. Wrong content type or oversize returns an error (413 for size, 415 for type).

**Errors:** row-level problems never fail the file. They are stored in `rejected_rows` with row number, raw line and reason. File-level problems (no header found, no date or amount column) return 422 with a clear message.

**Idempotency:**

- `fingerprint` = SHA-256 of `userId | date | direction | amountPaise | normalizedDescription | balancePaise-or-empty | occurrenceIndex`.
- `occurrenceIndex` is the 1-based count of identical tuples earlier in the same file, so two genuinely identical same-day purchases both survive, while re-uploading the file reproduces identical fingerprints.
- A unique index on `(user_id, fingerprint)` is the real guarantee. Insert in JDBC batches with `ON CONFLICT DO NOTHING` and count the conflicts as duplicates.
- Two simultaneous uploads of the same file must not create duplicates. This must be proven by a test.
- The upload response contains `acceptedCount`, `duplicateCount`, `rejectedCount` and the list of rejected rows.
- Document in the README that partially overlapping statements deduplicate reliably only when the bank provides a balance column.

## 7. Merchant normalization

`normalizeMerchant(description)` produces the key used for categorization, caching, recurring detection and anomaly grouping. Steps: uppercase; remove channel prefixes (UPI, IMPS, NEFT, RTGS, POS, ACH, ATM); remove tokens of 6 or more digits and masked card numbers; remove `@handle` suffixes; drop everything after `*`; collapse whitespace; keep the first 3 meaningful tokens.

Starter examples (extend to at least 30 test cases):

- `UPI/SWIGGY*ORDER4482/98765` becomes `SWIGGY`
- `UPI-ZOMATO-ZOMATO@icici-123456789012` becomes `ZOMATO`
- `POS 4512XXXXXX1234 AMAZON PAY INDIA` becomes `AMAZON PAY INDIA`
- `ATM WDL 0012345 KOLHAPUR` becomes `ATM WITHDRAWAL`

## 8. Categorization

Fixed category list (seeded by migration): Food & Dining, Groceries, Transport, Shopping, Bills & Utilities, Subscriptions, Rent, Health, Education, Entertainment, Travel, Cash Withdrawal, Transfers, Salary & Income, Investments, Fees & Charges, Uncategorized.

**Pipeline, first hit wins:**

1. User override for this merchant: source USER.
2. Keyword rules from `category-rules.yml`, whole-word match on the normalized merchant: source RULE.
3. LLM cache hit for this merchant: source LLM.
4. LLM call (if enabled), then store in cache: source LLM.
5. Uncategorized: source NONE.

**LLM requirements:**

- Interface `LlmCategorizer`. Implementations: `OllamaLlmCategorizer` and `FakeLlmCategorizer` (used in tests and the `test` profile).
- Send only the normalized merchant string. Never send amounts, dates, account numbers or user identity.
- The prompt must demand JSON `{category, confidence}` using only the fixed category list. Validate the response. On invalid output, timeout (5 seconds) or any error, return Uncategorized. The LLM must never be able to fail an upload.
- Call the LLM once per distinct unseen merchant per upload, capped at 50 calls per upload. Merchants beyond the cap stay Uncategorized and can be retried with `POST /api/uploads/{id}/recategorize`.
- Config: `categorizer.llm.enabled` (false by default), `categorizer.llm.baseUrl`, `categorizer.llm.model`.

**Feedback loop:** `PATCH /api/transactions/{id}/category` saves a user override for that merchant and applies it to all of that user’s existing transactions with the same merchant (source USER). Future uploads use the override first.

## 9. Insights

- Monthly totals: income (credits) and spend (debits). Spend totals exclude the categories Transfers and Investments by default (`includeTransfers=true` to include).
- Category breakdown for a month (debits only), with percentage of total.
- Top merchants by spend for a month.
- Recurring payments: for each merchant with at least 3 debits, sort by date. It is recurring when at least two consecutive gaps fall between 26 and 35 days and amounts are within 10 percent of the median. Return merchant, typical amount, last date and estimated next due date. Only monthly recurrence in v1.

### 9.1 Dashboard analysis

- Use the selected month and the immediately preceding calendar month. Apply the category spending exclusions. Use recorded data without extrapolating incomplete months.
- Smart financial insights work without Ollama. Summarize total spending change, the largest category change by absolute paise (alphabetical tie break), and the highest spending day (earliest tie). Omit unavailable observations.
- Compare total spending and every category in either month. Show both amounts, signed differences and percentage changes rounded half up to one decimal. A zero baseline with spending is "New". Months without transactions are missing. A credit-only month has zero spending.
- Show every date in a Monday-first heatmap with zero and four increasing intensity levels relative to the monthly peak. Expose exact rupee totals by pointer, touch and keyboard with accessible labels.

### 9.2 Local financial assistant and demo

- The dashboard accepts a short natural-language question about the selected month, with suggested questions and a visible answer source. Support spending, income, leading category or merchant, named category spending, highest spending day, monthly change and recurring payments across history. Explain missing data and unsupported topics. No advice, forecasts or write actions.
- POST /api/assistant requires a JWT and accepts {question} up to 240 characters. Return {topic, source}. Local Ollama classifies the question into an allowlisted topic in five seconds using the existing model configuration. Send only the question and fixed instructions, never statement records or identity. Never persist questions. Use deterministic matching when disabled, invalid or unavailable. Compute amounts from authenticated dashboard data in integer paise. Clear chat on month change.
- Public POST /api/auth/demo issues a normal one-hour JWT for a dedicated shared read-only synthetic user. Seed the fixed six-month fixture once, independently of Ollama. Allow dashboard and transaction reads plus assistant questions. Block uploads, category changes, recategorization and dismissals server-side. Offer demo entry on login and registration, a persistent demo label and an exit action.

## 10. Anomalies

Deterministic rules only, run on newly inserted transactions after each upload, safe to re-run. Each anomaly stores type, severity (LOW, MEDIUM, HIGH), a human-readable reason that includes the numbers, and a dismissed flag. At most one anomaly per transaction per type.

1. `LARGE_FOR_CATEGORY`: a debit greater than median + 3 x scaled MAD (MAD x 1.4826) of that user’s earlier debits in the same category. Requires at least 8 earlier samples and an amount of at least 50,000 paise.
2. `POSSIBLE_DUPLICATE`: same normalized merchant, same amount, DEBIT, dates at most 1 day apart, different fingerprints. Flag the later one. Exclude Cash Withdrawal.
3. `NEW_MERCHANT_LARGE`: the first transaction ever seen for that merchant for this user, amount greater than 3 x the user’s median debit and at least 200,000 paise.

## 11. Data model (Flyway migration V1)

- `users`: id uuid pk, email unique, password\_hash, created\_at.
- `categories`: id smallint pk, name unique.
- `uploads`: id uuid pk, user\_id, filename, file\_sha256, accepted\_count, duplicate\_count, rejected\_count, created\_at.
- `rejected_rows`: id, upload\_id, row\_number, raw\_line, reason.
- `transactions`: id uuid pk, user\_id, upload\_id, txn\_date, description, normalized\_merchant, amount\_paise bigint (check greater than 0), direction (DEBIT or CREDIT), balance\_paise nullable, fingerprint char(64), category\_id, category\_source (RULE, LLM, USER, NONE), created\_at. Unique `(user_id, fingerprint)`. Indexes on `(user_id, txn_date)` and `(user_id, normalized_merchant)`.
- `merchant_overrides`: user\_id, normalized\_merchant, category\_id. Primary key `(user_id, normalized_merchant)`.
- `llm_category_cache`: normalized\_merchant pk, category\_id, confidence, created\_at.
- `anomalies`: id, user\_id, transaction\_id, type, severity, reason, dismissed boolean, created\_at. Unique `(transaction_id, type)`.

## 12. API

All endpoints except register, login and demo sign-in require a JWT. Errors use a consistent JSON body `{error, message}`.

- `POST /api/auth/register`, `POST /api/auth/login` return a token.
- `POST /api/uploads` (multipart), `GET /api/uploads`, `GET /api/uploads/{id}`, `POST /api/uploads/{id}/recategorize`.
- `GET /api/transactions?month=YYYY-MM&categoryId=&q=&page=&size=`, `PATCH /api/transactions/{id}/category`.
- `GET /api/categories`.
- `GET /api/insights/monthly?from=&to=`, `GET /api/insights/categories?month=`, `GET /api/insights/top-merchants?month=&limit=`, `GET /api/insights/recurring`.
- `GET /api/insights/daily?month=YYYY-MM` returns ascending `{date, spendPaise}` rows for days with eligible debits. Omitted dates have zero recorded spend. Supports `includeTransfers=true`.
- `GET /api/anomalies?dismissed=false`, `POST /api/anomalies/{id}/dismiss`.

## 13. Security

- BCrypt password hashing. JWT HS256, secret from environment, 1 hour expiry. No secrets in the repository.
- Every query is scoped to the user id from the token. Requesting another user’s resource returns 404.
- CORS restricted to the configured frontend origin.
- Do not log transaction descriptions at INFO level. Do not store account numbers.

## 14. Frontend

Keep it plain and clean. Offer a light/dark mode toggle on every page. Start with the device preference and remember the chosen theme locally. Keep forms, charts, tooltips, tables and keyboard focus legible in both themes.
Lead the dashboard with charts and insights. Group secondary details in expandable sections with a visible review count. Open Ask SpendLens on demand in a dismissible side dialog, retaining the current month's conversation when closed. Support keyboard use and small screens.

Pages:

- Login and Register.
- Upload: file picker or drag and drop, then a result summary showing accepted, duplicate and rejected counts, with rejected rows expandable.
- Dashboard: month picker, smart financial insights, spending heatmap, month-over-month comparison, category donut, monthly income versus spend bars, top merchants, recurring payments list, anomalies list with a dismiss button.
- Transactions: table with month, category and text filters, and an inline category change that calls the PATCH endpoint.

All amounts are formatted from paise with the rupee symbol and Indian digit grouping.

## 15. Testing requirements

**Unit tests (no database):**

- Money parser: Indian grouping, parentheses, Dr/Cr, 3 decimals rejected, empty, zero.
- Date parser: every supported format, ambiguous and mixed formats.
- Merchant normalizer: at least 30 cases.
- Fingerprinter: same input gives same hash; occurrence index changes the hash.
- CSV parser using three fixture files in `src/test/resources/csv`: bank A (separate debit and credit columns), bank B (single amount column with Dr/Cr), bank C (preamble lines and trailing summary rows), plus a malformed file.
- Categorization pipeline with Mockito and `FakeLlmCategorizer`: precedence order; LLM not called when an override or rule matches; LLM failure gives Uncategorized; cache used on the second call; 50-call cap respected.
- Each anomaly rule: positive, negative and boundary cases. Recurring detector: monthly, irregular, and amount-drift cases.

**Integration tests (Testcontainers PostgreSQL, MockMvc):**

- Migrations apply cleanly on an empty database.
- Upload the same file twice: the second upload has 0 accepted and all rows counted as duplicates.
- Two threads upload the same file at once: no duplicate rows.
- User A cannot read or modify user B’s uploads, transactions or anomalies (404).
- Category correction propagates to existing transactions of that merchant and is used on the next upload.
- Bad file returns 422, oversize returns 413.

**Synthetic data:** a `SyntheticStatementGenerator` (Java, fixed random seed) produces 6 months of realistic transactions: salary, rent, monthly subscriptions, daily food and transport, plus injected cases (one duplicate charge, one large spike, one large new-merchant payment, a few malformed rows). It is used by tests and can write CSVs into `sample-data/`. Tests assert that every injected anomaly is detected and no more than a small number of false positives appear.

**Accuracy evaluation:** `sample-data/labeled-transactions.csv` holds at least 200 rows of description and expected category. `CategorizationEvalTest` runs the rules-only pipeline, prints overall accuracy and a per-category breakdown, and fails if accuracy is below a configurable threshold (start at 0.70 and raise as rules improve). A second evaluation tagged `llm`, excluded from the default build, runs rules plus the real LLM. Codex creates an initial synthetic labeled set; the README must tell the owner to replace or extend it with their own hand-labeled, sanitized rows before quoting any accuracy figure.

**Coverage and frontend:** JaCoCo requires at least 80 percent line coverage on `ingest`, `categorization`, `anomalies` and `insights`; the build fails below that. Vitest covers money formatting (Indian grouping), the upload result component, and the category change calling the API.

**Performance:** ingesting a 20,000-row file must complete in under 5 seconds on a laptop using JDBC batch inserts. Print the measured time in a test log and record it in the README.

## 16. Build order and acceptance criteria

Complete the milestones in order. Do not start the next one until the build is green.

- **M0 Scaffold:** repository layout, docker-compose with Postgres, Flyway V1, health endpoint, one Testcontainers test passing, GitHub Actions workflow. Accept: `./mvnw verify` is green.
- **M1 Auth:** register, login, JWT filter, user isolation helper. Accept: auth tests and a protected-endpoint test pass.
- **M2 Parsing (pure unit work):** money parser, date parser, CSV parser with header detection, merchant normalizer, fingerprinter. Accept: all unit tests in section 15 for these pass.
- **M3 Ingestion:** upload endpoint, bulk insert with dedupe, rejected rows, synthetic generator. Accept: idempotency and concurrency integration tests pass; 20,000-row timing recorded.
- **M4 Rules categorization:** seeded categories, `category-rules.yml`, pipeline steps 1, 2 and 5, categories and transactions endpoints. Accept: pipeline unit tests and the rules-only eval test pass.
- **M5 LLM and feedback:** `LlmCategorizer` interface, Ollama implementation, fake, cache, cap, recategorize endpoint, override endpoint. Accept: precedence and failure tests pass; works with the LLM disabled.
- **M6 Insights and recurring:** the four insight endpoints. Accept: tests against the synthetic six-month dataset.
- **M7 Anomalies:** three rules, anomaly endpoints, dismiss. Accept: every injected anomaly detected, unit tests for boundaries pass.
- **M8 Frontend:** pages from section 14. Accept: `npm test` and `npm run build` pass; manual walkthrough with synthetic data works end to end.
- **M9 Polish:** README with a mermaid architecture diagram and a results section (ingestion time, categorization accuracy, test counts), Dockerfile, `docker-compose up` runs the whole system, manual smoke checklist.

- **M10 Dashboard analysis** adds section 9.1. Test daily aggregation, exclusions, isolation, month boundaries, missing data, exact changes, ties and calendar layout. Verify all three features in the browser using synthetic statements.

- **M11 Assistant and demo** implements section 9.2. Test authentication, read isolation, blocked writes, repeatable seed, validated model responses, fallback and exact answers. Walk through demo and assistant with Compose.

## 17. Working agreements

- Run `./mvnw verify` (and `npm test` once the frontend exists) before finishing each milestone.
- Commit once per milestone with a message like `M3: idempotent ingestion`.
- Do not add dependencies or features outside this document. If something is ambiguous, choose the simplest option and write the choice and reason in `DECISIONS.md`.
- No `float` or `double` for money, ever.
- Prefer small classes, records for DTOs, constructor injection, no commented-out code.
- Keep the README current as you go.

## 18. Definition of done

- All milestones complete, all tests green, coverage gate met.
- Re-uploading any sample file produces zero new transactions.
- Works end to end with the LLM both disabled and enabled.
- README includes setup steps, architecture diagram, measured results, known limitations, and a note that sample data is synthetic.
- `DECISIONS.md` lists every assumption made.

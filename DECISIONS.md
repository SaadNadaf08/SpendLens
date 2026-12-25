# SpendLens decisions

## M0

- The sole supplied build specification was renamed to SPEC.md to keep one authoritative copy.
- Use /api/health under the same security rules as other protected routes because only register and login are public.
- PostgreSQL generates UUIDs and creation times to keep inserts simple. Category IDs can be null during ingestion until M4 seeds the categories.
- Add the frontend CI job in M8 when npm tests exist.
- Set the JVM default to UTC before opening JDBC connections because PostgreSQL rejected the Windows Asia/Calcutta alias. Statement dates stay LocalDate.

## M1

- Use JDK HMAC with a fixed HS256 header to avoid extra JWT dependencies. The subject is the user UUID. Tests generate an ephemeral key.
- Normalize email case for login. Limit registration passwords to 72 UTF-8 bytes for BCrypt.

## M2

- Read UTF-8 CSV with one physical line per row so malformed quotes cannot consume subsequent rows. Redact rejected lines with account columns or uncertain structure for privacy.
- The first valid date fixes the format. Slash dates are day-first and two-digit years mean 2000–2099.
- Direction columns take priority over signs. Zero can be a balance or an unused debit/credit field.
- Keep full descriptions with case and whitespace normalized in fingerprints to retain reference differences. Merchant keys collapse repeated words as in the Zomato example.

## M3

- Interpret 5 MB as 5 MiB and count valid plus rejected data rows. Require text/csv.
- Enable PostgreSQL batch rewriting and count rows belonging to the upload because rewritten batches may not return individual update counts.
- Retain each upload summary for audit. Replays never add transactions. Redact long numeric strings in filenames.

## M4

- Seed categories in V2 to keep applied V1 immutable. Reserve 17 for Uncategorized.
- Match whole keywords in file order with charges first. Classify each new merchant once and group updates by result to keep uploads fast.
- Return transaction arrays, newest first, with zero-based pages of 25 and case-insensitive description search.

## M5

- Ollama defaults to llama3.2:1b for a small local model. Confidence is a fraction from 0 to 1. Invalid and Uncategorized outputs remain uncached for retry.
- Use alphabetical order for the 50-merchant budget. Retry only source NONE. Existing cache hits remain usable when remote calls are disabled.
- Reject corrections on empty merchant keys so unrelated blank merchants cannot all be relabeled.

## M6

- Return months containing transactions in the inclusive range. Apply the same transfer and investment exclusions to all spending breakdowns. Percentages round half up to two decimal places.
- Require two consecutive qualifying gaps and all amounts within 10% of the merchant median. Round a half-paisa typical payment up and estimate the next date one calendar month after the latest payment.

## M7

- Use strictly earlier dates for median baselines because statements do not contain times. Order same-day transactions by creation time then UUID for deterministic duplicate selection. The unique fingerprint index guarantees distinct entries.
- A first transaction in either direction can trigger the new-merchant rule when prior debits exist. Mark large amounts HIGH and possible duplicates MEDIUM.
- Allow up to two extra flags in the synthetic six-month regression test.

## M8

- Use host ports 15432 and 18081 because the default PostgreSQL and HTTP ports were unavailable on the development machine.
- Keep the JWT in session storage. Default the dashboard to the most recent transaction month so historical uploads are visible. Use a file picker and native expandable details.
- Use React server rendering for Vitest markup assertions and React Testing Library act for the API interaction without adding a DOM emulator.

## M9

- Use a multi-stage backend Dockerfile and an inline Compose build with Vite preview to keep the stack local and avoid a separate web server dependency. Use LF for the Maven wrapper inside Linux images.
- The Compose Ollama profile exposes the model API on loopback for the opt-in evaluation. Loading the model stays optional so default startup needs no model download.
- Mask digit runs of six or more in persisted descriptions and rejected lines. Compute fingerprints before masking so different bank references remain distinguishable. Reject unusually long normalized keys that exceed the safe PostgreSQL index budget.
- Configure JaCoCo using dotted package names. Temporarily raising the threshold to 100% proved the gate fails for partially covered packages.

## Qwen follow-up

- Use qwen2.5:0.5b for the optional model because the previous 1B model timed out on this CPU. Keep model calls disabled by default and retain the five-second request deadline.
- Restrict output with a JSON schema and use two CPU threads, a 512-token context, 32 output tokens and zero temperature. Three illustrative merchants outside the labeled fixture guide the response. The confidence is model output, not a calibrated probability.
- Load weights asynchronously without input before warming the prompt because cancelling a cold request also cancels model loading. Allow up to three minutes for this startup-only load. Warm the fixed prompt only when enabled, with an empty merchant and one discarded token. Keep the model loaded for 30 minutes to reduce repeat startup costs. Warm-up failure is harmless.
- Report usable prediction counts and timing in the opt-in evaluation. Require a real prediction because the previous rules-only fallback could pass the accuracy threshold by itself.

## Full-stack timeout follow-up

- Limit the Compose backend JVM to a 320 MB heap and two active processors with Serial GC to reduce memory pressure alongside the CPU model.
- Run the same load and empty-merchant warm-up in the live evaluation as in the API. Measure setup separately. Do not retry or pre-classify any labeled merchant.
- Surface transport errors in the opt-in test so a timeout cannot silently count as a valid Uncategorized response. Production catches the same errors and continues ingestion. Keep the five-second deadline.

## M10 Dashboard analysis

- Reuse the monthly and category API responses and add one user-scoped daily aggregation. Generate observations from recorded values without requiring model calls or extra stored data.
- Treat absent monthly records as missing so a missing statement cannot trigger a fictitious decrease. Show a comparison for credit-only months. Rank category changes by absolute paise to surface the largest impact.
- Use Monday-first dates in UTC to avoid browser timezone shifts. Split nonzero calendar cells at 5%, 20% and 50% of peak daily spending to distinguish ordinary purchases from large charges. Use integer arithmetic for percentage rounding.

## M11 Assistant and demo

- Use one reserved synthetic identity with no login credentials. Insert it and generate the statement in one transaction, using the primary key to serialize first visits. Use rules only for repeatability. Permit read requests and assistant questions, and deny all other demo writes.
- Use Ollama for constrained intent classification and build answers from the dashboard already in memory so no model can invent balances or query another account. Limit model destinations to loopback and the Compose Ollama service. Keep the last five turns in page memory with no conversational context sent back.
- Use the existing model configuration and timeout. Match explicit financial terms locally when the model is unavailable or disagrees. Interpret the selected calendar month as the scope, with recurring payments covering all months.

## Dashboard layout and appearance

- Lead with totals and charts. Native disclosure controls keep details available without showing every table on arrival. Keep the review count visible.
- Use a native modal dialog for the assistant to handle keyboard focus and Escape. Closing preserves the conversation in memory until the month changes or the dashboard unmounts.
- Read the device theme on first visit, then store only the explicit theme choice in local storage. Higher heatmap values are lighter in dark mode to stand out against the background.

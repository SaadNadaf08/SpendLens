# SpendLens decisions

## M0

- The sole supplied build specification was renamed to SPEC.md to keep one authoritative copy.
- Use /api/health under the same security rules as other protected routes because only register and login are public.
- PostgreSQL generates UUIDs and creation times to keep inserts simple. Category IDs can be null during ingestion until M4 seeds the categories.
- Add the frontend CI job in M8 when npm tests exist.
- Set the JVM default to UTC before opening JDBC connections because PostgreSQL rejected the Windows Asia/Calcutta alias. Statement dates stay LocalDate.

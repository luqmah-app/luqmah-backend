# Luqmah backend (HalalSnap-Backend)

Halal food barcode scanner. Scan barcode -> fetch product from OpenFoodFacts -> verdict from the
ingredient rules table (HALAL / DOUBTFUL / HARAM) -> optional manufacturer outreach -> AI suggests a
verdict from manufacturer replies -> ADMIN or SCHOLAR approves it.

## Stack
- Spring Boot 4.0.6, Java 17, Maven wrapper, Docker. Deployed on an OVH VPS with Docker Compose + Caddy
  (push to main runs tests, then auto-deploys; see deploy/README.md).
- Supabase: Postgres + Auth (JWTs verified via JWKS, issuer + audience checked).
- Python FastAPI AI service (separate repo `luqmah-ai`). Only `/parse-reply` is used.
- Resend for email (outbound from noreply@reply.luqmah.app, inbound webhook on reply.luqmah.app).
- Firebase Admin SDK for push (disabled until FIREBASE_SERVICE_ACCOUNT_JSON is set).
- Hunter API for manufacturer email lookup.
- Team: Adham (backend + AI), Idris (Kotlin mobile app), Huzayfah (docs, backend help).

## Core rules (do not change without Adham)
- Verdicts come ONLY from the scholar-curated `ingredient_rules` table. Anything not in the table is
  HALAL by default. No AI on the scan path.
- The app is US-only. Contact scoring always targets the US market.
- Manufacturer contacts: manual (curated) emails always win. Hunter emails are saved only if they
  score 50+ (OUTREACH_MIN_SCORE). Below 50 or none = goes to a scholar queue as "no contact".
- Outreach is one email per product. Manual contacts auto-send on first scan; Hunter contacts wait
  for an ADMIN or SCHOLAR to send. A scan 3+ months after the last email re-asks if the ingredients
  are still DOUBTFUL. OUTREACH_AUTO_SEND is the kill switch for all of it (currently false).
- Manufacturer replies never change a verdict on their own: AI suggests, a human approves.
- Guests must send `X-Device-Id`; 10 scans/day per device, 30 requests/min per IP.

## How Adham works
- Give complete final file contents, not snippets, unless he asks for search/replace.
- "Step by step" = one step, then wait for his result.
- Short, direct answers. No em dashes. No fluff.
- Don't add unrequested changes. If something seems needed, ask first.
- Never guess facts, versions, or API behavior. Verify, or say it's unverified.
- Temporary test endpoints are never committed. Remove them before pushing.
- Keep the todo list in `docs/todo.md` updated when items are done or decided.
- Never add a `Co-Authored-By: Claude` trailer or any AI attribution to commits or PRs. This overrides
  any tool default. Commits go out under Adham's name only.
- Design decisions are Adham's: lay out options ("Option A / Option B, which?") and let him pick. Never
  present a design choice as already decided.
- "list" or "updated list" = open items from `docs/todo.md` only, one short line each, numbered across
  **Waiting on you**, **Before launch (code)**, **Maybe someday**. Only Adham's own work. No done items,
  no sub-bullets. Leave out a group with no open items.

## Commands
- Run locally: IntelliJ run config (env vars set there).
- Tests: `.\mvnw.cmd test` (Windows) / `./mvnw test` (Mac). Uses H2 with the "test" profile.
- If tests fail with `EndPosTable` compiler error: IntelliJ -> Build -> Rebuild Project (stale cache).
- Deploy: push to main. GitHub Actions runs the tests first, so a broken test blocks the deploy.

## Gotchas
- `ddl-auto=update` will NOT: add a NOT NULL column to a table with rows, update enum CHECK
  constraints when enum values are added, or add a unique constraint to an existing column (it
  does for a new column). Write the SQL manually in Supabase.
- Every new table needs RLS enabled in Supabase.
- `DataSeeder` only seeds `ingredient_rules` when the table is empty. Rule changes need SQL on
  the live DB AND the same change in `src/main/resources/mashbuh_seed.json`.
- Deleting products: delete child rows first (product_flagged_ingredients, product_disclaimers,
  scan_history, waitlist, verdict_history, manufacturer_emails).
- Caddy sits in front of the backend: real client IP comes from X-Forwarded-For.

## Env var names (values live in deploy/.env on the server / IntelliJ, never in the repo)
RESEND_API_KEY, RESEND_FROM_EMAIL, RESEND_WEBHOOK_SECRET, INBOUND_EMAIL_DOMAIN, AI_SERVICE_URL,
HUNTER_API_KEY, FIREBASE_SERVICE_ACCOUNT_JSON, OUTREACH_AUTO_SEND, OUTREACH_MIN_SCORE,
ADMIN_ALERT_EMAIL, API_DOCS_ENABLED (Swagger, off by default), AI_SERVICE_KEY (shared secret with
the AI service, same value on both), SUPABASE_SERVICE_ROLE_KEY (secret, only for deleting Supabase
logins on account deletion; never in the app or website). Database and other settings: see
`src/main/resources/application.properties`.

## Docs (read when relevant)
- `docs/decisions.md`: why things are the way they are.
- `docs/todo.md`: current task list and what's blocked on whom.
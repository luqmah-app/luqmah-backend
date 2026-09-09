# TESTS.md

> **What this file is for:** the checklist to run after finishing each item in `PLAN.md`, so we know it's actually safe to move on instead of just "looks done." Each `PLAN.md` track item gets a matching entry here with concrete manual steps (and, once it exists, the automated test that should back it up). Treat a track item as done only when everything under it passes — not just from your machine, but from a second person on the team if the change touches something they'll build on next (e.g. Adham's AI service contract).
>
> **How to use this during a task:**
> 1. Before starting a `PLAN.md` item, skim its entry here so you know what "done" looks like up front.
> 2. After implementing it, run every check listed.
> 3. If you add an automated test for it (per Track B.6, this should become the norm going forward, not the exception), check it off and leave it running in the suite — don't delete it once it passes once.
> 4. Only then move to the next item. If something's flaky or you're not sure it's really fixed, don't move on — that's exactly how small bugs compound into the kind of buggy scheduler job logged in `PROBLEMS.md`.

---

## General smoke test (run this before AND after every track, not just once)

Confirms the app still boots and the baseline flow works — cheap insurance against a change in one track silently breaking another.

1. [x] `./mvnw spring-boot:run` — app starts cleanly on port 8080, no stack trace on startup. Verified 2026-08-18 against local Docker Postgres.
2. [x] `GET /api/products/scan/3017624010701` (a real barcode, e.g. Nutella) — returns 200 with a product body, not a 500. Verified 2026-08-18; real Open Food Facts data came back, AI service unreachable locally so status fell back to `UNKNOWN` (not tested against a live AI service).
3. [ ] `POST /api/auth/sync` with a real Supabase token — returns `{ email, role }`. Not tested — needs a real Supabase-issued JWT, unavailable in local testing.
4. [ ] `GET /api/auth/me` with the same token — returns the same `{ email, role }`. Not tested — same blocker as above.

If any of these break after a change that shouldn't have touched them, stop and fix it before continuing — it means something is more coupled than you think.

---

## Track A — Close out Phase 1 (Foundation/MVP)

### A.1 — Persist AI verdict reasoning on `Product`
- [ ] Scan a barcode that's **not already in the DB** and comes back DOUBTFUL from the AI service. Confirm the scan response includes non-null `verdictReason` and `flaggedIngredients`.
- [ ] `GET /api/products/{id}` for that same product **on a second, separate request** (simulating "someone else looks it up later") — confirm `verdictReason`/`flaggedIngredients` are still present, not null. This is the actual bug this task fixes — test the *second* lookup, not just the first scan.
- [ ] Confirm existing products scanned before this change don't crash the endpoint (null-safe on old rows with no reason stored).
- [ ] Automated test: a `ProductServiceTest` asserting `fetchFromOpenFoodFacts` persists both fields from a mocked `AiAnalysisResponse`.

### A.2 — Mashbuh Ingredient Reference Library
- [ ] `GET /api/mashbuh-ingredients` (no auth) returns a list, even if empty initially.
- [ ] As ADMIN/SCHOLAR, create a `MashbuhIngredient` entry via the curation endpoint; confirm it now appears in the public list.
- [ ] As a plain USER (or unauthenticated), confirm the curation (create/update/delete) endpoints are rejected — 401/403, not 200.
- [ ] If Adham's AI service now consumes this list for `/analyze` context: scan a product containing an ingredient you just added to the library, and confirm the AI's `reason` reflects the curated explanation (not a generic one) — this is a cross-service integration check, do it together with Adham, not solo.
- [ ] Automated test: repository-level test for `MashbuhIngredientRepository` search/list; controller test for the role gate on curation endpoints.

### A.3 — `dataSource` field on `Product`
- [ ] Scan a new barcode; confirm the created `Product` row has `dataSource = OPEN_FOOD_FACTS` (or whatever the current single source's enum value is).
- [ ] Confirm existing rows don't break `GET`/`search` after the migration (null or backfilled default, not a 500 from a non-nullable column with no default on old rows).

### A.4 — Tightened scan response contract
- [ ] `GET /api/products/scan/{barcode}` response, in one call, includes: `status`, `verdictReason`, `flaggedIngredients`, and a verified/last-checked timestamp — confirm with Idris/frontend that this matches what the result screen actually needs before calling it done (don't guess at the contract solo).
- [ ] Confirm no *extra* round trip is needed from the frontend's perspective — this is the actual point of the task.

---

## Track B — Hardening

### B.1 — Global exception handler
- [ ] **FAILING (confirmed 2026-08-18).** Hit an endpoint with a bad/nonexistent ID (e.g. `GET /api/products/999999`) — confirm you get a structured 404 JSON body, not a raw 500 with a stack trace in the response. Actual: `GET /api/products/999999` returns a raw `403 Forbidden` with an **empty body** — worse than the 500 this item assumes, since it looks like an auth/permission failure to any client. Root cause: `ProductController.getById` throws a bare `RuntimeException("Product not found")` (`ProductController.java:50`); with no `@ControllerAdvice`, Spring Security's `ExceptionTranslationFilter` catches the uncaught exception as it bubbles up and translates it into a 403 instead of letting it surface as a 500.
- [ ] Repeat for at least one "not found" case in each of `ProductController`, `VerdictService`, `WaitlistService` — the fix needs to cover all three, not just the one you tested first.
- [ ] Automated test: a `@WebMvcTest` per controller asserting the 404 shape for a missing resource.

### B.2 — JWKS caching
- [ ] Send 5 authenticated requests in a row and confirm (via logs or a network inspector) that Supabase's JWKS endpoint is hit once, not 5 times.
- [ ] Let a request happen, wait past whatever cache TTL you set, send another request — confirm it *does* refresh (i.e. you didn't accidentally cache forever and miss real key rotation).
- [ ] Confirm a request with an invalid/expired token still correctly fails auth (didn't break verification while fixing caching).

### B.3 — Fix `alertAdminsForNoReply` scheduler bug
- [ ] Manually create a DOUBTFUL product with a `ManufacturerEmail` (`OUTGOING`) sent 8+ days ago (adjust `sentAt` directly in the DB for the test) and confirm the job (trigger it manually rather than waiting for 9am — consider exposing a manual-trigger admin endpoint for testing scheduled jobs) sends exactly one admin alert.
- [ ] Run the job a second time without any state change — confirm it does **not** re-alert for the same product (the dedup fix).
- [ ] Confirm a DOUBTFUL product emailed only 2 days ago does **not** trigger an alert yet.

### B.4 — SLF4J logging
- [ ] Grep the codebase for `System.out.println`/`System.err.println` — confirm zero remain in `service/`, `scheduler/`, `security/`.
- [ ] Trigger a caught exception path (e.g. AI service unreachable) and confirm it shows up in the log output at the right level (`WARN`/`ERROR`, not silently swallowed).

### B.5 — Dead code removal
- [ ] `mvn compile` still succeeds after removing `AuthRequest`/`AuthResponse`, unused `jjwt-*` deps, and the vestigial `AppUser.password` validation.
- [ ] Full smoke test (top of this file) still passes — confirms nothing was secretly depending on the "dead" code.

### B.6 — Integration tests for critical paths
- [ ] Scan → AI verdict → outreach path has a passing integration test that mocks the AI service and Resend, and asserts the email-sent + `ManufacturerEmail` record exists.
- [ ] Verdict override → waitlist notification path has a passing integration test asserting waitlisted users get emailed on a DOUBTFUL → HALAL/HARAM transition.
- [ ] `mvn test` runs both in CI (or locally) and both are green before merging.

### B.7 — Pagination + OpenAPI docs
- [ ] `GET /api/products/search?query=...&page=0&size=20` (or whatever param scheme you land on) returns a bounded page, not the full table.
- [ ] Confirm a query matching >20 results doesn't return more than the page size.
- [ ] `/swagger-ui.html` (or wherever springdoc mounts it) loads and lists all current endpoints correctly — spot-check against `README.md` for drift.

---

## Track C — Phase 2: Trust & Freshness

### C.1 — Redesigned re-verification (no more reset-to-UNKNOWN)
- [ ] Create/backdate a product's `lastVerifiedAt` to >90 days ago, trigger the job, confirm: (a) an outreach email goes out, (b) `status` is **unchanged** — this is the core regression test for the bug logged in `PROBLEMS.md`, don't skip it.
- [ ] Confirm a product verified <90 days ago does not trigger outreach yet.
- [ ] Confirm the interval actually used (90 days vs. whatever the team settles on reconciling the scholar's "4 months" vs. "3-month recheck") matches what's documented in `PLAN.md` Track C.1 — update the doc if the number changes.

### C.2 — Product History Log endpoint
- [ ] `GET /api/products/{id}/history` returns the full ordered list of `VerdictHistory` entries for a product that's had at least 2 verdict changes (test data: override it twice).
- [ ] Confirm entries are ordered oldest→newest (or whichever direction the frontend expects — confirm with Idris).
- [ ] Confirm a product with zero history returns an empty list, not a 404/500.

### C.3 — Inbound email parsing webhook
> Note: originally built against SendGrid's Inbound Parse (multipart form POST). The team switched email providers to Resend mid-implementation (2026-08-18), which uses a JSON, Svix-signed webhook (`email.received` event) that carries metadata only — the body is fetched separately via `GET /emails/receiving/{email_id}`. The checks below reflect the Resend version.
- [x] Send a Svix-signed POST matching Resend's `email.received` webhook shape to `/api/emails/inbound` and confirm a new `ManufacturerEmail` row is created with `EmailType.INCOMING` and `receivedAt` set. Verified 2026-08-18 via curl with a manually computed HMAC-SHA256 signature: produced a row with `product_id=1`, `email_type=INCOMING`, `received_at` set, `sent_at` null. Fetch-the-body step (`GET /emails/receiving/{id}`) verified against a local mock server standing in for Resend's API, since we don't have a real Resend account yet.
- [x] Confirm signature verification actually rejects bad input: tampered `svix-signature` → `401`; missing signature headers entirely → `401`. Both verified 2026-08-18. Automated: `InboundEmailServiceTest` (valid signature, tampered signature, signature/body mismatch, missing `svix-id`/`svix-timestamp`/`svix-signature`) — added 2026-09-01.
- [x] Confirm an unsubscribed/irrelevant event type (e.g. `email.delivered`) is ignored (`200`, no row created) rather than rejected or crashing. Verified 2026-08-18.
- [x] Confirm malformed/unexpected payloads don't crash the endpoint (should 400, not 500). Verified 2026-08-18: invalid JSON body (still correctly signed) → clean `400`.
- [x] Confirm Resend being unreachable during the fetch-the-body step fails as a clean `502` (so Resend's automatic webhook retry has a reason to try again), not a 500/403. Verified 2026-08-18 by killing the mock server mid-test.
- [ ] Send an actual test email to the configured inbound address (after DNS/MX is set up, and a real Resend account/API key exist) and confirm it round-trips into the DB — this is the one item on this list that can't be verified without real DNS config and real Resend credentials, so budget time for that setup separately.

### C.4 — AI reply reader
- [ ] Feed a sample manufacturer reply (e.g. "yes, all ingredients are halal-certified, no animal-derived additives") through the new AI endpoint and confirm it extracts the correct structured verdict.
- [ ] Feed an ambiguous/non-answer reply (e.g. "we'll get back to you") and confirm the AI doesn't force a HALAL/HARAM verdict incorrectly — confirm what it does instead (leaves DOUBTFUL? flags for manual scholar read?) matches what the team intended.
- [ ] Confirm the resulting `Product.status` update also creates a `VerdictHistory` entry attributed correctly (system/AI actor, not a null or wrong user).

### C.5 — Scholar CC / review loop
- [ ] Trigger an AI-driven status update (via C.4) and confirm a scholar review notification actually goes out (check the inbox/log, don't just check that code ran).
- [ ] Confirm a scholar can still override the AI's verdict via the existing `POST /api/verdict/override/{id}` afterward, and that this creates a *second* `VerdictHistory` entry showing the correction (both entries visible in C.2's history endpoint).

### C.6 — Waitlist/history notifications on AI-driven status change
- [ ] Join the waitlist for a DOUBTFUL product, then drive a status resolution through the AI reply path (C.4) instead of manual override — confirm the waitlisted user still gets notified (this is the "extend the same path" part of the task — verify it's not *only* wired to the manual-override path).

---

## Track D — Phase 3: User Experience

### D.1 — No-signup unknown-product capture
- [ ] `POST /api/products/{barcode}/notify-me` with just an email, no auth header — succeeds (this is the point: no forced signup).
- [ ] Confirm a duplicate submission for the same barcode+email doesn't create duplicate rows (or at least doesn't send duplicate notification emails later).
- [ ] Once that barcode is later added to the product catalog, confirm the captured emails actually get notified — this is the payoff, don't stop at "the row got created."

### D.2 — Confirm no backend work needed for Idris's auth flow
- [ ] Sit down with Idris and walk through his DataStore state machine against `/api/auth/sync` and `/api/auth/me` directly — confirm every branch of his flow (token valid, token expired, guest mode, fresh install) maps to an existing backend call with no gaps. This is a conversation/checklist, not code — but don't skip it just because it feels like "not a real test."

### D.3 — Push notifications
- [ ] Register a device token via the new endpoint, then trigger a status-resolution event (from C.5/C.6) and confirm a push actually arrives on a real test device (iOS and Android both — don't sign off on one platform only).
- [ ] Confirm a second registration from the same device doesn't create duplicate tokens (dedupe on device ID or similar).

### D.4 — Admin role-promotion endpoint
- [ ] As ADMIN, promote a USER to SCHOLAR via the new endpoint; confirm their **next** request reflects the new role (per the existing "role looked up fresh every request" design — no new token needed).
- [ ] Confirm a non-ADMIN calling this endpoint gets rejected.

---

## Track E — Boycott List

- [ ] Add a `BoycottedCompany` entry for a company matching an existing product's `company` field; confirm the product response now includes populated `boycottInfo`.
- [ ] Confirm a product from a non-boycotted company returns `boycottInfo: null`.
- [ ] Confirm `boycottInfo` never affects `status` — scan a boycotted-company product that's independently HALAL and confirm `status` still reads HALAL. This is the one test that directly protects the scholar's "not a halal/haram signal" requirement — don't skip it.

## Track F — Meat/Barcode-Stamp Traceability

- No implementation yet — nothing to test. When this track starts, its first deliverable should be a research writeup (does structured plant/establishment data exist at all), and the first real test criteria should get added here once there's an actual design to verify against.

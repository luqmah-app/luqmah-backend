# PLAN.md

> **What this file is for:** the team's shared development roadmap for the HalalSnap backend, plus a study-reference catalog of every concept already implemented in the codebase. It sequences remaining work into tracks, names the specific files/entities each item touches, and records the architecture decisions we've already made so nobody re-litigates them. Update this file as tracks are completed or re-prioritized — it should always reflect where we actually are, not where we started.

---

## Context

Development has been disorganized across three people working somewhat independently: Adham built a Spring Boot skeleton plus a separate Python AI microservice, Idris built the frontend UI shell and wrote up an auth-flow spec, and now Huzayfah is joining backend work full-time with Idris following soon. The scholar consultation produced a clear differentiator thesis — most halal-scanning apps are shallow and inaccurate; the value is in (1) sourcing ingredient data reliably, (2) being honest about doubtful ("Mashbuh") ingredients instead of guessing, and (3) actually closing the loop with manufacturers over time instead of leaving a verdict to go stale.

Investigation of the current repo shows **Phase 1 is further along than the team realizes** — barcode scan, AI classification, manual search, scan history, waitlist, and one-shot manufacturer outreach all already work end-to-end. But several pieces the scholar called essential are missing (Mashbuh reference library, real re-verification loop, inbound email parsing) and there's a set of production-readiness gaps (no global error handling, JWKS re-fetched on every request, zero test coverage) that will bite as more people commit to this repo concurrently. The goal of this plan is to give the team one shared, sequenced roadmap — grounded in what's actually in the code today — so work can be divided without stepping on each other.

**Decisions already made:**
- Keep OpenFoodFacts as the MVP ingredient source despite the scholar's 1st-party preference; track it as explicit tech debt via a `dataSource` field rather than block on it.
- Keep the AI service as a separate Python microservice (Adham's repo), integrated over HTTP as it is today — not ported into Java.
- Defer the meat/barcode-stamp traceability problem entirely to a later research phase; MVP is packaged/barcoded goods only.
- Idris's guest-mode decision (do NOT sync guest scan history to an account on login) stands — this needs no backend work either way, since guest mode is purely a frontend/DataStore concept until a real sign-in happens.
- Replace the AI-drafted manufacturer outreach email with a fixed Java template — done (`6cf7d63`, Adham). Same question every time; no AI needed to ask a manufacturer for their ingredient sourcing. AI stays in the loop only where the input is genuinely freeform and hard to template — reading the manufacturer's reply (Track C.4).

---

## Blockers

- **Buy the HalalSnap domain.** Unblocks two things at once: (1) inbound email parsing (Track C.3) needs an MX record pointed at Resend's receiving infrastructure for manufacturer replies to land anywhere, and (2) a HalalSnap-specific Resend account/sender identity, instead of whatever's being used ad hoc today. Nothing in Track C.3/C.4 can go live without this — worth resolving before those tracks get picked up, not discovered as a blocker mid-implementation. Adham flagged this as the one loose end outside engineering's control.
- **Note (2026-08-18):** the team switched email providers from SendGrid to Resend mid-implementation of Track C.3 — see that entry below for what changed. `EmailService`, `InboundEmailService`, and the `SENDGRID_*`/`RESEND_*` env vars were all updated accordingly.

---

## Architecture Direction (In Progress): Rules-First Verdicts, AI as Fallback

Adham (backend lead) is proposing a shift in how verdicts actually get computed — this isn't finalized yet, but it changes what several roadmap items below are *for*, so it's documented here rather than left implicit:

- **Move ingredient classification from AI-first to rules-first with AI fallback.** Check each ingredient against a scholar-curated table first — deterministic, free, and religiously defensible in a way an LLM call isn't. Only ingredients the table doesn't recognize get sent to AI. AI's classification of a new ingredient then feeds back into the table, so the same ingredient never has to go back to AI again — the table grows and AI's share of the workload shrinks over time. **The Mashbuh Ingredient Reference Library (Track A.2) is the first brick of this** — it stops being just a display/reference feature and becomes the deterministic lookup table the whole classification flow will eventually run through. Open question worth settling before A.2 is built: does an AI-classified ingredient get auto-added to the table, or queued for scholar sign-off first? Auto-adding is faster but weakens the "religiously defensible" claim the rules-first table is supposed to provide.
- **Manufacturer email drafting already made this shift** (see Decisions above) — the template replacement is the first concrete instance of "stop asking AI to do something deterministic."
- **Target: AI as fallback-for-unknowns, not the frontline judge.** Full-zero-AI isn't realistic without capping which products the app can even handle (every catalog has genuinely novel ingredients) — the goal is shrinking AI's role over time, not eliminating it. Keep this framing in mind for Track A.2's design: it needs to be built as a growing table AI writes into, not a one-time curated list.

---

## Current State Snapshot (verified against code)

**Stack:** Java 17, Spring Boot 4.0.6, PostgreSQL (via Supabase), Spring Security + Nimbus JWT (JWKS-based), Resend (email, switched from SendGrid 2026-08-18), Bucket4j rate limiting. Single Maven module, no CI/CD (`.github` absent).

**What already works:**
- `GET /api/products/scan/{barcode}` — `ProductController.java:62`, backed by `ProductService.scanProduct` (`ProductService.java:38`): looks up locally, else fetches OpenFoodFacts, calls AI service `/analyze`, and — if the product comes back `DOUBTFUL` and already has a `manufacturerEmail` — fires a one-time templated outreach email (`EmailService.buildManufacturerEmail`, no AI call) via Resend. A `ManufacturerEmail` row is only recorded on a confirmed successful send now, not on every attempt — a failed send used to get recorded anyway, which permanently blocked retries via the "already contacted" guard.
- `GET /api/products/{id}`, `GET /api/products/search`, `GET /api/products/history` (auth'd), `PATCH .../manufacturer-email`, `POST .../send-manufacturer-email` — all in `ProductController.java`.
- Waitlist for DOUBTFUL products (`WaitlistController`/`WaitlistService`), verdict override with audit trail (`VerdictController`/`VerdictService` → `VerdictHistory` entity), Supabase JWT sync/auth (`AuthController`, `JwtFilter`, `JwtService`).
- Daily scheduler (`ProductScheduler.java`): resets expired products to `UNKNOWN` after 2 months, and a second job intended to alert admins about stuck DOUBTFUL products.
- Data model: `Product`, `AppUser`, `VerdictHistory`, `Waitlist`, `ScanHistory`, `ManufacturerEmail` (already has an unused `receivedAt` field — inbound email support was clearly planned but never finished), `EmailType`, `ProductStatus`, `UserRole`.

**What's missing relative to the scholar's MVP spec:**
- No Mashbuh ingredient reference library (curated doubtful-ingredient list) as its own data/API surface.
- Re-verification is wrong relative to the scholar's brief: the current scheduler **resets status to UNKNOWN** after 2 months (`ProductScheduler.java:24-33`), but the brief explicitly says *"the product is still Halal for the time being"* while re-verification is pending — status shouldn't be nuked, an outreach email should just go out at ~90 days.
- ~~No inbound email parsing~~ Webhook now exists (`EmailInboundController`/`InboundEmailService`, see Track C.3) and is tested locally — still can't receive real mail until the HalalSnap domain/MX record exists (see Blockers above).
- No Spring Boot side of the AI "reply reader" step, no scholar CC/review loop — the Python AI service already has a `/parse-reply` endpoint per Adham, this repo just has nothing calling it yet (see Track C.4).
- No no-signup "notify me when this product is added" capture for unknown products (current `Waitlist` requires a full `AppUser` and only covers DOUBTFUL products already in the DB).
- No boycott list feature at all.
- No push notifications (FCM/APNs).
- Meat/barcode-stamp traceability: unaddressed (deferred by decision above).

**Production-readiness gaps** (from full codebase audit, not scholar-driven but will cause real pain as 3 people commit):
- No global exception handler — every "not found" is a bare `RuntimeException` (`ProductController.java:58,122,131`, `VerdictService.java:30,33`, `WaitlistService.java:30,33`) surfacing as unstructured 500s.
- `JwtService.extractUsername` re-fetches the full Supabase JWKS over the network on **every authenticated request** — no caching (`JwtService.java:23`). This is a latency and cost problem the moment there's real traffic.
- `RateLimitFilter` is in-memory, per-instance, IP-only, and its bucket map is never evicted (`RateLimitFilter.java:22`) — fine for one dev instance, not for anything scaled.
- `ProductScheduler.alertAdminsForNoReply` (`ProductScheduler.java:35-54`) has buggy query logic (reuses the unrelated expiry-check query pattern) and no de-duplication — will spam admins daily for the same stuck product once triggered.
- Zero real test coverage — only an empty `contextLoads()` smoke test, despite test-scope dependencies already in `pom.xml`.
- Dead code: unused `AuthRequest`/`AuthResponse` DTOs, `EmailDraftRequest`/`EmailDraftResponse` DTOs (orphaned now that manufacturer email drafting was moved from AI to a Java template — `6cf7d63`), unused `jjwt-*` dependencies, vestigial `@Size(min=8)` password validation on `AppUser` that's always hardcoded to `"supabase-managed"` (`AuthService.java:25`).
- `System.out/err.println` used for logging throughout instead of SLF4J.
- No pagination on `search`/`history`, no OpenAPI/Swagger docs (README is manually maintained and will drift as 3 people add endpoints).

---

## Roadmap

### Track A — Close out Phase 1 (Foundation/MVP) — *do this first*

This is finishing what's already 80% built, not starting fresh.

1. ~~**Persist AI verdict reasoning on `Product`.**~~ **Done** (`a9eaec1`, Adham). `Product` gained `verdictReason` (`TEXT`) and `flaggedIngredients` (`@ElementCollection`, its own `product_flagged_ingredients` child table, eager-fetched — not a flat `TEXT` column as originally sketched here). `ProductService.fetchFromOpenFoodFacts` now sets both from `AiAnalysisResponse.reason`/`flaggedIngredients` right alongside `status`, so a repeat `GET /api/products/{id}` now shows the AI's reasoning, not just a bare status. `AiAnalysisResponse.flaggedIngredients` also picked up a `@JsonProperty("flagged_ingredients")` mapping in the same commit — the AI service returns that field snake_case, unlike `verdict`/`reason`, so it needed the same treatment `EmailDraftRequest`/`OpenFoodFactsResponse` already used elsewhere. As previously noted: the AI verdict sets `Product.status` directly at scan time (not purely advisory), but isn't final — scholars can still override it, and the manufacturer-reply loop (Track C.4) can resolve it further.
2. **Build the Mashbuh Ingredient Reference Library.** New entity `MashbuhIngredient` (name, aliases, category, explanation, commonSources, lastReviewedAt, reviewedBy), repository, and a `MashbuhController` with a public `GET /api/mashbuh-ingredients` (list/search, for an in-app reference screen) and an ADMIN/SCHOLAR-gated CRUD for curation. **This is now more than a reference screen** — per the Architecture Direction above, this table is meant to become the deterministic first stop in classification (checked before AI is ever called), with AI-classified ingredients feeding back into it over time. Design the entity/table with that growth path in mind from the start (e.g. a way to distinguish scholar-verified entries from AI-populated ones not yet reviewed) rather than bolting it on later. Decide with Adham whether the Java backend is the source of truth that feeds this list into the AI service's `/analyze` prompt context (recommended — keeps curation in one place under scholar control) versus the AI service keeping its own copy.
3. **Add a `dataSource` field to `Product`** (e.g. `OPEN_FOOD_FACTS`, later `MANUFACTURER_DIRECT`, etc.) so the OpenFoodFacts tech-debt is visible in the data model and swappable later without a schema rewrite.
4. **Tighten the scan response contract** so the frontend result screen has everything it needs in one call (status, reason, flagged ingredients, last-verified date) — no separate round trip needed.

### Track B — Hardening (runs in parallel with Track A, before more people commit heavily)

Cheap now, expensive once three people are all writing against this API.

1. **Bumped up — do this first.** Add a `@RestControllerAdvice` global exception handler with a small custom exception hierarchy (`ProductNotFoundException`, `UserNotFoundException`, etc.) replacing bare `RuntimeException` throughout `ProductController`, `VerdictService`, `WaitlistService`. This is actively costing Idris time right now — he's half-guessing at error codes on the mobile side because "not found" sometimes comes back as an unstructured 500 instead of a 404.
2. Cache the Supabase JWKS lookup in `JwtService` (Nimbus's `RemoteJWKSet` supports this natively) instead of fetching on every request.
3. Fix `ProductScheduler.alertAdminsForNoReply` — track "days since manufacturer email sent" off `ManufacturerEmail.sentAt` rather than reusing the expiry-check query, and add an `alreadyAlerted` guard so it doesn't re-notify daily forever.
4. Replace `System.out/err.println` with SLF4J logging.
5. Delete dead code: `AuthRequest`/`AuthResponse` DTOs, unused `jjwt-*` deps in `pom.xml`, the vestigial password validation on `AppUser`.
6. Add integration tests for the critical paths (scan → AI verdict → outreach; verdict override → waitlist notification) using the already-present-but-unused `spring-boot-starter-*-test` deps.
7. Add pagination to `search`/`history`, add springdoc-openapi for self-serve API docs (important now that Idris is joining backend — reduces README drift).
8. **Full end-to-end code cleanup pass.** Best done after B.1–B.7 land rather than before — cleaning up code that's about to get restructured by the exception handler/logging/test work is wasted effort twice over.

### Track C — Phase 2: Trust & Freshness (the scholar's core differentiator)

This is what makes the app more than "another inaccurate scanner." Sequence matters — do these in order since each depends on the last.

1. **Redesign re-verification.** Replace the "reset to UNKNOWN after 2 months" behavior with: a `lastVerifiedAt` timestamp on `Product`, a scheduled job (~90 days, matching the scholar's 3-month brief — reconcile with the 4-month ingredient-change cadence they mentioned, confirm exact interval with the team) that fires a templated "please confirm your current ingredients" email (same reasoning as the Architecture Direction above — this is another deterministic ask, no AI drafting needed) **without changing product status**. Status stays as last known, per the scholar's explicit instruction. **Coordinate with Idris before building this** — it directly affects how `UNKNOWN` is handled on the mobile side, and he's actively building scan-result screens right now.
2. **Product History Log.** Expose `VerdictHistory` (already exists) via a `GET /api/products/{id}/history` endpoint so the "verified since X" and change-over-time story is visible to users, not just stored. **This unblocks Idris** — he's flagged that he needs this to distinguish "just flagged" from "under investigation" in the UI, so treat this as higher priority within Track C than its position in the list suggests.
3. **Inbound email parsing.** *Webhook implemented, not yet merged/committed (2026-08-18, Huzayfah).* `POST /api/emails/inbound` (`EmailInboundController.java`) accepts Resend's Inbound webhook — a JSON, Svix-signed `email.received` event carrying metadata only (`from`/`to`/`subject`/`email_id`), not the body. `InboundEmailService.verifySignature` checks the `svix-id`/`svix-timestamp`/`svix-signature` headers by hand (HMAC-SHA256 over `id.timestamp.body`, no new dependency — deliberately not pulling in `resend-java` or `com.svix`, following the existing pattern of calling external APIs directly via `RestClient`). `InboundEmailService.processWebhook` then calls Resend's `GET /emails/receiving/{email_id}` to fetch the actual body/subject/to, and `recordReply` persists it as a `ManufacturerEmail` with `EmailType.INCOMING` and `receivedAt` set. Correlation problem (which `Product` does a reply belong to?) solved by tagging outgoing outreach with a per-product Reply-To address — `product-{id}@${INBOUND_EMAIL_DOMAIN}` (`EmailService.buildReplyToAddress`, wired into both `ProductService.fetchFromOpenFoodFacts` and `ProductController.sendManufacturerEmail`) — the webhook regexes the id back out of the fetched email's `to` field. Failure modes are distinguished: bad/missing signature → `401`, malformed payload or unknown product → `400`, Resend unreachable while fetching the body → `502` (so Resend's automatic webhook retry has a reason to try again), any other unexpected failure → `500` (never a stray `403` — see the B.1 bug this track deliberately avoids repeating). Verified locally end-to-end (see `TESTS.md` C.3) using a hand-computed signature and a local stub standing in for Resend's API. **Still blocked on buying the HalalSnap domain** for the real MX record / Resend receiving-domain config — the code path is done and testable, but nothing can round-trip a real email, and the fetch-the-body call can't be verified against the real Resend API, until that exists. `INBOUND_EMAIL_DOMAIN` env var defaults to `reply.localhost` for local dev; set it to the real subdomain once the domain is bought.
4. **AI reply reader.** The Python AI service already has a `/parse-reply` endpoint per Adham — this track is now just the Java side: call it from the C.3 webhook once a reply comes in, update `Product.status` + log a `VerdictHistory` entry attributed to a system/AI actor (not a real `AppUser` — may need `changedBy` to become nullable or gain an "AI_SYSTEM" sentinel). Confirm the exact `/parse-reply` request/response contract with Adham before wiring it up. Reading a freeform manufacturer reply is the one place AI stays frontline per the Architecture Direction above — it's genuinely hard to template.
5. **Scholar CC / review loop.** Per the Full Email Loop description, the AI update publishes automatically and scholars are notified *after* to review — not a hard gate. Send a review notification (email, or in-app if scholar accounts log in) whenever the AI reply-reader changes a product's status, so scholars can catch and correct AI mistakes using the existing verdict-override endpoint.
6. **Notify waitlisted + scan-history users** on status resolution (waitlist notification already exists in `VerdictService` — extend the same path to fire from the AI-driven update in step 4, not just manual override).

### Track D — Phase 3: User Experience

1. **No-signup unknown-product capture.** New lightweight entity (e.g. `ProductNotifyRequest`: barcode, email, createdAt) and endpoint `POST /api/products/{barcode}/notify-me` that takes just an email — distinct from `Waitlist`, which requires a real `AppUser` and only covers products already in the DB as DOUBTFUL. This directly answers the scholar's "don't force signup on an unknown-product dead end" note.
2. **Backend support for Idris's auth flow.** The flow itself (DataStore token/guest-mode state machine) is frontend-only and doesn't need backend changes — `/api/auth/sync` and `/api/auth/me` already cover it. Confirm this explicitly with Idris so no backend work gets scoped here by mistake.
3. **Push notifications.** FCM (Android)/APNs (iOS) device-token registration endpoint + a notification dispatch hook off the same events as Track C.5 (status resolved) and Track D.1 (product added).
4. Admin role-promotion endpoint (currently raw SQL per README) — small, but blocks scholars from being onboarded without a DB console.

### Track E — Boycott List

Explicitly *not* a halal/haram signal — scholar was clear this is a personal-conscience feature, not a religious verdict. New entity `BoycottedCompany` (name, reason, sourceLink, addedAt), admin-curated, matched against `Product.company`. Surface as a separate field on the product response (e.g. `boycottInfo: null | {...}`), never blended into `status`. Low complexity, can slot in whenever capacity allows — not dependent on Track C.

### Track F — Meat/Barcode-Stamp Traceability (deferred research spike)

No implementation yet. When picked up: research whether USDA establishment/plant numbers or halal-certifying-body plant lists exist as structured, queryable data at all before committing to a data model — this may end up being a manually curated internal table rather than any kind of live lookup, given the scholar's own description of stamps and barcodes not being reliably linked today.

### Track G — Security & Access Control

New track (added from Adham's audit) — letter assignment is just to avoid renumbering A–F, not a claim it's lower priority than they are. Some of this is arguably as urgent as Track B and worth pulling forward:

1. **Guest scan limit.** Cap unauthenticated scans per day, keyed by IP/device — unlimited once signed in. Prevents the public `scan` endpoint from being a free, unlimited OpenFoodFacts/AI-service proxy for anyone who finds it.
2. **Audit every mutating/personal endpoint for a JWT gap.** Confirm there's no route that should require auth but doesn't — go through `SecurityConfig.java`'s rule list against the full endpoint list in `README.md` line by line, don't just spot-check.
3. **Verify JWT issuer + audience, not just signature.** `JwtService.extractUsername` currently checks the signature and expiry (`isTokenValid`) but never checks `iss`/`aud` claims — meaning a validly-signed token from a *different* Supabase project (if one ever existed) or a token intended for a different audience would still pass. Worth confirming this is actually a gap and not implicitly handled somewhere before treating it as urgent.
4. **Enable Supabase Row Level Security on all tables.** Worth confirming first what DB role `SUPABASE_DB_URL`/`SUPABASE_DB_USER` actually connects as — RLS policies are enforced per Postgres role, and if this app's JDBC connection uses a role with `BYPASSRLS` (or superuser), enabling RLS policies would silently do nothing for traffic coming through this backend. RLS matters most here as defense-in-depth against anything that might query Postgres directly outside this API (e.g. Supabase's own dashboard/client SDKs, if those ever get used).
5. **Require verified email for account actions.** Confirm what "verified" means in Supabase's model and whether `AuthService.getOrCreateUser`/`/api/auth/sync` should reject or flag unverified accounts.
6. **(Later, only if abuse becomes real)** App Attest (iOS) / Play Integrity (Android) — explicitly deferred until there's evidence of actual abuse; don't build this preemptively.

### Track H — Personalized Verdicts

New track (added from Adham's audit). Builds directly on Track A.1 (persisted reasoning) and the ingredient-categorization work coming out of the Architecture Direction above — a personalized verdict needs per-ingredient classification data to compute against, which doesn't fully exist yet. Two independent axes, both set by the user, with the verdict computed against the combination:

1. **Strictness tier** — e.g. pork/alcohol-only → trusts front-of-pack labeling → cares about ingredient derivation → zabiha/certified-only. Product-led design decision, needs only light scholar validation since it's about how cautious a user wants to be, not a jurisprudential question.
2. **Madhhab/school rulings** — genuine jurisprudential differences between schools of thought (e.g. scope of what's considered seafood). Fully scholar-dependent, high accuracy bar — do not guess at these rulings in code without direct scholar sign-off per rule, unlike the strictness tier above.

Sequence this after Track A/C are stable — it's a multiplier on classification accuracy, not useful until the underlying classification itself is trustworthy.

---

## Other Work Streams (outside this backend roadmap, tracked here for coordination)

- **Kotlin mobile app (Idris)** — currently building scan-result screens. Two direct dependencies on this backend: the global exception handler (Track B.1, bumped up above) and the verdict history endpoint (Track C.2, also bumped up above).
- **Admin frontend (web)** — coming later. When it's deployed, remember to set `FRONTEND_URL` on Render so CORS actually allows it (`cors.allowed-origins` currently only covers the one configured origin — see `SecurityConfig.java`).

---

## Suggested Team Split

Track assignment is flexible — pick whatever interests you, including the Spring Boot side; nobody is locked to one language/service. Adham will likely stay closest to the Python AI service given he owns that architecture, but that's a leaning, not a boundary. For sequencing: Track A and B first (finishing Phase 1 + hardening) before Track C, since C builds on both. Revisit Tracks E/F once C and D are stable — they're additive and don't block the core loop.

**Process:** Adham is lead on backend — all backend PRs get reviewed by him before merging to `main` (branch protection enabled). When a track touches the Python AI service contract (Track A.2, C.4), agree on request/response JSON shapes with him before implementing either side, so Java and Python work can proceed in parallel without a mismatched contract surprise at integration time.

---

## Verification

- No automated tests exist yet, so verification is manual against the running app until Track B.6 lands: `./mvnw spring-boot:run`, then exercise the documented curl flows in `README.md` (scan → check DOUBTFUL → set manufacturer email → send outreach → override verdict → confirm waitlist email fires).
- For each Track A/C item, add the corresponding integration test alongside the feature rather than deferring all testing to Track B — don't let the test debt compound further.
- Confirm the AI service contract changes (Track A.2, Track C.4) against Adham's actual Python repo before merging the Java side — this plan only has visibility into the HTTP contract as currently consumed (`/analyze`, and per Adham, an already-built but not-yet-wired-up `/parse-reply`), not Adham's implementation.

---

## Concepts Implemented So Far (Study Reference)

A catalog of every technical concept actually implemented in the codebase — for interview prep and onboarding, not a design doc. Not "what did we build" in the abstract, but "what's it called, why did we use it, and where's the proof in the code." Update this section whenever a new concept lands (a new track above gets completed, a new library gets adopted). Each entry: what it is → why we used it → where it lives → what an interviewer might probe next.

### Architecture

**Layered architecture (Controller → Service → Repository).** Requests flow through a `@RestController` (HTTP concerns only) → a `@Service` (business logic) → a `@Repository` (data access via Spring Data JPA). Keeps HTTP-specific code (status codes, headers) out of business logic, and business logic out of SQL. Where: `controller/`, `service/`, `repository/` packages, e.g. `ProductController.java` → `ProductService.java` → `ProductRepository.java`. Interviewer angle: where does validation belong (mostly missing here — see the Problems log)? Why not put DB queries directly in the controller?

**Microservice split: Java backend + Python AI service.** The Spring Boot API and the AI/LLM logic are two separate deployable services communicating over plain HTTP/JSON, not a shared library or monolith. Where: `ProductService.java:28,67-93` calls out to `ai.service.url` (`/analyze` for ingredient classification) via Spring's `RestClient` — note this call surface is intentionally shrinking: manufacturer email drafting used to be a second AI call (`/draft-email`) but was replaced with a Java template (see Architecture Direction above), and the classification path itself is headed the same way once the rules-first Mashbuh table (Track A.2) exists. Why the split at all: different language strengths (Python's LLM/AI ecosystem vs. Java's web/enterprise strengths), independent deploy/scale, and it forces a clean HTTP contract between the two rather than tight coupling. Interviewer angle: how do you version a contract between two independently-deployed services? What happens if the AI service is down (currently: caught generically and swallowed, `ProductService.java:112-114` — a real resilience gap)?

**Delegated authentication (Auth-as-a-Service).** This backend never handles passwords or issues its own tokens. Supabase owns sign-up/sign-in entirely; the client gets a Supabase-issued JWT and this API only *verifies* it. Where: `AuthController.java`, `README.md:61-70`. The `/api/auth/sync` endpoint is the "create a local shadow record" pattern — verify the external token, then create/fetch a local `AppUser` row keyed by the verified email. Why: avoids owning credential storage/rotation/reset-flow security surface entirely; offloads it to a provider that specializes in it. Interviewer angle: what's the security tradeoff of trusting a third party's JWT? How would you handle Supabase being unreachable?

### Authentication & Security

**JWT verification via JWKS (asymmetric signature verification).** JSON Web Tokens signed by Supabase with an asymmetric key; this backend fetches Supabase's public key set (JWKS — JSON Web Key Set) and verifies the token's signature against it, rather than sharing a secret. Where: `JwtService.java`, `security/JwtFilter.java`, `application.properties` (`supabase.jwks.url`), using the Nimbus JOSE+JWT library (`pom.xml`). Why asymmetric over shared-secret: the backend never needs to hold a signing secret — it can only *verify*, not *issue* — which is the correct trust boundary when an external party (Supabase) is the actual issuer. Known issue (see the Problems log below): JWKS is currently re-fetched over the network on every single request instead of cached.

**Custom Spring Security filter chain.** A `SecurityFilterChain` bean (`SecurityConfig.java`) wires in two custom filters (`JwtFilter`, `RateLimitFilter`) ahead of Spring's built-in `UsernamePasswordAuthenticationFilter`, plus per-route authorization rules and stateless session policy. Interviewer angle: why `SessionCreationPolicy.STATELESS`? What does "stateless" buy you for a REST API served to a mobile client? Why order filters the way we did (rate limit before JWT verification — reject cheaply before doing crypto work)?

**Role-based access control (RBAC).** Three roles (`USER`, `ADMIN`, `SCHOLAR`) stored on `AppUser`, enforced per-route via `hasAnyRole(...)` in `SecurityConfig.java` (e.g. verdict overrides and manufacturer-outreach endpoints are ADMIN/SCHOLAR-only) — looked up fresh from the database on every request rather than trusted from the JWT's own claims, so a role change takes effect immediately without needing a new token. Interviewer angle: RBAC vs. more granular permission-based access control — what would you switch to if roles needed to be more fine-grained (e.g. per-product scholar assignment)?

**Rate limiting (token bucket algorithm).** Bucket4j-based rate limiting, applied per client before authentication runs. Where: `security/RateLimitFilter.java`, wired in `SecurityConfig.java`. Why token bucket: allows short bursts while still enforcing an average rate — contrast with fixed-window counters, which allow a burst of `2x limit` right at a window boundary. Known limitation: in-memory only (won't work correctly across multiple instances behind a load balancer) and IP-keyed with no eviction.

### Data & Persistence

**JPA/Hibernate ORM with entity relationships.** Java objects annotated with `@Entity`/`@Table`/`@Column` map directly to Postgres tables; Hibernate generates the SQL. Relationships modeled with `@ManyToOne`/`@JoinColumn` (e.g. `VerdictHistory.product`, `Waitlist.user`, `ScanHistory.product`). Interviewer angle: N+1 query problem — does lazy-loading a `@ManyToOne` from a list of `ScanHistory` risk this? Worth being able to explain how you'd detect/fix it with a join fetch.

**Derived query methods (Spring Data JPA).** Repository methods whose SQL is generated from the method name itself, no `@Query` needed — e.g. `findByNameContainingIgnoreCaseOrCompanyContainingIgnoreCaseOrBarcodeContaining` (`ProductRepository`) or `findByExpiresAtBeforeAndStatusNot` (`ProductScheduler.java`). Fast to write, but method names get unwieldy and it's easy to write a query that's subtly wrong since there's no separate place to review the actual SQL intent — see the `alertAdminsForNoReply` entry in the Problems log for a concrete example.

**Auto DDL / schema evolution (`ddl-auto=update`).** Hibernate automatically creates/alters tables to match the entity classes on every startup. Fast iteration speed while the schema is churning solo/small-team; but it can't express safe migrations (renames, data backfills, drops) and isn't repeatable/reviewable the way a migration tool is. We'd move to Flyway/Liquibase before this goes to a real production dataset with real users' data at stake.

**Unique constraints as data-integrity guarantees.** `ScanHistory` has a composite unique constraint on `(user_id, product_id)` so a user's scan history can't get duplicate rows for the same product — enforced at the DB level, not just application logic. Interviewer angle: why enforce this in the database instead of just checking `existsByUserAndProduct` in code first (which `ProductController.java` also does)? Race condition: two concurrent requests can both pass the check before either commits — the DB constraint is the actual guarantee.

**Audit trail / history pattern.** Rather than only storing current state, `VerdictHistory` stores every status transition (`previousStatus`, `newStatus`, `changedAt`, `changedBy`) as an immutable append-only log, separate from the mutable `Product.status` field. Current-state-only storage can't answer "when did this change and who changed it" — exactly what the scholar's "verification timestamp / product history" requirement needs (Track C.2).

**Enum-based state machines.** `ProductStatus` (`UNKNOWN`/`HALAL`/`HARAM`/`DOUBTFUL`), `UserRole`, `EmailType` (`OUTGOING`/`INCOMING`) modeled as Java enums, persisted via `@Enumerated(EnumType.STRING)` rather than ordinal ints. Ordinal storage breaks silently if enum values are ever reordered/inserted in the middle; string storage is self-describing in the DB and safe to reorder in code.

### Integration

**Third-party REST API consumption.** `ProductService.fetchFromOpenFoodFacts` calls the public OpenFoodFacts API via Spring's `RestClient` and deserializes into a typed DTO (`OpenFoodFactsResponse`). Interviewer angle: what happens if the third-party API changes its response shape, or is slow/down? Currently no timeout/circuit breaker configured.

**Transactional email integration.** Resend's REST API (called directly via `RestClient`, no SDK — consistent with how `ProductService` talks to OpenFoodFacts and the AI service) sends manufacturer-outreach and admin-alert emails, and is also used to fetch full inbound reply content. Where: `service/EmailService.java`, `service/InboundEmailService.java`.

**DTOs (Data Transfer Objects) separate from entities.** Request/response shapes like `AiAnalysisResponse`, `OpenFoodFactsResponse` (`dto/` package) are distinct classes from the JPA entities they're built from or map onto. Decouples the wire format (what the AI service or OpenFoodFacts sends/expects) from the persistence model (what we store) — they're allowed to evolve independently, and it avoids ever accidentally serializing internal-only entity fields (e.g. `AppUser.password`) straight into an HTTP response. Known gap: several controller endpoints currently return entities (`Product`) directly instead of a response DTO — fine for now, worth naming as an inconsistency. (`EmailDraftRequest`/`EmailDraftResponse` used to belong in this list too — now dead code since manufacturer email drafting moved to a Java template; see Track B.5.)

**Scheduled background jobs.** `@Scheduled(cron = "...")` methods run on a timer inside the same process — no separate job scheduler/queue. Where: `scheduler/ProductScheduler.java`. Interviewer angle: what happens to a `@Scheduled` job if you run multiple instances of this app? It'll fire once per instance — a real problem once this isn't a single-instance deployment; the fix is usually a distributed lock or moving to an external scheduler.

### Configuration & Deployment

**Environment-based configuration (12-factor style).** All environment-specific values (DB credentials, API keys, service URLs, allowed CORS origins) come from environment variables, not hardcoded or committed. Same build artifact runs in dev/staging/prod with different config injected at deploy time; secrets never live in source control.

**CORS configuration.** `SecurityConfig.java` builds an explicit `CorsConfigurationSource` allowing a configurable origin list, specific methods, all headers, and credentials. Interviewer angle: why is a wildcard origin (`*`) incompatible with `allowCredentials(true)`? Browsers reject that combination — a real CORS spec detail worth knowing cold.

**Containerization.** `Dockerfile` + `compose.yaml` + `.dockerignore` package the app for consistent deployment; `spring-boot-docker-compose` auto-manages local Compose services during `mvnw spring-boot:run` in dev. Where: repo root — `Dockerfile`, `compose.yaml`, `render.yaml` (Render.com platform deploy config).

**Lombok for boilerplate reduction.** `@Data`/`@NoArgsConstructor` annotations (used throughout `model/`) generate getters/setters/equals/hashCode/toString at compile time instead of hand-writing them. Interviewer angle: downsides of `@Data` on JPA entities specifically (mutable, and generated `equals`/`hashCode` on all fields can misbehave with lazy-loaded associations and Hibernate proxies) — a known, debatable pattern worth being able to discuss both sides of.

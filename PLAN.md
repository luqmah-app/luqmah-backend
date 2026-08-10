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

---

## Current State Snapshot (verified against code)

**Stack:** Java 17, Spring Boot 4.0.6, PostgreSQL (via Supabase), Spring Security + Nimbus JWT (JWKS-based), SendGrid, Bucket4j rate limiting. Single Maven module, no CI/CD (`.github` absent).

**What already works:**
- `GET /api/products/scan/{barcode}` — `ProductController.java:62`, backed by `ProductService.scanProduct` (`ProductService.java:38`): looks up locally, else fetches OpenFoodFacts, calls AI service `/analyze`, and — if the product comes back `DOUBTFUL` and already has a `manufacturerEmail` — fires a one-time AI-drafted outreach email via `/draft-email` + SendGrid.
- `GET /api/products/{id}`, `GET /api/products/search`, `GET /api/products/history` (auth'd), `PATCH .../manufacturer-email`, `POST .../send-manufacturer-email` — all in `ProductController.java`.
- Waitlist for DOUBTFUL products (`WaitlistController`/`WaitlistService`), verdict override with audit trail (`VerdictController`/`VerdictService` → `VerdictHistory` entity), Supabase JWT sync/auth (`AuthController`, `JwtFilter`, `JwtService`).
- Daily scheduler (`ProductScheduler.java`): resets expired products to `UNKNOWN` after 2 months, and a second job intended to alert admins about stuck DOUBTFUL products.
- Data model: `Product`, `AppUser`, `VerdictHistory`, `Waitlist`, `ScanHistory`, `ManufacturerEmail` (already has an unused `receivedAt` field — inbound email support was clearly planned but never finished), `EmailType`, `ProductStatus`, `UserRole`.

**What's missing relative to the scholar's MVP spec:**
- No Mashbuh ingredient reference library (curated doubtful-ingredient list) as its own data/API surface.
- No persisted AI reasoning/flagged-ingredients on `Product` — `AiAnalysisResponse.reason` (`dto/AiAnalysisResponse.java:9`) is read once at scan time and then discarded; a repeat `GET /api/products/{id}` can't show *why* a product is Mashbuh.
- Re-verification is wrong relative to the scholar's brief: the current scheduler **resets status to UNKNOWN** after 2 months (`ProductScheduler.java:24-33`), but the brief explicitly says *"the product is still Halal for the time being"* while re-verification is pending — status shouldn't be nuked, an outreach email should just go out at ~90 days.
- No inbound email parsing (SendGrid Inbound Parse / Postmark webhook) — the loop only sends, never receives. `ManufacturerEmail.receivedAt` (`ManufacturerEmail.java:32`) confirms this was the intent.
- No AI "reply reader" step, no scholar CC/review loop.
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
- Dead code: unused `AuthRequest`/`AuthResponse` DTOs, unused `jjwt-*` dependencies, vestigial `@Size(min=8)` password validation on `AppUser` that's always hardcoded to `"supabase-managed"` (`AuthService.java:25`).
- `System.out/err.println` used for logging throughout instead of SLF4J.
- No pagination on `search`/`history`, no OpenAPI/Swagger docs (README is manually maintained and will drift as 3 people add endpoints).

---

## Roadmap

### Track A — Close out Phase 1 (Foundation/MVP) — *do this first*

This is finishing what's already 80% built, not starting fresh.

1. **Persist AI verdict reasoning on `Product`.** Add `verdictReason` (TEXT) and `flaggedIngredients` (TEXT or a child table) columns; populate them in `ProductService.fetchFromOpenFoodFacts` from `AiAnalysisResponse.reason`/`flaggedIngredients` instead of discarding them. Note the AI verdict already sets `Product.status` directly at scan time — it's not purely advisory — but it's not final either: scholars can still override it, and the manufacturer-reply loop (Track C.4) can resolve it further. `flaggedIngredients` exist primarily to drive what we ask the manufacturer about, not just for display. Persisting both is still worth doing regardless, since today a repeat `GET /api/products/{id}` returns a status with zero reasoning attached — only the request that triggered the very first scan ever sees why something was flagged.
2. **Build the Mashbuh Ingredient Reference Library.** New entity `MashbuhIngredient` (name, aliases, category, explanation, commonSources, lastReviewedAt, reviewedBy), repository, and a `MashbuhController` with a public `GET /api/mashbuh-ingredients` (list/search, for an in-app reference screen) and an ADMIN/SCHOLAR-gated CRUD for curation. Decide with Adham whether the Java backend is the source of truth that feeds this list into the AI service's `/analyze` prompt context (recommended — keeps curation in one place under scholar control) versus the AI service keeping its own copy.
3. **Add a `dataSource` field to `Product`** (e.g. `OPEN_FOOD_FACTS`, later `MANUFACTURER_DIRECT`, etc.) so the OpenFoodFacts tech-debt is visible in the data model and swappable later without a schema rewrite.
4. **Tighten the scan response contract** so the frontend result screen has everything it needs in one call (status, reason, flagged ingredients, last-verified date) — no separate round trip needed.

### Track B — Hardening (runs in parallel with Track A, before more people commit heavily)

Cheap now, expensive once three people are all writing against this API.

1. Add a `@RestControllerAdvice` global exception handler with a small custom exception hierarchy (`ProductNotFoundException`, `UserNotFoundException`, etc.) replacing bare `RuntimeException` throughout `ProductController`, `VerdictService`, `WaitlistService`.
2. Cache the Supabase JWKS lookup in `JwtService` (Nimbus's `RemoteJWKSet` supports this natively) instead of fetching on every request.
3. Fix `ProductScheduler.alertAdminsForNoReply` — track "days since manufacturer email sent" off `ManufacturerEmail.sentAt` rather than reusing the expiry-check query, and add an `alreadyAlerted` guard so it doesn't re-notify daily forever.
4. Replace `System.out/err.println` with SLF4J logging.
5. Delete dead code: `AuthRequest`/`AuthResponse` DTOs, unused `jjwt-*` deps in `pom.xml`, the vestigial password validation on `AppUser`.
6. Add integration tests for the critical paths (scan → AI verdict → outreach; verdict override → waitlist notification) using the already-present-but-unused `spring-boot-starter-*-test` deps.
7. Add pagination to `search`/`history`, add springdoc-openapi for self-serve API docs (important now that Idris is joining backend — reduces README drift).

### Track C — Phase 2: Trust & Freshness (the scholar's core differentiator)

This is what makes the app more than "another inaccurate scanner." Sequence matters — do these in order since each depends on the last.

1. **Redesign re-verification.** Replace the "reset to UNKNOWN after 2 months" behavior with: a `lastVerifiedAt` timestamp on `Product`, a scheduled job (~90 days, matching the scholar's 3-month brief — reconcile with the 4-month ingredient-change cadence they mentioned, confirm exact interval with the team) that fires an AI-drafted "please confirm your current ingredients" email **without changing product status**. Status stays as last known, per the scholar's explicit instruction.
2. **Product History Log.** Expose `VerdictHistory` (already exists) via a `GET /api/products/{id}/history` endpoint so the "verified since X" and change-over-time story is visible to users, not just stored.
3. **Inbound email parsing.** Add a webhook endpoint (e.g. `POST /api/emails/inbound`) matching SendGrid Inbound Parse's POST format, storing the reply as a `ManufacturerEmail` with `EmailType.INCOMING` and `receivedAt` set (the field already exists, unused). Requires DNS/MX setup for a reply-to subdomain — coordinate with whoever owns domain/SendGrid config.
4. **AI reply reader.** New AI service endpoint (coordinate contract with Adham) that reads the parsed inbound email and extracts a structured verdict. Backend calls it, updates `Product.status` + logs a `VerdictHistory` entry attributed to a system/AI actor (not a real `AppUser` — may need `changedBy` to become nullable or gain an "AI_SYSTEM" sentinel).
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

---

## Suggested Team Split

Track assignment is flexible — pick whatever interests you, including the Spring Boot side; nobody is locked to one language/service. Adham will likely stay closest to the Python AI service given he owns that architecture, but that's a leaning, not a boundary. For sequencing: Track A and B first (finishing Phase 1 + hardening) before Track C, since C builds on both. Revisit Tracks E/F once C and D are stable — they're additive and don't block the core loop.

**Process:** all backend PRs get reviewed by Adham before merging to `main` (branch protection enabled) — he built the original architecture and has the most experience with this stack as we scale from 2 to 3 people on it. When a track touches the Python AI service contract (Track A.2, C.4), agree on request/response JSON shapes with Adham before implementing either side, so Java and Python work can proceed in parallel without a mismatched contract surprise at integration time.

---

## Verification

- No automated tests exist yet, so verification is manual against the running app until Track B.6 lands: `./mvnw spring-boot:run`, then exercise the documented curl flows in `README.md` (scan → check DOUBTFUL → set manufacturer email → send outreach → override verdict → confirm waitlist email fires).
- For each Track A/C item, add the corresponding integration test alongside the feature rather than deferring all testing to Track B — don't let the test debt compound further.
- Confirm the AI service contract changes (Track A.2, Track C.4) against Adham's actual Python repo before merging the Java side — this plan only has visibility into the HTTP contract as currently consumed (`/analyze`, `/draft-email`), not Adham's implementation.

---

## Concepts Implemented So Far (Study Reference)

A catalog of every technical concept actually implemented in the codebase — for interview prep and onboarding, not a design doc. Not "what did we build" in the abstract, but "what's it called, why did we use it, and where's the proof in the code." Update this section whenever a new concept lands (a new track above gets completed, a new library gets adopted). Each entry: what it is → why we used it → where it lives → what an interviewer might probe next.

### Architecture

**Layered architecture (Controller → Service → Repository).** Requests flow through a `@RestController` (HTTP concerns only) → a `@Service` (business logic) → a `@Repository` (data access via Spring Data JPA). Keeps HTTP-specific code (status codes, headers) out of business logic, and business logic out of SQL. Where: `controller/`, `service/`, `repository/` packages, e.g. `ProductController.java` → `ProductService.java` → `ProductRepository.java`. Interviewer angle: where does validation belong (mostly missing here — see the Problems log)? Why not put DB queries directly in the controller?

**Microservice split: Java backend + Python AI service.** The Spring Boot API and the AI/LLM logic are two separate deployable services communicating over plain HTTP/JSON, not a shared library or monolith. Where: `ProductService.java:28,67-93` calls out to `ai.service.url` (`/analyze`, `/draft-email`) via Spring's `RestClient`. Why: different language strengths (Python's LLM/AI ecosystem vs. Java's web/enterprise strengths), independent deploy/scale, and it forces a clean HTTP contract between the two rather than tight coupling. Interviewer angle: how do you version a contract between two independently-deployed services? What happens if the AI service is down (currently: caught generically and swallowed, `ProductService.java:112-114` — a real resilience gap)?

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

**Transactional email integration.** SendGrid's Java SDK sends manufacturer-outreach and admin-alert emails. Where: `service/EmailService.java`.

**DTOs (Data Transfer Objects) separate from entities.** Request/response shapes like `AiAnalysisResponse`, `EmailDraftRequest`/`EmailDraftResponse`, `OpenFoodFactsResponse` (`dto/` package) are distinct classes from the JPA entities they're built from or map onto. Decouples the wire format (what the AI service or OpenFoodFacts sends/expects) from the persistence model (what we store) — they're allowed to evolve independently, and it avoids ever accidentally serializing internal-only entity fields (e.g. `AppUser.password`) straight into an HTTP response. Known gap: several controller endpoints currently return entities (`Product`) directly instead of a response DTO — fine for now, worth naming as an inconsistency.

**Scheduled background jobs.** `@Scheduled(cron = "...")` methods run on a timer inside the same process — no separate job scheduler/queue. Where: `scheduler/ProductScheduler.java`. Interviewer angle: what happens to a `@Scheduled` job if you run multiple instances of this app? It'll fire once per instance — a real problem once this isn't a single-instance deployment; the fix is usually a distributed lock or moving to an external scheduler.

### Configuration & Deployment

**Environment-based configuration (12-factor style).** All environment-specific values (DB credentials, API keys, service URLs, allowed CORS origins) come from environment variables, not hardcoded or committed. Same build artifact runs in dev/staging/prod with different config injected at deploy time; secrets never live in source control.

**CORS configuration.** `SecurityConfig.java` builds an explicit `CorsConfigurationSource` allowing a configurable origin list, specific methods, all headers, and credentials. Interviewer angle: why is a wildcard origin (`*`) incompatible with `allowCredentials(true)`? Browsers reject that combination — a real CORS spec detail worth knowing cold.

**Containerization.** `Dockerfile` + `compose.yaml` + `.dockerignore` package the app for consistent deployment; `spring-boot-docker-compose` auto-manages local Compose services during `mvnw spring-boot:run` in dev. Where: repo root — `Dockerfile`, `compose.yaml`, `render.yaml` (Render.com platform deploy config).

**Lombok for boilerplate reduction.** `@Data`/`@NoArgsConstructor` annotations (used throughout `model/`) generate getters/setters/equals/hashCode/toString at compile time instead of hand-writing them. Interviewer angle: downsides of `@Data` on JPA entities specifically (mutable, and generated `equals`/`hashCode` on all fields can misbehave with lazy-loaded associations and Hibernate proxies) — a known, debatable pattern worth being able to discuss both sides of.

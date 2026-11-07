# PROBLEMS.md

> **What this file is for:** a running log of real problems we hit while building this and how we solved them — interviewers ask about this constantly ("tell me about a bug you fixed" / "a tricky tradeoff you made"), and it's easy to forget the details months later. Add an entry whenever you fix something non-trivial, hit a gotcha, or make a deliberate tradeoff you had to think hard about. Each entry: **Problem** → **Why it happened** → **Impact** → **Resolution** (or `OPEN` if not fixed yet, with your plan for it).
>
> Entries below marked `OPEN` were found during a codebase audit (2026-07) before being fixed — seeded here so we don't lose track of them, and so we can fill in the "Resolution" once each is actually addressed in code (all of them have since been resolved or consciously accepted; see each entry).

---

### JWKS fetched over the network on every authenticated request
**Problem:** `JwtService.extractUsername` fetches Supabase's full JWKS (public key set) fresh on every single API call instead of caching it.
**Why it happened:** simplest possible implementation to get JWT verification working at all — caching was deferred, then never circled back to.
**Impact:** every authenticated request pays an extra outbound HTTPS round-trip to Supabase before it can even check the token's signature — added latency on the hot path, and a dependency on Supabase's uptime for every request, not just login.
**Resolution:** Fixed. `JwtService` builds Nimbus's `RemoteJWKSet` once at startup; keys are cached and only re-fetched on a cache miss or unknown key ID. (Later also removed a second verification per request: `JwtFilter` now checks the token once.)

### Admin "no reply" alert scheduler job has buggy, non-deduplicated logic
**Problem:** `ProductScheduler.alertAdminsForNoReply` intends to find DOUBTFUL products that were emailed >7 days ago with no reply, but its query (`findByExpiresAtBeforeAndStatusNot(now.plusMonths(2).minusDays(7), HALAL)`) reuses the unrelated expiry-check query pattern instead of actually measuring "days since the outreach email was sent." It also has no flag to mark a product as already-alerted.
**Why it happened:** copy-pasted the query shape from the neighboring expiry-reset job without re-deriving the actual condition needed.
**Impact:** the job likely doesn't match the products it's supposed to, and for any product it does match, it will re-alert admins every single day indefinitely instead of once.
**Resolution:** Fixed. The job keys off `ManufacturerEmail.sentAt` (7+ days), dedupes with an `ADMIN_ALERT` record, and only counts a reply received *after* that email, so an older reply doesn't hide an ignored re-ask.

### Product re-verification resets status to UNKNOWN instead of preserving last-known status
**Problem:** `ProductScheduler.checkExpiredProducts` sets `Product.status` to `UNKNOWN` once `expiresAt` (2 months from creation) passes.
**Why it happened:** built before the full re-verification requirement (send a "please confirm" email while keeping the existing verdict) was nailed down with the scholar; "expire the verdict" was the naive first read of "verdicts go stale."
**Impact:** directly contradicts the product requirement — a product that was verified HALAL and just hasn't been re-checked yet should still *show* HALAL (with a "last verified" date), not flip to unknown and alarm/confuse users.
**Resolution:** Fixed, differently than planned: the nightly job re-checks expired products against the rules table and never resets to UNKNOWN. HALAL/HARAM refresh the verdict; DOUBTFUL keeps the last verdict and sets `reVerifying = true`. A scan 3+ months after the last email re-asks the manufacturer.

### AI-generated verdict reasoning is discarded after the first scan
**Problem:** `AiAnalysisResponse.reason` and `flaggedIngredients` are read once during `ProductService.fetchFromOpenFoodFacts` but never persisted onto `Product` — only `status` is saved.
**Why it happened:** the first version of the scan flow only needed to decide a verdict, not explain it; the "explain why" requirement came from the scholar's "basic result screen" spec after the initial implementation.
**Impact:** a repeat `GET /api/products/{id}` (i.e. anyone who didn't trigger the very first scan) gets a status with no explanation — can't show flagged ingredients or reasoning on the result screen for already-known products.
**Resolution:** Superseded. AI was removed from scans; verdicts come from the ingredient rules table, and `verdictReason` + `flaggedIngredients` are persisted on `Product`.

### Every "not found" surfaces as an unstructured 500 error
**Problem:** controllers/services throw bare `RuntimeException("Product not found")` etc. with no global handler, so Spring returns a generic 500 Internal Server Error instead of a proper 404 with a structured JSON body.
**Why it happened:** fastest way to fail loudly during early development; no `@RestControllerAdvice` was ever added.
**Impact:** frontend can't distinguish "this really broke" from "this just doesn't exist yet" by status code alone, and error responses leak Java exception messages instead of a stable API contract.
**Resolution:** Fixed. `ResourceNotFoundException` / `BadRequestException` plus `GlobalExceptionHandler` return `{"error": ...}` with 404/400/401, and a clean 500 fallback.

### Zero automated test coverage despite test dependencies already present
**Problem:** the only test in the repo is an empty `contextLoads()` smoke test, even though `spring-boot-starter-data-jpa-test`, `-security-test`, `-validation-test`, and `-webmvc-test` are already in `pom.xml`.
**Why it happened:** solo/small-team early development prioritized shipping features over test scaffolding; the test dependencies were added preemptively but never used.
**Impact:** no safety net for regressions as three people start committing to the same endpoints concurrently — every change is a manual re-test of the full curl flow in `README.md`.
**Resolution:** Fixed. Integration tests (H2, `test` profile) cover every endpoint, plus unit tests for scoring, outreach, and webhook verification.

### Rate limiter doesn't work correctly across multiple app instances
**Problem:** `RateLimitFilter`'s bucket map is an in-memory `Map` local to a single JVM instance, keyed by IP, and never evicted.
**Why it happened:** correct and sufficient for a single local/dev instance, which is all that's existed so far.
**Impact:** the moment this runs behind a load balancer with 2+ instances, each instance enforces its own independent limit, so the *effective* rate limit becomes `N × configured limit` — and the unbounded map means memory grows slowly forever under many distinct client IPs.
**Resolution:** `OPEN` by choice — fine for one Render instance. The memory growth is handled by clearing the buckets every midnight. Before running 2+ instances, move to a shared store (e.g. Redis-backed Bucket4j) or push rate limiting to an API gateway layer.

---

## Template for new entries

```
### <short title>
**Problem:** <what broke or what was hard>
**Why it happened:** <root cause, not just symptom>
**Impact:** <who/what was affected, how bad>
**Resolution:** <what we actually did to fix it — or `OPEN` with the plan>
```

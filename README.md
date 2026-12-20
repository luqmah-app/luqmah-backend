# 🌙 Luqmah Backend

Spring Boot REST API for **Luqmah** (لقمة) — a halal food ingredient scanner. Scan verdicts come from a scholar-curated ingredient rules table; AI is used only to *suggest* a verdict from manufacturer email replies, which a human then reviews.

![Scanning a barcode: the API checks the ingredients against the rules table and returns a Doubtful verdict](docs/demo/scan-demo.gif)

*Demo with sample data. The JSON fields match the real `GET /api/products/scan/{barcode}` response (trimmed).*

> **Naming note:** The app is branded **Luqmah**. Technical identifiers (the Java package `com.halalsnap.*` and some local folder names) still use the original `halalsnap` name — renaming those is a separate migration and isn't required for anything to work. Where you see `halalsnap` in code or paths, that's expected.

**Production base URL:** `https://api.luqmah.app`

Hosted on an OVH VPS with Docker Compose and Caddy, next to the AI service and the website. Every push to `main` runs the tests and redeploys. Server setup: [`deploy/README.md`](deploy/README.md).

Why things are the way they are: [`docs/decisions.md`](docs/decisions.md). Current work and who it's blocked on: [`docs/todo.md`](docs/todo.md).

---

## 🧠 How verdicts work (important)

Product verdicts are decided by a **scholar-curated ingredient rules table** (`ingredient_rules`), **not** by AI.

- The table holds **haram** and **doubtful** ingredients, plus some **cleared (HALAL)** entries (with aliases, categories, reasons, and optional disclaimers). It is seeded on first startup from `src/main/resources/mashbuh_seed.json`.
- On scan, the product's ingredient text is matched against the table. **Anything not matched is treated as halal** — a deliberate scholarly ruling (default permissibility). Unknown ingredients are *not* sent to AI.
- Verdict combination is strictest-wins: any HARAM ingredient → product HARAM; else any DOUBTFUL → product DOUBTFUL; else HALAL.
- **Cleared (HALAL) rules** never flag anything, but they stop broad rules from firing on the same label item. Example: `soy lecithin (emulsifier)` is HALAL because the cleared Lecithin rule hides the broad Emulsifiers rule.
- **Disclaimers:** any rule can carry a note (e.g. the Hanafi note on shellfish, the trace-alcohol note on vanilla extract). Matched notes are returned on the product as `disclaimers`.
- Matching is done in-memory (loaded once at startup) and is layered for correctness: exact match, then whole-word match, then guarded prefix match (catches plurals/variants like "lécithines" → Lecithin), with accent-stripping and a small exceptions list to avoid false positives (e.g. "maltodextrin" is not flagged as "malt").
- Rule changes need SQL on the live DB **and** the same change in `mashbuh_seed.json` (the seeder only runs on an empty table), then a restart so the rules reload.

AI (the separate `luqmah-ai` service) is used for **one thing only**: reading manufacturer email replies (`/parse-reply`). Its verdict is only a suggestion; an ADMIN or SCHOLAR approves it. It is **not** called during scans.

---

## 🛠️ Tech Stack

- Java 17
- Spring Boot 4.x
- PostgreSQL (Supabase-hosted)
- Spring Security + Supabase JWT verification (cached JWKS, issuer + audience checks)
- Bucket4j rate limiting (general brake + guest scan cap)
- Resend (email — outbound sending **and** inbound receiving)
- Hunter (manufacturer email lookup)
- Firebase Admin SDK (push notifications; off until configured)
- Deployed on an OVH VPS (Docker Compose + Caddy)

---

## ✅ Prerequisites

- Java 17+
- Maven (or the included `./mvnw`)
- A reachable PostgreSQL instance (a Supabase project's Postgres, or your own — any Postgres works, since JWT verification only needs the Supabase project's public JWKS endpoint, not its database)
- A Resend account with a full-access API key
- A verified Resend sending domain (and, for the manufacturer reply loop, a Resend **receiving** domain with MX records)

---

## 🚀 Setup

### 1. Clone the repo

```bash
git clone git@github.com:luqmah-app/luqmah-backend.git
cd luqmah-backend
```

### 2. Set environment variables

| Variable | Description |
|---|---|
| `SUPABASE_DB_URL` | JDBC URL for your Postgres instance, e.g. `jdbc:postgresql://localhost:5432/halalsnap` |
| `SUPABASE_DB_USER` | Database user |
| `SUPABASE_DB_PASSWORD` | Database password |
| `RESEND_API_KEY` | Your Resend API key. **Must be a full-access key**, not sending-only — the inbound reply loop fetches received email content via the Resend API. |
| `RESEND_FROM_EMAIL` | Verified Resend sender address, e.g. `noreply@reply.luqmah.app` |
| `RESEND_WEBHOOK_SECRET` | Signing secret (`whsec_...`) for Resend's inbound webhook — verifies `POST /api/emails/inbound` really came from Resend |
| `INBOUND_EMAIL_DOMAIN` | Domain manufacturer replies route through, e.g. `reply.luqmah.app`. Defaults to `reply.localhost`. |
| `AI_SERVICE_URL` | Base URL of the AI service. Defaults to `http://localhost:8000`. In production: `http://ai:8000` (set in `deploy/docker-compose.yml`). Only used for manufacturer replies. |
| `AI_SERVICE_KEY` | Shared secret sent to the AI service as `X-Service-Key`. Must match the AI service's `AI_SERVICE_KEY`, or replies get no AI suggestion. |
| `HUNTER_API_KEY` | Hunter API key for manufacturer email lookup. Unset = no lookups. |
| `OUTREACH_MIN_SCORE` | Minimum score for a Hunter email to be saved. Defaults to `50`. |
| `OUTREACH_AUTO_SEND` | Kill switch for automatic outreach (first sends to manual contacts, and 3-month re-asks). Defaults to `false`. |
| `ADMIN_ALERT_EMAIL` | Where "no manufacturer reply after 7 days" alerts go. Defaults to `admin@luqmah.app`. |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Full Firebase service account JSON, in one variable. Unset = push notifications off. |
| `SUPABASE_SERVICE_ROLE_KEY` | Supabase secret (service_role) key, used only to delete Supabase logins when an account is deleted. Server only, never in the app or website. Unset = account deletion returns `503`. |
| `FRONTEND_URL` | Allowed CORS origin. Defaults to `http://localhost:3000`. Only relevant for browser clients. |
| `API_DOCS_ENABLED` | `true` turns on Swagger UI (`/swagger-ui.html`) and `/v3/api-docs`. Off by default; keep it off in production. |
| `RESEND_API_URL` | Base URL for the Resend API. Defaults to `https://api.resend.com` — only override for local testing against a stub. |

These are set in `application.properties` (not env vars), tied to the Supabase project:

- `supabase.jwks.url` — the project's public JWKS endpoint (keys cached in memory)
- `supabase.jwt.issuer` — the expected token issuer, e.g. `https://<project-ref>.supabase.co/auth/v1`
- `supabase.jwt.audience` — the expected audience, normally `authenticated`

**Database connection pool:** capped at `spring.datasource.hikari.maximum-pool-size=5`. Supabase's free tier allows 15 total connections, and during a deploy the old and new instances run at the same time — without this cap the new deploy can crash on boot with `EMAXCONNSESSION`.

### 3. Run the app

```bash
./mvnw spring-boot:run
```

The app starts on **port 8080** (or `$PORT` if set). Tables are created/updated automatically on startup (`spring.jpa.hibernate.ddl-auto=update`). `ddl-auto` will **not** add a NOT NULL column to a table with rows, change enum CHECK constraints, or reliably add a unique constraint to an existing table — write that SQL by hand in Supabase. Every new table needs RLS enabled in Supabase.

### 4. Run the tests

```bash
./mvnw test
```

Tests use H2 with the `test` profile; no real database or external service is needed.

---

## ❤️ Health Check

#### `GET /api/health`
Returns `{"status": "ok"}`. Runs `SELECT 1` against the database on each call, so it doubles as a keep-alive for the Supabase project.

**🔓 Auth:** Not required

---

## 🔐 Authentication

Auth is handled by Supabase, not this API — there's no register/login endpoint here.

1. The client signs up/logs in directly against Supabase, getting a Supabase-issued JWT
2. The client `POST`s that token to `/api/auth/sync`, which verifies it and creates (or fetches) a matching `AppUser` row — new users default to the `USER` role
3. The client sends that same token as `Authorization: Bearer <token>` on every authenticated request; `JwtFilter` verifies it and loads the caller's role from the `AppUser` table

**Token verification** checks signature (against Supabase's cached JWKS), issuer, audience, and expiry, once per request.

**Roles:** the first ADMIN is set directly in the database (`UPDATE app_users SET role = 'ADMIN' WHERE email = '...'`); after that, use `PATCH /api/admin/users/{email}/role`. Role changes take effect on the next request, since the role is read from the database each time.

---

## 🚦 Rate Limiting

Two limits are applied by `RateLimitFilter` (in-memory Bucket4j buckets):

1. **General brake** — 30 requests/minute per client IP, across all endpoints. Returns `429 "Too many requests - please slow down"`.
2. **Guest scan cap** — 10 scans/day on `/api/products/scan/**` for requests **without a valid login token**. A made-up `Authorization` header still counts as a guest. Guests must send an `X-Device-Id` header (`400 "X-Device-Id header required"` otherwise); the cap is per device id. Returns `429 "Daily scan limit reached. Sign in for unlimited scans."`.

The client IP comes from the first entry in `X-Forwarded-For` (set by Caddy on the server), falling back to the connection address.

> Buckets are in-memory and cleared every midnight (server time), so the guest cap is "10 per calendar day" and counts reset on restart. Fine for a single instance; move to a shared store at scale.

---

## ⚠️ Error Responses

A global exception handler returns clean JSON instead of stack traces:

- Not found → `404` with `{"error": "..."}` (a missing product/user, or an unknown path)
- Bad request / invalid state → `400` with `{"error": "..."}`
- Missing `Authorization` header on an endpoint that reads it → `401 {"error": "Authentication required"}`
- Invalid or expired token on `/api/auth/sync` → `401 {"error": "Invalid or expired token"}`
- Protected endpoint called without a valid token → `403` (from Spring Security)
- Anything unexpected → `500` with `{"error": "An unexpected error occurred"}` (the real cause is logged, not exposed)

The inbound email webhook handles its own error responses (`401`/`400`/`502`).

---

## 📡 API Endpoints

### 👤 Auth

#### `POST /api/auth/sync`
Verifies the Supabase-issued token and creates the caller's `AppUser` row if one doesn't exist yet. Call this once right after a client-side sign up/sign in.

**🔒 Auth:** a valid Supabase JWT (the route itself is public so it works before the user row exists). Bad or expired token → `401`.

**Response:**
```json
{ "email": "user@example.com", "role": "USER" }
```

#### `GET /api/auth/me`
The current user's email and role, from the `AppUser` table.

**🔒 Auth:** Required

Possible roles: `USER`, `ADMIN`, `SCHOLAR`

#### `DELETE /api/auth/account`
Deletes the caller's account (Apple requires in-app account deletion). Removes their Supabase login first, then their scan history, waitlist entries, device FIDs and user row. Products stay. Returns `{"status": "deleted"}`; the app should then sign out locally.

Shoppers only: an `ADMIN` or `SCHOLAR` gets `400` (an admin removes those accounts instead). `502` if Supabase couldn't delete the login (nothing is deleted, try again); `503` if `SUPABASE_SERVICE_ROLE_KEY` isn't set.

**🔒 Auth:** Required

---

### 🥫 Products

#### `GET /api/products/scan/{barcode}`
Scan a product by barcode. If it isn't in the database, it's fetched from Open Food Facts, evaluated against the **ingredient rules table** (no AI), and saved. If it's DOUBTFUL, the backend looks up a manufacturer contact (manual contacts first, then Hunter). Records scan history when a valid token is sent.

If an existing product is scanned 3+ months after the last email to its manufacturer and its ingredients still match a DOUBTFUL rule, the manufacturer is asked again (only when `OUTREACH_AUTO_SEND=true`).

**🔓 Auth:** Optional. Guests need `X-Device-Id` and are capped at 10 scans/day; signed-in users are unlimited.

**Example:** `GET /api/products/scan/3017624010701`

**Response:**
```json
{
  "id": 36,
  "barcode": "3017624010701",
  "name": "Nutella",
  "company": "Ferrero",
  "ingredients": "Sugar, palm oil, hazelnuts...",
  "status": "DOUBTFUL",
  "verdictReason": "Artificial Flavors: Synthetic flavoring; carrier or solvent not stated",
  "flaggedIngredients": ["Artificial Flavors"],
  "disclaimers": [],
  "reVerifying": false,
  "dataSource": "OPEN_FOOD_FACTS",
  "manufacturerEmail": null,
  "createdAt": "2026-06-16T00:00:00",
  "expiresAt": "2026-08-16T00:00:00"
}
```

- `status`: `UNKNOWN` ⏳ · `HALAL` ✅ · `HARAM` ❌ · `DOUBTFUL` ❓ (`UNKNOWN` only appears briefly before evaluation)
- `disclaimers`: notes to show under the verdict (may be empty, or null on old products)
- `reVerifying`: `true` while a re-check is pending — show a "re-checking" label

#### `GET /api/products/{id}`
A product by its database ID (numeric only). `404 {"error": "Product not found"}` if it doesn't exist.

**🔓 Auth:** Not required

#### `GET /api/products/search?query={query}&page=0&size=20`
Search products by name, company, or barcode (case-insensitive).

**🔓 Auth:** Not required

**Response:** a paginated object (`content`, `totalElements`, ...), not a bare array.

#### `GET /api/products/history?page=0&size=20`
The current user's scan history, most recent first.

**🔒 Auth:** Required

**Response:** a paginated object (`content`, `totalElements`, ...).

#### `PATCH /api/products/{productId}/manufacturer-email?email={email}&saveForCompany={company}`
Set a product's manufacturer email. Pass `saveForCompany` (e.g. `Ferrero`) to also save it as that company's checked contact, so future products from that company use it.

**🔒 Auth:** Required (ADMIN or SCHOLAR)

#### `POST /api/products/{productId}/send-manufacturer-email?resend=false`
Sends the templated outreach email (plain text plus the same text in the Luqmah HTML layout). Each flagged ingredient gets the exact question the scholar ruling needs (e.g. gelatin source and halal certification). `Reply-To` is `product-{id}@{INBOUND_EMAIL_DOMAIN}`, so replies come back through the inbound webhook.

Only works if the product is DOUBTFUL and has a manufacturer email. If it was already contacted, pass `resend=true` (e.g. after fixing a bad address); that restarts the 7-day no-reply clock. A resend is only allowed 7 days after the last email (`400` with the date it opens up). If the send fails, nothing is recorded and it returns `502`.

**🔒 Auth:** Required (ADMIN or SCHOLAR)

---

### 📨 Inbound Email (Manufacturer Reply Loop)

#### `POST /api/emails/inbound`
Webhook called by **Resend** when an email arrives at `INBOUND_EMAIL_DOMAIN`. Not called by clients.

1. A manufacturer replies to `product-{id}@reply.luqmah.app`
2. Resend `POST`s an `email.received` event here
3. The Svix signature (`svix-id`, `svix-timestamp`, `svix-signature`) is checked against `RESEND_WEBHOOK_SECRET`; requests older than 5 minutes are rejected
4. A reply already saved from the same Resend `email_id` is skipped, so retries don't create duplicates
5. The full email is fetched from the Resend API, and the reply is stored as an `INCOMING` `ManufacturerEmail` with review status `PENDING`
6. The reply goes to the AI service's `/parse-reply`, which returns a **suggested** verdict and reason, stored on the reply
7. **The product does not change.** An ADMIN or SCHOLAR approves, overrides, or rejects it in the review queue (see **Admin & Scholar**)

**🔓 Auth:** Not required (authenticity is the Svix signature)

**Response:** `"Reply recorded"`, or `"Event ignored (not email.received)"` for other events. `401` on a bad or old signature, `400` on a malformed payload, `502` if the Resend fetch fails. An AI failure doesn't fail the webhook; the reply is still saved for review.

---

### 🛡️ Admin & Scholar

All under `/api/admin`. **ADMIN only**, except where marked **ADMIN or SCHOLAR**.

| Endpoint | Who | What it does |
|---|---|---|
| `GET /outreach/pending` | ADMIN or SCHOLAR | DOUBTFUL products with a manufacturer email but no outreach sent yet |
| `GET /outreach/missing-contact` | ADMIN or SCHOLAR | DOUBTFUL products with no manufacturer email, grouped by company (most products first) |
| `GET /outreach/no-reply` | ADMIN | Products emailed with no reply since that email, oldest first |
| `GET /replies/pending` | ADMIN or SCHOLAR | Manufacturer replies waiting for review, with the AI's suggestion |
| `POST /replies/{replyId}/approve?status=&reason=` | ADMIN or SCHOLAR | Applies the reply. No `status` = take the AI suggestion; pass one to set a different verdict. Clears `reVerifying`; notifies the waitlist only if the verdict changed. |
| `POST /replies/{replyId}/reject` | ADMIN or SCHOLAR | Dismisses the reply; the product keeps its verdict. Approve and reject only succeed while the reply is still pending: a second decision (another reviewer or a double click) gets `400` "Reply has already been reviewed". |
| `GET /company-contacts` | ADMIN | All saved manufacturer contacts (manual and Hunter) |
| `PUT /company-contacts` | ADMIN | Body `{"companyName": "...", "email": "..."}`. Saves a checked (manual) contact that beats Hunter. |
| `PATCH /users/{email}/role?role=` | ADMIN | Sets a user's role (`USER`, `ADMIN`, `SCHOLAR`) |
| `DELETE /users/{email}` | ADMIN | Deletes a scholar's or shopper's account, same as `DELETE /api/auth/account`. Verdict history they made stays but no longer points to them. Can't delete an admin or yourself (`400`). `400` if the user hasn't signed in since this was added (no stored Supabase id yet). |

---

### 🔔 Waitlist

#### `POST /api/waitlist/join/{productId}`
Join the waitlist for a DOUBTFUL product. The user gets an email (and a push, once push is on) when the verdict changes: from an override, an approved manufacturer reply, or the nightly re-check.

**🔒 Auth:** Required, **and the user's email must be verified** (`email_verified` in the token, top-level or in `user_metadata`).

**Errors:** `404` product or user not found · `400` product not doubtful · `400` already on the waitlist · `400` email not verified

---

### 📲 Push Notifications

#### `POST /api/notifications/register`
Body `{"fid": "<Firebase Installation ID>"}`. FCM registration tokens are deprecated, so the app registers its FID (Android: `FirebaseMessaging.register()` / `onRegistered`). Call after login and whenever the FID changes. If the same device logs into another account, the FID moves to that account.

#### `POST /api/notifications/unregister`
Same body. Call on logout. Only removes the caller's own FID; always returns `200`.

**🔒 Auth:** Required for both. Push data includes `productId`, so a tap can open the product.

---

### ⚖️ Verdict

#### `POST /api/verdict/override/{productId}?newStatus={status}&reason={reason}`
Manually set a product's verdict. `reason` is optional; when given, it replaces `verdictReason` so the shown reason matches the new verdict. Clears `reVerifying`. If the verdict actually changed, writes `VerdictHistory` (with the acting user as `changedBy`) and notifies the waitlist; setting the same verdict changes nothing else.

**🔒 Auth:** Required (ADMIN or SCHOLAR)

Possible values for `newStatus`: `HALAL`, `HARAM`, `DOUBTFUL`, `UNKNOWN`

#### `GET /api/verdict/history/{productId}`
The verdict change history for a product, most recent first. Who made each change is stored but never returned, so reviewer emails stay private.

**🔓 Auth:** Not required

---

## ⏰ Background Jobs (`ProductScheduler`)

- **Nightly re-check (00:00 server time):** expired products are re-checked against the current rules. HALAL/HARAM results update the verdict; DOUBTFUL keeps the last verdict, marks `reVerifying`, and refreshes the flagged list if it was already DOUBTFUL. A changed verdict writes history and notifies the waitlist. Products are re-checked every 2 months.
- **No-reply alerts (09:00 server time):** emails `ADMIN_ALERT_EMAIL` about products emailed 7+ days ago with no reply since that email.

---

## 🗄️ Data Models

### Product
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `barcode` | String | Product barcode (unique) |
| `name` | String | Product name |
| `company` | String | Brand/company names from Open Food Facts |
| `ingredients` | String | Full ingredients list |
| `status` | Enum | `UNKNOWN`, `HALAL`, `HARAM`, `DOUBTFUL` |
| `verdictReason` | String | Why: from the matched rules, an approved reply, or an override |
| `flaggedIngredients` | List&lt;String&gt; | The HARAM/DOUBTFUL ingredients driving the verdict |
| `disclaimers` | List&lt;String&gt; | Notes to show under the verdict |
| `reVerifying` | boolean | A re-check is pending; the last verdict is still shown |
| `dataSource` | Enum | `OPEN_FOOD_FACTS`, `MANUAL`, or `MANUFACTURER` (may be null on old products) |
| `manufacturerEmail` | String | Contact used for outreach |
| `createdAt` | DateTime | When first scanned |
| `expiresAt` | DateTime | When the verdict is next re-checked |

### IngredientRule
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `ingredient` | String | Canonical ingredient name (unique) |
| `status` | Enum | `HARAM`, `DOUBTFUL`, or `HALAL` (cleared) |
| `category` | String | e.g. pork-derived, alcohol, seafood |
| `condition` | String | For source-dependent ingredients, the condition |
| `reason` | String | Short explanation shown to users |
| `disclaimer` | String | Optional note shown when this ingredient is present |
| `aliases` | List&lt;String&gt; | Alternate spellings, translations, and E-numbers |

### ManufacturerEmail
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `product` | Product | The product this email relates to |
| `emailType` | Enum | `OUTGOING`, `INCOMING`, or `ADMIN_ALERT` |
| `subject` / `body` | String | Email content |
| `sentAt` / `receivedAt` | DateTime | When sent (outgoing) or received (incoming) |
| `resendEmailId` | String | Resend's id for an incoming reply (unique; blocks duplicates) |
| `suggestedStatus` / `suggestedReason` | | The AI's suggestion (incoming only) |
| `reviewStatus` | Enum | `PENDING`, `APPROVED`, `REJECTED` (incoming only) |
| `reviewedBy` / `reviewedAt` | | Who reviewed it and when |

### AppUser
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `email` | String | Unique email address |
| `password` | String | Unused placeholder (`"supabase-managed"`) |
| `role` | Enum | `USER`, `ADMIN`, `SCHOLAR` |

### VerdictHistory
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `product` | Product | The product whose verdict changed |
| `previousStatus` / `newStatus` | Enum | Status before and after |
| `changedBy` | AppUser | The user, or `null` for the nightly re-check. Not included in API responses. |
| `changedAt` | DateTime | When the change happened |

Deleting a product: delete child rows first (`product_flagged_ingredients`, `product_disclaimers`, `scan_history`, `waitlist`, `verdict_history`, `manufacturer_emails`).

---

## 📱 Notes for Client Developers (Mobile / Web)

- **Base URL:** `https://api.luqmah.app` (production) or `http://localhost:8080` (local)
- **Auth:** sign in through Supabase directly, call `POST /api/auth/sync`, then send the Supabase JWT as `Authorization: Bearer <token>`. A `401` from sync means log in again.
- **Guests:** send a stable per-install UUID as `X-Device-Id` on every request. Guests get 10 scans/day; signed-in users are unlimited.
- **Verdict screen:** show `status`, `verdictReason`, `flaggedIngredients`, every entry in `disclaimers`, and a "re-checking" label when `reVerifying` is true.
- **Push:** register the FCM token after login and on refresh; unregister on logout.
- **Lists:** `search` and `history` are paginated (`content`, `totalElements`, ...).
- **Errors:** non-2xx responses return `{"error": "message"}`.
- **CORS:** only affects browser clients; native apps can ignore it.

# 🌙 Luqmah Backend

Spring Boot REST API for **Luqmah** (لقمة) — a halal food ingredient scanner. Scan verdicts come from a scholar-curated ingredient rules table; AI is used only for reading manufacturer email replies.

> **Naming note:** The app is branded **Luqmah**. Technical identifiers (the GitHub repo `HalalSnap-Backend`, the Java package `com.halalsnap.*`, and the service/URL names) still use the original `halalsnap` name — renaming those is a separate migration and isn't required for anything to work. Where you see `halalsnap` in code, paths, or repo names, that's expected.

**Production base URL:** `https://luqmah-backend.onrender.com`

> ⚠️ Hosted on Render's free tier — the service spins down after inactivity, so the first request after an idle period can take 30–50 seconds to respond (a "cold start"). An UptimeRobot monitor pings `/api/health` every 5 minutes to keep it warm, but expect the occasional slow first call.

---

## 🧠 How verdicts work (important)

Product verdicts are decided by a **scholar-curated ingredient rules table** (`ingredient_rules`), **not** by AI.

- The table holds only **haram** and **doubtful** ingredients (with aliases, categories, and reasons). It is seeded on first startup from `src/main/resources/mashbuh_seed.json`.
- On scan, the product's ingredient text is matched against the table. **Anything not matched is treated as halal** — this is a deliberate scholarly ruling (default permissibility). Unknown ingredients are *not* sent to AI.
- Verdict combination is strictest-wins: any HARAM ingredient → product HARAM; else any DOUBTFUL → product DOUBTFUL; else HALAL.
- Matching is done in-memory (loaded once at startup) and is layered for correctness: exact match, then whole-word match, then guarded prefix match (catches plurals/variants like "lécithines" → Lecithin), with accent-stripping and a small exceptions list to avoid false positives (e.g. "maltodextrin" is not flagged as "malt").

AI (the separate `luqmah-ai` service) is now used for **one thing only**: parsing manufacturer email replies (`/parse-reply`). It is **not** called during scans.

---

## 🛠️ Tech Stack

- Java 17
- Spring Boot 4.x
- PostgreSQL (Supabase-hosted)
- Spring Security + Supabase JWT verification (JWKS)
- Bucket4j rate limiting
- Resend (email — outbound sending **and** inbound receiving)
- Deployed on Render (Docker)

---

## ✅ Prerequisites

- Java 17+
- Maven
- A reachable PostgreSQL instance (a Supabase project's Postgres, or your own — any Postgres works, since JWT verification only needs the Supabase project's public JWKS endpoint, not its database)
- A Resend account with an API key
- A verified Resend sending domain (and, for the manufacturer reply loop, a Resend **receiving** domain with MX records)

For local development against an isolated database instead of a shared one, run Postgres yourself (`docker run` or `podman run` with the `postgres` image) and point `SUPABASE_DB_URL` at it — the app doesn't need the database to actually be Supabase-hosted, only the JWKS URL needs to point at your real Supabase project so real frontend-issued tokens verify correctly.

---

## 🚀 Setup

### 1. Clone the repo

```bash
git clone git@github.com:Muslims-Who-Code/HalalSnap-Backend.git
cd HalalSnap-Backend
```

### 2. Set environment variables

| Variable | Description |
|---|---|
| `SUPABASE_DB_URL` | JDBC URL for your Postgres instance, e.g. `jdbc:postgresql://localhost:5432/halalsnap` |
| `SUPABASE_DB_USER` | Database user |
| `SUPABASE_DB_PASSWORD` | Database password |
| `SUPABASE_JWT_SECRET` | Currently unused by the app (JWT verification uses the JWKS URL instead) — set to any value |
| `RESEND_API_KEY` | Your Resend API key. **Must be a full-access key**, not sending-only — the inbound reply loop fetches received email content via the Resend API, which a sending-only key cannot do. |
| `RESEND_FROM_EMAIL` | Verified Resend sender address, e.g. `noreply@reply.luqmah.app` (must be on a domain verified in your Resend account) |
| `RESEND_WEBHOOK_SECRET` | Signing secret (`whsec_...`) for Resend's inbound webhook, from the Resend dashboard's webhook settings — verifies `POST /api/emails/inbound` really came from Resend |
| `AI_SERVICE_URL` | Base URL of the running AI service. Defaults to `http://localhost:8000` if unset. In production: `https://luqmah-ai.onrender.com`. Only used for manufacturer reply parsing — **not** for scans. |
| `FRONTEND_URL` | Allowed CORS origin (also used for any generated frontend links). Defaults to `http://localhost:3000` if unset. Only relevant for browser clients — native mobile apps are not subject to CORS. |
| `INBOUND_EMAIL_DOMAIN` | Domain manufacturer replies route through, e.g. `reply.luqmah.app` (requires a Resend receiving domain with MX records). Defaults to `reply.localhost` if unset. |
| `RESEND_API_URL` | Base URL for the Resend API. Defaults to `https://api.resend.com` — only override for local testing against a stub. |

The Supabase project's JWKS URL is hardcoded in `application.properties` (`supabase.jwks.url`) rather than being an env var — update it there if you're pointing at a different Supabase project.

**Note on the database connection pool:** `application.properties` caps the Hikari pool at `spring.datasource.hikari.maximum-pool-size=5`. Supabase's free tier allows only 15 total connections, and during a deploy the old and new instances run simultaneously — without this cap, two instances at the default pool size exhaust the limit and the new deploy crashes on boot with `EMAXCONNSESSION`.

### 3. Run the app

```bash
./mvnw spring-boot:run
```

The app starts on **port 8080** (or `$PORT` if set). Database tables are created/updated automatically on startup (`spring.jpa.hibernate.ddl-auto=update`). On first startup, the `ingredient_rules` table is seeded from `src/main/resources/mashbuh_seed.json` (it skips seeding if the table already has rows).

---

## ❤️ Health Check

#### `GET /api/health`
Returns `{"status": "ok"}`. Runs a lightweight `SELECT 1` against the database on each call, so it doubles as a keep-alive for the Supabase project (Supabase's free tier pauses after ~1 week of inactivity; a regular ping here prevents that). Accepts both `GET` and `HEAD`.

**🔓 Auth:** Not required

Used by UptimeRobot to keep both the Render service and the Supabase database warm.

---

## 🔐 Authentication

Auth is handled by Supabase, not this API — there's no register/login endpoint here. The flow:

1. The client signs up/logs in directly against Supabase (`supabase.auth.signUp` / `signInWithPassword`), getting a Supabase-issued JWT
2. The client `POST`s that token to `/api/auth/sync`, which verifies it against Supabase's JWKS endpoint and creates (or fetches) a matching `AppUser` row — new users default to the `USER` role
3. The client sends that same token as `Authorization: Bearer <token>` on every authenticated request; `JwtFilter` verifies it and loads the caller's real role from the `AppUser` table for authorization

There's currently no endpoint to promote a user to `ADMIN`/`SCHOLAR` — do it directly in the database (`UPDATE app_users SET role = 'ADMIN' WHERE email = '...'`). Role changes take effect on the next request; no new token is needed since role is looked up fresh from the database each time, not baked into the JWT.

---

## 📡 API Endpoints

### 👤 Auth

#### `POST /api/auth/sync`
Verifies the Supabase-issued token and creates the caller's `AppUser` row if one doesn't exist yet. Call this once right after a client-side Supabase sign up/sign in.

**🔒 Auth:** Required (a valid Supabase JWT)

**Response:**
```json
{
  "email": "user@example.com",
  "role": "USER"
}
```

---

#### `GET /api/auth/me`
Get the current user's email and role, from the `AppUser` table (not from the JWT's own claims).

**🔒 Auth:** Required

**Response:**
```json
{
  "email": "user@example.com",
  "role": "USER"
}
```

Possible roles: `USER`, `ADMIN`, `SCHOLAR`

---

### 🥫 Products

#### `GET /api/products/scan/{barcode}`
Scan a product by barcode. If not in the database, fetches it from Open Food Facts and evaluates its ingredients against the **ingredient rules table** (no AI). Optionally records scan history if a token is provided.

**🔓 Auth:** Optional (send token to record history)

**Example:** `GET /api/products/scan/3017624010701`

**Response:**
```json
{
  "id": 1,
  "barcode": "3017624010701",
  "name": "Nutella",
  "company": "Ferrero",
  "ingredients": "Sugar, palm oil, hazelnuts...",
  "status": "DOUBTFUL",
  "verdictReason": "Lecithin: Emulsifier; sources mainly soybean and egg yolk; Vanillin: Vanilla flavoring agent",
  "flaggedIngredients": ["Lecithin", "Vanillin"],
  "manufacturerEmail": null,
  "createdAt": "2026-06-16T00:00:00",
  "expiresAt": "2026-08-16T00:00:00"
}
```

Possible statuses: `UNKNOWN` ⏳ · `HALAL` ✅ · `HARAM` ❌ · `DOUBTFUL` ❓ (a fresh scan resolves to HALAL, HARAM, or DOUBTFUL from the table; UNKNOWN is only a transient pre-evaluation state)

---

#### `GET /api/products/{id}`
Get a product by its database ID.

**🔓 Auth:** Not required

**Example:** `GET /api/products/1`

**Response:** Same as scan response above.

---

#### `GET /api/products/search?query={query}`
Search products by name, company, or barcode (case-insensitive).

**🔓 Auth:** Not required

**Example:** `GET /api/products/search?query=nutella`

**Response:** Array of product objects.

---

#### `GET /api/products/history`
Get the current user's scan history (products they've scanned before), most recent first.

**🔒 Auth:** Required

**Response:** Array of product objects.

---

#### `PATCH /api/products/{productId}/manufacturer-email?email={email}`
Set or update the manufacturer's contact email for a product.

**🔒 Auth:** Required (ADMIN or SCHOLAR role)

**Example:** `PATCH /api/products/1/manufacturer-email?email=contact@ferrero.com`

**Response:** `"Manufacturer email updated"`

---

#### `POST /api/products/{productId}/send-manufacturer-email`
Sends a templated outreach email to the manufacturer asking about the sources of the product's flagged ingredients. The email body is built from a fixed template (no AI) and includes the product's `flaggedIngredients`. The outgoing message sets a `Reply-To` of `product-{id}@{INBOUND_EMAIL_DOMAIN}` so that manufacturer replies route back through the inbound webhook (see **Manufacturer Reply Loop** below).

Only works if the product is DOUBTFUL, has a manufacturer email set, and hasn't already been contacted. If the send fails, no record is written and the endpoint returns an error (so the "already contacted" check stays accurate).

> **Status: phase 2 / not active in practice.** The full send-and-reply loop is implemented and works, but there is currently no source of manufacturer email addresses (Open Food Facts does not provide them), so `manufacturerEmail` is `null` on normal scans and no outreach fires automatically. Populating manufacturer emails (a brand→email table, manual admin entry, etc.) is a post-launch task.

**🔒 Auth:** Required (ADMIN or SCHOLAR role)

**Example:** `POST /api/products/1/send-manufacturer-email`

**Response:** `"Manufacturer email sent"`, or an error message explaining why it couldn't be sent (e.g. `502 Email failed to send — not recorded`).

---

### 📨 Inbound Email (Manufacturer Reply Loop)

#### `POST /api/emails/inbound`
Webhook endpoint called by **Resend** when an email is received at the inbound domain (`INBOUND_EMAIL_DOMAIN`). Not called by clients — Resend calls it automatically.

This closes the manufacturer feedback loop end to end:

1. A manufacturer replies to a `product-{id}@reply.luqmah.app` address (the `Reply-To` set on the outreach email)
2. Resend receives it and `POST`s an `email.received` event to this endpoint
3. The request's Svix signature (`svix-id`, `svix-timestamp`, `svix-signature` headers) is verified against `RESEND_WEBHOOK_SECRET`
4. The webhook payload is metadata-only, so the service fetches the full email body from the Resend API using the `email_id`
5. The product ID is extracted from the recipient address, and the reply is stored as an `INCOMING` `ManufacturerEmail` row
6. The reply body is sent to the AI service's `/parse-reply`, which returns an updated verdict + reason
7. The product's `status` and `verdictReason` are updated
8. If the status actually changed, a `VerdictHistory` row is written (with `changedBy = null`, marking it an automated change)

> This is the one place AI is still used — reading a free-text manufacturer reply. Scans do not use AI.

**🔓 Auth:** Not required (public route — authenticity is enforced via the Svix signature, not a JWT)

**Response:** `"Reply recorded"`, or `"Event ignored (not email.received)"` for other event types. Returns `401` on a bad signature, `400` on a malformed payload, `502` if the Resend fetch fails.

> A failure in the AI parse/verdict-update step does not fail the webhook — the incoming reply is always recorded first, so nothing is lost even if the AI service is temporarily unavailable.

---

### 🔔 Waitlist

#### `POST /api/waitlist/join/{productId}`
Join the waitlist for a DOUBTFUL product. The user will be emailed when the verdict is resolved.

**🔒 Auth:** Required

**Example:** `POST /api/waitlist/join/1`

**Response:** `"Successfully joined the waitlist"`

**Errors:**
- Product not found
- User not found
- Product is not DOUBTFUL
- User already on waitlist

---

### ⚖️ Verdict

#### `POST /api/verdict/override/{productId}?newStatus={status}`
Manually override a product's halal verdict. Logs to `VerdictHistory` (with the acting user as `changedBy`) and emails all waitlisted users if the status changes from DOUBTFUL to HALAL or HARAM.

**🔒 Auth:** Required (ADMIN or SCHOLAR role)

**Example:** `POST /api/verdict/override/1?newStatus=HALAL`

Possible values for `newStatus`: `HALAL`, `HARAM`, `DOUBTFUL`, `UNKNOWN`

**Response:** `"Verdict updated successfully"`

> Verdict changes come from two sources: **manual overrides** here (a real user in `changedBy`) and **automated updates** from the manufacturer reply loop (`changedBy = null`). Both are recorded in `VerdictHistory`.

---

## 🗄️ Data Models

### Product
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `barcode` | String | Product barcode |
| `name` | String | Product name |
| `company` | String | Brand/company name |
| `ingredients` | String | Full ingredients list |
| `status` | Enum | `UNKNOWN`, `HALAL`, `HARAM`, `DOUBTFUL` |
| `verdictReason` | String | Explanation for the current verdict (from the matched ingredient rules, or from a manufacturer reply / manual override) |
| `flaggedIngredients` | List&lt;String&gt; | The flagged ingredients driving a DOUBTFUL/HARAM verdict |
| `manufacturerEmail` | String | Contact email for outreach (currently null on normal scans — see phase 2 note) |
| `createdAt` | DateTime | When first scanned |
| `expiresAt` | DateTime | When verdict expires (2 months after scan) |

### IngredientRule
The scholar-curated table that drives scan verdicts. Seeded on first startup from `mashbuh_seed.json`, loaded into memory by `IngredientRuleService`.

| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `ingredient` | String | Canonical ingredient name (unique) |
| `status` | Enum | `HARAM` or `DOUBTFUL` (only flagged ingredients are stored; anything absent is treated as halal) |
| `category` | String | e.g. pork-derived, alcohol, slaughter-dependent, source-uncertain |
| `condition` | String | For source-dependent ingredients, the condition (e.g. "halal if plant-derived") |
| `reason` | String | Short explanation shown to users |
| `aliases` | List&lt;String&gt; | Alternate spellings, translations, and E-numbers used for matching |

### AppUser
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `email` | String | Unique email address |
| `password` | String | Unused placeholder (`"supabase-managed"`) — Supabase owns the real credential, this API never sees it |
| `role` | Enum | `USER`, `ADMIN`, `SCHOLAR` — set manually in the database, no promotion endpoint yet |

### ManufacturerEmail
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `product` | Product | The product this email relates to |
| `emailType` | Enum | `OUTGOING` (outreach sent) or `INCOMING` (manufacturer reply received) |
| `subject` | String | Email subject |
| `body` | String | Email body |
| `sentAt` | DateTime | When an outgoing email was sent (outgoing only) |
| `receivedAt` | DateTime | When an incoming reply was received (incoming only) |

### VerdictHistory
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `product` | Product | The product whose verdict changed |
| `previousStatus` | Enum | Status before the change |
| `newStatus` | Enum | Status after the change |
| `changedBy` | AppUser | The user who made the change, or `null` for automated changes (e.g. from a manufacturer reply) |
| `changedAt` | DateTime | When the change occurred |

---

## 📱 Notes for Client Developers (Mobile / Web)

- **Base URL:** `https://luqmah-backend.onrender.com` (production) or `http://localhost:8080` (local)
- **Auth:** clients handle sign-in through Supabase directly, then send the Supabase JWT as `Authorization: Bearer <token>`. Native (Kotlin/Swift) apps can use a Supabase client SDK or hit Supabase's auth REST endpoints directly. You'll need the Supabase **project URL** and **anon key** (the anon key is safe to ship in a client app).
- **CORS:** only affects browser clients. Native mobile apps are **not** subject to CORS — ignore any CORS setup, it doesn't apply to you. For a web client, the allowed origin is controlled by the backend's `FRONTEND_URL`.
- The scan endpoint is public (no token needed), but send a token to record scan history.
- Scans are resolved from the ingredient rules table and do **not** require the AI service to be running. The AI service is only needed for the manufacturer reply loop.
- Tokens are Supabase-issued; expiry and refresh are governed by your Supabase project's session settings, not this API.
- **Cold starts:** the free-tier host sleeps after inactivity, so the first request after an idle period can take 30–50s. This is expected, not a bug — subsequent requests are fast.
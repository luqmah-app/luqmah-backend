# 🌙 HalalSnap Backend

Spring Boot REST API for HalalSnap — a halal food ingredient scanner that uses AI to verify product halal status.

**Production base URL:** `https://halalsnap-backend-0ple.onrender.com`

> ⚠️ Hosted on Render's free tier — the service spins down after inactivity, so the first request after an idle period can take 30–50 seconds to respond (a "cold start"). An UptimeRobot monitor pings `/api/health` every 5 minutes to keep it warm, but expect the occasional slow first call.

---

## 🛠️ Tech Stack

- Java 17
- Spring Boot 4.x
- PostgreSQL (Supabase-hosted)
- Spring Security + Supabase JWT verification (JWKS)
- Bucket4j rate limiting
- Resend (email)
- Deployed on Render (Docker)

---

## ✅ Prerequisites

- Java 17+
- Maven
- A reachable PostgreSQL instance (a Supabase project's Postgres, or your own — any Postgres works, since JWT verification only needs the Supabase project's public JWKS endpoint, not its database)
- A Resend account with an API key
- A verified Resend sender email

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
| `RESEND_API_KEY` | Your Resend API key |
| `RESEND_FROM_EMAIL` | Your verified Resend sender email |
| `RESEND_WEBHOOK_SECRET` | Signing secret (`whsec_...`) for Resend's Inbound webhook, from the Resend dashboard's webhook settings — verifies `POST /api/emails/inbound` really came from Resend |
| `AI_SERVICE_URL` | Base URL of the running AI service. Defaults to `http://localhost:8000` if unset. In production: `https://halalsnap-ai-e60v.onrender.com` |
| `FRONTEND_URL` | Allowed CORS origin (also used for any generated frontend links). Defaults to `http://localhost:3000` if unset. Only relevant for browser clients — native mobile apps are not subject to CORS. |
| `INBOUND_EMAIL_DOMAIN` | Domain manufacturer replies route through, e.g. `reply.halalsnap.com` (requires a Resend receiving domain with MX records). Defaults to `reply.localhost` if unset. |
| `RESEND_API_URL` | Base URL for the Resend API. Defaults to `https://api.resend.com` — only override for local testing against a stub. |

The Supabase project's JWKS URL is hardcoded in `application.properties` (`supabase.jwks.url`) rather than being an env var — update it there if you're pointing at a different Supabase project.

### 3. Run the app

```bash
./mvnw spring-boot:run
```

The app starts on **port 8080** (or `$PORT` if set). Database tables are created/updated automatically on startup (`spring.jpa.hibernate.ddl-auto=update`).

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
Scan a product by barcode. If not in the database, fetches from Open Food Facts and runs AI analysis. Optionally records scan history if a token is provided.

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
  "manufacturerEmail": null,
  "createdAt": "2026-06-16T00:00:00",
  "expiresAt": "2026-08-16T00:00:00"
}
```

Possible statuses: `UNKNOWN` ⏳ · `HALAL` ✅ · `HARAM` ❌ · `DOUBTFUL` ❓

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
Triggers an AI-drafted outreach email to the manufacturer asking about ingredient sources. Only works if the product is DOUBTFUL, has a manufacturer email set, and hasn't already been contacted.

**🔒 Auth:** Required (ADMIN or SCHOLAR role)

**Example:** `POST /api/products/1/send-manufacturer-email`

**Response:** `"Manufacturer email sent"` or an error message explaining why it couldn't be sent.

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
Override a product's halal verdict. Logs to audit history and emails all waitlisted users if status changes from DOUBTFUL to HALAL or HARAM.

**🔒 Auth:** Required (ADMIN or SCHOLAR role)

**Example:** `POST /api/verdict/override/1?newStatus=HALAL`

Possible values for `newStatus`: `HALAL`, `HARAM`, `DOUBTFUL`, `UNKNOWN`

**Response:** `"Verdict updated successfully"`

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
| `manufacturerEmail` | String | Contact email for outreach |
| `createdAt` | DateTime | When first scanned |
| `expiresAt` | DateTime | When verdict expires (2 months after scan) |

### AppUser
| Field | Type | Description |
|---|---|---|
| `id` | Long | Auto-generated ID |
| `email` | String | Unique email address |
| `password` | String | Unused placeholder (`"supabase-managed"`) — Supabase owns the real credential, this API never sees it |
| `role` | Enum | `USER`, `ADMIN`, `SCHOLAR` — set manually in the database, no promotion endpoint yet |

---

## 📱 Notes for Client Developers (Mobile / Web)

- **Base URL:** `https://halalsnap-backend-0ple.onrender.com` (production) or `http://localhost:8080` (local)
- **Auth:** clients handle sign-in through Supabase directly, then send the Supabase JWT as `Authorization: Bearer <token>`. Native (Kotlin/Swift) apps can use a Supabase client SDK or hit Supabase's auth REST endpoints directly. You'll need the Supabase **project URL** and **anon key** (the anon key is safe to ship in a client app).
- **CORS:** only affects browser clients. Native mobile apps are **not** subject to CORS — ignore any CORS setup, it doesn't apply to you. For a web client, the allowed origin is controlled by the backend's `FRONTEND_URL`.
- The scan endpoint is public (no token needed), but send a token to record scan history.
- Tokens are Supabase-issued; expiry and refresh are governed by your Supabase project's session settings, not this API.
- **Cold starts:** the free-tier host sleeps after inactivity, so the first request after an idle period can take 30–50s. This is expected, not a bug — subsequent requests are fast.
- The AI service (`halalsnap-ai`) must be reachable (via `AI_SERVICE_URL`) for scan and manufacturer-outreach features to work end to end.
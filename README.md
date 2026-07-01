# 🌙 HalalSnap Backend

Spring Boot REST API for HalalSnap — a halal food ingredient scanner that uses AI to verify product halal status.

---

## 🛠️ Tech Stack

- Java 17
- Spring Boot 4.x
- PostgreSQL (via Docker)
- Spring Security + JWT
- SendGrid (email)
- Docker Compose

---

## ✅ Prerequisites

- Java 17+
- Maven
- Docker Desktop
- IntelliJ IDEA (recommended)
- A SendGrid account with an API key
- A verified SendGrid sender email

---

## 🚀 Setup

### 1. Clone the repo

```bash
git clone git@github.com:Muslims-Who-Code/halalsnap-backend.git
cd halalsnap-backend
```

### 2. Start Docker Desktop

Make sure Docker Desktop is running before starting the app. Spring Boot will automatically start the PostgreSQL container via Docker Compose.

### 3. Set environment variables

In IntelliJ, go to **Run > Edit Configurations > Environment Variables** and add:

| Variable | Description |
|---|---|
| `JWT_SECRET` | Base64-encoded secret key for signing JWT tokens |
| `JWT_EXPIRATION` | Token expiry in milliseconds (e.g. `86400000` for 24 hours) |
| `SENDGRID_API_KEY` | Your SendGrid API key |
| `SENDGRID_FROM_EMAIL` | Your verified SendGrid sender email |

### 4. Run the app

Run `HalalsnapBackendApplication.java` from IntelliJ. The app starts on **port 8080**.

The database tables are created automatically on first run.

---

## 🔐 Authentication

Most endpoints require a Bearer token in the `Authorization` header.

To get a token:
1. Register a user via `POST /api/auth/register`
2. Login via `POST /api/auth/login`
3. Copy the `token` from the response
4. Add `Authorization: Bearer <token>` to all authenticated requests

---

## 📡 API Endpoints

### 👤 Auth

#### `POST /api/auth/register`
Register a new user. All new users are assigned the `USER` role by default.

**Request body:**
```json
{
  "email": "user@example.com",
  "password": "yourpassword"
}
```

**Response:**
```json
{
  "token": "eyJhbGci..."
}
```

---

#### `POST /api/auth/login`
Login and get a JWT token.

**Request body:**
```json
{
  "email": "user@example.com",
  "password": "yourpassword"
}
```

**Response:**
```json
{
  "token": "eyJhbGci..."
}
```

---

#### `GET /api/auth/me`
Get the current user's email and role.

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

**🔒 Auth:** Required

**Example:** `PATCH /api/products/1/manufacturer-email?email=contact@ferrero.com`

**Response:** `"Manufacturer email updated"`

---

#### `POST /api/products/{productId}/send-manufacturer-email`
Triggers an AI-drafted outreach email to the manufacturer asking about ingredient sources. Only works if the product is DOUBTFUL, has a manufacturer email set, and hasn't already been contacted.

**🔒 Auth:** Required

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
| `password` | String | Bcrypt-hashed password |
| `role` | Enum | `USER`, `ADMIN`, `SCHOLAR` |

---

## 📱 Notes for Mobile Developers

- All endpoints are at `http://localhost:8080` in development
- CORS is currently configured for `http://localhost:3000` — you'll need to add your mobile app's origin or use `*` during development
- The scan endpoint is public (no token needed), but send a token to record scan history
- Tokens expire after 24 hours — re-login to get a new one
- The AI service (`halalsnap-ai`) must be running on port 8000 for scan and manufacturer outreach to work

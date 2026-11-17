# Server setup (OVH VPS)

One VPS runs the backend, the AI service and the website with Docker Compose. Caddy serves
HTTPS for `luqmah.app` (website) and `api.luqmah.app` (backend). The AI service is only reachable
by the backend. The database stays on Supabase; email stays on Resend.

## Layout on the server

```
/opt/luqmah/
  luqmah-backend/   (this repo; deploy/ holds the compose file, Caddyfile and .env)
  luqmah-ai/
  luqmah-web/
```

## First-time setup

1. Ubuntu 26.04 with Docker installed, firewall allowing only OpenSSH, 80 and 443.
2. DNS: A records for `luqmah.app`, `www.luqmah.app` and `api.luqmah.app` point to the server IP.
3. Clone the three repos from the `luqmah-app` GitHub org into `/opt/luqmah/` (read-only deploy keys).
4. `cp deploy/.env.example deploy/.env` and fill in the values (same as on Render).
5. From `luqmah-backend/deploy`: `docker compose up -d --build`.

## Updating

Pull the repo that changed, then rebuild from `luqmah-backend/deploy`:

```
git -C /opt/luqmah/<repo> pull
docker compose up -d --build
```

## Useful commands

- Status: `docker compose ps`
- Logs: `docker compose logs -f backend` (or `ai`, `web`, `caddy`)
- Restart one service: `docker compose restart backend`

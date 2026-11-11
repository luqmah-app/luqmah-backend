# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Decide hosting for website + backend + AI service:
  - Free: keep backend + AI on Render free, website on Render free or Vercel Hobby. Free services
    sleep, so the first request is slow.
  - Vercel Hobby only deploys private-repo commits made by the repo owner. Fix: make the repo
    public, or make commits as luqmahsalimah.
  - One VPS for all 3 (Docker + Caddy, `api.luqmah.app` for the backend): Hetzner/OVH 2 vCPU 4 GB
    ~EUR 4.30-6/mo monthly; Hostinger KVM 1 (1 vCPU 4 GB) $155.76 for 24 months then $11.99/mo;
    AWS Lightsail 4 GB $24/mo (new accounts get up to $200 credits for 6 months). Pick a US
    location. Prices checked 2026-11-08 from third-party pages; verify before buying.
  - Leaning: stay free until launch is close, then a US 2-core monthly VPS.
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## After backend complete, before launch
- Website (`luqmah-web`): built and merged 2026-11-08. Before launch: set CONTACT_EMAIL in
  `src/lib/site.ts`, pick a domain and host, add it to FRONTEND_URL on Render and the Supabase
  redirect list (see its README). Click through the signed-in admin pages once.
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend
- In-app account deletion (Apple requires it for apps with sign-up)

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
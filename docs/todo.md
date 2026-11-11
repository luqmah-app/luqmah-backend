# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham (in this order)
- Set up Luqmah as its own organization/company (sign up with admin@luqmah.app):
  - GitHub org: created 2026-11-10, team invited. Finish setting it up (profile picture,
    description, website link, member roles).
  - Claim social handles (same name everywhere, e.g. @luqmahapp; admin@luqmah.app; 2FA on):
    - Instagram, TikTok, X: created 2026-11-10. Set up the profiles (picture, bio, website link).
    - Claim now, use later: YouTube, Facebook page, Threads, WhatsApp Channel
    - Optional: Snapchat, Reddit
  - LinkedIn company page (from a personal profile; add a second admin).
  - Later: legal entity (nonprofit or LLC, ask a lawyer/accountant); needed to publish on the app
    stores as "Luqmah".
- Move the repos (backend, AI service, website) into the Luqmah GitHub org. After moving, reconnect
  the hosts' deploys to the new repo paths (Vercel's free plan can't deploy from an org repo).
- Pick hosting and set up website + backend + AI service:
  - Free: keep backend + AI on Render free, website on Render free or Vercel Hobby. Free services
    sleep, so the first request is slow.
  - Vercel Hobby only deploys private-repo commits made by the repo owner. Fix: make the repo
    public, or make commits as luqmahsalimah.
  - One VPS for all 3 (Docker + Caddy, `api.luqmah.app` for the backend): Hetzner/OVH 2 vCPU 4 GB
    ~EUR 4.30-6/mo monthly; Hostinger KVM 1 (1 vCPU 4 GB) $155.76 for 24 months then $11.99/mo;
    AWS Lightsail 4 GB $24/mo (new accounts get up to $200 credits for 6 months). Pick a US
    location. Prices checked 2026-11-08 from third-party pages; verify before buying.
  - Leaning: stay free until launch is close, then a US 2-core monthly VPS.
  - Then set up all three (website, backend, AI service) with all their env vars: backend list in
    CLAUDE.md (includes the new SUPABASE_SERVICE_ROLE_KEY, needed for account deletion), website
    and AI service in their READMEs.
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Waiting on volunteers
- UI/UX designer for the app and website (volunteer post written 2026-11-10)
- Logo and branding designer: logo plus brand kit (colors, fonts, usage rules) (volunteer post written 2026-11-10)

## After backend complete, before launch
- Website (`luqmah-web`): built and merged 2026-11-08. Before launch: set CONTACT_EMAIL in
  `src/lib/site.ts`, pick a domain and host, add it to FRONTEND_URL on Render and the Supabase
  redirect list (see its README). Click through the signed-in admin pages once.
  Privacy page must say accounts are deleted in the app, not by email (do it with the redesign,
  once Idris's delete button is live).
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
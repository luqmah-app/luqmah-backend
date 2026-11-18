# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham (in this order)
- Set up Luqmah as its own organization/company (sign up with admin@luqmah.app):
  - Accounts are created but NOT set up yet. Set up each one (profile picture, bio/description,
    website link, second admin where possible, 2FA on):
    - GitHub org (also member roles)
    - Instagram
    - TikTok
    - X
    - YouTube
    - Threads
    - Snapchat
    - WhatsApp Channel
    - LinkedIn company page
  - Still to create: Facebook page (waiting on Facebook verifying Adham's personal account).
    Reddit: account made 2026-11-11, auto-suspended; appeal sent, waiting on Reddit.
  - Later: legal entity (nonprofit or LLC, ask a lawyer/accountant); needed to publish on the app
    stores as "Luqmah".
- Finish moving to the OVH VPS (all three apps live since 2026-11-16 at https://luqmah.app and
  https://api.luqmah.app; repos are in the luqmah-app GitHub org; setup in deploy/README.md):
  - Resend: change the inbound webhook URL to https://api.luqmah.app/api/emails/inbound.
  - Supabase Auth: set Site URL to https://luqmah.app and add
    https://luqmah.app/admin/reset-password to the redirect URLs.
  - Idris told 2026-11-16 to switch the app to https://api.luqmah.app; waiting on his build.
  - Then shut down the Render services, and archive the old repos (Muslims-Who-Code
    HalalSnap-Backend / HalalSnap-AI, luqmahsalimah/luqmah-web).
  - Later: auto-deploy on push (today: git pull on the server, then docker compose up -d --build).
- Set OUTREACH_AUTO_SEND=true in deploy/.env on the server when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Rebrand (design handoff received 2026-11-17: logo, brand kit, all screens)
- Website + admin pages: rebuilt with the new brand (merged 2026-11-18). Update the server:
  `cd /opt/luqmah/luqmah-web && git pull && cd /opt/luqmah/luqmah-backend/deploy && docker compose up -d --build web`.
  Then click through the signed-in admin pages once. Placeholders left: App Store / Google Play
  links, Donate, Terms of use, Contact, scholar names on How verdicts work.
- Mobile app: Idris has the handoff folder (icons, tokens, screens).

## After backend complete, before launch
- Website (`luqmah-web`): set CONTACT_EMAIL in `src/lib/site.ts`, then click through the
  signed-in admin pages once on https://luqmah.app.
  Privacy page must say accounts are deleted in the app, not by email (do it with the redesign,
  once Idris's delete button is live).
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham (in this order)
- Finish moving to the OVH VPS (all three apps live since 2026-11-16 at https://luqmah.app and
  https://api.luqmah.app; repos are in the luqmah-app GitHub org; setup in deploy/README.md):
  - Resend inbound webhook: moved to https://api.luqmah.app/api/emails/inbound (new signing secret on the server), done 2026-11-19.
  - Supabase Auth: Site URL https://luqmah.app, redirect https://luqmah.app/admin/reset-password,
    done 2026-11-19.
  - Later: auto-deploy on push (today: git pull on the server, then docker compose up -d --build).
- Set OUTREACH_AUTO_SEND=true in deploy/.env on the server when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)
- Later: register Luqmah as a legal entity (nonprofit or LLC; ask a lawyer/accountant). Needed to
  publish on the app stores as "Luqmah". (Main social accounts set up 2026-11-18; the rest are
  claimed and parked.)

## Rebrand (design handoff received 2026-11-17: logo, brand kit, all screens)
- Website + admin pages: rebuilt with the new brand, live on https://luqmah.app since 2026-11-18;
  admin pages checked logged in 2026-11-19. Store buttons replaced by "coming soon"; Donate and
  scholar names removed (2026-11-19). Terms of use page drafted and contact set to
  support@luqmah.app (2026-11-19). Create support@luqmah.app in Zoho; have the terms and
  privacy policy reviewed by someone qualified before the app stores.

## After backend complete, before launch
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
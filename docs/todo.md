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
  support@luqmah.app (2026-11-19; Zoho alias of admin@, tested).
- Before the app stores: have the terms of use and privacy policy reviewed by someone qualified.

## After backend complete, before launch
- Branded emails for everything we send (no Supabase name or address anywhere):
  - Supabase auth emails (confirm sign-up, reset password, change email, magic link, invite):
    Supabase Auth > SMTP through Resend from a luqmah.app address (e.g. noreply@luqmah.app), and
    Luqmah-styled HTML templates. Their links still point at <project>.supabase.co; to hide that,
    link to luqmah.app (token_hash) with a small confirm route on the site, or use Supabase's paid
    custom domain. Decide which.
  - Backend emails via Resend, currently plain text: waitlist verdict updates to users,
    manufacturer outreach, and admin alerts (no-reply). Move to Luqmah-styled HTML (with a
    plain-text version).
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
- Halal alternatives: when a scan comes back Doubtful or Haram, show a tab of verified Halal
  products of the same kind, so shoppers have an option on the spot instead of waiting or giving
  up. Example from Adham: Kraft Singles American cheese -> Sargento Natural American Cheese slices.
  To decide: what counts as "verified" (Halal by our list, or confirmed by the manufacturer /
  certified), and how products are matched as the same kind (e.g. Open Food Facts categories).
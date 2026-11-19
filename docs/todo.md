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
- Website + admin pages: rebuilt with the new brand, live on https://luqmah.app since 2026-11-18.
  Click through the signed-in admin pages once. Placeholders left: App Store / Google Play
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
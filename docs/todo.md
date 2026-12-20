# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham (in this order)
- Server down since 2026-12-07: the OVH VPS (40.160.37.23) is unreachable (SSH, HTTP, HTTPS and
  ping all time out), so luqmah.app and api.luqmah.app are down. OVH's status page shows no outage
  at Vint Hill. Can't log in to the OVHcloud US account or get the reset email; DMed
  @OVH_Support_US. Find out if the account or server is suspended (unpaid bill?), then reboot.
  Pushes to main can't deploy until it is back.
- Finish moving to the OVH VPS (all three apps live since 2026-11-16 at https://luqmah.app and
  https://api.luqmah.app; repos are in the luqmah-app GitHub org; setup in deploy/README.md):
  - Resend inbound webhook: moved to https://api.luqmah.app/api/emails/inbound (new signing secret on the server), done 2026-11-19.
  - Supabase Auth: Site URL https://luqmah.app, redirect https://luqmah.app/admin/reset-password,
    done 2026-11-19.
  - Auto-deploy on push to main: GitHub Actions (tests, then SSH to deploy/deploy.sh), live 2026-11-19.
- Set OUTREACH_AUTO_SEND=true in deploy/.env on the server when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)
- Make the 3 repos public (secret scan of all history done 2026-12-19: no keys, tokens, passwords
  or filled env files). Before or right after:
  - GitHub "Keep my email addresses private": on since 2026-12-19 (the two Gmail addresses stay in
    old commit author info; hiding those would need a history rewrite).
  - After going public, turn on secret scanning and push protection in each repo
    (Settings -> Code security).
  - Fine as is: team names in CLAUDE.md, server IP in this file (already public through DNS).
- Later: register Luqmah as a legal entity (nonprofit or LLC; ask a lawyer/accountant). Needed to
  publish on the app stores as "Luqmah". (Main social accounts set up 2026-11-18; the rest are
  claimed and parked.)

## Rebrand (design handoff received 2026-11-17: logo, brand kit, all screens)
- Website + admin pages: rebuilt with the new brand, live on https://luqmah.app since 2026-11-18;
  admin pages checked logged in 2026-11-19. Store buttons replaced by "coming soon"; Donate and
  scholar names removed (2026-11-19). Terms of use page drafted and contact set to
  support@luqmah.app (2026-11-19; Zoho alias of admin@, tested).

## After backend complete, before launch
- Branded emails: done 2026-11-19 (all 6 Supabase templates live; password reset and sign-up
  confirmation tested). "Confirm email" is on in Supabase, so the app needs a "check your email"
  screen after sign-up (signUp returns no session until confirmed).

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
- Halal alternatives: when a scan comes back Doubtful or Haram, show a tab of verified Halal
  products of the same kind, so shoppers have an option on the spot instead of waiting or giving
  up. Example from Adham: Kraft Singles American cheese -> Sargento Natural American Cheese slices.
  To decide: what counts as "verified" (Halal by our list, or confirmed by the manufacturer /
  certified), and how products are matched as the same kind (e.g. Open Food Facts categories).
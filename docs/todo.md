# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Blocked on Idris (mobile)
- Firebase service account key (JSON) for the app's project, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render to turn push on

## Later (Claude to run)
- Check Nutella (id 36) and Hershey's (id 25) after the nightly re-check: flagged list should no
  longer include Lecithin/Vanillin
- Test login-protected endpoints against a running backend (auth/me, history, waitlist, push
  register/unregister, admin/scholar queues, overrides). Needs a test account on a non-production
  setup (local or a staging Render service); Claude won't use a real login token on production
- Test a new-barcode scan end to end (creates a real product; may use a Hunter credit)

## At the very end
- Full end-to-end cleanup pass

## After backend complete, before launch
- Admin frontend (includes the reply review queue: `/api/admin/replies/*`)

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
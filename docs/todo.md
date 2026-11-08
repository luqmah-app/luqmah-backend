# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Blocked on Idris (mobile)
- Firebase service account key (JSON) for the app's project, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render to turn push on

## After backend complete, before launch
- Website (`luqmah-web`): built and merged 2026-11-08. Before launch: set CONTACT_EMAIL in
  `src/lib/site.ts`, pick a domain and host, add it to FRONTEND_URL on Render and the Supabase
  redirect list (see its README). Check the signed-in admin pages in dark mode.
- Backend: make reply approve/reject transactional (lock or conditional update on PENDING), and
  add a cooldown on manufacturer email resend
- In-app account deletion (Apple requires it for apps with sign-up)
- Waitlist update emails still say "HalalSnap" in the subject

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
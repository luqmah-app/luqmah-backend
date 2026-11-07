# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)
- After the cleanup-pass deploy, confirm the unique constraints on `products.barcode` and
  `manufacturer_emails.resend_email_id` exist (no duplicate barcodes were found beforehand)
- Optional: delete the unused SUPABASE_JWT_SECRET env var on Render

## Blocked on Idris (mobile)
- Firebase service account key (JSON) for the app's project, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render to turn push on

## After backend complete, before launch
- Admin frontend (includes the reply review queue: `/api/admin/replies/*`)

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
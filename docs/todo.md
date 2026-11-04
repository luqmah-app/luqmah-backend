# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Blocked on Idris (mobile)
- Push notifications: waiting on his Firebase answer and app-side token registration, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render
- App text explaining DOUBTFUL: avoid in principle, like HARAM, but not sinful
- Show `disclaimers` under the verdict (new field on product responses)

## Blocked on the scholar (Sakib)
- Confirm the draft disclaimer wording for shellac and trace alcohol (vanilla, vanilla extract),
  and whether the alcohol note also goes on natural flavors. Swap in his wording: SQL update on
  the live DB + `mashbuh_seed.json`

## At the very end
- Re-evaluate email scoring with real data: run Hunter for ~20 big US food companies, check picks
  by hand, tune the constants in `EmailScorer` (watch pending-list rejections of `info@` until then)
- Full end-to-end cleanup pass
- Expand integration tests for new endpoints (including re-adding "history without token
  returns 403")

## After backend complete, before launch
- Admin frontend (includes the reply review queue: `/api/admin/replies/*`)

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
# Todo

Update this file when an item is done, decided, or blocked.

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)
- Run the Cream of Tartar SQL on the live DB (already in `mashbuh_seed.json`), then redeploy so
  the rules reload
- Disclaimers: decide how they work (where the text lives, how the app shows it) and the wording
  for trace alcohol and shellac

## Blocked on Idris (mobile)
- Push notifications: waiting on his Firebase answer and app-side token registration, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render
- App text explaining DOUBTFUL: avoid in principle, like HARAM, but not sinful

## Blocked on the scholar (Sakib)
- Seafood: which ingredients get the disclaimer, and what verdict?
- PDF contradictions: Bone Char (rules DOUBTFUL, PDF halal), Lecithin/Vanillin/Antioxidants (halal in
  Table A, mawquf in Table D), Yeast (all yeast DOUBTFUL flags most bread)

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
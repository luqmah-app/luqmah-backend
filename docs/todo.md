# Todo

Update this file when an item is done, decided, or blocked.

## Ready to build
- Double re-ask: two scans at the same instant can both send the re-ask (rare; `shortcut:` comment
  in `ProductService.reAskIfDue`)
- Test the reply webhook end to end: a fake reply through the AI step stores the suggestion and
  does not change the product

## Waiting on Adham
- Set OUTREACH_AUTO_SEND=true on Render when ready for real outreach emails (manual-contact first
  sends and 3-month re-asks stay off until then)

## Waiting on the team
- Remaining scoring fixes: domain-name match, .org penalty, "affairs" keyword, foreign-office
  penalty, disqualify foodservice/PR

## Blocked on Idris (mobile)
- Push notifications: waiting on his Firebase answer and app-side token registration, then set
  FIREBASE_SERVICE_ACCOUNT_JSON on Render

## Blocked on a scholar/mufti
- Whether a manufacturer's statement counts as enough evidence to change a verdict
- Strictness tier verdicts
- Madhhab/school rulings

## At the very end
- Full end-to-end cleanup pass
- Expand integration tests for new endpoints (including re-adding "history without token
  returns 403")

## After backend complete, before launch
- Admin frontend (includes the reply review queue: `/api/admin/replies/*`)

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
# Todo

Update this file when an item is done, decided, or blocked.

## Ready to build
- (nothing right now)

## Done
- "Missing contact" admin list: `GET /api/admin/outreach/missing-contact`, DOUBTFUL products with no
  manufacturer email, grouped by company (most products first, blank company = "Unknown")
- SCHOLAR can read `GET /api/admin/outreach/pending` and `/missing-contact`; other admin endpoints
  stay ADMIN-only

## Waiting on the team (outreach, frozen until decided)
- Outreach redesign: ask once per company per ingredient, human review of replies before verdicts
  change, curated contacts for the top ~30 US manufacturers
- Remaining scoring fixes: domain-name match, .org penalty, "affairs" keyword, foreign-office
  penalty, disqualify foodservice/PR
- Auto-send stays off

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
- Admin frontend

## Maybe someday
- Boycott list (separate field, never blended into halal status)
- Meat/barcode-stamp traceability
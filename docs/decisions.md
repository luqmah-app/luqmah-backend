# Decisions

Why things are the way they are. Newest decisions at the top of each section.

## Verdicts and ingredient rules
- **Rules-first verdicts (scholar ruling, Mawlana).** Only flag ingredients in the `ingredient_rules`
  table (haram + doubtful). Anything not in the table is HALAL by default. Unknown ingredients do not
  go to AI. AI is only used to parse manufacturer email replies.
- **Artificial Flavors = DOUBTFUL.** Mawlana confirmed. Added as its own rule so "artificial flavor"
  is no longer mislabeled as Natural Flavors.
- **Generic rules yield to specific ones.** Emulsifiers, Enzymes, Lipids and Natural Flavors are
  dropped when a specific ingredient matches in the same piece ("lecithin as emulsifier" = Lecithin
  only). Natural Flavors is kept if the piece says "natural". Never lowers a verdict, since every
  rule is HARAM or DOUBTFUL.
- **Removed duplicate rules.** Glycerol (duplicate of Glycerine) deleted; "glyceryl monostearate"
  removed from Mono- and Diglycerides (it has its own rule). Same status, so no verdict changes.
- **Re-verification never resets to UNKNOWN.** Expired products are re-checked against the rules
  table. HALAL/HARAM results refresh the verdict. DOUBTFUL keeps the last verdict and sets
  `reVerifying = true`.

## Manufacturer contacts and outreach
- **App is US-only.** Contact scoring always targets the US market. Barcode-prefix market
  detection was removed.
- **Contact resolution:** manual (curated) emails always win. Otherwise Hunter Domain Search
  (generic emails only) is scored by `EmailScorer`. Results are cached per company in
  `company_contacts`, including "nothing found". Failed lookups are not cached.
- **Cutoff 50.** Based on a 20-company test. Only Hunter emails scoring 50+ are saved.
  Below 50 or none = the product goes to a scholar/professional queue in the admin backend.
- **Auto-send is OFF.** The scoring has limited real-world testing and a wrong email to a company
  wastes the contact. Turn on only after the outreach redesign.
- **Known scoring gaps (fixes frozen with outreach):** wrong-company domains can still pass
  (Conagra resolved to congobrands.com, scored 54), .org nonprofits can pass, generic info@ can
  beat consumer.affairs@, some foreign offices aren't detected.
- **Proposed outreach redesign (waiting on team):** ask each company once per ingredient and reuse
  the answer; human approval before sending unless the contact is curated; human review of
  replies before any verdict changes; curated contacts for the top ~30 US manufacturers.
- **Why not fully automatic:** in testing, Hunter had a correct consumer email for about 6 of 20
  big US food companies. 8 had no email at all (many big brands only use web forms or phone).
- **No-signup notify: dropped.**

## Security and access
- **Guests must send `X-Device-Id`.** 10 scans/day per device, 30 requests/min per IP. The IP
  fallback was removed once the app sent the header. Known gap: device IDs can be spoofed.
- **Only numeric product IDs are public** (`GET /api/products/{id:\d+}`). The old `{id}` rule
  also matched words like "history" and made protected routes public.
- **Missing Authorization header returns 401**, not 500.
- **`/api/admin/**` is ADMIN-only.** The first admin is set via SQL; after that, use the
  role-promotion endpoint.

## Notifications
- **Waitlist users get email and push** when a verdict changes, from an admin override or a
  manufacturer reply.
- **Admin no-reply alerts go to admin@luqmah.app** (ADMIN_ALERT_EMAIL), not the Resend inbound
  address.

## API contracts (mobile depends on these)
- `/search` and `/history` return a paginated object (`content`, `totalElements`, ...), not a
  bare array.
- Product responses include `reVerifying` (show a "re-checking" label when true).
- Push data includes `productId` so a tap opens the product.
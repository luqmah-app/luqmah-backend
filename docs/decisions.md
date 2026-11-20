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
- **Manufacturer statements (scholar ruling, Sakib, 2026-11).** A written reply can change a
  verdict, decided manually by a reviewer. Gelatin: check for fish first (fish gelatin is halal;
  some kosher products switch bovine to fish). Bovine gelatin is flagged unless the product has a
  proper halal certification (e.g. HMS, HFSAA, HMC, HMA); with one it can become HALAL. Natural
  flavors: HALAL if the company confirms "not derived from wine or date-derived alcohol, and no
  animal-derived sources except dairy". Companies often call flavors "proprietary"; without that
  confirmation it stays DOUBTFUL.
- **Outreach email and AI prompt follow the ruling.** The email asks each flagged ingredient the
  exact question the ruling needs (gelatin: fish/bovine/porcine and halal certification; natural
  flavors: the wine/date alcohol and animal-except-dairy confirmation) plus whether the product is
  halal-certified and by whom. The AI (`/parse-reply`, now sent the flagged ingredients) applies the
  same rules and suggests HALAL only when every flagged ingredient is cleared. Uncertified bovine
  is suggested as DOUBTFUL and flagged for the reviewer, who decides the final verdict (Adham).
  Kosher certification does not count as halal (Adham).
- **Ingredient follow-ups (scholar ruling, Sakib, 2026-11-04).** The paper's "mawquf" is
  theoretical; apply it only when there is a specific reason to doubt the source.
  - Seafood (crab, lobster, shrimp, oysters, calamari, other non-fish seafood): HALAL, with a
    disclaimer that this is the general ruling and Hanafis hold a differing position, so Hanafi
    followers should take extra caution.
  - Bone char: HALAL (primarily from cattle). HARAM only if the manufacturer confirms swine bones.
  - Lecithin, vanillin, vanilla extract, antioxidants: HALAL unless there is a specific reason to
    question the source.
  - Plain commercial baker's yeast: HALAL. The enzyme concern doesn't flag all yeast.
  - Enzymes, rennet, lipase, pepsin: DOUBTFUL unless confirmed plant/vegetable or microbial.
  - Madhhab: no user selection (confusing; many don't know their madhhab's ruling). Where something
    is impermissible for a specific madhhab, add a disclaimer.
- **Cleared (HALAL) rules and disclaimers.** The rules table can hold HALAL rules: they never flag
  or raise the verdict, but still hide broad rules (Emulsifiers, Natural Flavors...) on the same
  label item, so "soy lecithin (emulsifier)" is HALAL. A cleared key that contains a DOUBTFUL key
  beats it ("animal-free microbial rennet" is not Rennet); never beats HARAM. Any rule can carry a
  `disclaimer`; products return `disclaimers` (list) next to the verdict. Shellfish uses this for
  the Hanafi note. "natural vanilla flavor" stays DOUBTFUL because "natural" keeps Natural Flavors.
- **Disclaimers (Sakib, 2026-11-05).** Shellac: scholars and certifiers differ, advisable to avoid.
  Vanilla Extract: trace alcohol note for non-Hanafis (not on plain vanilla flavor). Natural
  Flavors: if alcohol is used it's usually trace amounts of alcohol or solvents, very minuscule in
  the final product; same non-Hanafi note.
- **No strictness levels (scholar ruling).** Keep the DOUBTFUL and HARAM labels and let the
  consumer decide. Guidance: in principle avoid DOUBTFUL like HARAM, but consuming DOUBTFUL is not
  called sinful.
- **No madhhab selection (scholar ruling).** One consistent methodology for everyone. Where there is
  room for caution (e.g. trace alcohol, seafood, shellac as "mukhtalaf fih"), show a disclaimer
  instead of separate madhhab rulings. Clear-cut rulings (porcine = haram, gelatin must be from a
  halal-slaughtered animal) carry no madhhab label.
- **Source document:** "An Islamic Perspective on Ingredients" by Sakib Ibn Shahinah (last updated
  2026-10-28). Focus verification on the ingredients it marks "mawquf"; don't chase every FDA
  ingredient.
- **Re-verification never resets to UNKNOWN.** Expired products are re-checked against the rules
  table. HALAL/HARAM results refresh the verdict. DOUBTFUL keeps the last verdict and sets
  `reVerifying = true`.

## Manufacturer contacts and outreach
- **Resend cooldown (Adham, 2026-11-19).** A manual resend to a product's manufacturer is allowed only
  7 days after the last email, matching the no-reply clock, so repeated clicks can't spam anyone.
- **One decision per reply (2026-11-19).** Approve/reject claims the reply with a conditional update
  on `PENDING` inside the same transaction as the verdict change, so two reviewers can't both decide it.
- **App is US-only.** Contact scoring always targets the US market. Barcode-prefix market
  detection was removed.
- **Contact resolution:** manual (curated) emails always win. Otherwise Hunter Domain Search
  (generic emails only) is scored by `EmailScorer`. Results are cached per company in
  `company_contacts`, including "nothing found". Failed lookups are not cached.
- **Cutoff 50.** Based on a 20-company test. Only Hunter emails scoring 50+ are saved.
  Below 50 or none = the product goes to a scholar/professional queue in the admin backend.
- **`OUTREACH_AUTO_SEND` is the kill switch (Adham).** When false (the default), nothing sends on
  its own: no manual-contact first sends, no re-asks. Every send is then done by hand from the
  pending list.
- **Scoring fixes (Adham).** Domain vs company name: +15 if the email domain contains a company
  word (3+ letters, generic words like inc/brands/foods ignored), -30 if not. Chosen knowing that a
  correct parent-company email from a brand search (Oreo -> mondelezinternational.com) also drops
  below 50 and goes to the missing-contact queue; a wrong email is worse than none. `.org` domains
  -30. "affairs" counts as a strong role word. Countries in subdomains (`uk.brand.com`) or joined to
  a role word (`infouk@`) get the foreign-market penalty; `contactus@` is not read as US.
  `foodservice` and `publicrelations` are disqualified. Values can be tuned; see `EmailScorerTest`.
  Hunter results already cached in `company_contacts` keep their old scores.
- **Scoring tuned on a real Hunter run (2026-11-05, 20 US food companies).** Hunter guessed a
  foreign, wrong or empty domain for 13 of 20 (e.g. Conagra -> conagra.com.pe), so those go to the
  missing-contact queue. Fixes: any country-code domain except .us and generic ones (.co, .io, .ai,
  .me, .tv) counts as foreign; more countries in the token list; foreign penalty -50 (was -25); the
  +25 market bonus needs a consumer/support signal; import/export/supplier/procurement/purchasing
  are disqualified. Result: Conagra Peru and McCormick import desk no longer saved; Haribo
  info-us@, Kraft Heinz consumer.services@, General Mills contactus@, Mars info@, Ferrero
  customer.quality@ still picked. A public-source check found none of these published; the
  companies list web forms or phone lines instead, so Hunter picks stay guesses that a human
  approves before sending. General Mills publishes cshelp@genmills.com (2019 policy page), which
  Hunter can't find because it searches generalmills.com.
- **Outreach is one email per product (Adham).** Sources can differ between products from the same
  company, so answers are never reused across products, even if a company says "all our products".
  Re-ask to catch source changes: when a product is scanned 3+ months after the last email to its
  manufacturer, and its ingredients still match a DOUBTFUL rule, the email is sent again
  automatically (manual contacts and Hunter contacts scoring 50+). No scan = no re-ask. While
  waiting for the new reply, the product keeps its last verdict with `reVerifying = true`.
- **Manufacturer replies need human review (Adham).** AI only suggests a verdict; the product does
  not change until an ADMIN or SCHOLAR approves. The reviewer can approve, reject, or set a different
  verdict. Users are notified only after approval. 3-month re-ask replies are reviewed too, even if
  the verdict is unchanged (for now). Replies show in the admin/scholar frontend queue; reviewers
  are not emailed. Endpoints: `GET /api/admin/replies/pending`, `POST /api/admin/replies/{id}/approve`
  (optional `status` and `reason`), `POST /api/admin/replies/{id}/reject`. Approving clears
  `reVerifying`.
- **No curated contact list for the top ~30 US manufacturers (Adham).** Dropped. Manual contacts
  can still be saved one at a time via `PUT /api/admin/company-contacts`.
- **Sending (Adham).** Manual (human-checked) contacts auto-send on scan. Hunter contacts wait in
  the pending list for an ADMIN or SCHOLAR to send. The email uses the fixed template (no editing
  before sending).
- **Why not fully automatic:** in testing, Hunter had a correct consumer email for about 6 of 20
  big US food companies. 8 had no email at all (many big brands only use web forms or phone).
- **No-signup notify: dropped.**

## Security and access
- **Account deletion (Adham, 2026-11-10).** Apple requires it. `DELETE /api/auth/account` removes
  the user's data and their Supabase login in one call; the backend uses the service_role key
  (server only). Admin and scholar accounts are handled separately from shopper accounts: they
  can't delete themselves; an admin removes them with `DELETE /api/admin/users/{email}`. Admins
  can't be deleted that way. Verdict history they made stays but no longer points to them. The
  Supabase login is deleted first, so a failure there leaves everything in place.
- **Guests must send `X-Device-Id`.** 10 scans/day per device, 30 requests/min per IP. The IP
  fallback was removed once the app sent the header. Known gap: device IDs can be spoofed. Only a
  valid login token skips the guest cap (a made-up `Authorization` header doesn't). Buckets are
  cleared every midnight, so the cap is per calendar day and memory doesn't grow forever.
- **The AI service only answers the backend.** `/parse-reply` requires `X-Service-Key` matching
  `AI_SERVICE_KEY` (same value on the backend and the AI service); its API docs are off. It uses
  `claude-haiku-5-5`; the prompt's rule checks live in `eval_prompt.py` in the AI repo.
- **API docs (Swagger) are off in production.** Turn on locally with `API_DOCS_ENABLED=true`.
- **Bad or expired token on `/api/auth/sync` returns 401** (was 500).
- **Only numeric product IDs are public** (`GET /api/products/{id:\d+}`). The old `{id}` rule
  also matched words like "history" and made protected routes public.
- **Missing Authorization header returns 401**, not 500.
- **`/api/admin/**` is ADMIN-only, except scholar queues.** SCHOLAR can also read
  `GET /api/admin/outreach/pending` and `/outreach/missing-contact`, and use `/api/admin/replies/**`.
  The first admin is set via SQL; after that, use the role-promotion endpoint.

## Notifications
- **Backend emails send branded HTML plus the plain text** (2026-11-19). `EmailLayout` holds the
  one shared layout (table-based, inline styles, every dynamic value HTML-escaped). Outreach and
  admin alerts are their plain text wrapped in the layout, so the HTML never says more than the
  text. The waitlist email shows the verdict as a word (Halal/Doubtful/Haram/Checking), not color
  alone. From, Reply-To and subjects are unchanged.
- **Overrides only notify on a real change.** Setting the same verdict clears `reVerifying` but
  writes no history and keeps the waitlist.
- **Manufacturer replies are saved once.** Each reply stores Resend's `email_id` (unique); a
  retried webhook is skipped. Webhooks older than 5 minutes are rejected.
- **Waitlist users get email and push** when a verdict changes, from an admin override, an
  approved manufacturer reply, or the nightly re-check against the rules table (which also writes
  verdict history with no user).
- **Admin no-reply alerts go to admin@luqmah.app** (ADMIN_ALERT_EMAIL), not the Resend inbound
  address.

## API contracts (mobile depends on these)
- `/search` and `/history` return a paginated object (`content`, `totalElements`, ...), not a
  bare array.
- Product responses include `reVerifying` (show a "re-checking" label when true).
- Product responses include `disclaimers` (list of strings, may be empty or null on old products);
  show them under the verdict.
- Push data includes `productId` so a tap opens the product.
- Push registration uses the Firebase Installation ID (FID), not the FCM token, which Firebase
  deprecated (2026-11-08, flagged by Idris). `POST /api/notifications/register` `{"fid": "..."}`
  after login and when the FID changes; `POST /api/notifications/unregister` with the same body on
  logout (only removes the caller's own FID, always returns 200). The `device_tokens.token` column
  now holds the FID; it kept its name so no migration was needed.
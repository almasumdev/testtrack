# First-screenshot experiment (week 4 draft, start in week 5)

Draft of 2026-12-08. Nothing created in Play Console. Plan: docs/aso-plan-2026-11.md, "Experiment (from week 5)".

## What is tested

One thing: which image is first in the phone screenshots. Nothing else differs between the two sides.

| | Image 1 | The rest |
|---|---|---|
| A (current) | the landscape hero, "Closed testing, done together" | as live now |
| B (variant) | the portrait "Every open is proven" slide: the crew page grid of who opened the app each night, with the "9 of 12 opened tonight" card | the same slides in the same order, with the hero moved to second place |

Why B: the daily opens are the proof that testers really open an app, which is what a developer with a new account is shopping for. The hero says what the app is; this one shows that it works.

## Which art

Both images already exist in the photo slide set (`store/art/photo_slides.toml`). B needs no new art, only a different order.

- The B first image is the slide `proof`: photo `photo_proof.png`, capture `store/art/shots/members.png` (the crew page, night 6 of 14), title "Every open|is proven".
- Build it without touching the live set, into a scratch folder:

```
python H:/tools/mkit/scripts/photo_slides/build_app.py H:/android/onGoing/test_track proof hero --out <scratch folder>
```

- `store/screenshots/en` in the repo holds a local rebuild that may not match what is live on Play (it was rebuilt on 2026-12-08 and uses the older pop layout). Do not upload from it. For side A, take the images that are live now: Play Console, Store listing, Phone screenshots, or the last backup in `store/backups`. Check the live order first. This spec assumes the hero is first and the proof slide second, as `photo_slides.toml` has them. If the live order is different, B is still "the proof slide first, everything else unchanged".

## How to run it

Where: Play Console, Grow users, Store listing experiments (search "store listing experiments" if the menu moved).

1. Create experiment, type Default graphics (screenshots).
2. Target: the main store listing, English (United States). Do not target en-GB, en-IN or the Bangladesh custom listing: they carry their own text round at the same time and would muddy the read.
3. Metric: first-time installers (the default).
4. Variants: add one, B. In Phone screenshots upload the B set in this order: proof, hero, free, crew, feedback, review, volunteer, dark (8 images, Play's maximum). Leave icon and feature graphic as they are.
5. Traffic: 50% to the variant, 50% stays on A (the current listing).
6. Start it in week 5 (12-22 to 12-28), after the text round is applied, and do not change the listing text, the title or the screenshots while it runs.

## How long and when to stop

Traffic is about 10 to 15 visitors a day, and fewer over the holidays, so a real difference needs 4 weeks or more.

1. Do not read it before 4 weeks. Do not read single days, and do not act on the holiday weeks (12-22 to 01-04) on their own.
2. First read: Monday 01-19 (checkpoint 3), or 4 weeks after the start if it started later.
3. If Play shows a clear winner (the whole range above zero for B, or the whole range below zero for B), apply the winner. If B wins, apply the B set as the default listing. If A wins, end the test and keep A.
4. If it still says it needs more data, let it run to 6 weeks at most (about 02-02 if started 12-22). Then end it and keep the current image (A). Never pick a winner on a hunch.
5. If conversion falls below 20% for 2 weeks (decision rule 3), end the test early and keep A.
6. Write the result in docs/aso-plan-2026-11.md, Log.

# TestTrack: low-competition keyword research, 2026-12-25

Read-only research on Google Play. Nothing here is applied. It follows [aso-plan-2026-11.md](aso-plan-2026-11.md) and [aso-global-2026-12.md](aso-global-2026-12.md).

## How it was measured

- 574 autocomplete searches (US) from about 100 starting words gave 666 phrases. Most are other topics (diamond tester, HIV test, driving test).
- About 80 relevant phrases were scored on demand (how early autocomplete offers them), installs of the top 5, and how many of the top 5 are closed testing apps.
- 16 phrases were ranked in US, GB, IN and BD, and 81 more in 26 other country and language pairs.
- Demand is a ranking inside autocomplete, not a number of searches.

## What it shows

1. Today's scan: 72 phrases ranked, 83 on 12-23. "12 testers 14 days" is US #14 (was 12), BD #18 (13), IN #19 (14).
2. The exact title is not enough. en-GB and en-IN are live with "Get 12 Testers: TestTrack" and are still not in the top 30 for "get 12 testers".
3. Small apps do get in: 45 top-5 places on relevant phrases belong to closed testing apps with 500 installs or fewer. 20 of those 45 have all the words in their title.
4. Arabic is the proof that weak pages can be won: "12 مختبر" is #1 in SA, EG, MA, DZ and IQ.
5. Corrected the same day by the world research below: Vietnamese is worth adding. The first check used translated phrases, not the words developers type.
6. Phrases such as "publish app", "play console", "app feedback", "testflight" and "user testing" show other kinds of apps. "Tester app earn money" brings people who want cash. Skip them all.

## Phrases to go after (US)

| Phrase | Demand | Median installs, top 5 | Smallest in top 5 | Ours |
|---|---|---|---|---|
| beta testing | 0.71 | 1K | 100 | not in top 30 |
| beta tester app for android | 0.71 | 5K | 500 | not in top 30 |
| tester exchange | 0.57 | 1K | 100 (it is #1) | not in top 20 |
| closed test | 0.57 | 1K | 100 | not in top 30 |
| tester community | 0.57 | 100 | 100 | not in top 20, partly a search for a competitor |

## Proposed test: two markets, two phrases

en-US stays the same, as the comparison. Only the title and short description change.

| Listing | Now | Title to test | Short description to test |
|---|---|---|---|
| en-GB | Get 12 Testers: TestTrack | 12 Tester Exchange: TestTrack | Free tester exchange for closed testing: test apps and get 12 testers for yours. |
| en-IN | Get 12 Testers: TestTrack | 12 Beta Testers: TestTrack | Free beta testing app for Android developers. Get 12 beta testers for your app. |

Judge it 2 weeks after it goes live with `mkit aso rank`. Top 20 for the phrase: try it in en-US. Still not ranked: put the old text back and stop changing titles until installs and ratings grow.

Before the test, add "tester exchange", "beta testing", "beta tester app for android" and "closed test" to `console/aso/keywords.toml`, so the scan tracks them.

## Outside Play

People type full questions into Google: "how to get 12 testers for google play for free", "google play closed testing requirements", "google play 12 testers exchange". Six guides on eazyverse.com answer these and link to the app, live since 12-20. Index check about 12-27. One web search for the first question on 12-25 did not show our guide.

## World research, 2026-12-25

689 autocomplete searches in 21 language and country pairs, then 98 local phrases scored. Demand as above.

| Market | Phrase | Demand | Page one | Ours |
|---|---|---|---|---|
| VN | test chéo (testing each other's apps) | 0.71 | 1K, 100, 1K, 10K, 100 installs | not shown, no Vietnamese listing |
| TR | test takası (test swap) | 0.71 | mostly unrelated apps, one 1K rival | not shown |
| EG, SA | تبادل مختبرين (tester exchange) | 0.86, 0.57 | 100, 1K, then unrelated apps | not in top 20 |
| KR | 테스트 품앗이, 테스터 품앗이 (test exchange) | 0.86 | 1K, 1K, then 10 to 100 | not shown, although our title has the second one |
| KR | 비공개테스트 (closed test, one word) | 1.0 | 1K to 10K | not in top 20 |
| BR | teste fechado | 0.57 | 100, 1K, 50K, 5, 10K | not in top 50 |
| FR | 12 testeurs, beta testeurs | 0.86, 0.57 | big six; 100 to 500K | not shown |
| PL, BD, IN | tester exchange | 0.57 in PL and BD, offered in IN | 100, 10 and unrelated in PL | not shown in PL and BD |

What it means:

1. All nine local listings, en-GB and en-IN are live (checked on the store pages). In KR, FR and BR the exact phrase is in our title and we are absent or last, while apps with 10 to 100 installs show. Text is not the only limit. Likely causes, not proven: few installs in that country, two thirds of installs removed, app only in English.
2. Spanish, German, Italian, Polish and Indonesian developers mostly type English phrases, with the same big apps on top. Chinese, Ukrainian, Thai, Persian and Hindi offered no useful local phrase.

Proposed changes, not applied:

| Listing | Now | Proposed title |
|---|---|---|
| en-GB | Get 12 Testers: TestTrack | 12 Tester Exchange: TestTrack |
| en-IN | Get 12 Testers: TestTrack | 12 Beta Testers: TestTrack |
| tr-TR | 12 Testçi, 14 Gün: TestTrack | Kapalı Test Takası: TestTrack |
| vi (new) | automatic translation | Test chéo Android: TestTrack |
| ar | keep, #1 for "12 مختبر" | keep; put "تبادل مختبرين" in the short description |
| ko-KR | keep | keep; put "테스트 품앗이" and "비공개테스트" in the short description |

en-US, pt-BR, fr-FR, ru-RU, ja-JP, es-419 and bn-BD stay as they are, as the comparison.

# TestTrack global keyword research, 2026-12

Made 2026-12-08 from `mkit aso research` in 21 markets (files `console/aso/research-<GL>-20261208.json`) and `mkit aso rank` the same evening. Rules: `mkit guide aso` and the "Don't" list in [aso-plan-2026-11.md](aso-plan-2026-11.md).

Nothing here is applied. The en-US listing stays as it is until checkpoint 2 (12-22). New languages are separate search indexes, so they do not disturb that test.

## What the research says

1. **English page one is the same in every country.** The same six apps hold it everywhere: "12 Testers - Testers Community" (50K+), two "12 Testers - Closed Test..." apps (10K+), "12 Testers" (5K to 10K), "12 Testers Closed Testing" (1K+), "12 Testers 14 Days - P..." (1K+) and TestCircle (1K+). Our place for "12 testers 14 days" is #7 to #17 in every market. More English markets add nothing new: the English text already reaches them.
2. **Local languages are where the gap is.** In BR, FR, RU, JP, KR, SA and EG a local-language phrase has high demand (0.71 to 0.93) and we do not show, or show far down, because we have no text in that language. In several of them small local apps own page one.
3. **Some markets search in English anyway.** MX, DE, ID and VN developers type "12 testers" and "12 testers 14 days". Their local phrases have no autocomplete demand (VN, ID) or are a competitor's name ("12 tester" in DE).
4. Local-language runs could not read install counts ("1 mil+", "1万+" and so on). Where a page-one app also appears in an English run, its count is taken from there. "?" means unknown and probably small.

## Findings by market

"Ours" is our position for "12 testers 14 days" in the 12-08 evening `aso rank` (English text). Also new in that scan: US "app testers" #14 and "20 testers" #15, GB "android testers" #16; US "12 testers" dropped out again. Demand is 0 to 1 from Play's autocomplete.

| Market | Searches in | Ours | Best local phrase (demand) | Our rank there | Page one for that phrase |
|---|---|---|---|---|---|
| US | English | 10 | (English plan phrases) | | the six apps above |
| BD | English | 17 | (English) | | same |
| IN | English | 15 | "beta tester app for android" (0.71) | none | BetaCircle 1K, TesterApp 5K, AppBeta 100 |
| GB | English | 11 | (English) | | same |
| PK, NG, PH, MY, AE | English | 12 to 14 | (English) | | same |
| SA, EG | Arabic and English | 11, 13 | "12 مختبر" (0.86), "مختبرين" (0.71) | none (EG: "مجتمع المختبرين" #25) | Peerbeta: 12 مختبر (?), 12 مختبرًا - اختبار مغلق (?), تبادل مختبرين (?) |
| BR | Portuguese and English | 11 | "12 testadores" (0.86), "teste fechado" (0.57) | #43, none | 12 Testadores (?), 12 Testers: Amigos (10), Teste Fechado (100) |
| KR | Korean and English | 13 | "테스터" (0.93), "비공개 테스트", "앱 테스터", "테스터 품앗이" (0.86 each) | none ("12명 테스터" #48) | Korean community apps: 테스터즈, 테스터링, 품앗이 apps (?) |
| JP | Japanese and English | 13 | "クローズドテスト" (0.86), "テスター" (0.86) | none | クローズドテスト募集 TestCrew (?), テスとも (?), 12人のテスター (?) |
| FR | French and English | 8 | "12 testeurs" (0.86), "beta testeurs" (0.57) | none | "12 testeurs" apps (?) next to the English six |
| RU | Russian and English | 11 | "12 тестировщиков" (0.86), "бета тест" (0.71) | #28 | 12 тестировщиков (?) next to the English six |
| TR | Turkish and English | 13 | "kapalı test" (0.57), "test uygulama" (0.71, mixed) | none | 12 Testçi Kapalı Test (?), TesterApp (?); four apps already have "12 Testçi" in their title |
| MX (es-419) | mostly English | 11 | "12 testers 14 dias" | #5 | 12 probadores (?) next to the English six |
| DE | mostly English | 7 | "12 tester" (0.86, a competitor's name) | none | 12 Tester apps |
| ID | English | 7 to 12 | none in Indonesian ("12 tester 14 hari" #43, demand 0) | | 12 Penguji (?) |
| VN | English | 9 | none in Vietnamese ("thử nghiệm kín" #21, demand 0) | | |

English phrases worth knowing beyond the plan's list: "beta testing" (0.71, weakest top 5 only 50 to 500 installs in most markets) and "testers community app" (0.57, weakest 100) score highest of the honest phrases in every English market. Both are already in the full description. "find testers" is #17 in SA. "beta tester app for android" is new in IN.

## Languages to add, in order

Ranked by expected reach: demand of the local phrase, how weak page one is, how many developers use the language, and installs we already see there.

1. **Arabic (ar)**: one listing serves SA, EG, AE and every other Arabic-language phone. 13 installs already come from SA, AE and EG. Two phrases with real demand, page one of small Arabic apps, and we are absent.
2. **Portuguese, Brazil (pt-BR)**: "12 testadores" has top demand and we are #43 with English text only; one page-one app has 10 installs. Brazil has a large Android developer base.
3. **Korean (ko-KR)**: the most active local market found. Four Korean phrases at 0.86 or more, and "테스터 품앗이" (tester exchange) describes exactly what we do.
4. **Japanese (ja-JP)**: "クローズドテスト" and "テスター" at 0.86, page one of small Japanese apps.
5. **Turkish (tr-TR)**: "kapalı test" at 0.57. Four rivals already localised their titles, which says Turkish listings bring installs there.
6. **French (fr-FR)**: "12 testeurs" at 0.86, we are absent. Also reaches French-language phones in North and West Africa.
7. **Russian (ru-RU)**: "12 тестировщиков" at 0.86, we are #28. Also reaches Russian-language phones outside Russia.
8. **Spanish, Latin America (es-419)**: developers search in English and we are already #5 for "12 testers 14 dias". Low effort, small gain: do it last.

Not now: German (searches in English; "12 tester" is a brand query), Indonesian and Vietnamese (no local demand), Hindi. English-speaking markets need no new listing; the en-GB and en-IN drafts from the plan cover the English test.

Stage it like the plan: add Arabic, pt-BR and Korean first, run `mkit aso rank` before and 2 weeks after, then the next three. Each new language needs a listing file, a `[store.locales]` entry and a release note in every later release (`mkit guide` store rules). Screenshots can stay English at first.

## Text per language

Every full description must say plainly that the app itself is in English (it has no translations). Otherwise people install, see English, and uninstall, and uninstalls hurt rank. Write each full description for a reader in that language, not as a word-for-word copy, with the same facts as en.md: 15-seat crews, daily opens with Android's usage records and a picture, missed-day rules, tix refunded in full, volunteers, private testers, the Circle, no purchases or ads, open source, not affiliated with Google, Google decides production access.

Titles are 30 characters at most, shorts 80. Counts below are Play characters.

| Lang | Title | Short description |
|---|---|---|
| ar | 12 مختبر، 14 يومًا: TestTrack (29) | مختبرين حقيقيين لتطبيقك: مجتمع اختبار مغلق يفتح فيه المطورون تطبيقاتهم يوميًا (77) |
| pt-BR | 12 Testadores: TestTrack (24) | Teste fechado no Google Play: tenha 12 testadores que abrem seu app todo dia. (77) |
| ko-KR | 비공개 테스트 테스터 품앗이: TestTrack (26) | 비공개 테스트 12명 테스터를 개발자끼리 모으는 앱 테스터 커뮤니티. 매일 서로의 앱을 엽니다. (53) |
| ja-JP | クローズドテスト 12人のテスター: TestTrack (28) | Google Playのクローズドテストに必要な12人のテスターを、開発者同士で集めるコミュニティ。 (50) |
| tr-TR | 12 Testçi, 14 Gün: TestTrack (28) | Kapalı test topluluğu: uygulamanızı her gün açan 12 testçi bulun. (65) |
| fr-FR | 12 Testeurs: TestTrack (22) | Test fermé Google Play : trouvez 12 testeurs qui ouvrent votre app chaque jour. (79) |
| ru-RU | 12 тестировщиков: TestTrack (27) | Закрытое тестирование Google Play: 12 тестировщиков открывают ваше приложение. (78) |
| es-419 | 12 Testers 14 Días: TestTrack (29) | Prueba cerrada en Google Play: consigue 12 testers que abren tu app cada día. (77) |

Phrases each full description carries, two or three times each, in normal sentences. Keep "12 testers 14 days" once in English too, since developers everywhere also type it.

| Lang | Phrases |
|---|---|
| ar | 12 مختبر, مختبرين, اختبار مغلق, مجتمع المختبرين, اختبار التطبيقات |
| pt-BR | 12 testadores, teste fechado, testadores para app, comunidade de testadores, testar app |
| ko-KR | 비공개 테스트, 앱 테스터, 테스터 품앗이, 테스터 모집, 12명 테스터 |
| ja-JP | クローズドテスト, テスター募集, 12人のテスター, アプリテスト |
| tr-TR | kapalı test, 12 testçi, test kullanıcısı, uygulama test, beta test |
| fr-FR | 12 testeurs, test fermé, beta testeurs, communauté de testeurs, testeurs application |
| ru-RU | 12 тестировщиков, закрытое тестирование, бета тест, тестирование приложений |
| es-419 | 12 testers 14 días, prueba cerrada, testers para app, comunidad de testers, beta testers |

Have a native speaker or the translator agent check each text before it goes live; the titles above use the exact phrases people type, which matters more than perfect grammar in Arabic ("12 مختبر" rather than "12 مختبرًا").

## English text

No change to the en-US title or short before 12-22 (plan rule 9). For the week 5 full description pass, the research supports one addition: "beta tester app for android" once, in a natural sentence (new in IN, weak page one). "beta testing" and "testers community app" are already there and remain the best honest English phrases.

## Reach outside the listing

1. **Bangla how-to on YouTube.** BD is about three quarters of our users. A short Bangla version of the how-to video ("12 testers 14 days" in the title, Play link in the description) reaches people who find answers on YouTube rather than in Play search.
2. **Invite link first in BD and IN.** Word of mouth already drives BD. The planned invite link (reward when the new person's first crew starts) does the most there.
3. **Answer where each country asks.** Reddit r/androiddev and r/developersIndia (English), r/brdev (Brazil), r/CodingTR (Turkey); Facebook and Telegram developer groups for Bangladesh and the Arabic countries; Qiita or Zenn for Japan; OKKY for Korea. One honest post or answer at a time, saying it is our app, as in the plan.
4. **A local "how to pass the closed test" article** on eazyverse.com in Japanese and Korean first. Developers there write and read these step-by-step posts, and they rank in Google web search for "クローズドテスト 12人" and "비공개 테스트 12명".
5. **Add local phrases to `[leads]`** for the languages that use Reddit ("12 testadores", "teste fechado", "12 testeurs"), so the Telegram feed shows those threads too.

## Next

1. Owner picks which languages to add (suggested: ar, pt-BR, ko-KR first).
2. Translator writes the full descriptions from en.md with the phrases above; writer checks tone.
3. Listing files and `[store.locales]` entries, then `mkit listing plan --text-only --locales <new>` on the owner's go. No apply without it.
4. `mkit aso rank` before and 2 weeks after; then the next three languages.

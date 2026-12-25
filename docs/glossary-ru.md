# Russian glossary

For the Play listing, app strings, emails and notifications in Russian. Checked 25 December 2026.
Goal: text a Russian speaking Android developer could have written, not a translation of the English.

**Evidence.** Rows marked "listing" are words already used in our Russian store page
([ru.md](../store/listing/ru.md)). Rows marked "Google" are seen in Google's Russian help. Rows marked
"our choice" are a judgment with no source found, and are the ones to show a native speaker first. "AOSP"
is Android's own Russian resources (Settings, SystemUI). We did not collect samples of how Russian developers talk in forums or chats.

Google writes "доступ к рабочей версии" for production access. Developers say "продакшен", and so does our
store page. We follow the developers, and use Google's words only when pointing at a label on Google's
screen.

## Terms

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| test each other's apps | тестировать приложения друг друга | "взаимное тестирование" (office noun) | listing |
| closed test, closed testing | закрытый тест; "закрытое тестирование" for Google's label | "клоуз тест" | listing, [Google][g1] |
| closed track | закрытый канал | "трек" | [Google][g2] |
| tester | тестировщик | "тестер" (chat only) | listing, [Google][g1] |
| 14 days in a row | 14 дней подряд | | listing |
| production access | доступ к продакшену; "в продакшене", "в проде" in short lines | "доступ к производству" | listing; Google says "доступ к рабочей версии" |
| developer | разработчик | "девелопер" | listing |
| app | приложение | "апп" | listing |
| crew (15 developers) | команда; "Команда %1$s" | "экипаж", "бригада" | listing |
| seat | место; "свободно 3 места" | "слот" | listing |
| take a seat | Занять место | | our choice |
| lobby | Лобби | "зал ожидания" | our choice |
| run (a crew's 14 days) | круг; "Ваш круг пройден" for "your nights are done" | "забег" | listing |
| night (one of the 14) | день; "ночью" only for a start at midnight: "старт сегодня ночью" | "ночь" (reads as after midnight, and people open apps by day). The store page still says "ночь" | our choice |
| nightly round of opening apps | прогон; only where a word is needed: "Отменить прогон" | "обход" (a bypass, to a developer), "круг" (that is the run). The store page still says "круг" here | our choice |
| crew tabs: Open, Lobby, Run, Record | Набор, Лобби, Круг, Архив | "Открытые" (too long), "Идут" (a verb among nouns) | our choice |
| nightly guide | Памятка | "Гид" | our choice |
| Record (finished runs) | Архив | "Запись" (audio), "Рекорд" (best score). The store page quotes "Record" | our choice |
| Circle | Circle | "Круг" (that is the run) | listing |
| tix | tix, never declined: "1 tix", "20 tix" | "тиксы", "билеты", "монеты" | listing |
| volunteer | волонтёр | "доброволец" | listing |
| private tester | личный тестировщик | "приватный тестер" | listing |
| feedback, review | отзыв | "фидбек" (chat only) | listing |
| private feedback (Play) | личный отзыв | | [Google][g1] |
| reviewer | тестировщик | "ревьюер", "рецензент" (books, papers) | our choice |
| accept / refuse | принять / отклонить | "одобрить" is fine in running text | our choice |
| dispute | спор; "Спор решён в пользу разработчика" for "sided with" | "диспут" (debate) | listing |
| refused and upheld | Отклонён окончательно | "спор проигран" (does not say who lost) | our choice |
| given up (a review) | Отменён | | our choice |
| TestTrack team | поддержка TestTrack, verb in the feminine singular: "поддержка TestTrack решила"; "мы" where we speak | "команда TestTrack" (команда means a crew here), "модераторы" (sounds like a forum). The store page says "наша команда" | our choice |
| report (an app, a message) | жалоба; Пожаловаться | "репорт" | listing |
| withdraw (a report) | отозвать | | our choice |
| stake | залог | "ставка" (betting) | our choice |
| held tix | tix удерживаются | | our choice |
| down tonight | Сегодня не работает; button "Отметить", chip "Отмечено" | "Пауза на сегодня" (does not say the app is broken) | our choice |
| miss, missed day | пропуск, пропущенный день | "прогул" | listing |
| let off | не в счёт | "прощено" (sounds like guilt) | our choice |
| kept / short night | полный / неполный день | "закрытая ночь" | our choice |
| has a sign-in | есть логин | "есть вход" (an entrance) | our choice |
| out (of a run) | выбыло (приложение), "вы выбываете" | | our choice |
| after a day | через сутки | "через день" (every other day) | our choice |
| live app | в продакшене, в проде | "живое приложение" | our choice |
| feedback for tix | отзывы за tix | | our choice |

## Phone and Play labels

| English | Use | Note |
|---|---|---|
| usage access | доступ к данным об использовании | AOSP Settings: "Доступ к данным об использовании" |
| display over other apps | Поверх других приложений | AOSP Settings |
| screen sharing prompt | Показать экран, Начать | AOSP SystemUI. In running text: "показ экрана" |
| Testing and release, Closed testing, Testers, Google Groups | Тестирование и выпуск, Закрытое тестирование, Тестировщики, Google Группы | [Google][g2] |
| Countries/regions | Страны/регионы | [Google][g3], with the slash |
| Device catalog, Excluded devices | Каталог устройств, Исключенные устройства | [Google][g4] |
| Sign-in details (was App access) | Учетные данные | [Google][g5], written with "е" |
| Apply for production access | Подать заявку, доступ к рабочей версии | [Google][g1] |
| Join group | Вступить в группу, then Присоединиться к группе | [Google][g6] |
| Private feedback to developer, Write feedback | Личный отзыв для разработчика, Оставить отзыв | [Google][g7] |
| Write a review, Edit your review | Напишите отзыв, Изменить отзыв | [Google][g8] |
| Become a tester | Стать тестировщиком | seen only in a search result for a Google page, check on a phone |
| Continue with Google | Продолжить с аккаунтом Google | from memory. Google's help only showed "Войти через Google" |

## Voice

- **Address:** "вы", lower case, as in the store page. Never "ты".
- **Never show a person's gender.** No "вы вышел" and no "выбыл(а)". Use the plural past after "вы", or
  rephrase.
- **Names and app names** stay in the nominative: "%1$s: мест нет", "приложение %1$s".
- **A crew name** arrives as "Команда 06", so never "в команде %1$s" ("в команде Команда 06"). Put it first
  with a colon, or in brackets.
- **Buttons:** infinitive, one to three words, no full stop: "Занять место", "Открыть все".
- **Instructions:** imperative: "Установите из Google Play".
- **Errors:** what happened, then what to do. No "Упс".
- **No em dashes.** Where Russian would put a dash between subject and noun, rephrase. A range of dates
  takes an en dash.
- **Plurals:** one, few, many, other. "one" also covers 21, 31 and 101, so it always keeps the number.
- **Dates and times:** 24 hour clock. Avoid a weekday inside a sentence (its case changes); use a colon:
  "Открытие: %1$s".
- **ё** is written where it belongs (волонтёр, отчёт).

## Ten lines, natural against literal

| English | Natural | Stiff, do not use |
|---|---|---|
| Developers test each other's apps. | Разработчики тестируют приложения друг друга. | Разработчики выполняют взаимное тестирование приложений. |
| Need 12 testers for 14 days? | Нужны 12 тестировщиков на 14 дней? | Вы нуждаетесь в 12 тестировщиках в течение 14 дней? |
| 3 seats left. | Свободно 3 места. | 3 места остались доступными. |
| 5 apps left today. | Осталось 5 приложений сегодня. | 5 приложений являются оставшимися. |
| Check your connection and try again. | Проверьте интернет и попробуйте ещё раз. | Пожалуйста, проверьте ваше соединение и повторите попытку снова. |
| Your review was accepted. | Ваш отзыв принят. | Ваш обзор был одобрен. |
| Can't install it? Report it. | Не устанавливается? Пожалуйтесь. | Не можете установить это? Сообщите об этом. |
| That doesn't count against you. | Вам в минус это не пойдёт. | Это не будет засчитано против вас. |
| Take a seat | Занять место | Взять сиденье |
| Google decides production access. | Доступ к продакшену решает Google. | Google принимает решения о доступе к производству. |

## Store title

"12 тестировщиков: TestTrack", as it is in [ru.md](../store/listing/ru.md). No change here.

## Sources

- [Google: testing requirements for new personal accounts, Russian][g1]
- [Google: set up a test, Russian][g2]
- [Countries][g3], [device catalog][g4], [sign-in details][g5], [joining a group][g6], [private feedback][g7],
  [reviews][g8]
- Android source, Settings and SystemUI, values-ru
- Our own Russian store page and release notes

[g1]: https://support.google.com/googleplay/android-developer/answer/14151465?hl=ru
[g2]: https://support.google.com/googleplay/android-developer/answer/9845334?hl=ru
[g3]: https://support.google.com/googleplay/android-developer/answer/7550024?hl=ru
[g4]: https://support.google.com/googleplay/android-developer/answer/7353455?hl=ru
[g5]: https://support.google.com/googleplay/android-developer/answer/9859455?hl=ru
[g6]: https://support.google.com/groups/answer/1067205?hl=ru
[g7]: https://support.google.com/googleplay/answer/7003180?hl=ru
[g8]: https://support.google.com/googleplay/answer/4346705?hl=ru

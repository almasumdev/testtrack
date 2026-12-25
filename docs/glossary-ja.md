# Japanese glossary and voice

For the store listing, the app strings, notifications and mail. Written 2026-12-25.
"House choice" means no outside source settles it: it is our pick for this app.

The app is in English today. While that is true, a text that points at something on screen keeps the
English label (「Open all」, 「Record」, 「Circle」). Use the Japanese labels below once the app is translated.

## Terms

### Google Play and Android

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| closed test | クローズドテスト | クローズド テスト with a space: only Google's own style. 非公開テスト: nobody searches for it | [Play Help][req], [Qiita][q-nap] |
| tester | テスター | 試験者, 検査者: laboratory or factory words. テスターさん is friendly in a chat, too casual for the UI | [Play Help][req] |
| recruit testers | テスター募集, テスターを集める | テスターを獲得する: sounds like sales | [Play Help][req], [Qiita][q-oms] |
| test each other's apps | 相互テスト, お互いのアプリをテストし合う | テスト交換: understood, but not the usual phrase | [note][n-goat], [Zenn][z-mutual] |
| opt in | オプトインする for the requirement, テストに参加する for the action | 選択参加, 同意する: not what Play says | [Play Help][req], [Play Help, tests][tracks] |
| 14 days in a row | 14日間連続 | 14連続日, 14日連続で参加した: stiff | [Play Help][req] |
| production access | 製品版へのアクセス. Applying: 製品版へのアクセスを申請する | 本番環境へのアクセス in body text: the help page says it once, as the name of the button, and 製品版 everywhere else. Use it only to quote the button 「本番環境へのアクセスを申請」 | [Play Help][req], [Qiita][q-kazu] |
| Play Console | Play Console (first time: Google Play Console) | プレイコンソール, プレイ・コンソール | [Play Help][req] |
| personal developer account | 個人用デベロッパーアカウント | 個人の開発者アカウント: a literal version of the Play term | [Play Help][req] |
| developer | 開発者. デベロッパー only when quoting a Google label (「デベロッパーへの非公開のフィードバック」) | デベロッパー in our own text: Google's word, people on Zenn and Qiita write 開発者同士 | [Zenn][z-mutual] |
| indie developer | 個人開発者 | インディー開発者: mostly means game makers | [note][n-comm] |
| install | インストール, インストールする | 導入する: company IT word | [Play Help, tests][tracks] |
| usage access permission | 「使用状況へのアクセス」の許可 (the exact name on the phone) | 使用履歴へのアクセス, 利用状況アクセス: the user cannot find these in Settings | [Android Settings, ja][aosp-set] |
| screen sharing | 画面共有, 画面を共有 | スクリーンシェア | [Android SystemUI, ja][aosp-sys] |
| screenshot | スクリーンショット, counted in 枚 | 写真: means a camera picture and sounds like we use the camera. スクショ: chat only. 画像 is fine for the stored file | [Android SystemUI, ja][aosp-sys] |
| notification | 通知 | お知らせ as the name of the feature: that means news. お知らせします as a verb is fine | House choice |
| settings | 設定 | セッティング | House choice |

### TestTrack words

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| crew | クルー. First time in a text: 15人1組のクルー | グループ: clashes with the Google Group testers join. 乗組員, 班: wrong picture | House choice |
| seat | 枠 (参加枠, 残り3枠, 枠が埋まる) | 席, 座席: a chair in a theatre or on a train | House choice |
| take a seat | クルーに参加する | 席を取る, 着席する | House choice |
| lobby | ロビー (known from online games). Status: メンバー募集中 | 待合室: a clinic | House choice |
| volunteer | ボランティア, ボランティアとして参加する | 志願者: army or exam word | House choice |
| private tester | 招待テスター, the testing itself 招待テスト. Explain once: 招待した人だけが、好きなときにアプリを開く | 専属テスター: sounds like a paid contract. 非公開のテスター: a tester who hides. 知り合いテスター: not always true | House choice |
| tix | tix, always small Latin letters. First time: アプリ内ポイント「tix」. 20 tix | チケット: reads as an event ticket. クレジット: reads as a credit card | House choice |
| earn tix | tixをもらう, tixを貯める | 稼ぐ: sounds like money, and tix are not money | House choice |
| Circle | Circle, as a name. First time: フィードバックを頼める「Circle」 | サークル: a student club | House choice |
| feedback | フィードバック, counted in 件 | ご意見: a company's complaint box. 感想: only a feeling | [Play Help][req], [Zenn][z-mutual] |
| review (feedback in the app) | フィードバック | レビュー for this: people think of a store review | House choice |
| review (on Google Play) | Google Playのレビュー | 口コミ: restaurants and shops | House choice |
| review (check it), verb | 確認する | 審査する: Google does that | House choice |
| approve, accept | 承認する, 承認済み | 受諾する, 受け入れる: stiff | [Play Help, policy][policy] |
| refuse | 却下する, 却下 | 拒否: that is for permissions and blocked people. 否承認: Google's own word, looks like a typing error | House choice, see Unsure |
| send back to its owner | 差し戻す | 返却する: a library book | House choice |
| dispute | 異議を申し立てる, 異議申し立て. Always add 運営が判断します | 紛争, 争議: legal or labour fight. 論争: a debate | House choice |
| warning | 警告 | ワーニング: build logs. 注意 is weaker, use it for tips | [Play Help, policy][policy] |
| missed day | 未達成. 未達成の日, 2日続けて未達成 | ミスした日: made a mistake. 逃した日, 失われた日: literal | House choice |
| day, night | 日 for both: 3日目, 14日間, 毎日. tonight = 今日, because the day ends at local midnight. 夜 only for the 8 pm reminder and for a crew's start (今夜開始, 満員になった日の夜、午前0時) | 今夜 for the day's work, 晩, 夜目. 満員になった日の午前0時: reads as the midnight already past | House choice |
| streak | 連続達成, 5日連続 | ストリーク: known to few. 連勝: winning games | House choice |
| finish a crew | 終了. Every day done: 14日間達成 | 完走 only as praise, not as a status | House choice |
| drop out | 途中で抜ける, short label 離脱. Removed by the rule: クルーから外れる, short label 除外 | ドロップアウト: leaving school. 脱落: harsh. 脱退: only for leaving by choice, wrong for being removed | [Qiita][q-nap] |
| open an app | アプリを開く for buttons and steps, 起動する for the fact that it was opened (毎日起動) | 立ち上げる: also means to start a project | [Qiita][q-oms], [Zenn][z-comm] |
| Open all | すべて開く (while the app is English: 「Open all」) | 全部オープン | House choice |
| record | 記録. The tab: 記録 (while the app is English: 「Record」) | レコード: vinyl or a database row. 録画, 録音: capture | House choice |
| invite | 招待, 招待する, 招待リンク | お誘い: a party | [Play Help][req] |
| member | メンバー | 会員: a paid club | [note][n-comm] |
| team (TestTrack's) | 運営 | 私たちのチーム, 当社: literal, or a big company | [note][n-comm] (運営方針) |
| team (a developer's) | チーム | | House choice |
| retry | 再試行 on the button | リトライ: developers only. やり直す: may sound like starting over | [Android Settings, ja][aosp-set] |
| test logins | テスト用のログイン情報 | テストログイン: reads as trying to log in | House choice |

## Terms added with the app strings

All house choices unless noted.

| English | Use | Note |
|---|---|---|
| tabs Open, Lobby, Run, Record | 募集中, ロビー, 進行中, 記録 | |
| Open all, Run all | すべて開く | one word for both |
| ready review | 文例 | a text the owner writes for testers |
| slot (review) | 枠 | same as seat |
| let off | 免除 | |
| down tonight | 今日は停止 | |
| round (nightly opening) | 起動 | no separate noun |
| no penalty (nothing counts against you) | ペナルティはありません | |
| Play review (public) | レビュー | in-app feedback and closed tests stay フィードバック |
| review steps (four chips) | 入れる, 使う, 書く, 送る | four verbs; no 入手, 意見 or 証拠 |
| written, detailed feedback (the level asked for) | コメント付き, 詳しいコメント; tiles 星のみ, コメント, 詳しく | not 記述フィードバック; the whole thing stays フィードバック |
| waiting to start | 開始待ち | |
| slot goes back | 枠は解放されました; open to others: ほかの人に開放 | |
| Private feedback on Play | heading 「デベロッパーへの非公開のフィードバック」, button 「フィードバックを入力」, then 「投稿」 | [Play Help, early access][beta] |
| Edit your review | 「レビューを編集」 | [Play Help, reviews][rate] |
| Play Console names, in quotes as shown | 「クローズド テスト」, 「トラックを管理」, 「テスター」, 「Google グループ」, 「国 / 地域」, 「デバイス カタログ」, App access is now 「ログインの詳細」 | [tests][tracks], [countries][countries], [devices][devices], [review][access] |
| Join group | 「グループに参加」 | [Groups Help][groups] |

## Voice

**One politeness level: です・ます.** Everywhere: listing, screens, notifications, mail. No だ・である in
running text and no heavy keigo (させていただきます, 賜る, 〜くださいませ). We are developers talking to developers, politely.

- **Leave out あなた.** Japanese drops it. Use it only when the text must separate your app from theirs
  (あなたのアプリだけ). 自分の is often better.
- **Leave out 私たち and 当社.** Say 運営 for the people and TestTrack for the app.
- **People do things, not the app or the test.** 14日間達成すると、tixが戻ります, not クルーがtixを返します.
- **No exclamation marks** except one for finishing a crew.
- **Say the rule, then the result.** 3個以上開かなかった日は未達成になります.

### Buttons

- Short: a noun or the plain verb, no です・ます, no full stop. 参加する, 承認する, すべて開く, 再試行, 閉じる, キャンセル.
- The button repeats the verb of the question: 「クルーから抜けますか？」 has 抜ける and キャンセル, never はい and いいえ.
- Page names and tabs are nouns: 設定, 記録, ロビー.

### Errors

- What happened, then what to do. Two short sentences: 読み込めませんでした。もう一度お試しください。
- 〜できませんでした, not 〜に失敗しました. No エラーが発生しました alone: it says nothing.
- No 申し訳ございません for small things. Never blame the person: tixが足りません, not tixを持っていません.

### Counters

| Thing | Counter | Example |
|---|---|---|
| people | 人 | 12人のテスター, 15人1組 |
| apps | 個 (つ up to nine in soft text) | 14個のアプリ, 1人1つ |
| seats | 枠 | 残り3枠 |
| crews | 組 | 募集中のクルー 2組 |
| feedback, reports, notifications | 件 | 報告2件 |
| screenshots | 枚 | スクリーンショット1枚 |
| length, position | 日間, 日目 | 14日間, 9日目 |
| times | 回 | 1日1回 |
| tix | none | 20 tix |

名 for people is for forms and events. Use 人 everywhere, also because people search for 12人.

### Spacing and punctuation

- **No space between Latin and Japanese**: Google Playのテスト, 12人. Google's help pages do put one; the
  [JTF style guide][jtf] does not, and neither do we. Two exceptions: inside English names
  (Play Console) and between a number and tix (20 tix).
- Full-width 、 。 （ ） 「 」 ： ？. Numbers and Latin letters are half-width.
- After ？ inside a paragraph, one full-width space.
- 「」 around screen labels and settings names. No “ ” and no italics.
- ・ between short nouns if needed. Bullets in the Play listing stay •.
- No em dashes. Split the sentence instead. Ranges: 1～3日 in text.
- No comma chain: more than two 、 in one sentence usually means two sentences.
- Katakana with the long mark: ユーザー, サーバー, デベロッパー, メンバー.

### Numbers and dates

- Half-width digits: 14日間, 2回. Words that are not counts stay in kanji: 一度, 一緒.
- Thousands with a comma: 1,000人.
- Date: 12月25日, with year 2026年12月25日, with weekday 12月25日（金）. Tables: 2026/12/25.
- Time on screens: 24 hours, 20:00. In sentences: 午前0時, 夜8時. Midnight is 午前0時, never 深夜12時.
- Time left: 残り1日4時間. Ago: 3時間前.

## Ten lines, natural against stiff

| # | English | Natural | Stiff, do not write |
|---|---|---|---|
| 1 | Get 12 testers who really open your app | 実際にアプリを起動してくれるテスターが12人集まります。 | あなたのアプリを本当に開く12人のテスターを得てください。 |
| 2 | 3 seats left | 残り3枠 | 3つの席が残っています |
| 3 | One missed day is a warning. Two in a row and your app leaves the crew. | 未達成が1日なら警告、2日続くとアプリがクルーから外れます。 | 1つの逃した日は警告です。連続2回であなたのアプリはクルーを去ります。 |
| 4 | Every open is proven, not by a button anyone can tap | 起動したかどうかは自己申告ではなく、記録で確認します。 | すべてのオープンは、誰でもタップできるボタンではなく証明されます。 |
| 5 | 4 apps left to open tonight | 今日はあと4個のアプリが残っています。 | 今夜開くべき4つのアプリが残されています。 |
| 6 | Your review was refused. The team will decide. | フィードバックが却下されました。運営が内容を確認して判断します。 | あなたのレビューは拒否されました。チームが決定するでしょう。 |
| 7 | You need 30 more tix | tixがあと30足りません。 | あなたはさらに30のtixを必要とします。 |
| 8 | Couldn't send the picture. Try again. | スクリーンショットを送信できませんでした。もう一度お試しください。 | その写真は送られることができませんでした。再び試してください。 |
| 9 | Your crew starts at midnight, your time | クルーは今夜0時にスタートします。 | あなたのクルーはあなたの時間の真夜中に始まります。 |
| 10 | Allow usage access so TestTrack can time each app you test | テストするアプリの利用時間を測るため、「使用状況へのアクセス」を許可してください。 | TestTrackがあなたがテストする各アプリの時間を計れるように使用アクセスを許可してください。 |

## Unsure, ask a native developer

- **招待テスター**: clear with its one-line explanation; does it read as a role on its own?
- **文例**: common for texts to copy and adapt; some may expect テンプレート.
- **却下**: correct and short, a little cold between two members. Softer: 承認しない.
- **クルー**: easy to understand, but it was not a word we saw in the articles read for this file. That is why 15人1組 comes with it.
- **未達成**: right for a goal not reached. Some may prefer 未完了.

[req]: https://support.google.com/googleplay/android-developer/answer/14151465?hl=ja
[tracks]: https://support.google.com/googleplay/android-developer/answer/9845334?hl=ja
[policy]: https://support.google.com/googleplay/android-developer/answer/9899234?hl=ja
[q-nap]: https://qiita.com/naporidon/items/9c9b1c9df85ff317305c
[q-kazu]: https://qiita.com/kazukichi_0914/items/c28401f5435219d13dc6
[q-oms]: https://qiita.com/omsllc/items/5cd1a54c6020fe8adac9
[n-goat]: https://note.com/bulegoat/n/nf02f5a4ace2c
[n-comm]: https://note.com/androidclosed_jp
[z-mutual]: https://zenn.dev/android_tester/articles/aa6ba962d51ef3
[z-comm]: https://zenn.dev/bruno5239/articles/012d0e8788f6af
[aosp-set]: https://android.googlesource.com/platform/packages/apps/Settings/+/refs/heads/main/res/values-ja/strings.xml
[aosp-sys]: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/res/values-ja/strings.xml
[jtf]: https://www.jtf.jp/pdf/jtf_style_guide.pdf
[beta]: https://support.google.com/googleplay/answer/7003180?hl=ja
[rate]: https://support.google.com/googleplay/answer/4346705?hl=ja
[countries]: https://support.google.com/googleplay/android-developer/answer/7550024?hl=ja
[devices]: https://support.google.com/googleplay/android-developer/answer/7353455?hl=ja
[access]: https://support.google.com/googleplay/android-developer/answer/9859455?hl=ja
[groups]: https://support.google.com/groups/answer/1067205?hl=ja

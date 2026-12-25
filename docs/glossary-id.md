# Indonesian glossary

For the Play listing, app strings, emails and notifications in Indonesian. Checked 25 December 2026.
Goal: text an Indonesian Android developer could have written, not a translation of the English.

**Evidence.** Rows with a source are words seen in that source. Rows marked "our choice" are a judgment
with no source found, and are the ones to show a native speaker first. We found few personal posts by
Indonesian developers: forums and social networks were mostly closed to our search. The best samples of
real speech are the Indonesian reviews of apps like ours on Play.

Two registers exist. Google writes "pengujian tertutup", "penguji", "ikut serta", "masukan" and "Anda".
Developers and local services write "closed testing", "tester", "opt-in", "feedback". On Play in Indonesia,
search suggestions exist for "12 tester", "12 testers 14 days", "closed testing" and "tester aplikasi",
and there are none for "12 penguji", "uji tertutup", "tukar tester", "saling test" or "cari tester"
(checked 25 December 2026). We follow the developers, and use Google's words only when pointing at a label on Google's
screen.

## Terms

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| test each other's apps | saling test aplikasi | "menguji aplikasi satu sama lain" (long, translated), "pertukaran pengujian" (office noun). "Tukar tester" is understood but sounds like trading people; "barter tester" was not found in use | "dev saling bantu dalam test aplikasi", "bertukar uji coba aplikasi": [Play reviews][rev1], [Play reviews][rev2]. "saling menguji": [service][ctp]. The exact words "saling test" are our choice |
| closed test, closed testing | closed testing; "closed test" for one run of it | "tes tertutup", "uji tertutup" (translated). "Pengujian tertutup" only for Google's label | [local service][jtg], [Google][g1] |
| test (verb) | test, coba; "aplikasi yang kamu test" | "menguji" (formal, exam or lab). "Tes" is the dictionary spelling; we keep "test" everywhere so there is one spelling | [Play reviews][rev2] |
| tester | tester, no plural s: "12 tester" | "penguji" (Google's word, also an exam examiner), "testers" inside a sentence | [local service][jtg], [Play reviews][rev2], [Google][g1] |
| opt in | ikut test; "opt-in" and "link opt-in" for the Play step | "memilih untuk ikut serta" (translated). "Ikut serta" is Google's label | [local service][jtg], [Google][g1] |
| 14 days in a row | 14 hari berturut-turut | "14 hari dalam satu baris" (literal) | [service][tr] |
| production access | akses produksi; "mengajukan akses produksi" | "akses pabrik" and other literal forms. "Akses Production" is also heard and fine in chat | [Google][g1], [local service][jtg] |
| personal developer account | akun developer personal | "akun pengembang pribadi". Google writes "akun developer pribadi", others "perorangan (personal)" | [Google][g1], [local service][jtg] |
| Play Console | Play Console | "Konsol Play" (Google's help pages only) | [Google][g1], [local service][jtg] |
| developer | developer; "dev" in casual lines | "pengembang" (also a housing developer) | [Google][g1], [Play reviews][rev2] |
| app | aplikasi | "apl" (Android's own short form, nobody says it). "App" is fine in chat | [Play reviews][rev2] |
| crew (15 developers) | crew; first time "crew berisi 15 developer" | "kru" (ship, film or cabin crew), "awak". "Grup" would be mixed up with Google Group | our choice |
| seat | tempat; "masih ada 3 tempat" | "slot": natural to say, but tied to online gambling in Indonesia, so keep it out of store text and notifications. "Kursi" (furniture, or a seat in parliament) | our choice |
| take a seat | Gabung crew | "Ambil kursi" | our choice |
| lobby | lobby; "Tunggu di lobby" | "lobi" (hotel lobby, or political lobbying), "ruang tunggu" (clinic, airport) | our choice, common in online games |
| volunteer | volunteer; verb "jadi volunteer" | "relawan" (disaster relief, election campaigns), "sukarelawan" (long and formal) | our choice |
| private tester | tester privat | "tester pribadi" (reads as my personal tester), "penguji swasta" (private sector) | our choice |
| tix | tix, lower case, no plural: "20 tix". Explain once: "poin di dalam TestTrack" | "tiket" (tickets), "kredit" (sounds like a loan or instalments), "koin" (crypto, games) | "poin" for in-app credit: [Play reviews][rev1]. Other services do write "kredit": [service][ctp] |
| earn tix | dapat, kumpulkan | "hasilkan" (sounds like earning money) | "kumpulkan": [service][tc] |
| Circle | Circle | "Lingkaran" (the shape) | our choice, product name |
| feedback | feedback | "umpan balik" (textbook). "Masukan" is Google's word, natural too, and fine to avoid repeating | [service][tc], [Google][g1] |
| review (on Play) | ulasan; "tulis ulasan" | "tinjauan" (a study). "Review" is fine in chat | [Play reviews][rev1], [Google][g2] |
| review (checking an app or feedback) | cek; "sedang dicek" | "ditinjau" in our own voice (Google's formal word), "ulasan" (reads as a star rating) | our choice |
| approve | setujui; "disetujui" | "mengesahkan" (laws and documents). "Di-approve" is common speech, fine in chat | "di approve": [Play reviews][rev1] |
| refuse | tolak; "ditolak" | "menyangkal" (to deny a charge) | our choice |
| dispute | ajukan keberatan; the team "memutuskan" | "sengketa" (land and court cases), "perselisihan" (a quarrel). "Banding" only for appealing a decision already made | our choice |
| warning | peringatan; "kamu dapat peringatan" | "awas", "teguran" (a boss telling you off) | our choice |
| missed day | hari bolong; verb "bolong sehari" | "hari yang hilang" (a lost day), "melewatkan hari" (literal) | "hari kosong" and "terlewat" elsewhere: [service][ctp], [service][tr]. "Bolong" is our choice |
| streak | streak; "streak 14 hari" | "coretan" (a mark), "rekor" (a record), "rangkaian hari" (stiff) | our choice |
| day, night | hari for counting, "hari ini" for what is left to do; "malam" only for the evening reminder | "malam" for counting ("14 malam" sounds like a hotel stay) | our choice; day counts: [service][tr] |
| midnight | tengah malam; "00.00" with a clock time | "jam 12" alone (noon or midnight?) | our choice |
| open an app | buka aplikasi | "luncurkan aplikasi" (to launch a product) | [service][tr] |
| Open all | Buka semua. While the app is in English, quote "Open all" | "Buka seluruhnya" | our choice |
| install | install; "di-install", button "Install" | "pasang" (understood, used by some services). "Instal" is the dictionary and Google spelling, correct but less used by developers | "bukan install": [service][tcb]; "menginstal": [Google][g2]; "memasang": [local service][jtg] |
| uninstall | uninstall, hapus aplikasi | "copot pemasangan" (Android's label, never spoken) | our choice |
| screenshot | screenshot; "ambil screenshot" | "tangkapan layar" (formal), "gambar" (any picture), "foto" (a camera photo) | [Android][sysui], [local service][clo] |
| usage access permission | izin akses penggunaan | "izin pemakaian" (permission to use something). Phone makers may word the page differently | [Android][aosp] |
| share your screen | berbagi layar; Android's button is "Bagikan layar" | "transmisikan layar" (casting to a TV) | [Android][sysui] |
| notification | notifikasi; "notif" in chat | "pemberitahuan" (a formal notice) | [Android][aosp] |
| Record (finished runs) | Riwayat. While the app is in English, quote "Record" | "Rekor" (best score), "Rekaman" (audio or video) | our choice |
| invite | undang; button "Undang developer", noun "undangan" | "ajakan" for a link | our choice |
| member | anggota | "member" (fine in chat, also a shop card holder) | our choice |
| team (TestTrack) | tim TestTrack, tim kami | "regu" (school or rescue squad) | our choice |
| retry | Coba lagi | "Ulangi" (start over from the beginning) | [Android][aosp] |
| settings | Pengaturan; "Setelan" when pointing at Android's own page | "Setting" on a screen (fine in speech) | "Setelan": [Android][aosp], [Google][g3]. "Pengaturan" is our choice |
| report an app | laporkan; "lapor tidak bisa di-install" | "adukan" (complain to the police or a ministry) | our choice |

## Added with the app strings

The words for our own ideas are our choice. The Google and Android labels at the end were checked on Google's
Indonesian pages on 25 December 2026, except where the note says otherwise.

| English | Use | Note |
|---|---|---|
| run (a crew's 14 days) | masa test; "test" in short lines | "Left the run": "keluar dari test" |
| night (counting) | hari, "hari ke-4" | "tonight": "hari ini"; "malam ini" only for a start time |
| owed (apps) | wajib, "aplikasi wajib" | "not owed": "tidak wajib" |
| miss, missed day | bolong, hari bolong | |
| down (app marked for a day) | down, "Down hari ini" | developers say it |
| let off | dibebaskan | |
| kept / short night | penuh / kurang | |
| slot (a review place) | kuota | never "slot", and never for a crew seat, which is "tempat" |
| withdraw a report | cabut laporan | "tarik" is not used |
| take an app out of a crew | keluarkan | "tarik" is not used |
| an open (one time an app is opened) | test kamu, or the verb "membuka" | not "bukaan" (an opening, or a stage of labour) |
| picture of an app | screenshot | "gambar" only for chat pictures, icons and general uploads |
| perfect run | test sempurna | not "tanpa bolong": one app left unopened is no missed day, yet the tix are kept |
| nothing counts against you | tidak ada yang merugikan kamu | not "dihitung melawan kamu" (literal), and not "tidak dihitung bolong" (promises less) |
| your nights are done | hari test kamu sudah selesai | |
| standings | Peringkat, papan peringkat | not "Klasemen" (a football league table) |
| the team sided with X | tim setuju dengan X | not "memihak" (sounds biased) |
| request (for feedback) | permintaan | |
| review (the job in Circle) | review | "ulasan" only for the public one on Play |
| ready review | teks siap pakai | |
| half pay | bayaran separuh | "separuh" alone only on the narrow ticket |
| appeal | banding ("banding masih diproses") | asking is "minta dikembalikan" |
| held tix | tix ditahan | |
| record / My apps / You (tabs) | Riwayat / Aplikasiku / Profil | crew tabs: Terbuka, Lobby, Berjalan, Riwayat |
| sign in / sign out | login / logout | |
| screenshot as a button or chip | screenshot, "Screenshot" on the narrow tile | not "SS" |
| Closed testing, Testers, Google Groups | Pengujian tertutup, Penguji, Google Grup | Play Console: [set up a test][g2]. Not "Grup Google" |
| Countries/regions | Negara/wilayah | Play Console: [distribution][g4] |
| Device catalog | Katalog perangkat | Play Console: [device catalog][g5] |
| App access | Detail login | Play Console's present name for it: [app content][g6] |
| Join group | Gabung ke grup | Google Groups: [join a group][g7] |
| Send private feedback | section "Masukan pribadi untuk developer", button "Tulis masukan" | Play: [beta apps][g8] |
| Write a review, Edit your review | Tulis ulasan, Edit ulasan | Play: [ratings][g9] |
| Install (Play's button) | Instal | Play: [beta apps][g8]. Our own button is "Install" |
| Continue with Google | Lanjutkan dengan Google | [Google sign-in branding][g10] |
| Display over other apps | Tampilkan di atas aplikasi lain | [Android][aosp] |
| Stuck on pending (Play) | Tertunda | not confirmed, needs a look on a phone |

## Voice

- **Address:** always "kamu", lower case, in the listing, app, emails and notifications. Google and paid
  tester services write "Anda"; the free groups where developers help each other write "kamu"
  ([one][ctp], [two][tr]), and that is what we are. Never mix the two. No "lo/gue" (Jakarta slang), no
  "gan", "mas" or "kak" (they guess age or gender).
- **Drop "kamu" when it is clear.** "Cek koneksi, lalu coba lagi", not "Kamu harus mengecek koneksi kamu".
- **"Aplikasi kamu"**, not "aplikasimu" in one line and "aplikasi kamu" in the next.
- **Tone:** relaxed but correct. "Tapi", "kalau", "susah" and "dapat" are fine. "Gak", "nggak", "udah"
  and "banget" are not. "Buat" and "lagi" (for "sedang") at most in an opening line.
- **Buttons:** the bare verb first, one to three words, no "silakan", no full stop: "Gabung crew",
  "Buka semua", "Kirim feedback", "Setujui", "Tolak", "Coba lagi", "Nanti saja".
- **Errors:** what happened, then what to do. "Belum terkirim. Cek koneksi, lalu coba lagi." Prefer
  "belum" to "gagal" when trying again can work. No "Ups", no "Mohon maaf atas ketidaknyamanannya".
- **Passive:** "di-" verbs are normal Indonesian and fine ("sudah dibuka", "disetujui"). Avoid the long
  "telah berhasil dilakukan oleh".
- **"Adalah", "yang", "untuk":** drop them when the line still reads well. Too many is the clearest sign
  of a translation.
- **English words** stay lower case in a sentence, with no s, and take a hyphen after "di-" or before
  "-nya": "di-install", "screenshot-nya". Plurals need no doubling after a number: "14 aplikasi".
- **Numbers:** digits for counts (14 aplikasi, 20 tix). Dot for thousands (1.000), comma for decimals
  (4,5), no space before %. One string serves every number.
- **Time and date:** 24 hour clock with a dot, "20.00". "25 Desember 2026", short "25/12/2026". "Hari ke-3
  dari 14", not "Hari 3/14", which can read as a date.
- **Length:** no em dashes. Two short sentences, or a comma.

## Ten lines, natural against literal

| English | Natural | Stiff, do not use |
|---|---|---|
| Developers test each other's apps. | Sesama developer saling test aplikasi. | Para pengembang menguji aplikasi satu sama lain. |
| Need 12 testers for 14 days? | Lagi cari 12 tester buat 14 hari? | Apakah Anda membutuhkan 12 penguji untuk 14 hari? |
| 3 seats left in this crew. | Crew ini masih ada 3 tempat. | 3 kursi tersisa di dalam kru ini. |
| 5 apps left tonight. | Hari ini masih ada 5 aplikasi yang belum dibuka. | 5 aplikasi tersisa malam ini. |
| You missed a day. Miss tomorrow too and your app leaves the crew. | Kamu bolong sehari. Kalau besok bolong lagi, aplikasi kamu keluar dari crew. | Anda melewatkan satu hari. Lewatkan besok juga dan aplikasi Anda akan meninggalkan kru. |
| Not sent. Check your connection, then try again. | Belum terkirim. Cek koneksi, lalu coba lagi. | Tidak dikirim. Periksa koneksi Anda, kemudian silakan mencoba kembali. |
| Your feedback was approved. You earned 20 tix. | Feedback kamu disetujui. Kamu dapat 20 tix. | Umpan balik Anda telah disetujui. Anda telah menghasilkan 20 tiket. |
| Can't install it? Report it. | Tidak bisa di-install? Laporkan. | Tidak dapat menginstalnya? Laporkan itu. |
| Allow usage access so TestTrack can time each app you test. | Aktifkan akses penggunaan supaya TestTrack bisa menghitung berapa lama kamu membuka setiap aplikasi. | Izinkan akses pemakaian sehingga TestTrack dapat mengatur waktu setiap aplikasi yang Anda uji. |
| Google Play decides production access. | Keputusan akses produksi tetap di tangan Google Play. | Google Play memutuskan akses produksi. |

## Store title

"12 Tester Aplikasi: TestTrack" (29 characters). It holds two phrases that Play suggests in Indonesia, "12
tester" and "tester aplikasi", sharing one word. Not chosen: "12 Tester 14 Hari" (almost no demand in our
own scan, see [aso-global-2026-12.md](aso-global-2026-12.md)), "Closed Testing 12 Tester" (35 with the
brand, too long), "Cari 12 Tester" and "12 Penguji" (no search suggestions).

## Sources

- [Play reviews, a tester exchange app][rev1] and [another one][rev2]: reviews in Indonesian, the closest we have to real speech
- [Google: testing requirements for personal accounts, Indonesian][g1]
- [Google: set up a test, Indonesian][g2]
- [Google: Android help, Indonesian][g3]
- [A local tester service: what closed testing is][jtg]: "closed testing", "opt-in", "HP Android asli"
- [A local QA service][clo]: "Screenshot & Rekaman Layar"
- [A free exchange app, Indonesian page][ctp]: "saling menguji", "kamu", "kredit", "hari kosong"
- [Another free exchange app, Indonesian page][tr]: "kamu", "closed test", "berturut-turut", "terlewat"
- [A large tester service, Indonesian page][tc] and [its blog][tcb]: mixes "penguji" and "tester", "Anda"
- [Android Settings, Indonesian strings][aosp] and [Android System UI, Indonesian strings][sysui]

The service pages may be translated from English in part, so they show which words are understood, not how
people talk. All of these are for research only and are never named in the listing.

[rev1]: https://play.google.com/store/apps/details?id=com.testerscommunity&hl=id&gl=ID
[rev2]: https://play.google.com/store/apps/details?id=com.closedtest.pro.closedtest_pro&hl=id&gl=ID
[g1]: https://support.google.com/googleplay/android-developer/answer/14151465?hl=id
[g2]: https://support.google.com/googleplay/android-developer/answer/9845334?hl=id
[g3]: https://support.google.com/android/answer/9079646?hl=id
[g4]: https://support.google.com/googleplay/android-developer/answer/7550024?hl=id
[g5]: https://support.google.com/googleplay/android-developer/answer/7353455?hl=id
[g6]: https://support.google.com/googleplay/android-developer/answer/9859455?hl=id
[g7]: https://support.google.com/groups/answer/1067205?hl=id
[g8]: https://support.google.com/googleplay/answer/7003180?hl=id
[g9]: https://support.google.com/googleplay/answer/4346705?hl=id
[g10]: https://developers.google.com/identity/branding-guidelines?hl=id
[jtg]: https://www.jasatestergoogleplay.com/artikel/apa-itu-closed-testing-google-play
[clo]: https://www.testclo.com/
[ctp]: https://closedtestpro.com/id
[tr]: https://testroost.com/id
[tc]: https://www.testerscommunity.com/id
[tcb]: https://www.testerscommunity.com/blog/jasa-tester-google-play
[aosp]: https://android.googlesource.com/platform/packages/apps/Settings/+/refs/heads/main/res/values-in/strings.xml
[sysui]: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/res/values-in/strings.xml

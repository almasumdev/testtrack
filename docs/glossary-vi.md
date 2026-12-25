# Vietnamese glossary

For the Play listing, app strings, emails and notifications in Vietnamese. Checked 25 December 2026.
Goal: text a Vietnamese Android developer could have written, not a translation of the English.

**Evidence.** Rows with a source are words seen in that source. Rows marked "our choice" are a judgment
with no source found, and are the ones to show a native speaker first.

Two registers exist. Google's own pages use full Vietnamese ("thử nghiệm khép kín", "người thử
nghiệm"). Developers on forums, and the Vietnamese app for this job, write "closed testing", "tester",
"test chéo", "app". We follow the developers, and use Google's words only when pointing at a label on
Google's screen.

## Terms

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| test each other's apps | test chéo | "kiểm tra chéo" (sounds like an audit), "trao đổi thử nghiệm" (translated) | [voz][voz1], [voz][voz2], [Play app][app] |
| closed test, closed testing | closed testing; "đợt test" for one run of it | "bài kiểm tra kín" (a school exam). "Thử nghiệm khép kín" only for Google's label | [voz][voz1], [Google][g1] |
| test (verb) | test | "kiểm tra" (to check), "kiểm thử" (QA textbook word) | [voz][voz2] |
| tester | tester, no plural s: "12 tester" | "người kiểm tra" (inspector); "người thử nghiệm" is Google's word, stiff in our app | [voz][voz1], [Google][g1] |
| opt in | tham gia test; "link opt-in" for the link | "chọn tham gia" outside Google's label, "đăng ký" (sounds like creating an account) | [Google][g2], [Play app][app] |
| production access | quyền production; "xin quyền lên production" | "quyền truy cập sản xuất" (factory production). Google's full label: "quyền truy cập vào kênh phát hành công khai" | [Google][g1], [service blog][tc] |
| Play Console | Play Console | "Bảng điều khiển Play" | [Google][g2] |
| Google Play | Google Play; "CH Play" is fine in chat and support replies | "Cửa hàng Play" | [voz][voz3] |
| developer | lập trình viên; "dev" in short or casual lines | "nhà phát triển" in our own voice (corporate, Google's word) | [Play app][app], [voz][voz1] |
| app | app | "ứng dụng" in our own voice. Correct but formal, and longer | [voz][voz3], [Play app][app] |
| crew (15 developers) | nhóm; "nhóm 15 người" | "phi hành đoàn", "thủy thủ đoàn" (aircraft and ship crews), "đội" (sports). Always write "Google Group" in full for Google's group | [Play app][app] |
| seat | chỗ; "còn 3 chỗ" | "ghế" (furniture) | our choice |
| take a seat | Vào nhóm | "Lấy một chỗ ngồi" | our choice |
| lobby | phòng chờ | "sảnh" (hotel or building) | our choice, common in online games |
| volunteer | tình nguyện viên; verb "test giúp" | "người tự nguyện" | "test giúp": [voz][voz2] |
| private tester | tester riêng | "tester tư nhân" (private sector), "tester kín" (reads as closed tester) | our choice |
| tix | tix, lower case, no plural. Explain once: "điểm dùng trong TestTrack" | "vé" (tickets), "tín dụng" (bank credit), "xu" (another app's coins) | "điểm" for in-app credit: [Play app][app] |
| Circle | Circle | "Vòng tròn" (the shape) | our choice, product name |
| feedback | góp ý (noun and verb) | "phản hồi" for this, since it also means a reply. "Ý kiến phản hồi" only for Google's label | [voz][voz3], [Play app][app], [Google][g1] |
| review (on Play) | đánh giá | "nhận xét" alone, "xem lại" (look again) | our choice |
| review (Google checks an app) | duyệt; "chờ duyệt" | "đánh giá" (reads as a star rating) | [voz][voz1] |
| approve | duyệt; button "Duyệt" | "phê duyệt" (office paperwork), "chấp thuận" | [Play app][app] |
| refuse | từ chối | "bác bỏ" (court) | our choice |
| dispute | khiếu nại; the admins "phân xử". Asking to come back into a run is "xin quay lại", not khiếu nại | "tranh chấp" (legal or land dispute) | "phân xử": [Play app][app] |
| warning | cảnh báo; "bị cảnh báo" | "lời cảnh cáo" (a scolding) | our choice |
| missed day | ngày bị lỡ; verb "lỡ một ngày" | "ngày mất tích" (missing person), "ngày bỏ lỡ" (a lost chance) | our choice |
| streak | chuỗi ngày; "chuỗi 14 ngày" | "vệt", "kỷ lục" (a record) | [Play app][app] |
| in a row | liên tục, liên tiếp | "trong một hàng" | [Google][g1], [voz][voz2] |
| day, night | ngày for counting, tối nay for tonight | "đêm" for counting: it reads as late night, and locals count this in days | our choice |
| open an app | mở app | "khởi chạy ứng dụng" | [Play app][app] |
| Open all | Mở tất cả. While the app is in English, quote "Open all" | "Mở hết" (fine in speech, loose on a button) | our choice |
| install | cài; button "Cài app" | "Cài đặt" on the button. It is also the word for Settings, see below | [voz][voz3] |
| uninstall | gỡ; "gỡ app" | "gỡ bỏ cài đặt" (long); "xóa app" is fine in chat | "xoá app": [voz][voz2] |
| settings | Cài đặt | "Thiết lập" | [Android][aosp] |
| screenshot | ảnh chụp màn hình; "ảnh" once it is clear | "ảnh màn hình", "chụp ảnh màn hình" as a noun | [Android][sysui], [Play app][app] |
| usage access | quyền truy cập dữ liệu sử dụng; the Android page is "Truy cập dữ liệu sử dụng" | "quyền sử dụng" (right to use). Phone makers may word the page differently | [Android][aosp] |
| share your screen | chia sẻ màn hình | "phát màn hình" (casting) | [Android][sysui] |
| notification | thông báo | "thông tin báo" | [Android][aosp] |
| Record (finished runs) | Lịch sử test. While the app is in English, quote "Record" | "Kỷ lục" (best score), "Ghi lại" (to record), "Hồ sơ" (reads as Profile) | our choice |
| invite | mời; button "Mời bạn bè" | "thư mời" for a link | our choice |
| member | thành viên | "hội viên" (club or paid membership) | [Play app][app] |
| team (TestTrack) | admin TestTrack; "admin" once it is clear, always the full name in chat | "đội ngũ" (corporate, translated), "nhóm TestTrack" (clashes with nhóm, a crew) | our choice |
| tap | nhấn | "chạm" (Google Help says "nhấn vào") | [Google][g3] |
| held (tix) | tạm giữ | "giữ" alone (reads as keep) | our choice |
| half pay | một nửa; "trả một nửa" | "nửa giá" (a sale price) | our choice |
| accept after all | vẫn duyệt | "duyệt lại" (reads as review it again) | our choice |
| nothing counts against you | bạn không bị ảnh hưởng gì | "không bị tính gì" (unclear) | our choice |
| filling (a crew) | đang tuyển | "gom người" | our choice |
| app down tonight | tạm ngưng tối nay | "báo lỗi" (that is a member's report) | our choice |
| by day 7 | chậm nhất ngày 7 | "trước hết ngày 7" (also reads as "first of all") | our choice |
| upload (a picture) | gửi ảnh | "tải ảnh" (reads as download) | our choice |
| team (a small company) | team nhỏ | "đội nhỏ" | our choice |
| retry | Thử lại | "Tái thử" | [Android][aosp] |
| report an app | báo lỗi | "báo cáo" for this. On social apps it means reporting abuse, so keep it for chat | our choice |
| slot (Circle), spot (volunteer) | suất; "còn 2 suất" | "chỗ" (that is a crew seat) | our choice |
| volunteer in a crew (verb, chip) | test giúp | "tình nguyện" as a button | "test giúp": [voz][voz2] |
| run (a crew's 14 days) | đợt test | "lượt chạy" | our choice |
| round (Open all) | lượt mở | "vòng" | our choice |
| report an app (button, count) | báo lỗi; "lượt báo lỗi" | "báo cáo" (chat only) | our choice |
| the testers group (Google Group) | Google Group tester | "nhóm tester" (reads as a crew) | our choice |
| ready review | bài mẫu | "đánh giá soạn sẵn" (long) | our choice |
| app owner | chủ app | "người sở hữu" | our choice |
| app is live | đã phát hành; "đã lên Play" | "trực tiếp" | our choice |
| sign-in details of a tested app | tài khoản đăng nhập | "thông tin đăng nhập" (long) | our choice |
| level, exp, rank | cấp, exp, hạng | "trình độ" | our choice |
| You tab, My apps tab | Cá nhân, App của tôi | "Bạn" as a tab name | our choice |
| crew tabs Open, Lobby, Run, Record | Còn chỗ, Phòng chờ, Đang test, Lịch sử | "Mở" (reads as a button) | our choice |
| private feedback on Play | section "Phản hồi riêng cho nhà phát triển", button "Viết phản hồi" | "Gửi ý kiến phản hồi riêng tư" (not found on any Google page) | [Google][g3] |
| Edit your review (on Play) | "Chỉnh sửa bài đánh giá của bạn" | | [Google][g4] |
| Join group (Google Groups) | "Tham gia nhóm" | | [Google][g5] |
| App access (Play Console) | "Thông tin đăng nhập", the name the Help page uses now | "Quyền truy cập vào ứng dụng" (older name) | [Google][g6] |
| Display over other apps | "Hiện trên các ứng dụng khác" | "Hiển thị trên các ứng dụng khác" (older Android) | [Android][aosp] |
| Play Console: testers tab, countries, device catalog | "Người thử nghiệm", "Quốc gia/khu vực", "Danh mục thiết bị" | | [Google][g2] |

Two clashes to keep in mind:

- **Cài đặt** is both Install and Settings in Android's own Vietnamese. We split them: "Cài app" and
  "Cài đặt".
- **Nhóm** is a crew. A crew with only a number is "Nhóm 07", so never write "nhóm" before a crew name. TestTrack's staff are "admin TestTrack", and Google's group is "Google Group".

## Voice

- **Address:** always "bạn", lower case. The product is "TestTrack", not "chúng tôi", unless a person
  from the team is writing. Never "bác", "thím", "anh em" (forum talk that assumes age or gender),
  "quý khách" (shops and banks) or "các bạn" (the reader is one person). Other members are "người
  khác", "thành viên" or "họ".
- **Drop "bạn" when it is clear.** "Kiểm tra mạng rồi thử lại", not "Bạn hãy kiểm tra mạng của bạn".
- **Buttons:** the verb first, one to three words, no "hãy", no full stop: "Vào nhóm", "Cài app",
  "Gửi góp ý", "Duyệt", "Thử lại", "Để sau".
- **Errors:** what happened, then what to do. "Chưa gửi được. Kiểm tra mạng rồi thử lại." Prefer
  "chưa ... được" to "không thể ..." when trying again can work. No "Lỗi:" and no "Rất tiếc".
- **Bad news:** "bị" for something that happens to the reader ("bị cảnh báo"), "được" for something
  good ("được duyệt", "được hoàn tix").
- **Passive:** avoid "được ... bởi". Say who does it: "Google Play quyết định".
- **English words** stay in lower case inside a sentence and take no s: "12 tester", "14 app".
- **Headings:** capital on the first word only. All capitals only for headings in the store text.
- **Tone marks:** one style, "xóa", "hủy", "hóa", not "xoá", "huỷ", "hoá". Save as Unicode NFC.
- **Numbers:** digits for counts (14 app, 20 tix). Dot for thousands (1.000), comma for decimals (4,5).
  No space before %. Vietnamese has no plural form, so one string serves every number.
- **Time and date:** 24 hour clock, "20:00"; midnight is "0 giờ". Dates "25/12/2026", short
  "25/12". A range inside one month is "6 đến 19/10". Progress is "Ngày 3/14". For one day of the run in a
  sentence write "ngày 6 của đợt test"; never "ngày thứ 6", which is Friday. Time left is "5 giờ", "14 phút"; only a
  countdown with two units is short, "9h 14p".
- **Length:** no em dashes. Two short sentences, or a comma.

## Ten lines, natural against literal

| English | Natural | Stiff, do not use |
|---|---|---|
| Developers test each other's apps. | Bạn test app của người khác, người khác test app của bạn. | Các nhà phát triển kiểm tra các ứng dụng của nhau. |
| Need 12 testers for 14 days? | Đang kẹt vì chưa đủ 12 tester trong 14 ngày? | Bạn có cần 12 người kiểm tra cho 14 ngày không? |
| 3 seats left in this crew. | Nhóm còn 3 chỗ. | Còn lại 3 ghế trong phi hành đoàn này. |
| 5 apps left tonight. | Tối nay còn 5 app chưa mở. | 5 ứng dụng còn lại đêm nay. |
| You missed a day. Miss tomorrow too and your app leaves the crew. | Bạn đã lỡ một ngày. Mai lỡ nữa là app của bạn phải rời nhóm. | Bạn đã bỏ lỡ một ngày. Nếu bỏ lỡ cả ngày mai, ứng dụng của bạn sẽ rời khỏi đoàn. |
| Not sent. Check your connection, then try again. | Chưa gửi được. Kiểm tra mạng rồi thử lại. | Không được gửi. Hãy kiểm tra kết nối của bạn, sau đó thử lại lần nữa. |
| Your feedback was approved. You earned 20 tix. | Góp ý của bạn đã được duyệt. Bạn nhận 20 tix. | Phản hồi của bạn đã được phê duyệt. Bạn đã kiếm được 20 vé. |
| Can't install it? Report it. | Không cài được? Báo lỗi nhé. | Không thể cài đặt nó? Hãy báo cáo nó. |
| Allow usage access so TestTrack can time each app you test. | Bật quyền truy cập dữ liệu sử dụng để TestTrack tính thời gian bạn mở từng app. | Cho phép truy cập sử dụng để TestTrack có thể định thời gian mỗi ứng dụng bạn kiểm tra. |
| Google Play decides production access. | Cấp quyền production hay không là do Google Play quyết định. | Quyền truy cập sản xuất được quyết định bởi Google Play. |

## Sources

- [voz: Google's new policy for developer accounts][voz1]: "test chéo", "nhóm test chéo", "20 tester cho closed testing", "được duyệt"
- [voz: how to find 12 testers][voz2]: "test chéo", "test giúp", "liên tục", "xoá app"
- [voz: asking for testers for a baby diary app][voz3]: "app", "cài từ CH Play", "góp ý"
- [A Vietnamese test exchange app on Google Play][app]: its description. For our research only, never named in the listing
- [Google: testing requirements for personal accounts, Vietnamese][g1]
- [Google: set up a test, Vietnamese][g2]
- [A tester service's blog in Vietnamese][tc]: mixes Google's words with "tester" and "production access"
- [Android Settings, Vietnamese strings][aosp] and [Android System UI, Vietnamese strings][sysui]

Forum posts are written casually. We take the nouns and verbs from them, not the slang.

[voz1]: https://voz.vn/t/chinh-sach-moi-cua-google-doi-voi-tai-khoan-developer.885385/
[voz2]: https://voz.vn/t/hoi-ngu-xin-cach-tim-12-tester-cho-app-moi-len-google-play-ket-14-ngay-cay-qua-cac-bac.1213449/
[voz3]: https://voz.vn/t/nho-15-thim-android-test-giup-app-nhat-ky-em-be-14-ngay-de-qua-cua-google-play-free-khong-quang-cao.1297412/
[app]: https://play.google.com/store/apps/details?id=com.dmtrinc.testcheo12&hl=vi&gl=VN
[g1]: https://support.google.com/googleplay/android-developer/answer/14151465?hl=vi
[g2]: https://support.google.com/googleplay/android-developer/answer/9845334?hl=vi
[tc]: https://www.testerscommunity.com/blog/dich-vu-12-tester-google-play
[aosp]: https://android.googlesource.com/platform/packages/apps/Settings/+/refs/heads/main/res/values-vi/strings.xml
[sysui]: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/res/values-vi/strings.xml
[g3]: https://support.google.com/googleplay/answer/7003180?hl=vi
[g4]: https://support.google.com/googleplay/answer/4346705?hl=vi
[g5]: https://support.google.com/groups/answer/1067205?hl=vi
[g6]: https://support.google.com/googleplay/android-developer/answer/9859455?hl=vi

# PRIME TRADE Official — Android App Guide

یہ دستاویز موجودہ Android source code کے مطابق ہے۔ PRIME TRADE کا business workspace، POS، ریکارڈز اور native tools Android میں native screens پر چلتے ہیں۔ Game Zone کے لیے اب الگ محفوظ same-origin WebView ہے جو عین Official Web Game Zone استعمال کرتا ہے، اس لیے Web اور APK میں ایک ہی گیم UI، 3D/WebGL graphics، multiplayer، community، invitations، tournaments، analytics اور cloud progress رہتے ہیں۔ باقی business workspace native ہی رہتا ہے۔

## 1. Current build information

- Application ID: `com.primetrade.official`
- Debug test application ID: `com.primetrade.official.v162`
- Current source version: `1.13.67` (versionCode 171; Android API 36; JDK 17)
- Minimum Android: API 24 (Android 7.0)
- Target Android: API 36 (Android 16)
- Java: 17
- Android source branch: `android-apk-build`

## 2. Mobile app screens

- Native email/one-time-code sign-in اور employee application/approval flow
- Business Dashboard اور quick module navigation
- Customer book، customer ledger اور searchable customer records
- Sales/Cash Memos، invoice search، invoice item details، payment summary اور PDF sharing
- Products، SKU/barcode search، barcode/QR scanning اور Cash Memo کے اندر direct barcode lookup
- Warehouse، stock IN/OUT اور searchable stock snapshot
- Payments اور Expenses، searchable saved records
- Supplier accounts، purchase bills، supplier payments اور supplier ledger
- Business Reports، date range، permission-aware CSV summary
- Notifications/Sync status، failed queue actions، profile، security settings، safe diagnostics اور چھ گیمز والا Native Game Zone

**Native offline Game Zone fallback میں 18 game titles** شامل ہیں: Prime Snake (20 levels)، Block Puzzle (20 missions)، Sort Puzzle (20 levels)، Word Connect (20 levels)، Chess 360° (35 ranked levels، 360° rotating 3D board اور computer opponent)، اور Tap Rush Reflex (5 rounds، reaction-time average، false-start penalty اور local best score)۔

Prime Snake Dashboard کے **Play** button اور More menu دونوں سے کھلتا ہے۔ اس میں swipe steering، بڑا on-screen D-pad، centre pause key، Start/Pause/Restart، تین speed levels اور device-local best score ہے۔ Snake مکمل offline ہے اور اپنی gameplay کے لیے ads/network call یا نئی Android permission استعمال نہیں کرتا۔ Game Zone کے scores/achievements کاروباری records سے الگ اور device-local رہتے ہیں۔

Role-based navigation signed-in employee کی saved permissions کے مطابق business modules دکھاتی ہے۔ Official backend ہر online operation پر اپنی permission check بھی کرتا ہے؛ app-side menu filtering کو server security کا متبادل نہیں سمجھنا چاہیے۔


## 3B. Official Web Game Zone inside Android · version 1.13.67

- Game Zone now opens the exact production Official Game Zone page inside a dedicated Android WebView. It is not a second fork of the game interface.
- The Android launch uses the signed-in WebView cookie session; the official page and authenticated same-origin APIs provide the same current graphics, games, multiplayer rooms, PT Player ID friends, friend requests, private groups, tournaments, analytics and cloud-saved progress as the Web App.
- The Friends, Invites & Groups shortcut opens the shared Official Community panel. Both platforms therefore use the same PT-XXXXXXXX player identity and friend/group records; the legacy native PTG-XXXXXXXX social list is no longer the shortcut for the Official Game Zone community.
- The Ludo tile in the Android Game Zone opens the exact Official Ludo Arena overlay directly. The Web and Android therefore use the same 1v1, 3-player, 4-player and PRIME TRADE AI room creation, board, dice, turns and match-result service.
- Navigation is restricted to the exact HTTPS Official origin. TLS errors stop loading, file/content access is disabled, external navigation and pop-up windows are blocked, no JavaScript-to-native bridge is exposed, and no new sensitive Android permission is added.
- The prior native games remain in the APK as an offline/fallback experience; business modules, employee Messenger, role permissions and financial records remain native and separate.
- A physical-device sign-in/session and two-account friend-request acceptance test is still required after installing this release.

## 3. Online and offline behaviour

### Offline-supported actions
- Cached business records کو offline پڑھنا
- Customer، product، cash memo/invoice، customer payment، expense اور stock movement entries کو encrypted local outbox میں محفوظ کرنا
- Supported queued entries کو WorkManager کے ذریعے network واپس آنے پر sync کرنا
- Failed یا corrupt entries کو وجہ کے ساتھ محفوظ رکھنا؛ corrupt data خودکار طور پر دوبارہ upload نہیں ہوتا

ہر queued entry کو **Saved on phone / Pending sync** سمجھیں، جب تک PRIME TRADE Official server اس کی تصدیق نہ کرے۔

### Actions that currently require internet
- New supplier creation
- Supplier purchase bills
- Supplier payments
- Complete live customer/supplier ledgers
- Synced invoice کے مکمل item detail کو دوبارہ server سے fetch کرنا

Supplier account snapshots offline view ہو سکتے ہیں، مگر online-only supplier operations کو offline success ظاہر نہیں کیا جاتا۔

## 3A. Native employee Messenger · version 1.13.67

Native Android Messages now supports:
- Private employee chats and team groups using the signed-in Official session.
- Secure Android Documents / Photos picker for image, PDF, Office, text, archive, audio and video attachments up to 10 MB.
- Private same-origin attachment streaming. The app downloads a selected attachment to its app-scoped cache and opens it through Android FileProvider; no public storage permission is requested.
- Reply to a message, emoji reactions, edit your own text message within the server-enforced 15-minute window, and delete your own message. Group administrators can use server-approved moderation.
- Voice notes can be recorded in the foreground using the Messenger microphone button. Android explains the use first and requests `RECORD_AUDIO` only after the employee taps to record.
- Recording is limited to 120 seconds / 8 MB, uses AAC in an MP4/M4A container, uploads to Official's shared `send_voice` API, and is cancelled without sending if the app leaves the foreground.
- Voice notes received from Web or Android use the same private audio stream; image, PDF, Office and other attachment uploads continue to use the secure document/photo picker.

Every upload is sent with the encrypted native sign-in session. The Official server remains authoritative for conversation membership, attachment byte validation, edit window and delete/moderation permissions. Messenger attachments are not added to the financial offline queue.

## 4. Invoice and report exports

- Invoice detail online ہو تو Official server سے tenant-scoped item rows fetch ہوتی ہیں۔
- Pending offline cash memo کا local preview encrypted outbox سے بنتا ہے اور **Pending sync** label دکھاتا ہے۔
- Invoice PDF private app cache میں بنتی ہے اور Android Share Sheet کے ذریعے share ہوتی ہے۔
- Cached invoice summary اگر live server سے verify نہ ہو سکے تو PDF اسے cached copy ظاہر کرتی ہے۔
- Reports میں selected date range کے لیے invoice sales، receipts اور expenses filter ہوتے ہیں۔
- Receivables all-time cached estimate ہیں؛ stock valuation اور low-stock figures current snapshots ہیں۔
- CSV summary میں period، last sync اور pending queue status شامل ہوتے ہیں؛ unauthorized finance metrics export نہیں ہوتے۔

## 5. Security and privacy

- Credentials اور local business payloads Android Keystore-backed AES-GCM encryption استعمال کرتے ہیں۔
- App lock Android biometric/device credential verification استعمال کر سکتا ہے۔
- Official API HTTPS-only ہے؛ exact approved host اور redirect protections لاگو ہیں۔
- Android backup disabled ہے تاکہ private outbox/cache consumer backup میں نہ جائے۔
- Camera، GPS/location، contacts، SMS، phone، overlay یا broad file-storage permission declare نہیں کی جاتی۔ Messenger کے لیے RECORD_AUDIO صرف voice button پر runtime prompt کے بعد استعمال ہوتی ہے؛ background microphone service یا background recording permission موجود نہیں۔
- Safe diagnostics صرف app/device version، connection، last-sync اور local queue health share کرتی ہے۔ اس میں customer data، invoices، passwords یا session tokens شامل نہیں ہوتے۔
- Invoice/CSV export کے لیے private app-scoped FileProvider استعمال ہوتا ہے۔

Google Play Protect کو device-level protection کے لیے استعمال کریں۔ PRIME TRADE یہ دعویٰ نہیں کرتا کہ وہ phone کی دوسری apps کا malware scan یا remove کرتا ہے۔

## 6. Build and test

GitHub Actions workflow `.github/workflows/android-apk.yml` Android API 36, JDK 17 اور committed Gradle wrapper کے ساتھ یہ checks چلاتا ہے:

1. Dependency locking اور OSV vulnerability scan
2. MobSF static Android security analysis
3. Android lint اور unit tests
4. Android emulator security smoke tests
5. Debug اور unsigned release APK compilation
6. ClamAV malware-signature scan
7. APK package/signature/integrity checks
8. Debug APK artifact upload

Successful workflow کے بعد `PRIME_TRADE_Official_Debug_APK` artifact میں installable debug APK دستیاب ہوتی ہے۔ GitHub Actions page: <https://github.com/mughalmirza446/prime-trade-app/actions>.

## 7. Play Store release — remaining external requirements

Debug APK عوامی Play Store release نہیں ہے۔ Production launch سے پہلے:

1. Production upload keystore بنائیں اور signing credentials کو protected CI secrets میں رکھیں۔
2. Signed Release build اور Android App Bundle (.aab) بنائیں۔
3. Signing certificate، package ID، incremented versionCode اور release non-debuggable settings verify کریں۔
4. Physical devices پر internal testing مکمل کریں، خاص طور پر OTP, billing, offline sync, barcode scanning, invoice PDFs, keyboard and large-font layouts۔
5. Privacy policy، Data safety، store listing، screenshots، content declarations اور support contact مکمل کریں۔
6. Google Play Console کے organisation verification/D-U-N-S steps مکمل کریں، جہاں account type کے لیے لازم ہوں۔

Play Store upload key یا user keystore password کو public Git repository میں نہ رکھیں۔ AAB کو debug APK سے replace نہ کریں۔

## 8. Known product gaps before commercial launch

- Supplier create/purchase/payment actions ابھی online-only ہیں۔
- Notifications screen local/in-app sync status دکھاتی ہے؛ remote push notification service کے لیے Firebase credentials, device-token registration اور server delivery flow درکار ہیں۔
- Detailed finance, payable, supplier, stock movement reports اور PDF report templates مزید درکار ہیں۔
- English/Urdu UI localization اور proper RTL layout مکمل ہونا باقی ہے۔
- Large history pagination، status filters، real-device performance, TalkBack اور tablet/foldable QA مزید درکار ہیں۔
- Production signing, signed AAB, privacy policy, Play Console and business verification ابھی external release tasks ہیں۔

## 9. Important data-safety rule

Customer, invoice, payment, product, stock or supplier records manually delete نہ کریں تاکہ test clean ہو سکے۔ Official records server of record ہیں۔ Offline queue clear کرنے، app data clear کرنے یا uninstall کرنے سے پہلے confirm کریں کہ تمام queued entries Official server پر acknowledged ہیں۔


## 10. Financial evidence and POS Tax — source baseline 1.4.2 / build 34

- Every new customer cash memo receives the Official workspace's fixed **POS Tax** amount. The current Owner default is PKR 1.00; only the Owner may change the amount or disable it. The Official server recalculates the tax and total, so an employee or mobile client cannot remove or override the configured POS Tax.
- Up to eight additional tax/levy rows may be added separately. Tax is included in the invoice balance and invoice receipt/PDF/email calculations.
- Cash payments may be recorded without a slip. Every non-cash customer payment requires an original bank/wallet proof before server save. The initial amount received on a cash memo follows the same rule.
- Every supplier purchase requires the original supplier bill/invoice attachment. If an initial supplier payment is non-cash, it requires a separate bank/wallet receipt. Later non-cash supplier payments also require a receipt.
- Non-cash expense entries require the original payment receipt. Cash expenses do not require proof.
- Financial files are stored in private Official storage; only attachment metadata is mirrored into Owner Control. Signed short-lived URLs are used for authorised viewing. Supported uploads: PDF, JPEG, PNG and WebP up to 6 MB.
- These mobile flows require connectivity for secure upload and server confirmation. Do not show an online payment or supplier purchase as saved offline if Official has not confirmed it.
- Historical records are retained. Existing legacy entries without attachments are labelled as legacy/no file; they are not retroactively fabricated or blocked.



## Rank-based access changes · 1.10.10

- Game Zone ہر verified sign-in اور تمام employee ranks کو فوراً ملتا ہے، Owner's Assistant سے Warehouse Operator تک؛ اس کے لیے الگ Owner module approval نہیں چاہیے۔ Game Zone Player الگ non-employee profile ہے اور اسے صرف Game Zone ملتا ہے۔
- مکمل business-record history صرف Owner، confirmed Main Branch Admin اور confirmed Deputy Admin دیکھ اور ڈاؤنلوڈ کر سکتے ہیں۔ Admin/Deputy read-only ہیں؛ ان کی فائلیں موبائل کے Downloads میں محفوظ ہوتی ہیں، ایپ کے Share Sheet سے نہیں بھیجی جاتیں۔
- Senior Operations Executive صرف Cash Memo/Invoice اور Payment history دیکھ سکتا ہے؛ ترمیم، export، print یا proof-file download نہیں کر سکتا۔
- باقی ranks کو customer، invoice، payment، expense، supplier یا stock-movement کی پرانی history نہیں دکھائی جاتی۔ منظور شدہ operational catalogue اور موجودہ stock اعداد صرف متعلقہ کام کے لیے رہتے ہیں۔
- موبائل CSV فائل device کے cached snapshot سے بنتی ہے اور اس میں last-sync معلومات شامل ہوتی ہیں؛ مکمل ہونے کی تصدیق کے لیے اسے PRIME TRADE Official کے تازہ sync وقت سے ملائیں۔


## Game Zone default sign-in access · 1.10.14

- ہر verified sign-in، بشمول Owner approval کے منتظر applicant، Native Android sign-in screen سے براہِ راست Game Zone کھول سکتا ہے۔
- Owner Assistant، Main Branch Admin، Deputy Admin، Senior Operations Executive، Department Supervisor، Staff اور Warehouse Operator کو Game Zone کے لیے الگ Owner module approval درکار نہیں۔
- Applicant یا unconfirmed employee profile کو Native workspace میں صرف Game Zone دکھایا جاتا ہے۔ Dashboard، Customers، Invoices، Cash Menu، Payments، Warehouse، Expenses اور Reports تب تک بند رہتے ہیں جب تک Owner employee rank اور business modules approve نہ کرے۔
- Game Zone کا وقت foreground heartbeat کے ذریعے Official میں record ہوتا ہے؛ app session، فی game session، daily PKT usage، Owner block، temporary pause اور restore actions Owner Control میں sync ہوتے ہیں۔
- Native Android background ہونے پر Game Zone session pause ہوتا ہے؛ app واپس foreground میں آئے تو session دوبارہ شروع ہوتا ہے۔ Game Zone duration records میں GPS coordinates محفوظ نہیں ہوتے۔

# PRIME TRADE LEGEND UPGRADE PROGRAM
**Blueprint revision:** 1.0  
**Baseline verified:** 19 December 2026  
**Product surfaces:** Official Web App · Private Owner Control · Android APK · Shared Game Zone

## 1. مقصد اور کامیابی کا معیار

PRIME TRADE کو ایک مربوط، محفوظ اور قابلِ توسیع business operating system بنانا ہے۔ تینوں ایپس الگ الگ مصنوعات نہیں ہوں گی؛ یہ ایک ہی سرور سے منظور شدہ ڈیٹا اور اجازتیں استعمال کریں گی۔

اس پروگرام کے بنیادی نتائج:
- کاروباری ریکارڈ صرف Official Web App کے مرکزی نظام میں authoritative طور پر محفوظ ہوں۔
- Owner Control الگ، نجی governance/control plane رہے؛ حساس کارروائی Owner verification اور audit trail کے بغیر نہ ہو۔
- Android APK native، تیز، lifecycle-safe اور Web کے ساتھ ایک ہی identity، permissions اور record state پر کام کرے۔
- Game Zone میں کھلاڑی آسانی سے دوست بنائیں، دعوت بھیجیں، ایک ہی live match میں مختلف devices سے کھیلیں، اور verified results کے ذریعے ترقی کریں۔
- ہر مرحلہ tests، security checks، rollback plan اور قابلِ تصدیق release کے بعد ہی مکمل شمار ہو۔

## 2. موجودہ تصدیق شدہ بنیاد

| جزو | موجودہ ورژن / حالت |
|---|---|
| Official Web App | v186 · Live |
| Owner Control | v126 · Live · Private |
| Android APK | v1.13.4 · Signed GitHub release |
| Online head-to-head games | Chess، Checkers، Connect Four، Tic-Tac-Toe |
| Player connection | Player ID friend requests، private rooms، shareable invite links |
| Competitive progression | XP، skill rating، game ratings، Bronze تا Legend ladder |
| Owner monitoring | game sessions، usage duration، access controls، match/tournament records |

**اہم فرق:** باقی arcade titles solo یا score-challenge نوعیت کے ہیں۔ انہیں live multiplayer نہیں کہا جائے گا جب تک دو الگ اکاؤنٹس سے server-synchronised کھیل اور results ٹیسٹ نہ ہو جائیں۔

## 3. نظام کی بنیادی ساخت

### A. PRIME TRADE Official Web App — System of Record
- Customers، invoices، cash memos، receipts، expenses، inventory، purchases، suppliers اور business activity کا اصل ریکارڈ۔
- Player profiles، Game Zone settings، match state، verified results، XP اور game ratings کے لیے مرکزی server APIs۔
- Business employee ranks اور Game Zone player ranks الگ رہیں گے۔
- Server ہر write کے لیے identity، role، permission، record scope اور idempotency چیک کرے گا۔

### B. PRIME TRADE Owner Control — Governance Plane
- Official سے signed/sanitised snapshot کے ذریعے monitoring۔
- approvals، access limits، branch/department scopes، security، backups، restore اور verified Owner commands۔
- Owner Control کاروباری invoices یا payments کا متبادل transaction writer نہیں بنے گا۔
- Owner-only APIs، recent verification، passkey/OTP، audit events، private session اور backup health محفوظ رہیں گے۔

### C. PRIME TRADE Android APK — Native Client
- Native UI، secure session، biometric lock، device/session presence، update checks۔
- Offline queue میں صرف قابلِ اجازت actions؛ server acknowledgement کے بعد ہی sync کو مکمل ظاہر کیا جائے۔
- retries idempotent ہوں؛ offline conflict یا expired permission خاموشی سے overwrite نہ کرے۔
- active multiplayer match کی lifecycle recovery، reconnect، orientation/screen-off اور network change پر server state بحال ہو۔

### D. Game Zone — Shared Cross-platform Service
- Web اور Android ایک ہی match APIs، player identity، invitation links، game rules اور result validation استعمال کریں۔
- Live match state ہمیشہ server-authoritative ہو؛ client کا local score یا board اکیلا ranked result نہیں بنے گا۔
- realtime events primary ہوں، adaptive polling fallback؛ duplicate queue، stale moves، double result اور reconnect race محفوظ طریقے سے روکے جائیں۔

## 4. Game Zone: Legend Arena design

### Player identity اور دوست
1. مستقل PT-XXXXXXXX Player ID۔
2. Shareable profile/friend link؛ دوسرے پلیئر کے اپنے authenticated account سے درخواست بھیجنے اور قبول کرنے کا اختیار۔
3. Friend presence: Online، In Match، Offline؛ presence میں آخری activity دکھاتے وقت privacy settings کا احترام۔
4. Private room invite link + short code؛ link room کو prefill کرے، مگر خودکار login یا access bypass نہ دے۔
5. Block/report، mute، rate limits اور invite spam protection۔

### Matchmaking
- Quick Match: کم انتظار، supported game اور compatible player۔
- Ranked Match: game-specific rating، محدود skill gap، region/latency preference اور queue age کے ساتھ matchmaking window بتدریج بڑھے۔
- Friendly Match: rating پر اثر کے بغیر۔
- Re-match صرف دونوں کھلاڑیوں کی واضح رضامندی سے۔
- Queue heartbeat، cancel/leave semantics، duplicate queue prevention اور match reservation expiry واضح ہوں۔

### Rank اور progression
یہ چار الگ پیمانے رہیں:
- **XP / Level:** verified participation اور approved missions کی ترقی۔
- **Skill Rating:** ہر live game کے لیے الگ competitive rating؛ مستقبل میں calibrated Elo/Glicko-style updates۔
- **Season Points:** موجودہ season کی کارکردگی؛ ہر season کے آغاز پر reset یا placement rules۔
- **Arcade Points:** solo arcade records اور personal challenges؛ competitive rating سے الگ۔

Legend موجودہ ladder میں multiplayer کے لیے 25,000 XP اور arcade کے لیے 12,000 points پر ہے۔ آئندہ season ranks، promotion/relegation، rank history اور rewards اسی taxonomy کے ساتھ آئیں گے۔ XP یا cosmetic rewards کو skill rating کے برابر نہیں سمجھا جائے گا۔

### Fair Play اور verified results
- server-side move legality، turn ownership، expected version اور allowed state transitions۔
- ranked results کے لیے duplicate submission protection اور audit snapshot۔
- abnormal score, impossible timing, repeated disconnect/forfeit patterns کے لیے review signals۔
- automated flag فوری ban نہیں؛ Owner review، appeal اور evidence retention policy۔
- leaderboard privacy، profile visibility اور block rules ہر query میں لاگو ہوں۔

### Tournaments اور learning
- scheduled seasons، check-in، seeded brackets، round advancement، finals اور champion record۔
- replays، move history، match summary اور post-game learning hints۔
- AI coach پہلے chess/checkers جیسے deterministic games میں محدود تجزیہ کرے؛ غلط یا غیر مصدقہ move advice کو واضح طور پر advisory کہا جائے۔

## 5. کاروباری فائدے کے نئے ماڈیول

1. **Smart Inventory:** reorder alerts، stock ageing، fast/slow moving items اور purchase suggestions۔
2. **Purchasing & Supplier Intelligence:** supplier price history، lead time، uploaded bill، quotation comparison اور purchase order tracking۔
3. **Cash & Receivables Forecast:** آنے والی وصولیاں، due reminders، expense trend اور cash gap warning۔
4. **Customer CRM:** customer history، last purchase، outstanding balance، follow-up reminders اور consent-aware notes۔
5. **AI Business Assistant:** natural-language questions، weekly owner summary اور risk/stock recommendations؛ ہر جواب source figures سے traceable اور estimated values سے الگ۔
6. **Branch/Department Performance:** future branches کے لیے scoped dashboards؛ موجودہ single-workspace rules کو توڑے بغیر phased introduction۔

AI یا premium services صرف تب فعال ہوں جب حقیقی provider, security, usage cap اور خرچ واضح ہو؛ zero-cost ہونے کا غیر مصدقہ وعدہ نہیں کیا جائے گا۔

## 6. مرحلہ وار تعمیر اور قبولیت

| مرحلہ | کام | مکمل ہونے کی شرط |
|---|---|---|
| 0 · Baseline & Blueprint | موجودہ تینوں حصوں کی inventory، architecture، requirements اور release baseline | یہ blueprint محفوظ؛ versions اور existing capability درج |
| 1 · Platform Foundation | مشترک API contracts، permissions matrix، event/audit IDs، offline/idempotent sync، error telemetry | roles کے tests، duplicate requests/conflict tests، no critical security regression |
| 2 · Arena Connection | one-tap invites، friends presence، quick/ranked/friendly queue، reconnect/resume، cross-device match | دو الگ accounts پر PC ↔ Android live match؛ screen-off، rotation، network drop/rejoin tests |
| 3 · Competitive League | game-specific rating، seasons، rank history، leaderboard privacy، fair-play review | server-verified results، rating regression tests، duplicate/replay/abuse tests |
| 4 · Game Quality & APK parity | common design tokens، graphics profiles، smooth controls، 15-game library navigation، منتخب games کی native porting | low/mid/high device tests، touch/landscape/accessibility، battery/network checks |
| 5 · Business Intelligence | inventory/purchasing/CRM/forecast اور grounded AI assistant | reconciliation against source records، explainable figures، permission scope tests |
| 6 · Owner Command Center | system health، update/release status، access audit، backup verification، gaming/operations analytics | Owner-only API gate tests، no sensitive data leakage، restore drill |
| 7 · Scale & Release | load tests، indexes, retention, alerting، disaster recovery، staged release | capacity target pass، backup restore pass، signed APK and rollback-ready deployment |

## 7. لازمی release gates

ہر web deployment سے پہلے:
- deploy validator میں hard errors صفر؛ API endpoints کے authenticated اور denied access tests۔
- JavaScript syntax، key view render checks، current CSS/JS URLs HTTP 200۔
- business totals اور Game Zone records کے لیے source-of-truth reconciliation۔

ہر APK release سے پہلے:
- Android lint اور unit tests۔
- emulator instrumentation/smoke tests۔
- debug اور release variants compile۔
- OSV dependency scan، MobSF scan، ClamAV APK scan، signing/integrity/security-flag validation۔
- signed versioned GitHub release اور version/update metadata کی تصدیق۔
- install/update test؛ پہلے سے نصب stable app کے data کو ضائع کیے بغیر update۔

ہر multiplayer milestone سے پہلے:
- دو الگ accounts، ایک PC browser اور ایک Android device۔
- invitation accept، same match ID، move synchronisation، reconnect، screen lock/unlock، app background/foreground، rotate، network loss/recovery۔
- result صرف ایک بار record ہو؛ دونوں clients یکساں final result اور rating دکھائیں۔
- اگر یہ test نہیں ہوا تو milestone کو **code complete / live test pending** ہی کہا جائے گا۔

## 8. موجودہ اگلی ترتیب

**پہلا تعمیراتی کام:** Platform Foundation کے لیے ایک واضح permissions/API contract register اور automated smoke-test matrix۔  
**دوسرا:** دو-device Multiplayer Arena verification اور queue/reconnect edge cases۔  
**تیسرا:** season model اور rating history؛ موجودہ XP/skill rating کو migrate کیے بغیر additive انداز میں۔  
**چوتھا:** Game Zone graphics/controls consistency اور Android parity۔  
**پانچواں:** Smart Inventory + Purchasing + CRM کے چھوٹے قابلِ پیمائش releases۔

## 9. تبدیلی کا اصول

- موجودہ live stable version کو برقرار رکھیں؛ ہر بڑی تبدیلی الگ commit اور release میں۔
- database migrations additive اور backward-compatible ہوں؛ data deletion یا reset بطور upgrade کبھی نہ ہو۔
- API contract versioning اور rollback compatibility۔
- test accounts کا data حقیقی business records سے الگ۔
- ہر milestone پر Owner کو: کیا بدلا، کیا ٹیسٹ ہوا، کیا باقی ہے، اور کون سا version live ہے — واضح رپورٹ ملے۔

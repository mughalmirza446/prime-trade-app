# PRIME TRADE NEXUS 1.11.0 — Tournament & Business Intelligence Update

## ریلیز کا مقصد
ایک متحدہ نظام بنانا جس میں Android APK، Official Web App اور Owner Control ایک ہی Official workspace، ایک ہی player identity اور signed audit trail پر کام کریں۔ یہ اپگریڈ کاروباری ریکارڈز کو خودکار طور پر تبدیل نہیں کرے گا اور Game Zone membership کو Business Suite سے الگ رکھے گا۔

## 1) Android APK — Native Player & Tournament Center
- Native Game Zone Player Center میں Tournament Center۔
- چار موجودہ online board games: Chess، Checkers، Connect Four اور Tic-Tac-Toe۔
- Tournament create، 4/8/16/32 player capacity، invite code سے join۔
- Registration lock، participant check-in، no-show handling، start control۔
- Skill-rating seed ترتیب کے مطابق single-elimination bracket اور automatic bye handling۔
- Organizer/Owner کے ذریعے ہر match کا winner confirm اور next round auto-generate۔
- Live, check-in, completed اور cancelled حالتیں۔
- Existing Game Store & Membership screen برقرار؛ API سے wallet, items, equip اور membership requests۔
- Offline mode میں tournaments صرف read-only/غیر دستیاب؛ offline player کسی bracket یا result کو خود سے تصدیق نہیں کر سکتا۔

## 2) Official Web App — Nexus Arena & Business Intelligence
- ہر supported game کے Arena میں Tournament Control Desk۔
- Scheduled start time پاکستان کے وقت میں؛ unique invite code۔
- Join، roster، Check-in، registration lock، start، seeded bracket، result confirmation اور champion record۔
- Player check-in کے بغیر نئے check-in-enabled tournament کو start نہیں کیا جا سکتا؛ کم از کم دو checked-in players ضروری۔
- 32-player حد، duplicate join کی ممانعت، full roster guard، organizer-only roster control۔
- Working Capital Radar: actual open receivables، overdue balances، اگلے سات دن کی due amount، recorded monthly receipts، expenses اور net movement۔
- Smart Reorder Planner اور AI Business Assistant موجود؛ تمام suggestions read-only رہیں گی۔

## 3) Owner Control — Private Tournament & Operations Watchtower
- Global Operations میں Tournament Control Tower۔
- Signed audit snapshot سے registration، check-in، live brackets، roster, results اور champion status۔
- Game Store & Membership Ledger کے ساتھ tournament events بھی اسی private snapshot میں۔
- Business KPI اور operational data کا read-only oversight۔
- Owner Control کی visibility ہمیشہ personal/private رہے گی؛ عوامی access نہیں دی جائے گی۔

## 4) Tournament کا باقاعدہ طریقۂ آغاز
1. Organizer tournament بنائے اور game، title، player capacity اور optional schedule منتخب کرے۔
2. Unique invite code کھلاڑیوں کو بھیجا جائے؛ approved Game Zone users خود join کریں۔
3. کم از کم دو players کے بعد organizer registration lock کر کے check-in کھولے۔
4. کھلاڑی Check In کریں۔ جو check-in نہ کرے وہ no-show شمار ہوگا۔
5. Organizer START TOURNAMENT دبائے۔ صرف checked-in کھلاڑی seeded bracket میں شامل ہوں گے۔
6. ہر match کا نتیجہ organizer یا verified Owner confirm کرے گا؛ اگلا round خود بنے گا۔
7. آخری confirmed pairing سے champion record ہوگا اور Owner Control میں signed audit event پہنچے گا۔

## 5) Fair Play & Commercial Rules
- بنیادی Game Zone access منظور شدہ employee ranks کے لیے مفت رہے گی۔
- Tournament participation کے لیے کوئی paid entry fee، cash wallet، cashout یا خودکار prize payment نہیں۔
- Game Credits صرف Game Store کے cosmetic items کے لیے ہیں، tournament entry یا prize کے لیے نہیں۔
- Winner کسی match کے بعد صرف organizer/Owner کے confirmed result سے طے ہوگا۔
- Online tournament engine ابھی چار board games میں ہے؛ دیگر game titles کے لیے حقیقی multiplayer engine بننے اور test ہونے تک tournament start نہیں دکھایا جائے گا۔

## 6) Release Verification Checklist
- API: duplicate join، full roster، registration lock، check-in، 2-player minimum، scheduled-time guard، no-show، unauthorized organizer، duplicate result اور champion integrity۔
- Web: all supported tournament cards render، mobile layout، invite code، role checks، Owner watchtower۔
- Android: Java compile، lint، unit tests، emulator smoke/security tests، APK integrity، malware scan، stable signing اور release asset verification۔
- Security: public API rejected، Store/Owner authorization preserved، Official event snapshot signed، Owner Control private۔
- Physical Android devices of different RAM sizes: separate real-device test required; emulator result does not replace physical-device profiling.

## 7) Explicitly Not Included in This Release
- Cash prizes, paid tournament entries, withdrawals, automatic prize settlement۔
- Online tournament support for the other eleven solo titles۔
- Fully automated in-game result verification for all matches; current tournament winner confirmation is organizer/Owner controlled.
- Automatic purchase orders, stock changes or cashflow adjustments from AI/business intelligence suggestions.

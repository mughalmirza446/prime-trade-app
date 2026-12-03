# PRIME TRADE Official — Android APK Project

یہ Android Studio / Gradle پروجیکٹ منظور شدہ موبائل بلیوپرنٹ کے مطابق بنایا جا رہا ہے۔ اس کا مقصد موجودہ PRIME TRADE Official کاروباری نظام کو ایک الگ Android ایپ کے ذریعے استعمال کرنا ہے؛ لیپ ٹاپ والا sidebar موبائل انٹرفیس میں نہیں دکھایا جاتا۔

## موبائل ڈیزائن
- اوپر اصل PRIME TRADE لوگو اور Brand Bar
- کاروباری Dashboard، مختصر KPI کارڈز اور موجودہ Quick Actions
- نیچے Home / Sales / Stock / More نیویگیشن
- More کے اندر Customers، Warehouse، Payments، Expenses، Reports اور My Profile
- نیویگیشن موجودہ Official V40 ویب ایپ کے اصل business sections کھولتی ہے، اس لیے ریکارڈ اسی Official workspace میں رہتے ہیں

## اصل لوگو
- in-app brand bar اور launcher icon دونوں Official PRIME TRADE V40 کے verified original logo سے بنتے ہیں۔
- Launcher icon کی adaptive copy اب 72% safe-zone scale پر ہے؛ پرانی 62.5% scaling اور legacy icon کے اضافی 9% inset کو ہٹا دیا گیا ہے۔
- Logo asset کا pinned SHA-256 ca2dd2a34665e3004bd83273fdf7e00b9ab73279b6d63350fb5d64f16402ea32 ہر build میں validate ہوتا ہے۔
- صرف resize/safe-zone placement ہے؛ کوئی alternate, redrawn یا recoloured logo استعمال نہیں ہوتا۔

## Android Studio میں کھولنا
1. GitHub repository کو clone/download کریں۔
2. Android Studio میں Open دبائیں اور android فولڈر منتخب کریں۔
3. Gradle sync مکمل ہونے دیں۔
4. فون میں USB debugging فعال کر کے Run کریں، یا Build > Build APK(s) منتخب کریں۔

## APK Build
GitHub Actions workflow .github/workflows/android-apk.yml، android-apk-build branch پر Android API 36، JDK 17 اور Gradle 9.6 کے ساتھ APK بناتا ہے۔ کامیاب Build کے بعد Actions کے PRIME_TRADE_Official_Debug_APK artifact میں app-debug.apk موجود ہوتی ہے۔

## موجودہ Build کی واضح حدود
- اس ابتدائی APK میں موجودہ live Official workspace محفوظ HTTPS WebView کے ذریعے کھلتا ہے؛ پہلے ورژن کے لیے انٹرنیٹ درکار ہے۔
- اس Build میں offline bill entry / encrypted local invoice queue فعال نہیں ہے۔
- اس Build میں foreground GPS sharing دستیاب ہے: ملازم پہلے واضح location notice قبول کرے، پھر active field shift شروع کرے اور Android location permission دے۔ GPS updates تب تک بھیجی جاتی ہیں جب PRIME TRADE app کھلی ہو؛ background/locked-phone tracking اس ورژن میں فعال نہیں، اس لیے Owner map آخری موصولہ point اور اس کا وقت دکھائے گا۔
- Google sign-in کو اس WebView build میں چھپایا گیا ہے؛ Android ایپ میں verified email اور one-time code والا sign-in استعمال کریں۔
- یہ Debug APK ہے، Play Store کے لیے signed Release/AAB نہیں۔
- اصل device پر OTP، تمام business flows، bill print/PDF اور مختلف فون سائز کی جانچ کیے بغیر اسے Play Store release قرار نہیں دیا جائے گا۔

## تحفظ
یہ repository branch android-apk-build صرف Android پروجیکٹ/CI build کے لیے ہے۔ PRIME TRADE Official production V40 اور Owner Control production V19 میں اس workflow کے ذریعے کوئی تبدیلی نہیں کی جاتی۔

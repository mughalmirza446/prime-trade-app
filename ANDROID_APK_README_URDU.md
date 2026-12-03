# PRIME TRADE Official — Android APK Project

یہ Android Studio / Gradle پروجیکٹ منظور شدہ موبائل بلیوپرنٹ کے مطابق بنایا جا رہا ہے۔ اس کا مقصد موجودہ PRIME TRADE Official کاروباری نظام کو ایک الگ Android ایپ کے ذریعے استعمال کرنا ہے؛ لیپ ٹاپ والا sidebar موبائل انٹرفیس میں نہیں دکھایا جاتا۔

## موبائل ڈیزائن

- اوپر اصل PRIME TRADE لوگو اور Brand Bar
- کاروباری Dashboard، مختصر KPI کارڈز اور موجودہ Quick Actions
- نیچے Home / Sales / Stock / More نیویگیشن
- More کے اندر Customers، Warehouse، Payments، Expenses، Reports اور My Profile
- نیویگیشن موجودہ Official V40 ویب ایپ کے اصل business sections کھولتی ہے، اس لیے ریکارڈ اسی Official workspace میں رہتے ہیں

## Android Studio میں کھولنا

1. GitHub repository کو clone/download کریں۔
2. Android Studio میں **Open** دبائیں اور android فولڈر منتخب کریں۔
3. Gradle sync مکمل ہونے دیں۔
4. فون میں USB debugging فعال کر کے Run کریں، یا Build > Build APK(s) منتخب کریں۔

## APK خودکار Build

GitHub Actions workflow .github/workflows/android-apk.yml، android-apk-build branch پر Android API 36، JDK 17 اور Gradle 9.6 کے ساتھ APK بناتا ہے۔ کامیاب Build کے بعد Actions کے PRIME_TRADE_Official_Debug_APK artifact میں app-debug.apk موجود ہوتی ہے۔

## برانڈنگ

Android Gradle Build live Official V40 سے /prime-trade-original.jpg حاصل کرتا ہے اور pinned SHA-256 ca2dd2a34665e3004bd83273fdf7e00b9ab73279b6d63350fb5d64f16402ea32 verify کرتا ہے۔ یہی مکمل آفیشل لوگو ایپ کے header اور launcher icon میں استعمال ہوتا ہے۔ Launcher icon صرف اسی لوگو کی متناسب resize/safe padding ہے؛ کوئی نیا یا متبادل لوگو نہیں بنایا جاتا۔

## موجودہ Build کی واضح حدود

- اس ابتدائی APK میں موجودہ live Official workspace محفوظ HTTPS WebView کے ذریعے کھلتا ہے؛ پہلے ورژن کے لیے انٹرنیٹ درکار ہے۔
- اس Build میں offline bill entry / encrypted local invoice queue فعال نہیں ہے۔ موجودہ production Official V40 میں native offline bridge اور اس کی مکمل server-side synchronization ابھی deploy نہیں ہوئی۔
- اس Build میں background GPS tracking فعال نہیں کی گئی۔ ملازمین کی location صرف واضح اطلاع اور رضامندی کے بعد active work shift کے دوران ہونی چاہیے؛ متعلقہ native permissions اور production backend integration مکمل ہونے تک APK GPS نہیں بھیجتی۔
- Google sign-in کو اس WebView build میں چھپایا گیا ہے؛ Android ایپ میں verified email اور one-time code والا sign-in استعمال کریں۔
- یہ Debug APK ہے، Play Store کے لیے signed Release/AAB نہیں۔ اس کا Android application ID com.primetrade.official ہے؛ Debug build suffix کے باعث فون پر package com.primetrade.official.debug ہوگا۔
- اصل device پر OTP، تمام business flows، bill print/PDF اور مختلف فون سائز کی جانچ کیے بغیر اسے Play Store release قرار نہیں دیا جائے گا۔

## اہم تحفظ

یہ repository branch android-apk-build صرف Android پروجیکٹ/CI build کے لیے ہے۔ PRIME TRADE Official production V40 اور Owner Control production V19 میں اس workflow کے ذریعے کوئی تبدیلی نہیں کی جاتی۔

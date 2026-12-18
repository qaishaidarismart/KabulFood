# Kabul Food — کابل فود 🍽️

![Kabul Food logo](logo.jpg)

اپلیکیشن واقعی اندروید سفارش غذای کابل، به زبان دری و راست‌به‌چپ (RTL)،
با سرور واقعی Firebase و پنل مدیریت کامل.
Real Android food-ordering app for Kabul, in Dari RTL, with a real
Firebase backend and a complete admin panel.

- **نسخه / Version:** 2.0.0 (versionCode 3)
- **شناسه / Application ID:** `af.kabulfood.app`
- **اندروید / Minimum Android:** 8.0 (API 26) • Target SDK 35
- **مناطق / Areas:** شهرنو، وزیر اکبرخان، کارته سه (قابل افزایش از پنل مدیریت)
- **پرداخت / Payment:** نقدی هنگام تحویل (Cash on delivery)
- **ادمین / Admin:** فقط `qhvisionx@gmail.com`

## امکانات / Features

### مشتری / Customer
- منوی زنده از سرور: رستورانت‌ها و غذاها از Firestore گرفته می‌شوند
  (Live menu from Firestore: `restaurants` + `dishes`)
- جستجو، فیلتر منطقه و دسته‌بندی، جزئیات غذا و انتخاب تعداد
- سبد خرید ذخیره‌شده روی موبایل؛ هزینهٔ تحویل واقعی هر رستورانت
- ثبت سفارش واقعی به سرور با کد پیگیری `KF-XXXXXXXX`
  (Real order POST to `orders`, document ID = unguessable code)
- پیگیری حالت سفارش با کد: تازه ← در حال آماده‌سازی ← ارسال شد ← تحویل شد
- اگر منو خالی باشد، پیام صادقانه نشان داده می‌شود؛ هیچ غذای جعلی نیست

### مدیر / Admin (فقط qhvisionx@gmail.com)
- ورود امن با Firebase Auth؛ بار اول مدیر رمز خود را داخل اپ می‌سازد
  (First run: «ساخت رمز ادمین» creates the account with his own password)
- **سفارش‌ها:** فهرست زنده، فیلتر حالت، جزئیات کامل مشتری، تغییر حالت، حذف
- **رستورانت‌ها:** افزودن/ویرایش/حذف، منطقه، هزینهٔ تحویل، باز/بسته
- **غذاها:** افزودن/ویرایش/حذف، رستورانت، دسته، قیمت افغانی، موجود/ناموجود
- **تنظیمات:** خلاصه، ثبت دادهٔ نمونه (فقط با تأیید مدیر)، تغییر رمز، خروج
- خطاهای دقیق دری برای انترنت، رمز اشتباه، اجازهٔ سرور و غیره

## معماری سرور / Backend architecture (رایگان / free)

- **Firebase Authentication** (Email/Password) — فقط حساب ادمین
- **Cloud Firestore** — کالکشن‌های `restaurants`، `dishes`، `orders`
- اپ فقط با **REST API** وصل می‌شود (بدون Firebase SDK و بدون
  `google-services.json`): `identitytoolkit.googleapis.com` برای ورود و
  `firestore.googleapis.com/v1` برای داده‌ها
- تنظیمات در `app/src/main/java/af/kabulfood/app/FirebaseConfig.kt` است:
  `FIREBASE_API_KEY` و `FIREBASE_PROJECT_ID` باید از پروژهٔ Firebase پر شوند؛
  تا وقتی پر نشده‌اند اپ خطای دقیق دری نشان می‌دهد و وانمود نمی‌کند کار می‌کند

### قوانین امنیتی / Firestore Rules

فایل [`firestore.rules`](firestore.rules) را در
Firebase Console ← Firestore Database ← Rules پیست و Publish کنید:

- خواندن منو (رستورانت/غذا) برای همه آزاد است
- ساخت سفارش فقط با حالت `new` و فیلدهای سالم مجاز است
- مشتری فقط با کد حدس‌نزدنی سفارش خودش را می‌بیند (`get` تکی)؛
  فهرست همهٔ سفارش‌ها (نام و شمارهٔ مشتریان) فقط برای ادمین است (`list`)
- نوشتن منو و تغییر/حذف سفارش فقط برای `qhvisionx@gmail.com`

## دانلود و نصب / Download & install

لینک مستقیم آخرین نسخه:
https://github.com/qaishaidarismart/KabulFood/releases/download/v2.0.0/KabulFood-v2.0.0.apk

1. فایل `KabulFood-v2.0.0.apk` را دانلود کنید (اندروید ۸ یا بالاتر).
2. اگر Play Protect هشدار داد: **More details ← Install anyway**.
3. برای اولین ورود مدیر: صفحهٔ «مدیریت» ← «بار اول است؛ ساخت رمز ادمین»
   ← رمز دلخواه (حداقل ۶ حرف) ← بعد از «تنظیمات» دادهٔ نمونه را ثبت کنید
   و نام‌ها و قیمت‌ها را واقعی کنید.

## ساخت در GitHub / Build with GitHub Actions

`.github/workflows/android.yml` با هر push به `main`، تگ `v*` یا اجرای دستی
(Actions ← Build Kabul Food APK ← Run workflow) اپ را می‌سازد و در اجرای دستی/تگ،
Release با فایل `KabulFood-v2.0.0.apk` منتشر می‌کند.

امضای انتشار (اختیاری ولی پیشنهادی) از Secrets خوانده می‌شود و هیچ رمزی در
مخزن نیست: `KEYSTORE_BASE64`، `KEYSTORE_PASSWORD`، `KEY_ALIAS`، `KEY_PASSWORD`.
بدون آن‌ها APK اشکال‌زدایی (debug) ساخته می‌شود که نصب می‌شود، اما نسخه‌های
بعدی debug روی آن نصب نمی‌شوند؛ پس پیش از انتشار عمومی حتماً Secrets را بگذارید.

## ساخت محلی / Local build

JDK 17 + Android SDK 35 + Gradle 8.9:

```bash
gradle --no-daemon clean assembleDebug
# یا با امضای انتشار:
KEYSTORE_PATH=/path/release.jks KEYSTORE_PASSWORD=… KEY_ALIAS=… KEY_PASSWORD=… \
  gradle --no-daemon clean assembleRelease
```

## محدودیت‌های صادقانه / Honest limitations

- پرداخت آنلاین نیست؛ فقط نقدی هنگام تحویل
- اعلان لحظه‌ای (push notification) برای سفارش تازه نیست؛ مدیر صفحهٔ
  سفارش‌ها را تازه می‌کند
- عکس غذا فعلاً ایموجی است، نه عکس واقعی
- پیک و نقشهٔ زنده نیست؛ حالت «ارسال شد» را مدیر دستی تغییر می‌دهد
- برای انتشار عمومی: رستورانت‌های واقعی و قیمت‌های تأییدشده را خود مدیر
  وارد کند؛ دادهٔ نمونه برچسب «نمونه» دارد و باید واقعی یا حذف شود

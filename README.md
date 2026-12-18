# Kabul Food — کابل فود 🍽️

![Kabul Food logo](logo.jpg)

اپلیکیشن اندروید سفارش غذای کابل، به زبان دری و راست‌به‌چپ (RTL).
Android food-ordering app for Kabul, in Dari with a right-to-left layout.

- **نسخه / Version:** 1.0.0 (versionCode 2)
- **شناسه / Application ID:** `af.kabulfood.app`
- **اندروید / Minimum Android:** 8.0 (API 26) • Target SDK 35
- **مناطق آزمایشی / Pilot areas:** شهرنو، وزیر اکبرخان، کارته سه
- **پرداخت / Payment:** نقدی هنگام تحویل (Cash on delivery)

## امکانات نسخهٔ ۱٫۰٫۰ / Features

- جستجوی غذا و رستورانت، فیلتر منطقه و دسته‌بندی
  (Search, area and category filters)
- جزئیات هر غذا با انتخاب تعداد (Dish details with quantity picker)
- سبد خرید با کم‌وزیاد کردن تعداد، حذف و خالی کردن سبد؛ سبد روی موبایل ذخیره می‌شود
  (Cart with quantity controls, remove/clear; persisted on device)
- هزینهٔ تحویل نمونه: ۵۰ افغانی، و برای سفارش ۵۰۰ افغانی یا بیشتر رایگان
  (Sample delivery fee: 50 AFN, free from 500 AFN)
- فرم تحویل با بررسی نام، شمارهٔ تماس افغانی، منطقه، آدرس و یادداشت
  (Checkout validation: name, Afghan phone, area, address, notes)
- کد تأیید سفارش و تاریخچهٔ سفارش‌ها روی همین موبایل (SharedPreferences)، با حذف تکی یا همه
  (Order confirmation code and on-device order history)
- پنل مدیریت صادقانه: ورود مدیر تا راه‌اندازی سرور غیرفعال است و رمزی ذخیره نمی‌شود
  (Honest admin screen: no fake login, no stored password)

## ⚠️ محدودیت‌های صادقانه / Honest limitations

- نام رستورانت‌ها، غذاها و قیمت‌ها **نمونهٔ آزمایشی**‌اند، نه فهرست واقعی.
  Restaurant names, dishes and prices are **sample/demo data**, not real listings.
- این نسخه **سرور ندارد**؛ سفارش فقط روی موبایل مشتری ذخیره می‌شود و به هیچ رستورانتی فرستاده نمی‌شود.
  There is **no backend**; orders are saved only on the phone and never reach a restaurant.
- ورود امن مدیر به احراز هویت سمت سرور نیاز دارد و هنوز فعال نیست؛ هیچ رمز واقعی را در اپ وارد نکنید.
  Secure owner login needs backend authentication; do not enter any real password.
- برای انتشار عمومی: سرور و پایگاه داده، رستورانت‌های تأییدشده با اجازهٔ نشر،
  سند حریم خصوصی و شرایط استفاده، و بیلد انتشار امضاشده لازم است.
  A public release needs a backend, verified restaurants with permission, privacy/terms,
  and a properly signed release build.

## دانلود و نصب / Download & install

1. در صفحهٔ **Releases** همین مخزن، فایل **KabulFood-v1.0.0.apk** را دانلود کنید.
   Download **KabulFood-v1.0.0.apk** from this repository's **Releases** page.
2. فایل را روی موبایل اندروید باز و نصب کنید؛ اگر اندروید پرسید، نصب از این منبع را اجازه دهید
   و در Play Protect گزینهٔ **More details ← Install anyway** را بزنید.
   Open the file on the phone and install; allow installs from that source if asked,
   and use **More details → Install anyway** on the Play Protect prompt.

## ساخت خودکار در GitHub / Build with GitHub Actions

فایل `.github/workflows/android.yml` با هر push به `main`/`master`، با تگ `v*`
و با اجرای دستی (**Actions ← Build Kabul Food APK ← Run workflow**) اجرا می‌شود:
JDK 17، Android SDK و Gradle 8.9 را نصب و APK می‌سازد، آن را به‌صورت Artifact
با نام `KabulFood-v1.0.0-apk` آپلود می‌کند و در اجرای دستی یا تگ،
GitHub Release نسخهٔ `v1.0.0` را با فایل `KabulFood-v1.0.0.apk` می‌سازد یا به‌روز می‌کند.

The workflow runs on push to `main`/`master`, on `v*` tags, and manually via
**Actions → Build Kabul Food APK → Run workflow**. It installs JDK 17, the Android SDK
and Gradle 8.9, builds the APK, uploads it as the `KabulFood-v1.0.0-apk` artifact, and on
manual runs/tags creates or updates the `v1.0.0` GitHub Release with `KabulFood-v1.0.0.apk`.

### امضای انتشار (اختیاری) / Release signing (optional)

اگر این چهار Secret در **Settings ← Secrets and variables ← Actions** تنظیم شوند،
بیلد انتشار امضاشده ساخته می‌شود؛ در غیر آن، APK دیباگ قابل نصب برای آزمایش ساخته می‌شود.
هیچ کلید یا رمزی داخل مخزن ذخیره نمی‌شود.

If these four repository secrets are set under **Settings → Secrets and variables → Actions**,
a signed release APK is built; otherwise an installable debug APK is built for testing.
No keystore or password is ever stored in the repository.

| Secret | معنی / Meaning |
|---|---|
| `KEYSTORE_BASE64` | فایل keystore به‌صورت Base64 / the keystore file, Base64-encoded |
| `KEYSTORE_PASSWORD` | رمز keystore / keystore password |
| `KEY_ALIAS` | نام کلید / key alias |
| `KEY_PASSWORD` | رمز کلید / key password |

ساخت keystore (یک بار، روی کمپیوتر خودتان و در جای امن نگه دارید):
Create a keystore once on your own computer and keep it somewhere safe:

```bash
keytool -genkeypair -v -keystore kabulfood-release.jks -alias kabulfood \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 kabulfood-release.jks   # خروجی را در Secret با نام KEYSTORE_BASE64 بگذارید
```

> ⚠️ همان keystore را برای همهٔ نسخه‌های آینده نگه دارید تا نسخهٔ تازه روی نسخهٔ قبلی نصب شود.
> Keep the same keystore for every future version so updates install over the old app.

## ساخت محلی / Local build

```bash
gradle --no-daemon assembleDebug     # یا assembleRelease با متغیرهای محیطی امضا
# خروجی: app/build/outputs/apk/debug/app-debug.apk
```

## گام‌های بعدی / Next milestones

1. سرور (Backend API)، پایگاه داده و ورود امن مدیر
2. داشبورد مدیریت رستورانت‌ها، منوها و قیمت‌های واقعی
3. ثبت واقعی سفارش، وضعیت سفارش و تأیید رستورانت
4. تخصیص پیک و اعلان به مشتری و رستورانت
5. انتشار عمومی با بیلد امضاشده و آزمایش کامل

# ميامي ار بي (Miami RP) — Android SA-MP Launcher

مشروع لانشر Android متكامل بلغة **Kotlin** و **Jetpack Compose** مع خادم تحديثات مستقل (**Node.js + Express + SQLite**) ولوحة تحكم منفصلة للإدارة (**Admin Panel**).

## 1. هيكل المشروع

- **`app/src/main/java/com/example/`** — تطبيق Android:
  - `core/` (`LauncherCore`): الإعدادات (`LauncherConfig`)، نظام اللغة الحقيقي عربي RTL / إنجليزي LTR (`LauncherStrings`)، الحماية والتحقق من بصمات SHA-256 ومنع Path Traversal والتوقيع الرقمي (`SecurityUtils`)، فحص توافق عملاء SA-MP Android (`SampLauncherBridge`).
  - `database/` (`LauncherDatabase`): قاعدة بيانات **Room** (الأخبار المخزنة، ملفات الـ Manifest، سجل الإصدارات، مهام التحميل، إعدادات الهوية البصرية).
  - `network/` (`LauncherAPI` Client): عميل **Retrofit + OkHttp + Moshi** بالإضافة إلى بروتوكول استعلام SA-MP الحقيقي عبر UDP (`SampQueryClient`).
  - `updater/` (`LauncherUpdater`): محرك التحديث التفاضلي (`IntegrityScanner`، `ResumableDeltaDownloader` مع دعم `Range` والملفات المؤقتة `.tmp` والنسخ الاحتياطي والتراجع `.bak`، `UpdateWorker` عبر **WorkManager**، `ApkInstaller` عبر `FileProvider`).
  - `ui/` (`AndroidLauncher`): واجهات Gaming Glassmorphism (شاشة البداية، الرئيسية المتجاوبة، نافذة التحديث، شاشة التحميل المباشر، شاشة اكتمال التحميل، الأخبار، الإعدادات، نافذة فحص وإصلاح الملفات، سجل الإصدارات، وفحص عميل SA-MP).
- **`backend/`** — خادم التحديثات المستقل ولوحة الإدارة:
  - `server.js`: واجهة API (HTTPS-ready)، استعلام UDP حقيقي للسيرفر، توقيع رقمي ECDSA للـ Manifest، بث الملفات مع دعم استكمال التحميل `Range`، ورفع الملفات / ZIP.
  - `public/admin.html`: لوحة إدارة منفصلة بالكامل عن APK اللاعب.
- **`app/src/test/java/com/example/`** — اختبارات الوحدة و **Robolectric**.

## 2. تشغيل Backend ولوحة الإدارة

```bash
cd backend
npm install
cp .env.example .env
# عدّل PUBLIC_BASE_URL إلى نطاق HTTPS الخاص بك، ويمكنك تعيين ADMIN_PASSWORD أو تركه لإعداده من المتصفح أول مرة
npm start
```

- عنوان API: `http://localhost:3000/api/v1/`
- عنوان لوحة الإدارة: `http://localhost:3000/admin`
  - عند التشغيل لأول مرة بدون `ADMIN_PASSWORD` ستظهر لك شاشة إعداد كلمة مرور الإدارة وتُحفظ مشفّرة باستخدام `scrypt`.
  - تُحفظ جلسة الإدارة في الذاكرة فقط (Bearer Token) ولا توجد أي مفاتيح سرية داخل APK اللاعب.

## 3. طريقة رفع التحديثات

1. افتح لوحة الإدارة `/admin` وسجّل الدخول.
2. من قسم **رفع ملفات المودات أو أرشيف ZIP** ارفع ملفاتك (أو أرشيف ZIP مع تفعيل الاستخراج التلقائي).
3. يحسب الخادم تلقائيًا بصمة **SHA-256** ويحدّث جدول الـ Manifest ويوقعه رقميًا بمفتاح ECDSA محفوظ على الخادم فقط.
4. من قسم **إنشاء / نشر إصدار جديد** أدخل رقم الإصدار واختر النوع (`optional` / `mandatory` / `urgent`) واضغط **نشر الإصدار**.
5. عند فتح اللانشر لدى اللاعب، سيكتشف التطبيق **الملفات المتغيرة أو الناقصة أو المعدّلة فقط** ولن يعيد تحميل الملفات السليمة.

## 4. ربط التطبيق بسيرفر SA-MP

1. من لوحة الإدارة أو من شاشة **الإعدادات** داخل التطبيق:
   - أدخل رابط Backend (يفضل `https://...`، ويسمح `http://10.0.2.2:3000/` للتجربة المحلية على المحاكي فقط).
   - عنوان السيرفر الافتراضي: `45.154.98.154` والمنفذ `7793`.
   - رابط الديسكورد الرسمي: `https://discord.gg/pQWK9BeSw`.
   - التطبيق مضبوط ليعمل بالوضع الأفقي (`sensorLandscape`) تلقائيًا عند الفتح.
2. **ملاحظة تقنية مهمة حول تشغيل SA-MP على Android**:
   - ملفات SA-MP الخاصة بنظام Windows (`.exe` / `.dll` / `.asi`) لا تعمل مباشرة على Android.
   - يقوم التطبيق بفحص وجود عملاء SA-MP Android متوافقين عبر `PackageManager` (ومعالجات `samp://ip:port`) ويُظهر لك حالة التوافق بوضوح داخل نافذة **توافق عميل SA-MP**. لا يتم عرض إطلاق وهمي إذا لم يكن العميل مثبّتًا.

## 5. بناء APK / نسخة Release موقعة

```bash
# بناء Debug APK
./gradlew :app:assembleDebug

# بناء Release APK (مع توفير متغيرات التوقيع الخاصة بك)
KEYSTORE_PATH=/path/to/upload.jks STORE_PASSWORD=*** KEY_PASSWORD=*** ./gradlew :app:assembleRelease
```

## 6. تشغيل الاختبارات

```bash
./gradlew :app:testDebugUnitTest
```

## 7. أبرز ضوابط الأمان المنفّذة

- فرض **HTTPS** افتراضيًا عبر `network_security_config.xml`.
- التحقق من **SHA-256** باستخدام مقارنة ثابتة الزمن (`constantTimeEquals`) قبل استبدال أي ملف.
- منع هجمات **Path Traversal** على مستوى التطبيق (`SecurityUtils.resolveSafePath`) والخادم (`resolveSafeChild`) وفك ضغط ZIP.
- توقيع الـ Manifest رقميًا بـ **ECDSA P-256** (المفتاح الخاص على الخادم فقط).
- تثبيت APK عبر `FileProvider` وفحص صلاحية `REQUEST_INSTALL_PACKAGES` رسميًا بدون صلاحيات تخزين شاملة.
- لا توجد بيانات تجريبية أو أرقام تحميل وهمية أو أسرار إدارية داخل APK اللاعب.

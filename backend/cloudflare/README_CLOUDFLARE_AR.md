# نشر باك إند ميامي ار بي تلقائيًا عبر GitHub → Cloudflare

تم تجهيز باك إند متكامل وخفيف يعمل مباشرة على **Cloudflare Workers + D1 (SQLite) + R2** في مجلد `backend/cloudflare/`، ومعه Workflow للنشر التلقائي على GitHub Actions في `.github/workflows/deploy-cloudflare.yml`.

## الخطوات مرة واحدة فقط

1. ادخل على **Cloudflare Dashboard** وأنشئ:
   - قاعدة بيانات **D1** باسم `miami-rp-db`
   - مخزن ملفات **R2** باسم `miami-rp-files`
2. انسخ الـ `database_id` وضعه مكان `REPLACE_WITH_YOUR_D1_DATABASE_ID` داخل `backend/cloudflare/wrangler.toml`.
3. في إعدادات مستودع **GitHub** (`Settings → Secrets and variables → Actions`) أضف:
   - `CLOUDFLARE_API_TOKEN`
   - `CLOUDFLARE_ACCOUNT_ID`
4. ادفع (Push) التعديلات إلى `main` — سيعمل الـ Workflow تلقائيًا ويطبّق قاعدة البيانات وينشر الباك إند على رابط `https://miami-rp-launcher-api.<subdomain>.workers.dev`.
5. ضع رابط الـ Worker داخل إعدادات التطبيق (أو في `DEFAULT_API_BASE_URL` داخل `LauncherConfig.kt`).
6. افتح **`https://رابطك/admin`** وأنشئ كلمة مرور الإدارة (أول مرة فقط)، ومنها ارفع التحديثات/ملفات الـ APK/الأخبار/الإعدادات وستصل تلقائيًا للاعبين.

> **ملاحظة:** Cloudflare Workers لا يدعم UDP الخام مباشرة، لذلك يقوم تطبيق Android نفسه بالاستعلام المباشر عن سيرفر **`45.154.98.154:7793`** عبر UDP لعرض عدد اللاعبين الحقيقي والبنق الفعلي للاعبين.

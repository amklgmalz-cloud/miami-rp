# تقرير المرحلة الخامسة — MIAMI RP MOBILE (PHASE 5)

ركزت المرحلة الخامسة على الجاهزية التشغيلية للاستضافة، النسخ الاحتياطي والاستعادة، الأمان ومقاومة الحمل، وتوثيق التشغيل وتصدير Godot 4.

## الملفات الجديدة والمحدثة
- `SERVER/Database/backupService.js`: نسخ احتياطي آمن أثناء التشغيل باستخدام SQLite `VACUUM INTO` مع ملف بصمة `SHA-256` وفحص سلامة `PRAGMA integrity_check` وحماية ضد Path Traversal ونسخة أمان `.pre-restore.bak` قبل أي استعادة.
- `SERVER/ops/backup.js` و `SERVER/ops/restore.js`: أدوات سطر أوامر لإنشاء والتحقق من واستعادة النسخ الاحتياطية.
- `SERVER/ops/create-owner.js`: أداة إنشاء أو ترقية أول حساب مالك (`owner`) عبر متغيرات البيئة فقط بدون كلمات مرور مضمنة.
- `BUILD/miami-rp.service`: ملف خدمة `systemd` مقوّى أمنيًا (`NoNewPrivileges`, `ProtectSystem=strict`, `PrivateTmp`).
- `BUILD/nginx-miami-rp.conf`: إعداد Nginx مع HTTPS وWebSocket `/ws` وحد معدل الطلبات على `/api/auth/`.
- `BUILD/Dockerfile` و `BUILD/compose.yaml`: قوالب حاويات Node.js 22 Alpine مع حجم تخزين دائم.
- `SERVER/package.json`: ترقية الإصدار إلى `0.5.0-alpha` وإضافة أوامر `test`, `backup`, `restore`, `create-owner`.
- `DOCUMENTATION/HOSTING_AND_OPS_AR.md` و `DOCUMENTATION/GODOT_ANDROID_EXPORT_AR.md`: أدلة عربية شاملة للاستضافة والنسخ الاحتياطي وتصدير APK من Godot 4.3+.
- `TESTS/phase5.test.js`: اختبارات النسخ الاحتياطي/الاستعادة، كشف التلف، Path Traversal، محاولات حقن SQL، حد حجم الـ Payload (`413`)، حد المعدل (`429`)، عزل صلاحيات اللاعبين، وحمل متزامن خفيف (`25` طلب متوازٍ).

## القيود الصريحة
- بيئة البناء السحابية لا تحتوي على `Godot 4` أو `Docker` أو محاكي Android، لذلك لم تُبنَ صورة Docker ولم يُصدّر APK Godot 4 هنا.
- السيرفر المرفق هو Node.js 22 + SQLite وجاهز للرفع على VPS حقيقي.

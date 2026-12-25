# الأرشيف والواجهات السابقة (Legacy Archive)

تم حفظ جميع الملفات السابقة هنا بشكل منفصل دون حذفها، حتى تبقى **لعبة `MyLife-v16` الحقيقية** هي الأساس الوحيد داخل `MIAMI-RP/GAME/`.

## محتويات الأرشيف
- `godot_prototype/`: النموذج الأولي ثلاثي الأبعاد الذي أُنشئ قبل استيراد لعبة `MyLife-v16.zip` من مستودع `amklgmalz-cloud/miami-game`.
- `godot_menu_ui/`: شاشات القوائم القديمة (`BootScreen`, `LoginScreen`, `CharacterSelectScreen`, `GameHud`, `TouchControls`, و`DowntownBlock.tscn`).

## ملاحظة حول مجلد `app/` (Jetpack Compose)
- مجلد `app/` هو تطبيق اللانشر للأندرويد الذي يتصل بـ Cloudflare Worker وينزّل ملفات التحديث الإجباري ويعرض البيانات الحقيقية المستخرجة من `MyLife-v16` (20 وظيفة، 5 سيارات، 6 عصابات/جهات، 4 متاجر، 4 منازل، 15 عنصر متجر).

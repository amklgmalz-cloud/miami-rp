# دليل فتح المشروع وتصدير APK على Android — Godot 4.3+

بيئة البناء السحابية لا تحتوي على `Godot 4` أو `Blender`، لذلك يتم فتح المشروع وتصميم الأصول وتصدير الـ APK على جهاز الكمبيوتر الخاص بك.

## 1. المتطلبات على الكمبيوتر
- **Godot 4.3+** (نسخة Standard — لا تحتاج .NET).
- **Android Build Template** + **Export Templates** داخل Godot.
- **OpenJDK 17** و **Android SDK** (مع `platform-tools` و `build-tools`).

## 2. فتح المشروع
1. افتح Godot 4 واختر **Import**.
2. حدّد الملف: `MIAMI-RP/GAME/project.godot`.
3. تأكد من أن Renderer مضبوط على **Mobile** وأن ضغط الخامات **ETC2/ASTC** مفعّل.

## 3. ربط المشروع بسيرفرك
افتح `MIAMI-RP/GAME/Core/GameConfig.gd` وغيّر:
- `DEFAULT_API_BASE_URL` إلى رابط HTTPS الخاص بسيرفرك (مثلاً `https://rp.example.com`).
- `DEFAULT_GAME_SERVER_HOST` إلى نطاق سيرفرك.

> لا تضع أي كلمات مرور أو مفاتيح إدارة داخل `GameConfig.gd` أو أي ملف داخل الـ APK.

## 4. تجهيز الأصول ثلاثية الأبعاد (المرحلة التالية للإنتاج الفني)
- **المشهد الابتدائي الحالي**: `res://World/DowntownBlock.tscn` جاهز للتجربة المبدئية (أرضية + إضاءة + Spawn + HUD + تحكم لمس).
- **بث المناطق**: أضف العقدة `ChunkStreamer.gd` واربط `target_path` باللاعب، وحوّل كل منطقة من مناطق ميامي الـ 10 إلى مشهد مستقل `PackedScene` يُحمّل داخل الـ Chunk المناسب.
- **الإضاءة والطقس**: أضف `DayNightCycle.gd` واربطه بـ `DirectionalLight3D` و`WorldEnvironment`.

## 5. تصدير ملف APK لنظام Android
1. من القائمة العلوية اختر **Project → Export → Add... → Android**.
2. اختر معمارية **arm64-v8a** (ولأجهزة 32-bit أضف `armeabi-v7a`).
3. فعّل صلاحية **Internet** فقط (أقل صلاحيات مطلوبة).
4. أنشئ Release Keystore خاص بك خارج المستودع ولا تشاركه مع أحد.
5. اضغط **Export Project** لإنتاج ملف `.apk` (أو `.aab` لـ Google Play).

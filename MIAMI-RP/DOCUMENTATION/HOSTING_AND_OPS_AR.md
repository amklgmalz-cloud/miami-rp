# دليل الاستضافة والتشغيل والصيانة — MIAMI RP MOBILE

هذا الدليل يوضح كيفية تشغيل سيرفر **MIAMI RP** المستقل على خادم VPS (Linux) مع HTTPS، ونسخ احتياطي يومي، وإدارة آمنة.

## 1. المتطلبات على VPS
- Ubuntu 22.04 أو 24.04 (أو أي توزيعة Linux حديثة).
- **Node.js 22.5+** (لأن السيرفر يستخدم `node:sqlite` المدمج بدون مكتبات خارجية).
- **Nginx** + شهادة **HTTPS** (مثلاً عبر Certbot / Let's Encrypt).
- نطاق يشير إلى IP السيرفر (مثل `rp.example.com`).

> ملاحظة: **Cloudflare Workers** لا يناسب استضافة عالم 3D/WebSocket المستمر في `MIAMI-RP/SERVER`، لذلك يُشغّل هذا السيرفر على VPS حقيقي.

## 2. الإعداد والتشغيل الأولي
1. ارفع مجلد `MIAMI-RP/` إلى `/opt/miami-rp`.
2. أنشئ مستخدم تشغيل محدود الصلاحيات:
   ```bash
   sudo useradd --system --home /opt/miami-rp --shell /usr/sbin/nologin miamirp
   sudo mkdir -p /opt/miami-rp/SERVER/data/backups
   sudo chown -R miamirp:miamirp /opt/miami-rp/SERVER/data
   ```
3. انسخ ملف البيئة:
   ```bash
   cp /opt/miami-rp/SERVER/.env.example /opt/miami-rp/SERVER/.env
   ```
   وعدّل `NODE_ENV=production` و`HOST=127.0.0.1` و`PORT=8080`.
4. أنشئ حساب المالك الأول (Owner) عبر متغيرات البيئة فقط بدون وضع أي كلمة مرور داخل الكود:
   ```bash
   cd /opt/miami-rp/SERVER
   OWNER_USERNAME=OwnerName OWNER_EMAIL=you@example.com OWNER_PASSWORD='StrongPasswordHere!' npm run create-owner
   ```
5. فعّل خدمة `systemd`:
   ```bash
   sudo cp /opt/miami-rp/BUILD/miami-rp.service /etc/systemd/system/miami-rp.service
   sudo systemctl daemon-reload
   sudo systemctl enable --now miami-rp
   sudo systemctl status miami-rp
   ```

## 3. تفعيل Nginx و HTTPS
1. انسخ `/opt/miami-rp/BUILD/nginx-miami-rp.conf` إلى `/etc/nginx/sites-available/miami-rp`.
2. استبدل `rp.example.com` بنطاقك الحقيقي، ثم فعّل الموقع وأعد تحميل Nginx:
   ```bash
   sudo ln -s /etc/nginx/sites-available/miami-rp /etc/nginx/sites-enabled/miami-rp
   sudo nginx -t && sudo systemctl reload nginx
   ```
3. لوحة الإدارة ستعمل على: `https://rp.example.com/admin`
4. نقطة فحص الصحة: `https://rp.example.com/api/health`
5. قناة العالم المباشر WebSocket: `wss://rp.example.com/ws`

## 4. النسخ الاحتياطي والاستعادة
- **إنشاء نسخة احتياطية فورية ومتحقق منها (SHA-256 + `PRAGMA integrity_check`)**:
  ```bash
  cd /opt/miami-rp/SERVER
  npm run backup
  ```
- **مهمة Cron يومية (الساعة 3 صباحًا)**:
  ```cron
  0 3 * * * cd /opt/miami-rp/SERVER && /usr/bin/node ops/backup.js daily >> /var/log/miami-rp-backup.log 2>&1
  ```
- **استعادة نسخة احتياطية**:
  1. أوقف السيرفر أولًا: `sudo systemctl stop miami-rp`
  2. نفّذ الاستعادة (يتحقق من البصمة وسلامة SQLite ويأخذ نسخة أمان `.pre-restore.bak` قبل الاستبدال):
     ```bash
     cd /opt/miami-rp/SERVER
     npm run restore -- miami_rp_daily_2026-12-24T03-00-00-000Z.db
     ```
  3. أعد التشغيل: `sudo systemctl start miami-rp`

## 5. خيار Docker (اختياري)
إذا كان لديك Docker على السيرفر:
```bash
cd /opt/miami-rp/BUILD
docker compose up -d --build
```
*(تنويه: لم يُبنَ Image Docker داخل بيئة التطوير السحابية لعدم وجود Docker فيها.)*

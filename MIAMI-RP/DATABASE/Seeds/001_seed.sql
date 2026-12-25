-- MIAMI RP MOBILE — Initial Reference Seed Data (Idempotent)

INSERT OR IGNORE INTO admin_roles (id, code, name_ar, name_en, priority) VALUES
  (1, 'owner', 'المالك', 'Owner', 100),
  (2, 'head_admin', 'رئيس الإدارة', 'Head Admin', 90),
  (3, 'senior_admin', 'مشرف أول', 'Senior Admin', 70),
  (4, 'admin', 'مشرف', 'Admin', 50),
  (5, 'moderator', 'مراقب', 'Moderator', 30),
  (6, 'support', 'دعم فني', 'Support', 10);

INSERT OR IGNORE INTO admin_permissions (role_id, permission_key) VALUES
  (1, '*'),
  (2, 'player.kick'), (2, 'player.ban'), (2, 'player.unban'), (2, 'player.warn'), (2, 'player.mute'),
  (2, 'economy.view'), (2, 'economy.adjust'), (2, 'report.manage'), (2, 'announcement.send'), (2, 'logs.view'),
  (3, 'player.kick'), (3, 'player.ban'), (3, 'player.warn'), (3, 'player.mute'),
  (3, 'economy.view'), (3, 'report.manage'), (3, 'announcement.send'), (3, 'logs.view'),
  (4, 'player.kick'), (4, 'player.warn'), (4, 'player.mute'), (4, 'report.manage'), (4, 'logs.view'),
  (5, 'player.kick'), (5, 'player.warn'), (5, 'player.mute'), (5, 'report.manage'),
  (6, 'report.manage'), (6, 'player.warn');

INSERT OR IGNORE INTO factions (code, name_ar, name_en, faction_type, created_at) VALUES
  ('mrpd', 'شرطة ميامي ار بي', 'Miami RP Police Department', 'police', datetime('now')),
  ('ems', 'إسعاف ومستشفى ميامي', 'Miami RP Medical Services', 'medical', datetime('now')),
  ('gov', 'حكومة مدينة ميامي', 'Miami City Government', 'government', datetime('now'));

INSERT OR IGNORE INTO jobs (code, name_ar, name_en, description_ar, description_en, base_salary, min_level, district) VALUES
  ('taxi', 'سائق تاكسي', 'Taxi Driver', 'توصيل الركاب بين مناطق المدينة مقابل أجرة.', 'Transport passengers across city districts.', 250, 1, 'downtown'),
  ('bus', 'سائق حافلة', 'Bus Driver', 'قيادة الحافلة عبر مسارات محددة في المدينة.', 'Operate city bus routes on schedule.', 320, 1, 'commercial'),
  ('courier', 'عامل توصيل', 'Courier', 'تسليم الطلبات والطرود للمنازل والمتاجر.', 'Deliver packages to shops and homes.', 220, 1, 'residential'),
  ('trucker', 'سائق شاحنات', 'Trucker', 'نقل البضائع من الميناء إلى المنطقة الصناعية.', 'Haul cargo between port and industrial zones.', 480, 2, 'port'),
  ('cleaner', 'عامل نظافة', 'City Cleaner', 'تنظيف الشوارع والأرصفة والحفاظ على المدينة.', 'Clean streets and public avenues.', 180, 1, 'downtown'),
  ('fuel_attendant', 'عامل محطة وقود', 'Fuel Station Attendant', 'إدارة وتزويد المركبات بالوقود.', 'Service vehicles at city gas stations.', 210, 1, 'commercial'),
  ('mechanic', 'ميكانيكي', 'Mechanic', 'إصلاح وصيانة المركبات في الورش.', 'Repair and tune player vehicles.', 380, 2, 'industrial'),
  ('restaurant', 'موظف مطعم', 'Restaurant Staff', 'تحضير وتقديم الطعام للعملاء.', 'Prepare and serve food orders.', 200, 1, 'beach'),
  ('fisher', 'صياد', 'Fisherman', 'صيد الأسماك بالقرب من الشاطئ والميناء.', 'Catch and sell fish near the coast.', 270, 1, 'beach'),
  ('dock_worker', 'عامل ميناء', 'Dock Worker', 'تحميل وتفريغ الحاويات داخل الميناء.', 'Load and unload cargo containers.', 300, 1, 'port');

INSERT OR IGNORE INTO inventory_items (id, name_ar, name_en, description_ar, description_en, icon_key, category, weight, stack_limit, base_price) VALUES
  ('water_bottle', 'زجاجة مياه', 'Water Bottle', 'تستعيد النشاط والترطيب.', 'Restores hydration.', 'water', 'consumable', 0.5, 10, 15),
  ('burger', 'وجبة سريعة', 'Burger Meal', 'تستعيد الجوع وجزءًا من الصحة.', 'Restores hunger and small health.', 'food', 'consumable', 0.4, 5, 40),
  ('medkit', 'حقيبة إسعاف', 'Medkit', 'لعلاج الإصابات المتوسطة.', 'Heals moderate injuries.', 'medkit', 'consumable', 1.0, 3, 250),
  ('repair_kit', 'عدة إصلاح', 'Repair Kit', 'لإصلاح أعطال السيارة الأساسية.', 'Basic roadside vehicle repair.', 'wrench', 'tool', 2.5, 2, 450),
  ('fuel_can', 'جركن وقود', 'Fuel Can', 'تزويد طارئ للسيارة بالوقود.', 'Emergency vehicle fuel refill.', 'fuel', 'tool', 3.0, 2, 180),
  ('id_card', 'بطاقة الهوية', 'ID Card', 'بطاقة تعريف رسمية للمدينة.', 'Official citizen identity card.', 'card', 'document', 0.05, 1, 0);

INSERT OR IGNORE INTO server_settings (key, value, updated_at) VALUES
  ('server_name', 'MIAMI RP', datetime('now')),
  ('max_players_target', '20', datetime('now')),
  ('starting_cash', '1500', datetime('now')),
  ('starting_bank', '5000', datetime('now')),
  ('maintenance_mode', 'false', datetime('now'));

INSERT OR IGNORE INTO game_versions (version, build_number, min_compatible_build, release_notes_ar, release_notes_en, is_required, maintenance_mode, released_at) VALUES
  ('0.1.0-alpha', 1, 1, 'المرحلة الأولى: تأسيس الباك إند وقاعدة البيانات وهيكل Godot 4.', 'Phase 1: Backend, database schema, and Godot 4 project scaffold.', 0, 0, datetime('now'));

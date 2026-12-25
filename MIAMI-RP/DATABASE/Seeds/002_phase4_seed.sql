-- MIAMI RP MOBILE — Phase 4 Seed Data (Idempotent)
-- Properties across Miami districts, additional RP shop items, and faction admin permission.

INSERT OR IGNORE INTO admin_permissions (role_id, permission_key) VALUES
  (2, 'faction.manage');

INSERT OR IGNORE INTO inventory_items (id, name_ar, name_en, description_ar, description_en, icon_key, category, weight, stack_limit, base_price) VALUES
  ('bandage', 'ضمادة طبية', 'Medical Bandage', 'ضمادة سريعة لإيقاف النزيف واستعادة 25 صحة.', 'Quick bandage restoring 25 health.', 'bandage', 'consumable', 0.2, 10, 80),
  ('phone', 'هاتف ذكي', 'Smartphone', 'للتواصل والرسائل واستدعاء الخدمات.', 'City phone for messages and services.', 'phone', 'tool', 0.3, 1, 600),
  ('radio', 'جهاز لاسلكي', 'Walkie Radio', 'جهاز اتصال لمجموعات العمل والشرطة.', 'Short-range radio for work and factions.', 'radio', 'tool', 0.6, 1, 350),
  ('flashlight', 'كشاف يدوي', 'Flashlight', 'إضاءة محمولة للمناطق المظلمة والليلية.', 'Portable light for night exploration.', 'light', 'tool', 0.4, 2, 95);

INSERT OR IGNORE INTO properties (code, property_type, district, price, rent_price, pos_x, pos_y, pos_z, parking_slots, is_for_sale) VALUES
  ('dt_apt_101', 'apartment', 'downtown', 25000, 450, 18.0, 2.0, -14.0, 1, 1),
  ('dt_office_201', 'office', 'downtown', 65000, 1200, 42.0, 2.0, 28.0, 2, 1),
  ('res_house_01', 'house', 'residential', 40000, 700, -135.0, 2.0, 85.0, 2, 1),
  ('res_house_02', 'house', 'residential', 55000, 900, -162.0, 2.0, 110.0, 2, 1),
  ('com_shop_01', 'shop', 'commercial', 75000, 1500, 110.0, 2.0, 45.0, 3, 1),
  ('ind_garage_01', 'garage', 'industrial', 30000, 500, -195.0, 2.0, -90.0, 4, 1),
  ('bch_apt_301', 'apartment', 'beach', 90000, 1800, 240.0, 2.0, 140.0, 2, 1),
  ('bch_house_01', 'house', 'beach', 150000, 2800, 285.0, 2.0, 165.0, 3, 1),
  ('port_garage_01', 'garage', 'port', 48000, 850, 160.0, 2.0, -210.0, 5, 1),
  ('air_office_01', 'office', 'airport', 110000, 2100, -260.0, 2.0, 200.0, 3, 1);

INSERT OR IGNORE INTO announcements (id, title_ar, title_en, body_ar, body_en, priority, published_by_user_id, created_at) VALUES
  (1, 'مرحباً بكم في MIAMI RP', 'Welcome to MIAMI RP', 'تم تفعيل أنظمة الشرطة والإسعاف والعقارات والمتاجر ولوحة الإدارة في المرحلة الرابعة.', 'Phase 4 enabled Police, Medical, Properties, Inventory Shops, and the Web Admin Dashboard.', 'normal', NULL, datetime('now'));

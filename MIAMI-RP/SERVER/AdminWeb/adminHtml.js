export const ADMIN_DASHBOARD_HTML = `<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>لوحة إدارة MIAMI RP</title>
  <style>
    :root {
      color-scheme: dark;
      --bg: #0b101b;
      --surface: #131b2c;
      --surface2: #19243b;
      --border: #263554;
      --text: #e8eefb;
      --muted: #93a4c7;
      --accent: #00d2ff;
      --accent2: #ff4f87;
      --ok: #22c55e;
      --warn: #f59e0b;
      --danger: #ef4444;
    }
    * { box-sizing: border-box; font-family: system-ui, -apple-system, 'Segoe UI', Tahoma, sans-serif; }
    body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; }
    header {
      background: linear-gradient(90deg, #10192d, #19203a);
      border-bottom: 1px solid var(--border);
      padding: 16px 24px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      flex-wrap: wrap;
    }
    header h1 { margin: 0; font-size: 20px; letter-spacing: 0.5px; color: var(--accent); }
    main { max-width: 1200px; margin: 0 auto; padding: 20px; }
    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 18px;
      margin-bottom: 18px;
    }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 12px; }
    .stat {
      background: var(--surface2);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 14px;
    }
    .stat .label { color: var(--muted); font-size: 12px; }
    .stat .value { font-size: 24px; font-weight: 700; margin-top: 6px; color: var(--accent); }
    .row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
    input, select, textarea {
      background: #0e1524;
      color: var(--text);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 10px 12px;
      font-size: 14px;
      min-width: 150px;
    }
    button {
      background: var(--accent);
      color: #06101c;
      border: none;
      border-radius: 10px;
      padding: 10px 16px;
      font-weight: 700;
      cursor: pointer;
    }
    button.secondary { background: var(--surface2); color: var(--text); border: 1px solid var(--border); }
    button.danger { background: var(--danger); color: #fff; }
    .tabs { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
    .tabs button.active { background: var(--accent2); color: #fff; }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th, td { text-align: right; padding: 10px 8px; border-bottom: 1px solid var(--border); }
    th { color: var(--muted); font-weight: 600; }
    .hidden { display: none !important; }
    .notice { padding: 10px 14px; border-radius: 10px; margin-bottom: 12px; font-size: 14px; }
    .notice.ok { background: rgba(34,197,94,0.16); border: 1px solid var(--ok); color: #bbf7d0; }
    .notice.err { background: rgba(239,68,68,0.16); border: 1px solid var(--danger); color: #fecaca; }
    .scroll { overflow-x: auto; }
  </style>
</head>
<body>
  <header>
    <h1>MIAMI RP — لوحة إدارة السيرفر</h1>
    <div class="row">
      <span id="statusBadge" style="color:var(--muted);font-size:13px;">غير مسجل</span>
      <button id="logoutBtn" class="secondary hidden" type="button">تسجيل الخروج</button>
    </div>
  </header>

  <main>
    <div id="notice" class="notice hidden"></div>

    <section id="loginView" class="card" style="max-width:440px;margin:40px auto;">
      <h2 style="margin-top:0;">دخول المشرفين</h2>
      <p style="color:var(--muted);font-size:13px;">يتطلب حساباً بصلاحيات إدارة (Owner / Admin / Moderator).</p>
      <form id="loginForm" class="row" style="flex-direction:column;align-items:stretch;">
        <input id="loginUser" type="text" placeholder="اسم المستخدم" required autocomplete="username" />
        <input id="loginPass" type="password" placeholder="كلمة المرور" required autocomplete="current-password" />
        <button type="submit">دخول</button>
      </form>
    </section>

    <section id="dashView" class="hidden">
      <div class="tabs">
        <button type="button" class="tabBtn active" data-tab="overview">نظرة عامة</button>
        <button type="button" class="tabBtn secondary" data-tab="players">اللاعبون والقطاعات</button>
        <button type="button" class="tabBtn secondary" data-tab="reports">البلاغات</button>
        <button type="button" class="tabBtn secondary" data-tab="bans">الحظر</button>
        <button type="button" class="tabBtn secondary" data-tab="announcements">الإعلانات</button>
        <button type="button" class="tabBtn secondary" data-tab="logs">سجل الإدارة</button>
      </div>

      <div id="tab-overview" class="tabPanel">
        <div id="statsGrid" class="grid"></div>
      </div>

      <div id="tab-players" class="tabPanel hidden">
        <div class="card">
          <div class="row" style="margin-bottom:12px;">
            <input id="playerSearch" type="text" placeholder="بحث بالاسم أو الشخصية..." />
            <button id="searchPlayersBtn" type="button">بحث</button>
          </div>
          <div class="scroll"><table><thead><tr><th>User</th><th>الشخصية</th><th>الكاش</th><th>البنك</th><th>القطاع</th><th>المنطقة</th></tr></thead><tbody id="playersBody"></tbody></table></div>
        </div>
        <div class="card">
          <h3 style="margin-top:0;">تعيين قطاع / تعديل رصيد</h3>
          <form id="factionForm" class="row" style="margin-bottom:12px;">
            <input id="facCharId" type="number" placeholder="Character ID" required />
            <select id="facCode">
              <option value="mrpd">شرطة (MRPD)</option>
              <option value="ems">إسعاف (EMS)</option>
              <option value="gov">حكومة (GOV)</option>
              <option value="none">إزالة من القطاع</option>
            </select>
            <input id="facRank" type="number" value="1" min="1" max="20" placeholder="Rank" />
            <input id="facTitle" type="text" value="Officer" placeholder="المسمى" />
            <button type="submit">حفظ القطاع</button>
          </form>
          <form id="econForm" class="row">
            <input id="ecoCharId" type="number" placeholder="Character ID" required />
            <select id="ecoPool"><option value="bank">البنك</option><option value="cash">الكاش</option></select>
            <input id="ecoDelta" type="number" placeholder="المبلغ (+/-)" required />
            <input id="ecoReason" type="text" placeholder="السبب" required />
            <button type="submit">تنفيذ التعديل</button>
          </form>
        </div>
      </div>

      <div id="tab-reports" class="tabPanel hidden">
        <div class="card scroll">
          <table><thead><tr><th>#</th><th>المبلغ</th><th>الفئة</th><th>التفاصيل</th><th>الحالة</th><th>إجراء</th></tr></thead><tbody id="reportsBody"></tbody></table>
        </div>
      </div>

      <div id="tab-bans" class="tabPanel hidden">
        <div class="card">
          <form id="banForm" class="row">
            <input id="banUserId" type="number" placeholder="User ID" required />
            <input id="banReason" type="text" placeholder="سبب الحظر" required />
            <button class="danger" type="submit">حظر اللاعب</button>
          </form>
        </div>
        <div class="card scroll">
          <table><thead><tr><th>#</th><th>الحساب</th><th>السبب</th><th>الحالة</th><th>إجراء</th></tr></thead><tbody id="bansBody"></tbody></table>
        </div>
      </div>

      <div id="tab-announcements" class="tabPanel hidden">
        <div class="card">
          <form id="annForm" class="row" style="flex-direction:column;align-items:stretch;">
            <input id="annTitleAr" type="text" placeholder="عنوان الإعلان" required />
            <textarea id="annBodyAr" rows="3" placeholder="نص الإعلان" required></textarea>
            <div class="row">
              <select id="annPriority">
                <option value="normal">عادي</option>
                <option value="important">مهم</option>
                <option value="emergency">طارئ</option>
              </select>
              <button type="submit">نشر الإعلان</button>
            </div>
          </form>
        </div>
        <div class="card" id="annList"></div>
      </div>

      <div id="tab-logs" class="tabPanel hidden">
        <div class="card scroll">
          <table><thead><tr><th>#</th><th>المشرف</th><th>الإجراء</th><th>الهدف</th><th>السبب</th><th>الوقت</th></tr></thead><tbody id="logsBody"></tbody></table>
        </div>
      </div>
    </section>
  </main>

  <script>
    (() => {
      const TOKEN_KEY = 'miami_rp_admin_token';
      let token = sessionStorage.getItem(TOKEN_KEY) || '';

      const el = (id) => document.getElementById(id);
      const notify = (msg, ok = true) => {
        const box = el('notice');
        box.textContent = msg;
        box.className = 'notice ' + (ok ? 'ok' : 'err');
      };

      const cell = (text) => {
        const td = document.createElement('td');
        td.textContent = text == null ? '-' : String(text);
        return td;
      };

      async function api(path, opts = {}) {
        const headers = { 'Content-Type': 'application/json', ...(opts.headers || {}) };
        if (token) headers.Authorization = 'Bearer ' + token;
        const res = await fetch(path, { ...opts, headers });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || ('HTTP ' + res.status));
        return data;
      }

      function showLoggedIn(label) {
        el('loginView').classList.add('hidden');
        el('dashView').classList.remove('hidden');
        el('logoutBtn').classList.remove('hidden');
        el('statusBadge').textContent = label || 'متصل';
      }

      function showLoggedOut() {
        token = '';
        sessionStorage.removeItem(TOKEN_KEY);
        el('loginView').classList.remove('hidden');
        el('dashView').classList.add('hidden');
        el('logoutBtn').classList.add('hidden');
        el('statusBadge').textContent = 'غير مسجل';
      }

      async function loadOverview() {
        const data = await api('/api/admin/stats');
        const grid = el('statsGrid');
        grid.replaceChildren();
        const cards = [
          ['الحسابات', data.usersCount],
          ['الشخصيات', data.charsCount],
          ['متصلون الآن', data.onlinePlayers],
          ['بلاغات مفتوحة', data.openReports],
          ['حالات حظر نشطة', data.activeBans],
          ['إجمالي الكاش', data.totalCash],
          ['إجمالي البنك', data.totalBank],
          ['عقارات مباعة', data.propertiesSold],
          ['مركبات مملوكة', data.vehiclesOwned],
        ];
        for (const [label, value] of cards) {
          const box = document.createElement('div');
          box.className = 'stat';
          const l = document.createElement('div'); l.className = 'label'; l.textContent = label;
          const v = document.createElement('div'); v.className = 'value'; v.textContent = String(value ?? 0);
          box.append(l, v);
          grid.appendChild(box);
        }
      }

      async function loadPlayers() {
        const q = encodeURIComponent(el('playerSearch').value.trim());
        const data = await api('/api/admin/players?q=' + q);
        const body = el('playersBody');
        body.replaceChildren();
        for (const p of data.players || []) {
          const tr = document.createElement('tr');
          tr.append(
            cell(p.username + ' (#' + p.user_id + ')'),
            cell(p.full_name ? p.full_name + ' (#' + p.character_id + ')' : '-'),
            cell(p.cash ?? 0),
            cell(p.bank_balance ?? 0),
            cell(p.faction_code || '-'),
            cell(p.district || '-')
          );
          body.appendChild(tr);
        }
      }

      async function loadReports() {
        const data = await api('/api/admin/reports');
        const body = el('reportsBody');
        body.replaceChildren();
        for (const r of data.reports || []) {
          const tr = document.createElement('tr');
          tr.append(cell(r.id), cell(r.reporter_name || '-'), cell(r.category), cell(r.details), cell(r.status));
          const actTd = document.createElement('td');
          if (r.status === 'open' || r.status === 'reviewing') {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.textContent = 'إغلاق';
            btn.addEventListener('click', async () => {
              try {
                await api('/api/admin/reports/resolve', { method: 'POST', body: JSON.stringify({ reportId: r.id, status: 'resolved' }) });
                notify('تم إغلاق البلاغ #' + r.id);
                loadReports();
              } catch (e) { notify(e.message, false); }
            });
            actTd.appendChild(btn);
          } else {
            actTd.textContent = '-';
          }
          tr.appendChild(actTd);
          body.appendChild(tr);
        }
      }

      async function loadBans() {
        const data = await api('/api/admin/bans');
        const body = el('bansBody');
        body.replaceChildren();
        for (const b of data.bans || []) {
          const tr = document.createElement('tr');
          tr.append(cell(b.id), cell(b.username + ' (#' + b.user_id + ')'), cell(b.reason), cell(b.is_active ? 'نشط' : 'ملغي'));
          const actTd = document.createElement('td');
          if (b.is_active) {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'secondary';
            btn.textContent = 'فك الحظر';
            btn.addEventListener('click', async () => {
              try {
                await api('/api/admin/unban', { method: 'POST', body: JSON.stringify({ targetUserId: b.user_id, reason: 'Admin panel unban' }) });
                notify('تم فك الحظر عن #' + b.user_id);
                loadBans();
              } catch (e) { notify(e.message, false); }
            });
            actTd.appendChild(btn);
          } else {
            actTd.textContent = '-';
          }
          tr.appendChild(actTd);
          body.appendChild(tr);
        }
      }

      async function loadAnnouncements() {
        const data = await api('/api/announcements');
        const list = el('annList');
        list.replaceChildren();
        for (const a of data.announcements || []) {
          const box = document.createElement('div');
          box.className = 'stat';
          box.style.marginBottom = '10px';
          const h = document.createElement('div'); h.style.fontWeight = '700'; h.textContent = '[' + a.priority + '] ' + a.title_ar;
          const p = document.createElement('div'); p.style.color = 'var(--muted)'; p.style.marginTop = '4px'; p.textContent = a.body_ar;
          box.append(h, p);
          list.appendChild(box);
        }
      }

      async function loadLogs() {
        const data = await api('/api/admin/logs?limit=50');
        const body = el('logsBody');
        body.replaceChildren();
        for (const l of data.logs || []) {
          const tr = document.createElement('tr');
          tr.append(cell(l.id), cell(l.admin_user_id), cell(l.action), cell(l.target_id), cell(l.reason), cell(l.created_at));
          body.appendChild(tr);
        }
      }

      const loaders = {
        overview: loadOverview,
        players: loadPlayers,
        reports: loadReports,
        bans: loadBans,
        announcements: loadAnnouncements,
        logs: loadLogs,
      };

      document.querySelectorAll('.tabBtn').forEach((btn) => {
        btn.addEventListener('click', () => {
          document.querySelectorAll('.tabBtn').forEach((b) => { b.classList.remove('active'); b.classList.add('secondary'); });
          btn.classList.add('active'); btn.classList.remove('secondary');
          document.querySelectorAll('.tabPanel').forEach((p) => p.classList.add('hidden'));
          const tab = btn.dataset.tab;
          el('tab-' + tab).classList.remove('hidden');
          loaders[tab]().catch((e) => notify(e.message, false));
        });
      });

      el('loginForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          const data = await api('/api/auth/login', {
            method: 'POST',
            body: JSON.stringify({ username: el('loginUser').value.trim(), password: el('loginPass').value }),
          });
          token = data.token;
          sessionStorage.setItem(TOKEN_KEY, token);
          showLoggedIn(data.user?.username || 'Admin');
          await loadOverview();
          notify('تم تسجيل الدخول بنجاح.');
        } catch (err) {
          notify(err.message, false);
        }
      });

      el('logoutBtn').addEventListener('click', async () => {
        try { await api('/api/auth/logout', { method: 'POST' }); } catch {}
        showLoggedOut();
      });

      el('searchPlayersBtn').addEventListener('click', () => loadPlayers().catch((e) => notify(e.message, false)));

      el('factionForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api('/api/admin/factions/assign', {
            method: 'POST',
            body: JSON.stringify({
              characterId: Number(el('facCharId').value),
              factionCode: el('facCode').value,
              rankLevel: Number(el('facRank').value),
              rankTitle: el('facTitle').value.trim(),
            }),
          });
          notify('تم تحديث قطاع الشخصية.');
          loadPlayers();
        } catch (err) { notify(err.message, false); }
      });

      el('econForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api('/api/admin/economy/adjust', {
            method: 'POST',
            body: JSON.stringify({
              characterId: Number(el('ecoCharId').value),
              pool: el('ecoPool').value,
              delta: Number(el('ecoDelta').value),
              reason: el('ecoReason').value.trim(),
            }),
          });
          notify('تم تنفيذ التعديل المالي.');
          loadPlayers();
        } catch (err) { notify(err.message, false); }
      });

      el('banForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api('/api/admin/bans', {
            method: 'POST',
            body: JSON.stringify({ targetUserId: Number(el('banUserId').value), reason: el('banReason').value.trim() }),
          });
          notify('تم حظر الحساب بنجاح.');
          loadBans();
        } catch (err) { notify(err.message, false); }
      });

      el('annForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        try {
          await api('/api/admin/announcements', {
            method: 'POST',
            body: JSON.stringify({
              titleAr: el('annTitleAr').value.trim(),
              bodyAr: el('annBodyAr').value.trim(),
              priority: el('annPriority').value,
            }),
          });
          el('annTitleAr').value = '';
          el('annBodyAr').value = '';
          notify('تم نشر الإعلان.');
          loadAnnouncements();
        } catch (err) { notify(err.message, false); }
      });

      if (token) {
        loadOverview().then(() => showLoggedIn('متصل')).catch(() => showLoggedOut());
      }
    })();
  </script>
</body>
</html>`;

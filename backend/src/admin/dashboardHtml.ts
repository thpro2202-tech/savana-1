import { Hono } from 'hono';
import type { AppVariables, Env } from '../types';

const ADMIN_HTML = `<!DOCTYPE html>
<html lang="fa" dir="rtl">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>پنل مدیریت ساوانا استرایک | Savanna Strike Admin</title>
  <link rel="stylesheet" href="/admin/styles.css">
  <script src="/admin/cms.js" defer></script>
  <script src="/admin/app.js" defer></script>
</head>
<body>
  <div id="app-root" class="app-shell">
    <!-- Login View -->
    <section id="login-view" class="login-screen">
      <div class="login-card">
        <div class="login-header">
          <div class="brand-badge">SAVANNA STRIKE // OPS</div>
          <button id="login-lang-toggle" type="button" class="btn btn-ghost btn-sm">English</button>
        </div>
        <h1 id="login-title">پنل مدیریت ساوانا استرایک</h1>
        <p id="login-subtitle" class="muted">دسترسی این کنسول منحصراً برای مالک رسمی ساوانا استرایک است.</p>
        <form id="login-form" class="form-stack" autocomplete="off">
          <label class="field">
            <span id="lbl-username">ایمیل مالک (یا نام کاربری)</span>
            <input id="inp-username" name="username" type="text" required minlength="3" maxlength="254" placeholder="thpro2202@gmail.com">
          </label>
          <label class="field">
            <span id="lbl-password">رمز عبور</span>
            <input id="inp-password" name="password" type="password" required minlength="8" maxlength="128" placeholder="••••••••">
          </label>
          <div id="login-error" class="alert alert-danger hidden" role="alert"></div>
          <button id="btn-login" type="submit" class="btn btn-primary btn-block">ورود به پنل مدیریت</button>
        </form>
        <p id="login-note" class="login-footnote muted">توکن نشست تنها در حافظه موقت مرورگر نگهداری می‌شود و دسترسی فقط برای حساب‌های دارای نقش مدیر فعال است.</p>
      </div>
    </section>

    <!-- Authenticated Console View -->
    <div id="console-view" class="console-layout hidden">
      <aside class="sidebar">
        <div class="sidebar-brand">
          <div class="brand-badge">SAVANNA OPS</div>
          <h2 id="nav-brand-title">مدیریت سرور</h2>
        </div>
        <nav class="nav-list" aria-label="Admin Navigation">
          <button type="button" class="nav-item active" data-tab="overview" id="tab-overview">نمای کلی</button>
          <button type="button" class="nav-item" data-tab="users" id="tab-users">کاربران و مسدودیت</button>
          <button type="button" class="nav-item" data-tab="rooms" id="tab-rooms">اتاق‌های چندنفره</button>
          <button type="button" class="nav-item" data-tab="leaderboard" id="tab-leaderboard">جدول امتیازات و مسابقات</button>
          <button type="button" class="nav-item" data-tab="content" id="tab-content">مدیریت محتوای زنده (CMS)</button>
          <button type="button" class="nav-item" data-tab="monitoring" id="tab-monitoring">پایش سرور و سهمیه</button>
          <button type="button" class="nav-item" data-tab="audit" id="tab-audit">گزارش عملکرد (Audit)</button>
        </nav>
        <div class="sidebar-footer">
          <div class="admin-chip">
            <span id="admin-badge-label" class="muted">مدیر:</span>
            <strong id="admin-username-display">-</strong>
          </div>
          <div class="footer-actions">
            <button id="console-lang-toggle" type="button" class="btn btn-ghost btn-sm">English</button>
            <button id="btn-logout" type="button" class="btn btn-danger btn-sm">خروج</button>
          </div>
        </div>
      </aside>

      <main class="main-content">
        <header class="topbar">
          <div>
            <h1 id="page-title">نمای کلی سیستم</h1>
            <p id="page-subtitle" class="muted">وضعیت زنده سرویس‌های ساوانا استرایک</p>
          </div>
          <div class="topbar-actions">
            <span id="health-pill" class="pill pill-ok">آنلاین</span>
            <button id="btn-refresh-tab" type="button" class="btn btn-secondary">به‌روزرسانی</button>
          </div>
        </header>

        <div id="global-toast" class="toast hidden" role="status"></div>
        <div id="tab-content" class="tab-content"></div>
      </main>
    </div>

    <!-- Reusable In-Page Modal -->
    <div id="modal-backdrop" class="modal-backdrop hidden" role="dialog" aria-modal="true">
      <div class="modal-card">
        <div class="modal-header">
          <h3 id="modal-title">جزئیات</h3>
          <button id="modal-close" type="button" class="btn btn-ghost btn-sm" aria-label="Close">✕</button>
        </div>
        <div id="modal-body" class="modal-body"></div>
      </div>
    </div>
  </div>
</body>
</html>`;

const ADMIN_CSS = `:root {
  --bg: #070d18;
  --surface: #0f172a;
  --surface-2: #162238;
  --border: #23324d;
  --text: #f1f5f9;
  --muted: #94a3b8;
  --cyan: #22d3ee;
  --cyan-dark: #0891b2;
  --green: #10b981;
  --amber: #f59e0b;
  --red: #ef4444;
  --radius: 12px;
  --font: 'Vazirmatn', system-ui, -apple-system, 'Segoe UI', Tahoma, Arial, sans-serif;
}

* { box-sizing: border-box; }
html, body {
  margin: 0;
  padding: 0;
  background: radial-gradient(circle at top right, #0d1d38 0%, var(--bg) 55%);
  color: var(--text);
  font-family: var(--font);
  min-height: 100vh;
  line-height: 1.5;
}

.hidden { display: none !important; }
.muted { color: var(--muted); font-size: 0.9rem; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; direction: ltr; unicode-bidi: embed; }

.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 1px solid transparent;
  border-radius: 8px;
  padding: 9px 14px;
  font-family: inherit;
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, opacity 0.15s ease;
  color: var(--text);
  background: var(--surface-2);
}
.btn:hover { opacity: 0.92; }
.btn:disabled { opacity: 0.5; cursor: not-allowed; }
.btn-sm { padding: 6px 10px; font-size: 0.8rem; }
.btn-block { width: 100%; }
.btn-primary { background: var(--cyan); color: #04131c; }
.btn-secondary { background: var(--surface-2); border-color: var(--border); }
.btn-danger { background: rgba(239, 68, 68, 0.18); border-color: rgba(239, 68, 68, 0.45); color: #fecaca; }
.btn-success { background: rgba(16, 185, 129, 0.18); border-color: rgba(16, 185, 129, 0.45); color: #a7f3d0; }
.btn-ghost { background: transparent; border-color: var(--border); }

.pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 600;
}
.pill-ok { background: rgba(16, 185, 129, 0.18); color: #6ee7b7; border: 1px solid rgba(16, 185, 129, 0.35); }
.pill-warn { background: rgba(245, 158, 11, 0.18); color: #fcd34d; border: 1px solid rgba(245, 158, 11, 0.35); }
.pill-danger { background: rgba(239, 68, 68, 0.18); color: #fca5a5; border: 1px solid rgba(239, 68, 68, 0.35); }
.pill-info { background: rgba(34, 211, 238, 0.15); color: #67e8f9; border: 1px solid rgba(34, 211, 238, 0.35); }

.login-screen {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}
.login-card {
  width: 100%;
  max-width: 420px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: 28px;
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.45);
}
.login-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.brand-badge {
  display: inline-block;
  font-size: 0.72rem;
  letter-spacing: 0.08em;
  font-weight: 700;
  color: var(--cyan);
  background: rgba(34, 211, 238, 0.12);
  border: 1px solid rgba(34, 211, 238, 0.3);
  padding: 4px 10px;
  border-radius: 999px;
}
.login-card h1 { margin: 6px 0; font-size: 1.45rem; }
.form-stack { display: flex; flex-direction: column; gap: 14px; margin-top: 18px; }
.field { display: flex; flex-direction: column; gap: 6px; font-size: 0.88rem; }
.field input, .field select, .field textarea {
  width: 100%;
  background: #081020;
  color: var(--text);
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 10px 12px;
  font-family: inherit;
  font-size: 0.92rem;
}
.field input:focus, .field select:focus, .field textarea:focus {
  outline: none;
  border-color: var(--cyan);
}
.login-footnote { margin-top: 16px; font-size: 0.8rem; }

.alert {
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 0.86rem;
}
.alert-danger {
  background: rgba(239, 68, 68, 0.15);
  border: 1px solid rgba(239, 68, 68, 0.45);
  color: #fecaca;
}
.alert-warn {
  background: rgba(245, 158, 11, 0.15);
  border: 1px solid rgba(245, 158, 11, 0.45);
  color: #fde68a;
}

.console-layout {
  display: grid;
  grid-template-columns: 260px 1fr;
  min-height: 100vh;
}
.sidebar {
  background: var(--surface);
  border-inline-end: 1px solid var(--border);
  padding: 20px 16px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.sidebar-brand h2 { margin: 10px 0 0; font-size: 1.15rem; }
.nav-list { display: flex; flex-direction: column; gap: 6px; flex: 1; }
.nav-item {
  width: 100%;
  text-align: start;
  background: transparent;
  border: 1px solid transparent;
  color: var(--muted);
  padding: 10px 12px;
  border-radius: 10px;
  font-family: inherit;
  font-size: 0.92rem;
  font-weight: 600;
  cursor: pointer;
}
.nav-item:hover { background: var(--surface-2); color: var(--text); }
.nav-item.active {
  background: rgba(34, 211, 238, 0.13);
  border-color: rgba(34, 211, 238, 0.35);
  color: var(--cyan);
}
.sidebar-footer {
  border-top: 1px solid var(--border);
  padding-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.admin-chip { display: flex; align-items: center; gap: 6px; font-size: 0.88rem; }
.footer-actions { display: flex; gap: 8px; flex-wrap: wrap; }

.main-content {
  padding: 22px 26px;
  max-width: 1360px;
  width: 100%;
}
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border);
}
.topbar h1 { margin: 0 0 4px; font-size: 1.45rem; }
.topbar p { margin: 0; }
.topbar-actions { display: flex; align-items: center; gap: 10px; }

.toast {
  margin-bottom: 16px;
  padding: 10px 14px;
  border-radius: 10px;
  background: rgba(34, 211, 238, 0.14);
  border: 1px solid rgba(34, 211, 238, 0.4);
  color: #cffafe;
  font-size: 0.9rem;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(185px, 1fr));
  gap: 14px;
  margin-bottom: 20px;
}
.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 16px;
  margin-bottom: 18px;
}
.card-title { margin: 0 0 12px; font-size: 1.05rem; }
.kpi-label { color: var(--muted); font-size: 0.84rem; margin-bottom: 6px; }
.kpi-value { font-size: 1.65rem; font-weight: 700; color: var(--text); }

.toolbar {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
  margin-bottom: 14px;
}
.toolbar input, .toolbar select {
  background: #081020;
  color: var(--text);
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 8px 12px;
  font-family: inherit;
}

.table-wrap { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; font-size: 0.88rem; }
th, td {
  text-align: start;
  padding: 10px 10px;
  border-bottom: 1px solid var(--border);
  vertical-align: middle;
}
th { color: var(--muted); font-weight: 600; font-size: 0.8rem; white-space: nowrap; }
tr:hover td { background: rgba(255, 255, 255, 0.02); }

.actions-row { display: flex; gap: 6px; flex-wrap: wrap; }
.grid-2 { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px; }

.progress-track {
  width: 100%;
  height: 9px;
  border-radius: 999px;
  background: #081020;
  overflow: hidden;
  border: 1px solid var(--border);
  margin-top: 6px;
}
.progress-fill { height: 100%; background: var(--cyan); transition: width 0.25s ease; }
.progress-fill.warn { background: var(--amber); }
.progress-fill.danger { background: var(--red); }

.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(2, 6, 23, 0.78);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 18px;
  z-index: 50;
}
.modal-card {
  width: 100%;
  max-width: 680px;
  max-height: 88vh;
  overflow-y: auto;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 20px;
}
.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid var(--border);
}
.modal-header h3 { margin: 0; font-size: 1.12rem; }
.modal-body { display: flex; flex-direction: column; gap: 12px; }

.detail-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 10px;
}
.detail-box {
  background: #081020;
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 10px;
}

@media (max-width: 900px) {
  .console-layout { grid-template-columns: 1fr; }
  .sidebar { border-inline-end: none; border-bottom: 1px solid var(--border); }
  .nav-list { flex-direction: row; flex-wrap: wrap; }
  .nav-item { width: auto; }
  .main-content { padding: 16px; }
}
`;

const ADMIN_JS = `'use strict';

(function () {
  const I18N = {
    fa: {
      dir: 'rtl',
      langToggle: 'English',
      loginTitle: 'پنل مدیریت ساوانا استرایک',
      loginSubtitle: 'دسترسی این کنسول منحصراً برای مالک رسمی ساوانا استرایک است.',
      lblUsername: 'ایمیل مالک (یا نام کاربری)',
      lblPassword: 'رمز عبور',
      btnLogin: 'ورود مالک به پنل مدیریت',
      loginNote: 'توکن نشست تنها در حافظه موقت مرورگر نگهداری می‌شود و ورود فقط برای حساب تاییدشده مالک مجاز است.',
      navBrand: 'مدیریت سرور',
      adminLabel: 'مالک:',
      logout: 'خروج',
      refresh: 'به‌روزرسانی',
      healthy: 'آنلاین',
      degraded: 'ناپایدار',
      tabs: {
        overview: { nav: 'نمای کلی', title: 'نمای کلی سیستم', sub: 'وضعیت زنده سرویس‌های ساوانا استرایک' },
        users: { nav: 'کاربران و مسدودیت', title: 'مدیریت کاربران', sub: 'جستجو، مشاهده آمار و مسدودسازی یا رفع مسدودیت بازیکنان' },
        rooms: { nav: 'اتاق‌های چندنفره', title: 'اتاق‌های چندنفره زنده', sub: 'پایش اتاق‌های فعال Durable Objects و بستن اضطراری' },
        leaderboard: { nav: 'جدول امتیازات و مسابقات', title: 'جدول امتیازات و تاریخچه نبردها', sub: 'رتبه‌بندی تیراندازی، رکوردهای پارکور و نتایج مسابقات' },
        content: { nav: 'مدیریت محتوای زنده (CMS)', title: 'مدیریت محتوای زنده بدون آپدیت APK', sub: 'انتشار نقشه، اطلاعیه، رویداد، تنظیمات از راه دور و بازگشت نسخه' },
        monitoring: { nav: 'پایش سرور و سهمیه', title: 'پایش سرور و سهمیه رایگان کلودفلر', sub: 'ترافیک روزانه، خواندن/نوشتن D1 و هشدارهای مصرف' },
        audit: { nav: 'گزارش عملکرد (Audit)', title: 'گزارش عملکرد مالک', sub: 'ثبت کامل تمام اقدامات مدیریتی همراه با دلیل و نتیجه' }
      },
      errAdminOnly: 'دسترسی غیرمجاز: فقط حساب مالک رسمی مجاز به ورود به پنل مدیریت است.',
      errAuthExpired: 'نشست شما منقضی شده یا نامعتبر است. لطفاً دوباره وارد شوید.',
      errGeneric: 'خطا در ارتباط با سرور.',
      loading: 'در حال بارگذاری...',
      noData: 'موردی یافت نشد.',
      kpi: {
        totalUsers: 'کل کاربران ثبت‌شده',
        onlinePlayers: 'بازیکنان فعال / آنلاین',
        activeRooms: 'اتاق‌های فعال',
        completedMatches: 'مسابقات تکمیل‌شده',
        totalKills: 'مجموع حذف‌ها (Kills)',
        bannedUsers: 'حساب‌های مسدودشده'
      },
      recentRegs: 'ثبت‌نام‌های اخیر',
      serverHealth: 'سلامت سرور و پایگاه‌داده',
      d1Latency: 'تاخیر D1 (میلی‌ثانیه)',
      apiErrorsToday: 'خطاهای API امروز',
      searchPlaceholder: 'جستجو نام کاربری یا نام نمایشی...',
      searchBtn: 'جستجو',
      filterAll: 'همه',
      filterActive: 'فعال',
      filterBanned: 'مسدودشده',
      filterAdmins: 'مدیران',
      colUser: 'کاربر',
      colRole: 'نقش',
      colStatus: 'وضعیت',
      colStats: 'آمار نبرد',
      colDates: 'تاریخ',
      colActions: 'عملیات',
      statusActive: 'فعال',
      statusBanned: 'مسدود',
      roleAdmin: 'مدیر',
      rolePlayer: 'بازیکن',
      inspect: 'جزئیات',
      ban: 'مسدود کردن',
      unban: 'رفع مسدودیت',
      banPromptTitle: 'مسدود کردن کاربر',
      banReasonLabel: 'دلیل مسدودیت (الزامی، حداقل ۳ کاراکتر)',
      confirmBan: 'تایید مسدودیت',
      unbanPromptTitle: 'رفع مسدودیت کاربر',
      unbanReasonLabel: 'توضیح (اختیاری)',
      confirmUnban: 'تایید رفع مسدودیت',
      closeRoom: 'بستن اتاق',
      closeRoomTitle: 'بستن اجباری اتاق',
      closeRoomReasonLabel: 'دلیل بستن اتاق',
      confirmCloseRoom: 'بستن اتاق و قطع بازیکنان',
      activeRoomsOnly: 'فقط اتاق‌های فعال',
      allRooms: 'همه اتاق‌های اخیر',
      roomCode: 'کد اتاق',
      roomHost: 'میزبان',
      roomMode: 'حالت',
      roomOccupancy: 'ظرفیت / سوکت',
      roomStatus: 'وضعیت',
      shooterTop: 'برترین‌های تیراندازی',
      parkourTop: 'رکوردهای پارکور',
      recentMatches: 'مسابقات اخیر',
      removeRecord: 'حذف رکورد',
      resetStats: 'بازنشانی آمار',
      moderationReasonTitle: 'تایید اقدام اصلاحی جدول امتیازات',
      moderationReasonLabel: 'دلیل ثبت‌شده در گزارش عملکرد (الزامی)',
      confirmAction: 'تایید و اجرا',
      usageLimits: 'مصرف امروز در برابر سقف رایگان کلودفلر',
      dailyHistory: 'آمار ۷ روز اخیر',
      auditAction: 'نوع عملیات',
      auditTarget: 'هدف',
      auditAdmin: 'مدیر',
      auditReason: 'دلیل',
      auditResult: 'نتیجه',
      auditTime: 'زمان',
      prev: 'قبلی',
      next: 'بعدی',
      cancel: 'انصراف',
      userBannedToast: 'کاربر با موفقیت مسدود شد.',
      userUnbannedToast: 'مسدودیت کاربر رفع شد.',
      roomClosedToast: 'اتاق بسته شد و بازیکنان قطع شدند.',
      moderatedToast: 'اقدام اصلاحی انجام و در گزارش عملکرد ثبت شد.',
      cloudSaveYes: 'دارد (نسخه ',
      cloudSaveNo: 'ندارد',
      killsLbl: 'حذف',
      winsLbl: 'برد',
      matchesLbl: 'مسابقه',
      deathsLbl: 'مرگ',
      scoreLbl: 'امتیاز',
      timeMsLbl: 'زمان (ms)',
      workerD1Lbl: 'وضعیت سرویس و پایگاه‌داده',
      cloudSaveLbl: 'ذخیره ابری',
      winnerLbl: 'برنده',
      dayLbl: 'روز',
      httpLbl: 'درخواست',
      authLbl: 'احراز هویت',
      d1ReadLbl: 'خواندن D1',
      d1WriteLbl: 'نوشتن D1',
      doReqLbl: 'درخواست DO',
      errorsLbl: 'خطاها',
      workerReqLbl: 'درخواست‌های Worker',
      d1RowsReadLbl: 'ردیف‌های خوانده‌شده D1',
      d1RowsWrittenLbl: 'ردیف‌های نوشته‌شده D1',
      doReqQuotaLbl: 'درخواست‌های Durable Object',
      roomPlayersTitle: 'بازیکنان حاضر در اتاق',
      connectedLbl: 'اتصال',
      readyLbl: 'آماده',
      aliveLbl: 'زنده',
      yesLbl: 'بله',
      noLbl: 'خیر',
      matchDetailsTitle: 'جزئیات مسابقه',
      durationLbl: 'مدت (ثانیه)',
      detailsBtn: 'جزئیات'
    },
    en: {
      dir: 'ltr',
      langToggle: 'فارسی',
      loginTitle: 'Savanna Strike Owner Console',
      loginSubtitle: 'Restricted exclusively to the official Savanna Strike owner account.',
      lblUsername: 'Owner Email (or Username)',
      lblPassword: 'Password',
      btnLogin: 'Owner Sign In',
      loginNote: 'Session tokens are held strictly in JS memory. Only the verified owner account may enter.',
      navBrand: 'Server Operations',
      adminLabel: 'Owner:',
      logout: 'Logout',
      refresh: 'Refresh',
      healthy: 'Online',
      degraded: 'Degraded',
      tabs: {
        overview: { nav: 'Overview', title: 'System Overview', sub: 'Live health and metrics across Savanna Strike services' },
        users: { nav: 'Users & Bans', title: 'User Management', sub: 'Search accounts, inspect records, and enforce suspensions' },
        rooms: { nav: 'Multiplayer Rooms', title: 'Live Multiplayer Rooms', sub: 'Inspect active Durable Object rooms and force-close rooms' },
        leaderboard: { nav: 'Leaderboard & Matches', title: 'Leaderboard & Match History', sub: 'Global shooter rankings, parkour times, and completed matches' },
        content: { nav: 'Live Content (CMS)', title: 'Live Content Management', sub: 'Publish maps, announcements, events, remote config, and rollbacks without APK rebuilds' },
        monitoring: { nav: 'Server & Quotas', title: 'Server Monitoring & Free-Tier Quotas', sub: 'Daily traffic, D1 reads/writes, DO usage, and warnings' },
        audit: { nav: 'Audit Logs', title: 'Owner Audit Logs', sub: 'Tamper-evident record of every moderation action' }
      },
      errAdminOnly: 'Forbidden: only the official game owner may access the admin panel.',
      errAuthExpired: 'Session expired or invalid. Please sign in again.',
      errGeneric: 'Request failed.',
      loading: 'Loading...',
      noData: 'No records found.',
      kpi: {
        totalUsers: 'Registered Users',
        onlinePlayers: 'Online / Active Players',
        activeRooms: 'Active Rooms',
        completedMatches: 'Completed Matches',
        totalKills: 'Total Eliminations',
        bannedUsers: 'Banned Accounts'
      },
      recentRegs: 'Recent Registrations',
      serverHealth: 'Server & Database Health',
      d1Latency: 'D1 Latency (ms)',
      apiErrorsToday: 'API Errors Today',
      searchPlaceholder: 'Search username or display name...',
      searchBtn: 'Search',
      filterAll: 'All',
      filterActive: 'Active',
      filterBanned: 'Banned',
      filterAdmins: 'Admins',
      colUser: 'User',
      colRole: 'Role',
      colStatus: 'Status',
      colStats: 'Combat Stats',
      colDates: 'Timestamps',
      colActions: 'Actions',
      statusActive: 'Active',
      statusBanned: 'Banned',
      roleAdmin: 'Admin',
      rolePlayer: 'Player',
      inspect: 'Inspect',
      ban: 'Ban',
      unban: 'Unban',
      banPromptTitle: 'Suspend Player Account',
      banReasonLabel: 'Suspension reason (required, min 3 chars)',
      confirmBan: 'Confirm Ban',
      unbanPromptTitle: 'Lift Account Suspension',
      unbanReasonLabel: 'Reason (optional)',
      confirmUnban: 'Confirm Unban',
      closeRoom: 'Close Room',
      closeRoomTitle: 'Force-Close Multiplayer Room',
      closeRoomReasonLabel: 'Closure reason',
      confirmCloseRoom: 'Close Room & Disconnect Players',
      activeRoomsOnly: 'Active rooms only',
      allRooms: 'All recent rooms',
      roomCode: 'Room Code',
      roomHost: 'Host',
      roomMode: 'Mode',
      roomOccupancy: 'Players / Sockets',
      roomStatus: 'Status',
      shooterTop: 'Top Shooter Rankings',
      parkourTop: 'Top Parkour Records',
      recentMatches: 'Recent Matches',
      removeRecord: 'Remove Record',
      resetStats: 'Reset Stats',
      moderationReasonTitle: 'Confirm Leaderboard Moderation',
      moderationReasonLabel: 'Audit log reason (required)',
      confirmAction: 'Confirm Action',
      usageLimits: 'Today Usage vs Cloudflare Free Tier Limits',
      dailyHistory: 'Last 7 Days History',
      auditAction: 'Action',
      auditTarget: 'Target',
      auditAdmin: 'Admin',
      auditReason: 'Reason',
      auditResult: 'Result',
      auditTime: 'Timestamp',
      prev: 'Previous',
      next: 'Next',
      cancel: 'Cancel',
      userBannedToast: 'Player account suspended.',
      userUnbannedToast: 'Player suspension lifted.',
      roomClosedToast: 'Room closed and sockets disconnected.',
      moderatedToast: 'Moderation action applied and logged.',
      cloudSaveYes: 'Yes (v',
      cloudSaveNo: 'None',
      killsLbl: 'Kills',
      winsLbl: 'Wins',
      matchesLbl: 'Matches',
      deathsLbl: 'Deaths',
      scoreLbl: 'Score',
      timeMsLbl: 'Time (ms)',
      workerD1Lbl: 'Worker / D1',
      cloudSaveLbl: 'Cloud Save',
      winnerLbl: 'Winner',
      dayLbl: 'Day',
      httpLbl: 'HTTP',
      authLbl: 'Auth',
      d1ReadLbl: 'D1 Read',
      d1WriteLbl: 'D1 Write',
      doReqLbl: 'DO Req',
      errorsLbl: 'Errors',
      workerReqLbl: 'Worker Requests',
      d1RowsReadLbl: 'D1 Rows Read',
      d1RowsWrittenLbl: 'D1 Rows Written',
      doReqQuotaLbl: 'Durable Object Requests',
      roomPlayersTitle: 'Players in Room',
      connectedLbl: 'Connected',
      readyLbl: 'Ready',
      aliveLbl: 'Alive',
      yesLbl: 'Yes',
      noLbl: 'No',
      matchDetailsTitle: 'Match Scoreboard',
      durationLbl: 'Duration (s)',
      detailsBtn: 'Details'
    }
  };

  // In-memory auth state ONLY (never persisted to browser storage)
  let authToken = null;
  let adminUser = null;
  let lang = 'fa';
  let currentTab = 'overview';
  let usersFilter = { q: '', status: 'all', offset: 0 };
  let roomsFilter = 'active';
  let auditFilter = { actionType: '', offset: 0 };

  function t() { return I18N[lang]; }

  function fmtNum(val) {
    const n = Number(val || 0);
    return new Intl.NumberFormat(lang === 'fa' ? 'fa-IR' : 'en-US').format(n);
  }

  function fmtDate(ms) {
    if (!ms) return '-';
    try {
      return new Intl.DateTimeFormat(lang === 'fa' ? 'fa-IR' : 'en-US', {
        dateStyle: 'short',
        timeStyle: 'short'
      }).format(new Date(ms));
    } catch {
      return new Date(ms).toISOString();
    }
  }

  function el(tag, props, children) {
    const node = document.createElement(tag);
    if (props) {
      for (const [k, v] of Object.entries(props)) {
        if (v === undefined || v === null) continue;
        if (k === 'className') node.className = v;
        else if (k === 'text') node.textContent = String(v);
        else if (k.startsWith('on') && typeof v === 'function') {
          node.addEventListener(k.slice(2).toLowerCase(), v);
        } else {
          node.setAttribute(k, String(v));
        }
      }
    }
    if (children) {
      const arr = Array.isArray(children) ? children : [children];
      for (const child of arr) {
        if (child === null || child === undefined) continue;
        if (typeof child === 'string' || typeof child === 'number') {
          node.appendChild(document.createTextNode(String(child)));
        } else {
          node.appendChild(child);
        }
      }
    }
    return node;
  }

  function clearNode(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function showToast(msg) {
    const toast = document.getElementById('global-toast');
    toast.textContent = msg;
    toast.classList.remove('hidden');
    setTimeout(() => toast.classList.add('hidden'), 3500);
  }

  function openModal(title, contentNode) {
    document.getElementById('modal-title').textContent = title;
    const body = document.getElementById('modal-body');
    clearNode(body);
    body.appendChild(contentNode);
    document.getElementById('modal-backdrop').classList.remove('hidden');
  }

  function closeModal() {
    document.getElementById('modal-backdrop').classList.add('hidden');
    clearNode(document.getElementById('modal-body'));
  }

  async function apiFetch(path, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    if (authToken) headers['Authorization'] = 'Bearer ' + authToken;
    if (options.body && !headers['Content-Type']) headers['Content-Type'] = 'application/json';

    const res = await fetch(path, Object.assign({}, options, { headers }));
    let data = {};
    try { data = await res.json(); } catch { data = {}; }

    if (!res.ok) {
      if (res.status === 401 && authToken) {
        logoutLocal(t().errAuthExpired);
      }
      const err = new Error(data.error || t().errGeneric);
      err.status = res.status;
      err.data = data;
      throw err;
    }
    return data;
  }

  function applyTranslations() {
    const tr = t();
    document.documentElement.dir = tr.dir;
    document.documentElement.lang = lang;

    document.getElementById('login-lang-toggle').textContent = tr.langToggle;
    document.getElementById('console-lang-toggle').textContent = tr.langToggle;
    document.getElementById('login-title').textContent = tr.loginTitle;
    document.getElementById('login-subtitle').textContent = tr.loginSubtitle;
    document.getElementById('lbl-username').textContent = tr.lblUsername;
    document.getElementById('lbl-password').textContent = tr.lblPassword;
    document.getElementById('btn-login').textContent = tr.btnLogin;
    document.getElementById('login-note').textContent = tr.loginNote;

    document.getElementById('nav-brand-title').textContent = tr.navBrand;
    document.getElementById('admin-badge-label').textContent = tr.adminLabel;
    document.getElementById('btn-logout').textContent = tr.logout;
    document.getElementById('btn-refresh-tab').textContent = tr.refresh;

    for (const [key, tabInfo] of Object.entries(tr.tabs)) {
      const btn = document.getElementById('tab-' + key);
      if (btn) btn.textContent = tabInfo.nav;
    }
    const activeTabMeta = tr.tabs[currentTab];
    if (activeTabMeta) {
      document.getElementById('page-title').textContent = activeTabMeta.title;
      document.getElementById('page-subtitle').textContent = activeTabMeta.sub;
    }
  }

  function logoutLocal(errorMsg) {
    authToken = null;
    adminUser = null;
    closeModal();
    document.getElementById('console-view').classList.add('hidden');
    document.getElementById('login-view').classList.remove('hidden');
    const errBox = document.getElementById('login-error');
    if (errorMsg) {
      errBox.textContent = errorMsg;
      errBox.classList.remove('hidden');
    } else {
      errBox.classList.add('hidden');
    }
  }

  async function selectTab(tab) {
    currentTab = tab;
    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.classList.toggle('active', btn.getAttribute('data-tab') === tab);
    });
    applyTranslations();
    await loadCurrentTab();
  }

  async function loadCurrentTab() {
    const container = document.getElementById('tab-content');
    clearNode(container);
    container.appendChild(el('div', { className: 'card muted', text: t().loading }));
    try {
      if (currentTab === 'overview') await renderOverview(container);
      else if (currentTab === 'users') await renderUsers(container);
      else if (currentTab === 'rooms') await renderRooms(container);
      else if (currentTab === 'leaderboard') await renderLeaderboard(container);
      else if (currentTab === 'content') await window.SavannaCms.render(container, {
        el, clearNode, apiFetch,
        apiFetchBlob: async (path) => {
          const headers = {};
          if (authToken) headers['Authorization'] = 'Bearer ' + authToken;
          const res = await fetch(path, { headers });
          if (!res.ok) throw new Error('Preview fetch failed (HTTP ' + res.status + ')');
          return await res.blob();
        },
        showToast, openModal, closeModal, fmtNum, fmtDate, lang, baseTr: t()
      });
      else if (currentTab === 'monitoring') await renderMonitoring(container);
      else if (currentTab === 'audit') await renderAuditLogs(container);
    } catch (err) {
      clearNode(container);
      container.appendChild(el('div', { className: 'alert alert-danger', text: err.message || t().errGeneric }));
    }
  }

  async function renderOverview(container) {
    const tr = t();
    const data = await apiFetch('/admin/api/overview');
    const ov = data.overview;
    const sh = data.serverHealth;

    const pill = document.getElementById('health-pill');
    pill.textContent = sh.databaseConnected ? tr.healthy : tr.degraded;
    pill.className = 'pill ' + (sh.databaseConnected ? 'pill-ok' : 'pill-danger');

    clearNode(container);

    const kpis = [
      [tr.kpi.totalUsers, fmtNum(ov.totalUsers)],
      [tr.kpi.onlinePlayers, fmtNum(ov.onlineActivePlayers)],
      [tr.kpi.activeRooms, fmtNum(ov.activeRooms)],
      [tr.kpi.completedMatches, fmtNum(ov.totalCompletedMatches)],
      [tr.kpi.totalKills, fmtNum(ov.totalEliminations)],
      [tr.kpi.bannedUsers, fmtNum(ov.bannedUsers)]
    ];

    container.appendChild(
      el('div', { className: 'kpi-grid' }, kpis.map(([label, val]) =>
        el('div', { className: 'card' }, [
          el('div', { className: 'kpi-label', text: label }),
          el('div', { className: 'kpi-value', text: val })
        ])
      ))
    );

    const healthCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.serverHealth }),
      el('div', { className: 'detail-grid' }, [
        el('div', { className: 'detail-box' }, [
          el('div', { className: 'muted', text: tr.d1Latency }),
          el('strong', { text: fmtNum(sh.d1LatencyMs) + ' ms' })
        ]),
        el('div', { className: 'detail-box' }, [
          el('div', { className: 'muted', text: tr.apiErrorsToday }),
          el('strong', { text: fmtNum(data.usage.counters.apiErrors) })
        ]),
        el('div', { className: 'detail-box' }, [
          el('div', { className: 'muted', text: tr.workerD1Lbl }),
          el('strong', { text: sh.status + ' (' + sh.apiVersion + ')' })
        ])
      ])
    ]);

    const regRows = data.recentRegistrations.length === 0
      ? [el('tr', null, el('td', { colSpan: 5, className: 'muted', text: tr.noData }))]
      : data.recentRegistrations.map((u) =>
          el('tr', null, [
            el('td', { className: 'mono', text: u.username }),
            el('td', { text: u.displayName }),
            el('td', null, el('span', { className: 'pill ' + (u.role === 'admin' ? 'pill-info' : 'pill-ok'), text: u.role === 'admin' ? tr.roleAdmin : tr.rolePlayer })),
            el('td', null, el('span', { className: 'pill ' + (u.isBanned ? 'pill-danger' : 'pill-ok'), text: u.isBanned ? tr.statusBanned : tr.statusActive })),
            el('td', { text: fmtDate(u.createdAt) })
          ])
        );

    const regCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.recentRegs }),
      el('div', { className: 'table-wrap' },
        el('table', null, [
          el('thead', null, el('tr', null, [
            el('th', { text: tr.colUser }),
            el('th', { text: tr.lblUsername }),
            el('th', { text: tr.colRole }),
            el('th', { text: tr.colStatus }),
            el('th', { text: tr.colDates })
          ])),
          el('tbody', null, regRows)
        ])
      )
    ]);

    container.appendChild(el('div', { className: 'grid-2' }, [healthCard, regCard]));
  }

  async function renderUsers(container) {
    const tr = t();
    const params = new URLSearchParams({
      q: usersFilter.q,
      status: usersFilter.status,
      limit: '20',
      offset: String(usersFilter.offset)
    });
    const data = await apiFetch('/admin/api/users?' + params.toString());
    clearNode(container);

    const searchInput = el('input', {
      type: 'search',
      placeholder: tr.searchPlaceholder,
      value: usersFilter.q
    });
    const statusSelect = el('select', null, [
      el('option', { value: 'all', text: tr.filterAll }),
      el('option', { value: 'active', text: tr.filterActive }),
      el('option', { value: 'banned', text: tr.filterBanned }),
      el('option', { value: 'admins', text: tr.filterAdmins })
    ]);
    statusSelect.value = usersFilter.status;

    const toolbar = el('form', {
      className: 'toolbar',
      onsubmit: (e) => {
        e.preventDefault();
        usersFilter.q = searchInput.value.trim();
        usersFilter.status = statusSelect.value;
        usersFilter.offset = 0;
        loadCurrentTab();
      }
    }, [
      searchInput,
      statusSelect,
      el('button', { type: 'submit', className: 'btn btn-primary', text: tr.searchBtn })
    ]);

    const rows = data.users.length === 0
      ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: tr.noData }))]
      : data.users.map((u) => {
          const actions = [
            el('button', {
              type: 'button',
              className: 'btn btn-secondary btn-sm',
              text: tr.inspect,
              onclick: () => openUserDetailModal(u.id)
            })
          ];
          if (u.role !== 'admin') {
            if (u.isBanned) {
              actions.push(el('button', {
                type: 'button',
                className: 'btn btn-success btn-sm',
                text: tr.unban,
                onclick: () => openUnbanModal(u)
              }));
            } else {
              actions.push(el('button', {
                type: 'button',
                className: 'btn btn-danger btn-sm',
                text: tr.ban,
                onclick: () => openBanModal(u)
              }));
            }
          }
          return el('tr', null, [
            el('td', null, [
              el('div', { className: 'mono', text: u.username }),
              el('div', { className: 'muted', text: u.displayName })
            ]),
            el('td', null, el('span', {
              className: 'pill ' + (u.role === 'admin' ? 'pill-info' : 'pill-ok'),
              text: u.role === 'admin' ? tr.roleAdmin : tr.rolePlayer
            })),
            el('td', null, [
              el('span', {
                className: 'pill ' + (u.isBanned ? 'pill-danger' : 'pill-ok'),
                text: u.isBanned ? tr.statusBanned : tr.statusActive
              }),
              u.isBanned && u.banReason ? el('div', { className: 'muted', text: u.banReason }) : null
            ]),
            el('td', { text: fmtNum(u.stats.kills) + ' K / ' + fmtNum(u.stats.wins) + ' W / ' + fmtNum(u.stats.matchesPlayed) + ' M' }),
            el('td', { text: fmtDate(u.createdAt) }),
            el('td', null, el('div', { className: 'actions-row' }, actions))
          ]);
        });

    const pager = el('div', { className: 'toolbar' }, [
      el('button', {
        type: 'button',
        className: 'btn btn-secondary btn-sm',
        text: tr.prev,
        disabled: usersFilter.offset <= 0 ? 'disabled' : null,
        onclick: () => { usersFilter.offset = Math.max(0, usersFilter.offset - 20); loadCurrentTab(); }
      }),
      el('span', { className: 'muted', text: fmtNum(usersFilter.offset + 1) + ' - ' + fmtNum(Math.min(usersFilter.offset + data.users.length, data.total)) + ' / ' + fmtNum(data.total) }),
      el('button', {
        type: 'button',
        className: 'btn btn-secondary btn-sm',
        text: tr.next,
        disabled: usersFilter.offset + data.users.length >= data.total ? 'disabled' : null,
        onclick: () => { usersFilter.offset += 20; loadCurrentTab(); }
      })
    ]);

    container.appendChild(el('div', { className: 'card' }, [
      toolbar,
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: tr.colUser }),
          el('th', { text: tr.colRole }),
          el('th', { text: tr.colStatus }),
          el('th', { text: tr.colStats }),
          el('th', { text: tr.colDates }),
          el('th', { text: tr.colActions })
        ])),
        el('tbody', null, rows)
      ])),
      pager
    ]));
  }

  async function openUserDetailModal(userId) {
    const tr = t();
    openModal(tr.inspect, el('div', { className: 'muted', text: tr.loading }));
    try {
      const data = await apiFetch('/admin/api/users/' + encodeURIComponent(userId));
      const u = data.user;
      const st = data.stats;

      const wrap = el('div', { className: 'form-stack' }, [
        el('div', { className: 'detail-grid' }, [
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.lblUsername }), el('strong', { className: 'mono', text: u.username })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.colStatus }), el('strong', { text: u.isBanned ? tr.statusBanned : tr.statusActive })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.cloudSaveLbl }), el('strong', { text: u.hasCloudSave ? tr.cloudSaveYes + fmtNum(u.cloudSaveVersion) + ')' : tr.cloudSaveNo })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.killsLbl + ' / ' + tr.deathsLbl }), el('strong', { text: fmtNum(st.kills) + ' / ' + fmtNum(st.deaths) })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.winsLbl + ' / ' + tr.matchesLbl }), el('strong', { text: fmtNum(st.wins) + ' / ' + fmtNum(st.matchesPlayed) })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.scoreLbl }), el('strong', { text: fmtNum(st.totalScore) })])
        ]),
        u.isBanned ? el('div', { className: 'alert alert-danger', text: (u.banReason || '-') + ' (' + fmtDate(u.bannedAt) + ')' }) : null,
        el('h4', { text: tr.parkourTop }),
        data.parkourRecords.length === 0
          ? el('div', { className: 'muted', text: tr.noData })
          : el('div', { className: 'table-wrap' }, el('table', null, [
              el('tbody', null, data.parkourRecords.map((pk) => el('tr', null, [
                el('td', { className: 'mono', text: pk.courseId }),
                el('td', { text: fmtNum(pk.bestTimeMs) + ' ms' }),
                el('td', { text: fmtDate(pk.achievedAt) })
              ])))
            ])),
        el('h4', { text: tr.recentMatches }),
        data.recentMatches.length === 0
          ? el('div', { className: 'muted', text: tr.noData })
          : el('div', { className: 'table-wrap' }, el('table', null, [
              el('tbody', null, data.recentMatches.map((m) => el('tr', null, [
                el('td', { className: 'mono', text: m.roomCode }),
                el('td', { text: m.mode }),
                el('td', { text: fmtNum(m.kills) + ' K / ' + fmtNum(m.deaths) + ' D' }),
                el('td', { text: fmtDate(m.endedAt) })
              ])))
            ]))
      ]);

      openModal(u.displayName + ' (' + u.username + ')', wrap);
    } catch (err) {
      openModal(tr.inspect, el('div', { className: 'alert alert-danger', text: err.message }));
    }
  }

  function openBanModal(user) {
    const tr = t();
    const reasonInput = el('textarea', { rows: '3', required: 'required', minlength: '3', maxlength: '280' });
    const errBox = el('div', { className: 'alert alert-danger hidden' });
    const form = el('form', {
      className: 'form-stack',
      onsubmit: async (e) => {
        e.preventDefault();
        errBox.classList.add('hidden');
        try {
          await apiFetch('/admin/api/users/' + encodeURIComponent(user.id) + '/ban', {
            method: 'POST',
            body: JSON.stringify({ reason: reasonInput.value.trim() })
          });
          closeModal();
          showToast(tr.userBannedToast);
          await loadCurrentTab();
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      }
    }, [
      el('div', { className: 'muted', text: user.username + ' — ' + user.displayName }),
      el('label', { className: 'field' }, [el('span', { text: tr.banReasonLabel }), reasonInput]),
      errBox,
      el('div', { className: 'actions-row' }, [
        el('button', { type: 'submit', className: 'btn btn-danger', text: tr.confirmBan }),
        el('button', { type: 'button', className: 'btn btn-ghost', text: tr.cancel, onclick: closeModal })
      ])
    ]);
    openModal(tr.banPromptTitle, form);
  }

  function openUnbanModal(user) {
    const tr = t();
    const reasonInput = el('input', { type: 'text', maxlength: '280' });
    const errBox = el('div', { className: 'alert alert-danger hidden' });
    const form = el('form', {
      className: 'form-stack',
      onsubmit: async (e) => {
        e.preventDefault();
        errBox.classList.add('hidden');
        try {
          await apiFetch('/admin/api/users/' + encodeURIComponent(user.id) + '/unban', {
            method: 'POST',
            body: JSON.stringify({ reason: reasonInput.value.trim() })
          });
          closeModal();
          showToast(tr.userUnbannedToast);
          await loadCurrentTab();
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      }
    }, [
      el('div', { className: 'muted', text: user.username + ' — ' + user.displayName }),
      el('label', { className: 'field' }, [el('span', { text: tr.unbanReasonLabel }), reasonInput]),
      errBox,
      el('div', { className: 'actions-row' }, [
        el('button', { type: 'submit', className: 'btn btn-success', text: tr.confirmUnban }),
        el('button', { type: 'button', className: 'btn btn-ghost', text: tr.cancel, onclick: closeModal })
      ])
    ]);
    openModal(tr.unbanPromptTitle, form);
  }

  async function renderRooms(container) {
    const tr = t();
    const data = await apiFetch('/admin/api/rooms?status=' + encodeURIComponent(roomsFilter));
    clearNode(container);

    const filterSel = el('select', {
      onchange: () => { roomsFilter = filterSel.value; loadCurrentTab(); }
    }, [
      el('option', { value: 'active', text: tr.activeRoomsOnly }),
      el('option', { value: 'all', text: tr.allRooms })
    ]);
    filterSel.value = roomsFilter;

    const rows = data.rooms.length === 0
      ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: tr.noData }))]
      : data.rooms.map((r) => {
          const isClosable = r.status === 'waiting' || r.status === 'in_progress';
          const statusCls = r.status === 'in_progress' ? 'pill-warn' : r.status === 'waiting' ? 'pill-ok' : 'pill-danger';
          const actions = [
            el('button', {
              type: 'button',
              className: 'btn btn-secondary btn-sm',
              text: tr.inspect,
              onclick: () => openRoomDetailModal(r)
            })
          ];
          if (isClosable) {
            actions.push(el('button', {
              type: 'button',
              className: 'btn btn-danger btn-sm',
              text: tr.closeRoom,
              onclick: () => openCloseRoomModal(r)
            }));
          }
          return el('tr', null, [
            el('td', null, [
              el('div', { className: 'mono', text: r.roomCode }),
              el('div', { className: 'muted', text: r.title })
            ]),
            el('td', { className: 'mono', text: r.hostUsername }),
            el('td', { text: r.mode }),
            el('td', { text: fmtNum(r.currentPlayers) + ' / ' + fmtNum(r.maxPlayers) + ' (' + fmtNum(r.connectedSockets) + ' WS)' }),
            el('td', null, el('span', { className: 'pill ' + statusCls, text: r.status })),
            el('td', null, el('div', { className: 'actions-row' }, actions))
          ]);
        });

    container.appendChild(el('div', { className: 'card' }, [
      el('div', { className: 'toolbar' }, [filterSel]),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: tr.roomCode }),
          el('th', { text: tr.roomHost }),
          el('th', { text: tr.roomMode }),
          el('th', { text: tr.roomOccupancy }),
          el('th', { text: tr.roomStatus }),
          el('th', { text: tr.colActions })
        ])),
        el('tbody', null, rows)
      ]))
    ]));
  }

  function openRoomDetailModal(room) {
    const tr = t();
    const players = room.players || [];
    const body = el('div', { className: 'form-stack' }, [
      el('div', { className: 'detail-grid' }, [
        el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomCode }), el('strong', { className: 'mono', text: room.roomCode })]),
        el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomHost }), el('strong', { className: 'mono', text: room.hostUsername })]),
        el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomStatus }), el('strong', { text: room.status })]),
        el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomOccupancy }), el('strong', { text: fmtNum(room.currentPlayers) + ' / ' + fmtNum(room.maxPlayers) + ' (' + fmtNum(room.connectedSockets) + ' WS)' })])
      ]),
      el('h4', { text: tr.roomPlayersTitle }),
      players.length === 0
        ? el('div', { className: 'muted', text: tr.noData })
        : el('div', { className: 'table-wrap' }, el('table', null, [
            el('thead', null, el('tr', null, [
              el('th', { text: tr.colUser }),
              el('th', { text: tr.connectedLbl }),
              el('th', { text: tr.readyLbl }),
              el('th', { text: tr.aliveLbl }),
              el('th', { text: tr.killsLbl + ' / ' + tr.deathsLbl }),
              el('th', { text: tr.scoreLbl })
            ])),
            el('tbody', null, players.map((p) => el('tr', null, [
              el('td', { className: 'mono', text: p.username + ' (' + p.displayName + ')' }),
              el('td', { text: p.connected ? tr.yesLbl : tr.noLbl }),
              el('td', { text: p.ready ? tr.yesLbl : tr.noLbl }),
              el('td', { text: p.alive ? tr.yesLbl : tr.noLbl }),
              el('td', { text: fmtNum(p.kills) + ' / ' + fmtNum(p.deaths) }),
              el('td', { text: fmtNum(p.score) })
            ])))
          ]))
    ]);
    openModal(room.roomCode + ' — ' + room.title, body);
  }

  function openCloseRoomModal(room) {
    const tr = t();
    const reasonInput = el('input', { type: 'text', maxlength: '180', value: 'Closed by administrator' });
    const errBox = el('div', { className: 'alert alert-danger hidden' });
    const form = el('form', {
      className: 'form-stack',
      onsubmit: async (e) => {
        e.preventDefault();
        errBox.classList.add('hidden');
        try {
          await apiFetch('/admin/api/rooms/' + encodeURIComponent(room.roomCode) + '/close', {
            method: 'POST',
            body: JSON.stringify({ reason: reasonInput.value.trim() })
          });
          closeModal();
          showToast(tr.roomClosedToast);
          await loadCurrentTab();
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      }
    }, [
      el('div', { className: 'mono', text: room.roomCode + ' — ' + room.title }),
      el('label', { className: 'field' }, [el('span', { text: tr.closeRoomReasonLabel }), reasonInput]),
      errBox,
      el('div', { className: 'actions-row' }, [
        el('button', { type: 'submit', className: 'btn btn-danger', text: tr.confirmCloseRoom }),
        el('button', { type: 'button', className: 'btn btn-ghost', text: tr.cancel, onclick: closeModal })
      ])
    ]);
    openModal(tr.closeRoomTitle, form);
  }

  function openModerationModal(endpoint, labelText) {
    const tr = t();
    const reasonInput = el('textarea', { rows: '3', required: 'required', minlength: '3', maxlength: '240' });
    const errBox = el('div', { className: 'alert alert-danger hidden' });
    const form = el('form', {
      className: 'form-stack',
      onsubmit: async (e) => {
        e.preventDefault();
        errBox.classList.add('hidden');
        try {
          await apiFetch(endpoint, {
            method: 'POST',
            body: JSON.stringify({ reason: reasonInput.value.trim() })
          });
          closeModal();
          showToast(tr.moderatedToast);
          await loadCurrentTab();
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        }
      }
    }, [
      el('div', { className: 'muted', text: labelText }),
      el('label', { className: 'field' }, [el('span', { text: tr.moderationReasonLabel }), reasonInput]),
      errBox,
      el('div', { className: 'actions-row' }, [
        el('button', { type: 'submit', className: 'btn btn-danger', text: tr.confirmAction }),
        el('button', { type: 'button', className: 'btn btn-ghost', text: tr.cancel, onclick: closeModal })
      ])
    ]);
    openModal(tr.moderationReasonTitle, form);
  }

  async function openMatchesModal(matchId) {
    const tr = t();
    openModal(tr.matchDetailsTitle, el('div', { className: 'muted', text: tr.loading }));
    try {
      const data = await apiFetch('/admin/api/matches?limit=30');
      const match = (data.matches || []).find((m) => m.matchId === matchId);
      if (!match) {
        openModal(tr.matchDetailsTitle, el('div', { className: 'muted', text: tr.noData }));
        return;
      }
      const body = el('div', { className: 'form-stack' }, [
        el('div', { className: 'detail-grid' }, [
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomCode }), el('strong', { className: 'mono', text: match.roomCode })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.roomMode }), el('strong', { text: match.mode })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.winnerLbl }), el('strong', { className: 'mono', text: match.winnerUsername || '-' })]),
          el('div', { className: 'detail-box' }, [el('div', { className: 'muted', text: tr.durationLbl }), el('strong', { text: fmtNum(Math.round((match.durationMs || 0) / 1000)) })])
        ]),
        el('div', { className: 'table-wrap' }, el('table', null, [
          el('thead', null, el('tr', null, [
            el('th', { text: '#' }),
            el('th', { text: tr.colUser }),
            el('th', { text: tr.killsLbl }),
            el('th', { text: tr.deathsLbl }),
            el('th', { text: tr.scoreLbl })
          ])),
          el('tbody', null, (match.players || []).map((p) => el('tr', null, [
            el('td', { text: fmtNum(p.placement) }),
            el('td', { className: 'mono', text: p.username + ' (' + p.displayName + ')' }),
            el('td', { text: fmtNum(p.kills) }),
            el('td', { text: fmtNum(p.deaths) }),
            el('td', { text: fmtNum(p.score) })
          ])))
        ]))
      ]);
      openModal(tr.matchDetailsTitle + ' — ' + match.roomCode, body);
    } catch (err) {
      openModal(tr.matchDetailsTitle, el('div', { className: 'alert alert-danger', text: err.message }));
    }
  }

  async function renderLeaderboard(container) {
    const tr = t();
    const data = await apiFetch('/admin/api/leaderboard');
    clearNode(container);

    const shooterCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.shooterTop }),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: '#' }),
          el('th', { text: tr.colUser }),
          el('th', { text: tr.killsLbl }),
          el('th', { text: tr.winsLbl }),
          el('th', { text: tr.scoreLbl }),
          el('th', { text: tr.colActions })
        ])),
        el('tbody', null, data.shooterRankings.length === 0
          ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: tr.noData }))]
          : data.shooterRankings.map((r) => el('tr', null, [
              el('td', { text: fmtNum(r.rank) }),
              el('td', { className: 'mono', text: r.username + ' (' + r.displayName + ')' }),
              el('td', { text: fmtNum(r.kills) }),
              el('td', { text: fmtNum(r.wins) }),
              el('td', { text: fmtNum(r.totalScore) }),
              el('td', null, el('button', {
                type: 'button',
                className: 'btn btn-danger btn-sm',
                text: tr.resetStats,
                onclick: () => openModerationModal('/admin/api/leaderboard/stats/' + encodeURIComponent(r.userId) + '/reset', r.username)
              }))
            ]))
        )
      ]))
    ]);

    const parkourCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.parkourTop }),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: '#' }),
          el('th', { text: tr.colUser }),
          el('th', { text: tr.timeMsLbl }),
          el('th', { text: tr.colActions })
        ])),
        el('tbody', null, data.parkourRecords.length === 0
          ? [el('tr', null, el('td', { colSpan: 4, className: 'muted', text: tr.noData }))]
          : data.parkourRecords.map((pk) => el('tr', null, [
              el('td', { text: fmtNum(pk.rank) }),
              el('td', { className: 'mono', text: pk.username + ' [' + pk.courseId + ']' }),
              el('td', { text: fmtNum(pk.bestTimeMs) }),
              el('td', null, el('button', {
                type: 'button',
                className: 'btn btn-danger btn-sm',
                text: tr.removeRecord,
                onclick: () => openModerationModal('/admin/api/leaderboard/parkour/' + encodeURIComponent(pk.recordId) + '/remove', pk.username + ' - ' + pk.bestTimeMs + 'ms')
              }))
            ]))
        )
      ]))
    ]);

    const matchesCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.recentMatches }),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: tr.roomCode }),
          el('th', { text: tr.roomMode }),
          el('th', { text: tr.winnerLbl }),
          el('th', { text: tr.colDates }),
          el('th', { text: tr.colActions })
        ])),
        el('tbody', null, data.recentMatches.length === 0
          ? [el('tr', null, el('td', { colSpan: 5, className: 'muted', text: tr.noData }))]
          : data.recentMatches.map((m) => el('tr', null, [
              el('td', { className: 'mono', text: m.roomCode }),
              el('td', { text: m.mode }),
              el('td', { className: 'mono', text: m.winnerUsername || '-' }),
              el('td', { text: fmtDate(m.endedAt) }),
              el('td', null, el('button', {
                type: 'button',
                className: 'btn btn-secondary btn-sm',
                text: tr.detailsBtn,
                onclick: () => openMatchesModal(m.matchId)
              }))
            ]))
        )
      ]))
    ]);

    container.appendChild(el('div', { className: 'grid-2' }, [shooterCard, parkourCard]));
    container.appendChild(matchesCard);
  }

  async function renderMonitoring(container) {
    const tr = t();
    const data = await apiFetch('/admin/api/usage');
    const today = data.today;
    clearNode(container);

    const metrics = [
      [tr.workerReqLbl, today.counters.httpRequests, today.freeTierLimits.workerRequestsPerDay, today.estimatedUtilizationPct.workerRequests],
      [tr.d1RowsReadLbl, today.counters.d1Reads, today.freeTierLimits.d1RowsReadPerDay, today.estimatedUtilizationPct.d1Reads],
      [tr.d1RowsWrittenLbl, today.counters.d1Writes, today.freeTierLimits.d1RowsWrittenPerDay, today.estimatedUtilizationPct.d1Writes],
      [tr.doReqQuotaLbl, today.counters.doRequests, today.freeTierLimits.doRequestsPerDay, today.estimatedUtilizationPct.doRequests]
    ];

    const warningNodes = (today.quotaWarnings || []).map((w) =>
      el('div', {
        className: 'alert ' + (w.level === 'critical' ? 'alert-danger' : 'alert-warn'),
        text: w.resource + ': ' + w.pct + '%'
      })
    );

    const quotaCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.usageLimits }),
      ...warningNodes,
      el('div', { className: 'kpi-grid' }, metrics.map(([label, used, limit, pct]) => {
        const cls = pct >= 90 ? 'danger' : pct >= 70 ? 'warn' : '';
        return el('div', { className: 'detail-box' }, [
          el('div', { className: 'muted', text: label }),
          el('strong', { text: fmtNum(used) + ' / ' + fmtNum(limit) + ' (' + pct + '%)' }),
          el('div', { className: 'progress-track' }, el('div', {
            className: 'progress-fill ' + cls,
            style: 'width: ' + Math.min(100, Math.max(1, pct)) + '%'
          }))
        ]);
      }))
    ]);

    const historyCard = el('div', { className: 'card' }, [
      el('h3', { className: 'card-title', text: tr.dailyHistory }),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: tr.dayLbl }),
          el('th', { text: tr.httpLbl }),
          el('th', { text: tr.authLbl }),
          el('th', { text: tr.d1ReadLbl }),
          el('th', { text: tr.d1WriteLbl }),
          el('th', { text: tr.doReqLbl }),
          el('th', { text: tr.errorsLbl })
        ])),
        el('tbody', null, data.recentDays.length === 0
          ? [el('tr', null, el('td', { colSpan: 7, className: 'muted', text: tr.noData }))]
          : data.recentDays.map((d) => el('tr', null, [
              el('td', { className: 'mono', text: d.dayKey }),
              el('td', { text: fmtNum(d.httpRequests) }),
              el('td', { text: fmtNum(d.authOps) }),
              el('td', { text: fmtNum(d.d1Reads) }),
              el('td', { text: fmtNum(d.d1Writes) }),
              el('td', { text: fmtNum(d.doRequests) }),
              el('td', { text: fmtNum(d.apiErrors) })
            ]))
        )
      ]))
    ]);

    container.appendChild(quotaCard);
    container.appendChild(historyCard);
  }

  async function renderAuditLogs(container) {
    const tr = t();
    const params = new URLSearchParams({
      limit: '30',
      offset: String(auditFilter.offset)
    });
    if (auditFilter.actionType) params.set('actionType', auditFilter.actionType);
    const data = await apiFetch('/admin/api/audit-logs?' + params.toString());
    clearNode(container);

    const actionSelect = el('select', {
      onchange: () => {
        auditFilter.actionType = actionSelect.value;
        auditFilter.offset = 0;
        loadCurrentTab();
      }
    }, [
      el('option', { value: '', text: tr.filterAll }),
      el('option', { value: 'user_ban', text: 'user_ban' }),
      el('option', { value: 'user_unban', text: 'user_unban' }),
      el('option', { value: 'room_close', text: 'room_close' }),
      el('option', { value: 'parkour_record_remove', text: 'parkour_record_remove' }),
      el('option', { value: 'player_stats_reset', text: 'player_stats_reset' }),
      el('option', { value: 'cms_map_publish', text: 'cms_map_publish' }),
      el('option', { value: 'cms_announcement_publish', text: 'cms_announcement_publish' }),
      el('option', { value: 'cms_config_publish', text: 'cms_config_publish' }),
      el('option', { value: 'cms_release_rollback', text: 'cms_release_rollback' }),
      el('option', { value: 'cms_update_preview', text: 'cms_update_preview' }),
      el('option', { value: 'cms_update_test_start', text: 'cms_update_test_start' }),
      el('option', { value: 'cms_update_test_complete', text: 'cms_update_test_complete' }),
      el('option', { value: 'cms_update_approve', text: 'cms_update_approve' }),
      el('option', { value: 'cms_update_reject', text: 'cms_update_reject' }),
      el('option', { value: 'cms_update_publish', text: 'cms_update_publish' }),
      el('option', { value: 'cms_update_return_draft', text: 'cms_update_return_draft' }),
      el('option', { value: 'cms_draft_edit', text: 'cms_draft_edit' })
    ]);
    actionSelect.value = auditFilter.actionType;

    const rows = data.logs.length === 0
      ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: tr.noData }))]
      : data.logs.map((l) => el('tr', null, [
          el('td', { text: fmtDate(l.createdAt) }),
          el('td', { className: 'mono', text: l.adminUsername }),
          el('td', null, el('span', { className: 'pill pill-info mono', text: l.actionType })),
          el('td', { className: 'mono', text: l.targetType + ':' + l.targetId }),
          el('td', { text: l.reason || '-' }),
          el('td', null, el('span', { className: 'pill ' + (l.result === 'success' ? 'pill-ok' : 'pill-danger'), text: l.result }))
        ]));

    const pager = el('div', { className: 'toolbar' }, [
      el('button', {
        type: 'button',
        className: 'btn btn-secondary btn-sm',
        text: tr.prev,
        disabled: auditFilter.offset <= 0 ? 'disabled' : null,
        onclick: () => { auditFilter.offset = Math.max(0, auditFilter.offset - 30); loadCurrentTab(); }
      }),
      el('span', {
        className: 'muted',
        text: data.total === 0
          ? fmtNum(0)
          : fmtNum(auditFilter.offset + 1) + ' - ' + fmtNum(Math.min(auditFilter.offset + data.logs.length, data.total)) + ' / ' + fmtNum(data.total)
      }),
      el('button', {
        type: 'button',
        className: 'btn btn-secondary btn-sm',
        text: tr.next,
        disabled: auditFilter.offset + data.logs.length >= data.total ? 'disabled' : null,
        onclick: () => { auditFilter.offset += 30; loadCurrentTab(); }
      })
    ]);

    container.appendChild(el('div', { className: 'card' }, [
      el('div', { className: 'toolbar' }, [actionSelect]),
      el('div', { className: 'table-wrap' }, el('table', null, [
        el('thead', null, el('tr', null, [
          el('th', { text: tr.auditTime }),
          el('th', { text: tr.auditAdmin }),
          el('th', { text: tr.auditAction }),
          el('th', { text: tr.auditTarget }),
          el('th', { text: tr.auditReason }),
          el('th', { text: tr.auditResult })
        ])),
        el('tbody', null, rows)
      ])),
      pager
    ]));
  }

  document.addEventListener('DOMContentLoaded', () => {
    applyTranslations();

    const toggleLang = () => {
      lang = lang === 'fa' ? 'en' : 'fa';
      applyTranslations();
      if (authToken) loadCurrentTab();
    };
    document.getElementById('login-lang-toggle').addEventListener('click', toggleLang);
    document.getElementById('console-lang-toggle').addEventListener('click', toggleLang);

    document.getElementById('modal-close').addEventListener('click', closeModal);
    document.getElementById('modal-backdrop').addEventListener('click', (e) => {
      if (e.target && e.target.id === 'modal-backdrop') closeModal();
    });

    document.getElementById('btn-refresh-tab').addEventListener('click', loadCurrentTab);

    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.addEventListener('click', () => {
        const tab = btn.getAttribute('data-tab');
        if (tab) selectTab(tab);
      });
    });

    document.getElementById('btn-logout').addEventListener('click', async () => {
      try { await apiFetch('/auth/logout', { method: 'POST' }); } catch {}
      logoutLocal();
    });

    document.getElementById('login-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = document.getElementById('login-error');
      errBox.classList.add('hidden');
      const identifier = document.getElementById('inp-username').value.trim();
      const password = document.getElementById('inp-password').value;
      const loginPayload = identifier.includes('@')
        ? { email: identifier, password }
        : { username: identifier, password };

      try {
        const res = await fetch('/auth/login', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(loginPayload)
        });
        const data = await res.json();
        if (!res.ok) {
          throw new Error(data.error || t().errGeneric);
        }
        if (!data.user || data.user.role !== 'admin' || data.user.isOwner !== true) {
          throw new Error(t().errAdminOnly);
        }
        authToken = data.token;
        adminUser = data.user;
        // Double-verify with protected owner-only admin API
        await apiFetch('/admin/api/overview');

        document.getElementById('inp-password').value = '';
        document.getElementById('admin-username-display').textContent = adminUser.email || adminUser.username;
        document.getElementById('login-view').classList.add('hidden');
        document.getElementById('console-view').classList.remove('hidden');
        await selectTab('overview');
      } catch (err) {
        authToken = null;
        adminUser = null;
        errBox.textContent = err.message || t().errGeneric;
        errBox.classList.remove('hidden');
      }
    });
  });
})();
`;

import { ADMIN_CMS_JS } from './cmsClientJs';
import { authenticateUserToken, extractBearerToken } from '../middleware/auth';

const adminUiRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

const CSP_POLICY =
  "default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

adminUiRoutes.get('/admin', async (c) => {
  const authHeader = c.req.header('Authorization');
  if (authHeader) {
    const token = extractBearerToken(authHeader);
    if (!token) {
      return c.json({ error: 'Authentication required.' }, 401);
    }
    const authResult = await authenticateUserToken(token, c.env);
    if (!authResult.ok) {
      return c.json({ error: 'Invalid or expired session token.' }, authResult.reason === 'banned' ? 403 : 401);
    }
    if (authResult.role !== 'admin' || !authResult.isOwner) {
      return c.json({ error: 'Forbidden: exclusive owner administrator access required.' }, 403);
    }
  }

  c.header('Content-Security-Policy', CSP_POLICY);
  c.header('X-Content-Type-Options', 'nosniff');
  c.header('X-Frame-Options', 'DENY');
  c.header('Referrer-Policy', 'no-referrer');
  return c.html(ADMIN_HTML);
});

adminUiRoutes.get('/admin/styles.css', (c) => {
  c.header('Content-Type', 'text/css; charset=utf-8');
  c.header('X-Content-Type-Options', 'nosniff');
  return c.body(ADMIN_CSS, 200);
});

adminUiRoutes.get('/admin/cms.js', (c) => {
  c.header('Content-Type', 'application/javascript; charset=utf-8');
  c.header('X-Content-Type-Options', 'nosniff');
  return c.body(ADMIN_CMS_JS, 200);
});

adminUiRoutes.get('/admin/app.js', (c) => {
  c.header('Content-Type', 'application/javascript; charset=utf-8');
  c.header('X-Content-Type-Options', 'nosniff');
  return c.body(ADMIN_JS, 200);
});

export default adminUiRoutes;

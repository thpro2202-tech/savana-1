export const ADMIN_CMS_JS = `'use strict';

(function () {
  const CMS_I18N = {
    fa: {
      liveUpdateCenterTitle: 'مرکز به‌روزرسانی زنده (LIVE UPDATE CENTER)',
      liveUpdateCenterHint: 'هیچ محتوایی خودکار منتشر نمی‌شود. مسیر اجباری: پیش‌نویس ← پیش‌نمایش ← تست ← تایید مالک ← تایید نهایی انتشار.',
      tabDrafts: 'پیش‌نویس‌ها (Drafts)',
      tabMyPreviews: 'پیش‌نمایش‌های من',
      tabTesting: 'در حال تست',
      tabApproved: 'تاییدشده (آماده انتشار)',
      tabPublished: 'منتشرشده',
      tabReleases: 'تاریخچه انتشار',
      subnavCreateMap: 'ثبت نقشه جدید',
      subnavCreateAnn: 'ثبت اطلاعیه / رویداد',
      subnavCreateAsset: 'آپلود تصویر / فایل',
      subnavCreateConfig: 'پیش‌نویس تنظیمات',
      activeRelease: 'نسخه فعال محتوا',
      publishedMaps: 'نقشه‌های منتشرشده',
      publishedAnns: 'اطلاعیه‌های فعال',
      storageBackend: 'بستر ذخیره دارایی‌ها',
      storageUsed: 'فضای مصرفی CMS',
      r2Note: 'محدودیت ذخیره‌سازی: در حالت D1، هر ردیف Base64 حداکثر ۱٬۰۰۰٬۰۰۰ بایت (~۷۵۰KB فایل اصلی) برای رعایت ایمن سقف ~۲MB ردیف D1 و مجموع ۱۰MB رمزگذاری‌شده است. برای فایل‌های بزرگ‌تر R2 اختیاری را متصل کنید.',
      draftOnlyNote: 'تمامی موارد جدید فقط به صورت پیش‌نویس (DRAFT) ذخیره می‌شوند و برای بازیکنان عادی نامرئی هستند.',
      openPreviewBtn: 'باز کردن پیش‌نمایش',
      startTestingBtn: 'شروع تست',
      markTestCompleteBtn: 'پایان تست و ثبت نتیجه',
      returnToDraftBtn: 'بازگشت به پیش‌نویس',
      approveBtn: 'تایید برای انتشار',
      rejectBtn: 'رد به‌روزرسانی',
      editDraftBtn: 'ویرایش پیش‌نویس',
      publishBtn: 'انتشار نهایی',
      unpublishBtn: 'لغو انتشار',
      publishConfirmTitle: 'تایید نهایی انتشار عمومی',
      publishConfirmCheck: 'این به‌روزرسانی را تست کرده‌ام و انتشار آن برای تمام بازیکنان سازگار را تایید می‌کنم.',
      publishSummaryLbl: 'توضیح کوتاه انتشار',
      rejectModalTitle: 'رد به‌روزرسانی و بازگشت به پیش‌نویس',
      rejectReasonLbl: 'دلیل رد (الزامی)',
      completeTestModalTitle: 'ثبت نتیجه تست مالک',
      testResultLbl: 'نتیجه تست',
      testNotesLbl: 'یادداشت / مشاهدات تست',
      previewModalTitle: 'پیش‌نمایش خصوصی مالک',
      previewAndroidHint: 'برای تست این نقشه یا رویداد درون بازی واقعی اندروید، با حساب مالک وارد شوید و از بخش «پیش‌نمایش مالک» استفاده کنید.',
      editDraftModalTitle: 'ویرایش پیش‌نویس',
      statusDraft: 'DRAFT',
      statusPreviewReady: 'PREVIEW_READY',
      statusTesting: 'TESTING',
      statusApproved: 'APPROVED',
      statusPublished: 'PUBLISHED',
      statusUnpublished: 'UNPUBLISHED',
      statusRolledBack: 'ROLLED_BACK',
      colName: 'نام محتوا',
      colType: 'نوع',
      colVersion: 'نسخه',
      colDownload: 'دانلود',
      colSha: 'SHA-256',
      colCompat: 'سازگاری',
      colMapLoad: 'بارگذاری نقشه',
      colAssetVal: 'اعتبار فایل',
      colTestResult: 'نتیجه تست',
      colError: 'خطا',
      uploadMapTitle: 'ثبت نقشه جدید به صورت پیش‌نویس (savanna_map_v1)',
      mapKeyLbl: 'شناسه نقشه (انگلیسی بدون فاصله)',
      modeLbl: 'حالت',
      minClientLbl: 'حداقل نسخه کلاینت',
      nameFaLbl: 'نام فارسی نقشه',
      nameEnLbl: 'نام انگلیسی نقشه',
      descFaLbl: 'توضیح فارسی',
      descEnLbl: 'توضیح انگلیسی',
      mapJsonLbl: 'کد JSON نقشه (ساختار استاندارد موتور)',
      loadParkourTemplate: 'بارگذاری نمونه نقشه پارکور',
      loadShooterTemplate: 'بارگذاری نمونه نقشه تیراندازی',
      saveMapBtn: 'اعتبارسنجی و ذخیره به عنوان پیش‌نویس',
      createAnnTitle: 'ثبت اطلاعیه یا رویداد موقت (پیش‌نویس)',
      annKindLbl: 'نوع محتوا',
      kindNews: 'خبر (News)',
      kindUpdate: 'به‌روزرسانی (Update)',
      kindEvent: 'رویداد موقت (Event)',
      titleFaLbl: 'عنوان فارسی',
      titleEnLbl: 'عنوان انگلیسی',
      bodyFaLbl: 'متن فارسی',
      bodyEnLbl: 'متن انگلیسی',
      bannerAssetLbl: 'تصویر بنر (اختیاری)',
      noBanner: 'بدون بنر',
      startsAtLbl: 'زمان شروع (اختیاری)',
      endsAtLbl: 'زمان پایان (اختیاری)',
      priorityLbl: 'اولویت نمایش',
      saveAnnBtn: 'ذخیره پیش‌نویس اطلاعیه / رویداد',
      uploadAssetTitle: 'آپلود تصویر بنر / آیکون (پیش‌نویس — تا ۷۵۰KB در D1 یا ۲MB در R2)',
      assetNameLbl: 'نام دارایی',
      assetKindLbl: 'نوع دارایی',
      assetKindBanner: 'بنر اطلاعیه / رویداد',
      assetKindIcon: 'آیکون',
      assetFileLbl: 'انتخاب فایل تصویر',
      uploadAssetBtn: 'آپلود به عنوان پیش‌نویس و محاسبه SHA-256',
      assetsListTitle: 'دارایی‌های ذخیره‌شده',
      deleteBtn: 'حذف',
      configTitle: 'ثبت پیش‌نویس تنظیمات گیم‌پلی از راه دور',
      fireIntervalLbl: 'فاصله شلیک تپانچه (0.10 - 0.40 ثانیه)',
      magSizeLbl: 'ظرفیت خشاب (8 - 24)',
      reloadTimeLbl: 'زمان خشاب‌گذاری (0.90 - 2.50 ثانیه)',
      moveMultLbl: 'ضریب سرعت حرکت (0.80 - 1.35)',
      jumpMultLbl: 'ضریب ارتفاع پرش (0.85 - 1.25)',
      enemyReactionLbl: 'ضریب سرعت واکنش دشمن (0.70 - 1.50)',
      enemySpreadLbl: 'ضریب پراکندگی تیر دشمن (0.60 - 1.60)',
      activeParkourMapLbl: 'نقشه فعال پارکور',
      activeShooterMapLbl: 'نقشه فعال تیراندازی',
      noticeFaLbl: 'اعلان وضعیت کوتاه (فارسی)',
      noticeEnLbl: 'اعلان وضعیت کوتاه (انگلیسی)',
      configNoteLbl: 'یادداشت این تغییر',
      saveConfigBtn: 'ذخیره پیش‌نویس تنظیمات',
      releasesTitle: 'تاریخچه نسخه‌های منتشرشده و بازگشت (Rollback)',
      rollbackBtn: 'بازگشت به این نسخه',
      rollbackModalTitle: 'تایید بازگشت به نسخه قبلی محتوا',
      rollbackReasonLbl: 'دلیل بازگشت (الزامی)',
      activeBadge: 'فعال',
      rolledBackBadge: 'بازگشت‌داده',
      publishedBadge: 'منتشرشده',
      savedToast: 'تغییرات با موفقیت ثبت شد.',
      approvedToast: 'به‌روزرسانی تایید شد (هنوز منتشر نشده است).',
      publishedToast: 'به‌روزرسانی با موفقیت به صورت عمومی منتشر شد.',
      deletedToast: 'دارایی حذف شد.',
      rollbackToast: 'محتوای زنده با موفقیت به نسخه انتخابی بازگردانده شد.',
      builtinDefault: 'پیش‌فرض داخلی (Built-in)'
    },
    en: {
      liveUpdateCenterTitle: 'LIVE UPDATE CENTER',
      liveUpdateCenterHint: 'Nothing publishes automatically. Required flow: Draft -> Preview -> Testing -> Owner Approval -> Confirmed Publish.',
      tabDrafts: 'Drafts',
      tabMyPreviews: 'My Previews',
      tabTesting: 'Testing',
      tabApproved: 'Approved',
      tabPublished: 'Published',
      tabReleases: 'Release History',
      subnavCreateMap: '+ New Map Draft',
      subnavCreateAnn: '+ New Event / Notice',
      subnavCreateAsset: '+ Upload Asset',
      subnavCreateConfig: '+ New Config Draft',
      activeRelease: 'Active Content Release',
      publishedMaps: 'Published Maps',
      publishedAnns: 'Published Announcements',
      storageBackend: 'Asset Storage Backend',
      storageUsed: 'CMS Storage Used',
      r2Note: 'Storage limits: In D1 fallback mode, each Base64 row is capped at 1,000,000 bytes (~750 KB raw) safely below D1\'s ~2 MB row limit, with a 10 MiB aggregate encoded cap. Bind optional R2 for larger assets.',
      draftOnlyNote: 'All new uploads are saved strictly as DRAFT and remain invisible to normal players.',
      openPreviewBtn: 'Open Preview',
      startTestingBtn: 'Start Testing',
      markTestCompleteBtn: 'Mark Testing Complete',
      returnToDraftBtn: 'Return to Draft',
      approveBtn: 'Approve for Publishing',
      rejectBtn: 'Reject Update',
      editDraftBtn: 'Edit Draft',
      publishBtn: 'Publish',
      unpublishBtn: 'Unpublish',
      publishConfirmTitle: 'Confirm Public Publication',
      publishConfirmCheck: 'I have tested this update and confirm publishing it to all compatible players.',
      publishSummaryLbl: 'Release summary note',
      rejectModalTitle: 'Reject Update & Return to Draft',
      rejectReasonLbl: 'Rejection reason (required)',
      completeTestModalTitle: 'Complete Owner Testing',
      testResultLbl: 'Test Result',
      testNotesLbl: 'Testing Notes',
      previewModalTitle: 'Private Owner Preview',
      previewAndroidHint: 'Sign in with the owner account inside the Android app and use Owner Preview to test draft maps and events in-game without publishing.',
      editDraftModalTitle: 'Edit Draft',
      statusDraft: 'DRAFT',
      statusPreviewReady: 'PREVIEW_READY',
      statusTesting: 'TESTING',
      statusApproved: 'APPROVED',
      statusPublished: 'PUBLISHED',
      statusUnpublished: 'UNPUBLISHED',
      statusRolledBack: 'ROLLED_BACK',
      colName: 'Content Name',
      colType: 'Type',
      colVersion: 'Version',
      colDownload: 'Download',
      colSha: 'SHA-256',
      colCompat: 'Compat',
      colMapLoad: 'Map Load',
      colAssetVal: 'Asset Valid',
      colTestResult: 'Test Result',
      colError: 'Error Details',
      uploadMapTitle: 'Create Draft Map (savanna_map_v1)',
      mapKeyLbl: 'Map Key Slug',
      modeLbl: 'Mode',
      minClientLbl: 'Min Client VersionCode',
      nameFaLbl: 'Persian Display Name',
      nameEnLbl: 'English Display Name',
      descFaLbl: 'Persian Description',
      descEnLbl: 'English Description',
      mapJsonLbl: 'Map Bundle JSON',
      loadParkourTemplate: 'Load Parkour Sample JSON',
      loadShooterTemplate: 'Load Shooter Sample JSON',
      saveMapBtn: 'Validate & Save as Draft',
      createAnnTitle: 'Create Draft Announcement / Event',
      annKindLbl: 'Content Kind',
      kindNews: 'News',
      kindUpdate: 'Update Note',
      kindEvent: 'Temporary Event',
      titleFaLbl: 'Persian Title',
      titleEnLbl: 'English Title',
      bodyFaLbl: 'Persian Body',
      bodyEnLbl: 'English Body',
      bannerAssetLbl: 'Banner Image (Optional)',
      noBanner: 'No banner image',
      startsAtLbl: 'Starts At (Optional)',
      endsAtLbl: 'Ends At (Optional)',
      priorityLbl: 'Priority',
      saveAnnBtn: 'Save Announcement Draft',
      uploadAssetTitle: 'Upload Image Banner / Icon as Draft (<= 750 KB D1, <= 2 MiB R2)',
      assetNameLbl: 'Asset Name',
      assetKindLbl: 'Asset Kind',
      assetKindBanner: 'Banner Image',
      assetKindIcon: 'Icon',
      assetFileLbl: 'Choose Image File',
      uploadAssetBtn: 'Upload Draft & Compute SHA-256',
      assetsListTitle: 'Stored Content Assets',
      deleteBtn: 'Delete',
      configTitle: 'Create Draft Remote Gameplay Configuration',
      fireIntervalLbl: 'Pistol Fire Interval (0.10 - 0.40s)',
      magSizeLbl: 'Pistol Mag Size (8 - 24)',
      reloadTimeLbl: 'Reload Duration (0.90 - 2.50s)',
      moveMultLbl: 'Player Move Speed Multiplier (0.80 - 1.35)',
      jumpMultLbl: 'Player Jump Multiplier (0.85 - 1.25)',
      enemyReactionLbl: 'Enemy Reaction Multiplier (0.70 - 1.50)',
      enemySpreadLbl: 'Enemy Spread Multiplier (0.60 - 1.60)',
      activeParkourMapLbl: 'Active Parkour Map',
      activeShooterMapLbl: 'Active Shooter Map',
      noticeFaLbl: 'Short Status Banner (Persian)',
      noticeEnLbl: 'Short Status Banner (English)',
      configNoteLbl: 'Change Note',
      saveConfigBtn: 'Save Config Draft',
      releasesTitle: 'Content Release History & Rollback',
      rollbackBtn: 'Rollback to Here',
      rollbackModalTitle: 'Confirm Content Release Rollback',
      rollbackReasonLbl: 'Rollback reason (required)',
      activeBadge: 'ACTIVE',
      rolledBackBadge: 'ROLLED BACK',
      publishedBadge: 'PUBLISHED',
      savedToast: 'Saved successfully.',
      approvedToast: 'Update approved for publishing (not live yet).',
      publishedToast: 'Update published to compatible players.',
      deletedToast: 'Asset removed.',
      rollbackToast: 'Live content rolled back to selected release.',
      builtinDefault: 'Built-in Default'
    }
  };

  let subTab = 'drafts';

  function sampleParkourJson() {
    return JSON.stringify({
      schemaVersion: 1,
      mapKey: 'sky_gauntlet_01',
      mode: 'parkour',
      halfW: 32,
      halfL: 42,
      playerSpawn: { x: 0, y: 0, z: 32, yawDeg: 0 },
      hasVoidFall: true,
      voidFallY: -4.0,
      includeGroundZero: false,
      groundPlanes: [],
      boxes: [
        { minX: -4.5, minY: -0.8, minZ: 26, maxX: 4.5, maxY: 0.0, maxZ: 36, texId: 'ROOF_DECK', uvScale: 0.3 },
        { minX: -3.5, minY: 0.2, minZ: 12, maxX: 3.5, maxY: 1.6, maxZ: 19, texId: 'ROOF_DECK', uvScale: 0.3 },
        { minX: -3.8, minY: 0.6, minZ: -2, maxX: 3.8, maxY: 2.2, maxZ: 7, texId: 'STEEL_DARK', uvScale: 0.35 },
        { minX: -5.0, minY: 1.2, minZ: -20, maxX: 5.0, maxY: 3.0, maxZ: -8, texId: 'ROOF_DECK', uvScale: 0.28 }
      ],
      ramps: [
        { minX: -2.8, maxX: 2.8, minZ: 19, maxZ: 26, startY: 0.0, endY: 1.6, axis: 'Z-', texId: 'ACCENT_ORANGE', uvScale: 0.35 }
      ],
      checkpoints: [
        { index: 0, label: 'CP 1', section: 'BEGINNER', x: 0, y: 2.2, z: 2.5, respawnYawDeg: 0, halfSizeX: 2.8, halfSizeZ: 2.8, isFinish: false },
        { index: 1, label: 'FINISH', section: 'COMPLETE', x: 0, y: 3.0, z: -14, respawnYawDeg: 0, halfSizeX: 3.4, halfSizeZ: 3.4, isFinish: true }
      ],
      targets: [],
      ammoPads: []
    }, null, 2);
  }

  function sampleShooterJson() {
    return JSON.stringify({
      schemaVersion: 1,
      mapKey: 'foundry_arena_01',
      mode: 'shooter',
      halfW: 26,
      halfL: 24,
      playerSpawn: { x: 0, y: 0, z: 18, yawDeg: 0 },
      hasVoidFall: false,
      voidFallY: -4.0,
      includeGroundZero: true,
      groundPlanes: [
        { minX: -26, minZ: -24, maxX: 26, maxZ: 24, y: 0, texId: 'ARENA_FLOOR', uvScale: 0.25 }
      ],
      boxes: [
        { minX: -27, minY: 0, minZ: -25, maxX: 27, maxY: 4.5, maxZ: -24, texId: 'WALL_CONCRETE', uvScale: 0.28 },
        { minX: -27, minY: 0, minZ: 24, maxX: 27, maxY: 4.5, maxZ: 25, texId: 'WALL_CONCRETE', uvScale: 0.28 },
        { minX: -27, minY: 0, minZ: -24, maxX: -26, maxY: 4.5, maxZ: 24, texId: 'WALL_CONCRETE', uvScale: 0.28 },
        { minX: 26, minY: 0, minZ: -24, maxX: 27, maxY: 4.5, maxZ: 24, texId: 'WALL_CONCRETE', uvScale: 0.28 },
        { minX: -5.0, minY: 0, minZ: 8, maxX: -1.5, maxY: 1.3, maxZ: 9.2, texId: 'WALL_CONCRETE', uvScale: 0.45 },
        { minX: 1.5, minY: 0, minZ: 8, maxX: 5.0, maxY: 1.3, maxZ: 9.2, texId: 'WALL_CONCRETE', uvScale: 0.45 }
      ],
      ramps: [],
      checkpoints: [],
      targets: [{ id: 0, x: -3.2, y: 1.3, z: 8.6, facingYawDeg: 0 }],
      ammoPads: [{ x: 0, y: 0.02, z: 0 }],
      navGraph: {
        nodes: [
          { x: 0, y: 0, z: 12, zone: 'south' },
          { x: -10, y: 0, z: 0, zone: 'west' },
          { x: 10, y: 0, z: 0, zone: 'east' }
        ],
        edges: [
          { from: 0, to: 1, move: 'RUN' }, { from: 1, to: 0, move: 'RUN' },
          { from: 0, to: 2, move: 'RUN' }, { from: 2, to: 0, move: 'RUN' }
        ],
        enemySpawnNodes: [1, 2]
      }
    }, null, 2);
  }

  function fileToBase64(file) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result || ''));
      reader.onerror = () => reject(new Error('Failed to read file'));
      reader.readAsDataURL(file);
    });
  }

  function statusPillClass(status) {
    if (status === 'PUBLISHED' || status === 'APPROVED' || status === 'PASSED') return 'pill-ok';
    if (status === 'TESTING' || status === 'PREVIEW_READY' || status === 'IN_PROGRESS') return 'pill-info';
    if (status === 'FAILED' || status === 'ROLLED_BACK') return 'pill-danger';
    return 'pill-warn';
  }

  window.SavannaCms = {
    render: async function (container, ctx) {
      const { el, clearNode, apiFetch, apiFetchBlob, showToast, openModal, closeModal, fmtNum, fmtDate, lang, baseTr } = ctx;
      const tr = CMS_I18N[lang] || CMS_I18N.fa;

      const [summary, wfRes, mapsRes, assetsRes, cfgRes, relRes] = await Promise.all([
        apiFetch('/admin/api/content/summary'),
        apiFetch('/admin/api/content/workflow'),
        apiFetch('/admin/api/content/maps'),
        apiFetch('/admin/api/content/assets'),
        apiFetch('/admin/api/content/config'),
        apiFetch('/admin/api/content/releases')
      ]);

      clearNode(container);

      const usedMb = (summary.storage.activeBackend === 'r2' ? summary.storage.r2UsedBytes : (summary.storage.d1UsedEncodedBytes || summary.storage.d1UsedBytes)) / (1024 * 1024);
      const capMb = (summary.storage.activeBackend === 'r2' ? 10240 : (summary.storage.d1EncodedCapBytes || summary.storage.d1CapBytes) / (1024 * 1024));

      container.appendChild(
        el('div', { className: 'kpi-grid' }, [
          el('div', { className: 'card' }, [
            el('div', { className: 'kpi-label', text: tr.activeRelease }),
            el('div', { className: 'kpi-value', text: 'v' + fmtNum(summary.activeReleaseVersion) })
          ]),
          el('div', { className: 'card' }, [
            el('div', { className: 'kpi-label', text: tr.publishedMaps }),
            el('div', { className: 'kpi-value', text: fmtNum(summary.publishedMaps) })
          ]),
          el('div', { className: 'card' }, [
            el('div', { className: 'kpi-label', text: tr.publishedAnns }),
            el('div', { className: 'kpi-value', text: fmtNum(summary.publishedAnnouncements) })
          ]),
          el('div', { className: 'card' }, [
            el('div', { className: 'kpi-label', text: tr.storageBackend + ' (' + summary.storage.activeBackend.toUpperCase() + ')' }),
            el('div', { className: 'kpi-value', text: usedMb.toFixed(2) + ' / ' + Math.round(capMb) + ' MB' })
          ])
        ])
      );

      container.appendChild(el('div', { className: 'alert alert-warn', text: tr.liveUpdateCenterHint }));

      const counts = wfRes.counts || {};
      const workflowTabs = [
        ['drafts', tr.tabDrafts + ' (' + fmtNum((counts.DRAFT || 0) + (counts.UNPUBLISHED || 0) + (counts.ROLLED_BACK || 0)) + ')'],
        ['previews', tr.tabMyPreviews + ' (' + fmtNum(counts.PREVIEW_READY || 0) + ')'],
        ['testing', tr.tabTesting + ' (' + fmtNum(counts.TESTING || 0) + ')'],
        ['approved', tr.tabApproved + ' (' + fmtNum(counts.APPROVED || 0) + ')'],
        ['published', tr.tabPublished + ' (' + fmtNum(counts.PUBLISHED || 0) + ')'],
        ['releases', tr.tabReleases + ' (' + fmtNum(relRes.releases.length) + ')']
      ];

      const authorTabs = [
        ['maps', tr.subnavCreateMap],
        ['announcements', tr.subnavCreateAnn],
        ['assets', tr.subnavCreateAsset],
        ['config', tr.subnavCreateConfig]
      ];

      container.appendChild(el('div', { className: 'card', style: 'margin-top:12px;' }, [
        el('div', { style: 'display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;margin-bottom:8px;' }, [
          el('h3', { className: 'card-title', style: 'margin:0;', text: tr.liveUpdateCenterTitle }),
          el('div', { className: 'toolbar', style: 'margin:0;' }, authorTabs.map(([k, lbl]) =>
            el('button', {
              type: 'button',
              className: 'btn btn-sm ' + (subTab === k ? 'btn-primary' : 'btn-ghost'),
              text: lbl,
              onclick: () => { subTab = k; window.SavannaCms.render(container, ctx); }
            })
          ))
        ]),
        el('div', { className: 'toolbar', style: 'margin:0;' }, workflowTabs.map(([k, lbl]) =>
          el('button', {
            type: 'button',
            className: 'btn btn-sm ' + (subTab === k ? 'btn-primary' : 'btn-secondary'),
            text: lbl,
            onclick: () => { subTab = k; window.SavannaCms.render(container, ctx); }
          })
        ))
      ]));

      async function rerender() {
        await window.SavannaCms.render(container, ctx);
      }

      async function openOwnerPreviewModal(item) {
        try {
          const res = await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/preview', {
            method: 'POST',
            body: JSON.stringify({})
          });
          const bodyNodes = [
            el('div', { className: 'alert alert-info', text: tr.previewAndroidHint }),
            el('p', { className: 'mono', text: item.contentType + ' / ' + item.contentId + ' (v' + item.version + ')' })
          ];
          if (item.contentType === 'asset' && apiFetchBlob) {
            const blob = await apiFetchBlob('/admin/api/content/preview/assets/' + encodeURIComponent(item.contentId));
            const objUrl = URL.createObjectURL(blob);
            bodyNodes.push(el('img', { src: objUrl, alt: item.displayName, style: 'max-width:100%;max-height:240px;border-radius:6px;display:block;margin:8px auto;' }));
          } else if (res.previewManifest) {
            bodyNodes.push(el('pre', { className: 'mono', style: 'max-height:260px;overflow:auto;background:#0c1421;padding:10px;border-radius:6px;font-size:11px;', text: JSON.stringify(res.previewManifest, null, 2) }));
          }
          bodyNodes.push(el('div', { className: 'actions-row' }, [
            el('button', {
              type: 'button', className: 'btn btn-primary', text: tr.startTestingBtn,
              onclick: async () => {
                closeModal();
                await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/start-testing', { method: 'POST', body: '{}' });
                subTab = 'testing';
                showToast(tr.savedToast);
                await rerender();
              }
            }),
            el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: async () => { closeModal(); await rerender(); } })
          ]));
          openModal(tr.previewModalTitle + ' — ' + item.displayName, el('div', { className: 'form-stack' }, bodyNodes));
        } catch (err) {
          showToast(err.message || baseTr.errGeneric);
        }
      }

      function openEditDraftModal(item) {
        const errBox = el('div', { className: 'alert alert-danger hidden' });
        const fields = [];
        let buildPayload = () => ({});
        const m = item.meta || {};
        if (item.contentType === 'map') {
          const nameFa = el('input', { type: 'text', value: String(m.display_name_fa || '') });
          const nameEn = el('input', { type: 'text', value: String(m.display_name_en || '') });
          const minVer = el('input', { type: 'number', min: '1', value: String(item.minClientVersion || 1) });
          const descFa = el('input', { type: 'text', value: String(m.description_fa || '') });
          const descEn = el('input', { type: 'text', value: String(m.description_en || '') });
          fields.push(
            el('label', { className: 'field' }, [el('span', { text: tr.nameFaLbl }), nameFa]),
            el('label', { className: 'field' }, [el('span', { text: tr.nameEnLbl }), nameEn]),
            el('label', { className: 'field' }, [el('span', { text: tr.minClientLbl }), minVer]),
            el('label', { className: 'field' }, [el('span', { text: tr.descFaLbl }), descFa]),
            el('label', { className: 'field' }, [el('span', { text: tr.descEnLbl }), descEn])
          );
          buildPayload = () => ({
            displayNameFa: nameFa.value.trim(),
            displayNameEn: nameEn.value.trim(),
            descriptionFa: descFa.value.trim(),
            descriptionEn: descEn.value.trim(),
            minClientVersion: Number.parseInt(minVer.value || '1', 10)
          });
        } else if (item.contentType === 'announcement') {
          const titleFa = el('input', { type: 'text', value: String(m.title_fa || '') });
          const titleEn = el('input', { type: 'text', value: String(m.title_en || '') });
          const bodyFa = el('textarea', { rows: '3' }); bodyFa.value = String(m.body_fa || '');
          const bodyEn = el('textarea', { rows: '3' }); bodyEn.value = String(m.body_en || '');
          fields.push(
            el('label', { className: 'field' }, [el('span', { text: tr.titleFaLbl }), titleFa]),
            el('label', { className: 'field' }, [el('span', { text: tr.titleEnLbl }), titleEn]),
            el('label', { className: 'field' }, [el('span', { text: tr.bodyFaLbl }), bodyFa]),
            el('label', { className: 'field' }, [el('span', { text: tr.bodyEnLbl }), bodyEn])
          );
          buildPayload = () => ({
            titleFa: titleFa.value.trim(),
            titleEn: titleEn.value.trim(),
            bodyFa: bodyFa.value.trim(),
            bodyEn: bodyEn.value.trim()
          });
        } else if (item.contentType === 'asset') {
          const nameInp = el('input', { type: 'text', value: item.displayName });
          fields.push(el('label', { className: 'field' }, [el('span', { text: tr.assetNameLbl }), nameInp]));
          buildPayload = () => ({ name: nameInp.value.trim() });
        } else {
          const noteInp = el('input', { type: 'text', value: String(m.note || '') });
          const cfgJson = el('textarea', { rows: '6', className: 'mono' });
          cfgJson.value = JSON.stringify(m.config || {}, null, 2);
          fields.push(
            el('label', { className: 'field' }, [el('span', { text: tr.configNoteLbl }), noteInp]),
            el('label', { className: 'field' }, [el('span', { text: 'Config JSON' }), cfgJson])
          );
          buildPayload = () => ({ note: noteInp.value.trim(), config: JSON.parse(cfgJson.value) });
        }

        const form = el('form', {
          className: 'form-stack',
          onsubmit: async (ev) => {
            ev.preventDefault();
            errBox.classList.add('hidden');
            try {
              if (item.workflowStatus !== 'DRAFT') {
                await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/return-to-draft', {
                  method: 'POST', body: JSON.stringify({ reason: 'Returned to draft for editing' })
                });
              }
              await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/draft', {
                method: 'PUT', body: JSON.stringify(buildPayload())
              });
              closeModal();
              subTab = 'drafts';
              showToast(tr.savedToast);
              await rerender();
            } catch (err) {
              errBox.textContent = err.message || baseTr.errGeneric;
              errBox.classList.remove('hidden');
            }
          }
        }, [...fields, errBox, el('div', { className: 'actions-row' }, [
          el('button', { type: 'submit', className: 'btn btn-primary', text: baseTr.confirmAction }),
          el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: closeModal })
        ])]);
        openModal(tr.editDraftModalTitle + ' — ' + item.displayName, form);
      }

      function openRejectModal(item) {
        const reasonInp = el('input', { type: 'text', required: 'required', minlength: '3', maxlength: '200' });
        const errBox = el('div', { className: 'alert alert-danger hidden' });
        const form = el('form', {
          className: 'form-stack',
          onsubmit: async (ev) => {
            ev.preventDefault();
            errBox.classList.add('hidden');
            try {
              await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/reject', {
                method: 'POST', body: JSON.stringify({ reason: reasonInp.value.trim() })
              });
              closeModal();
              subTab = 'drafts';
              showToast(tr.savedToast);
              await rerender();
            } catch (err) {
              errBox.textContent = err.message || baseTr.errGeneric;
              errBox.classList.remove('hidden');
            }
          }
        }, [
          el('p', { className: 'mono', text: item.displayName }),
          el('label', { className: 'field' }, [el('span', { text: tr.rejectReasonLbl }), reasonInp]),
          errBox,
          el('div', { className: 'actions-row' }, [
            el('button', { type: 'submit', className: 'btn btn-danger', text: tr.rejectBtn }),
            el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: closeModal })
          ])
        ]);
        openModal(tr.rejectModalTitle, form);
      }

      function openCompleteTestModal(item) {
        const resSel = el('select', null, [
          el('option', { value: 'PASSED', text: 'PASSED' }),
          el('option', { value: 'FAILED', text: 'FAILED' })
        ]);
        const notesInp = el('textarea', { rows: '3', maxlength: '280' });
        const errBox = el('div', { className: 'alert alert-danger hidden' });
        const form = el('form', {
          className: 'form-stack',
          onsubmit: async (ev) => {
            ev.preventDefault();
            errBox.classList.add('hidden');
            try {
              await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/complete-testing', {
                method: 'POST', body: JSON.stringify({ result: resSel.value, notes: notesInp.value.trim() })
              });
              closeModal();
              showToast(tr.savedToast);
              await rerender();
            } catch (err) {
              errBox.textContent = err.message || baseTr.errGeneric;
              errBox.classList.remove('hidden');
            }
          }
        }, [
          el('label', { className: 'field' }, [el('span', { text: tr.testResultLbl }), resSel]),
          el('label', { className: 'field' }, [el('span', { text: tr.testNotesLbl }), notesInp]),
          errBox,
          el('div', { className: 'actions-row' }, [
            el('button', { type: 'submit', className: 'btn btn-primary', text: tr.markTestCompleteBtn }),
            el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: closeModal })
          ])
        ]);
        openModal(tr.completeTestModalTitle + ' — ' + item.displayName, form);
      }

      function openConfirmPublishModal(item) {
        const confirmChk = el('input', { type: 'checkbox', required: 'required' });
        const summaryInp = el('input', { type: 'text', maxlength: '180', value: 'Owner-approved publish: ' + item.displayName });
        const errBox = el('div', { className: 'alert alert-danger hidden' });
        const form = el('form', {
          className: 'form-stack',
          onsubmit: async (ev) => {
            ev.preventDefault();
            errBox.classList.add('hidden');
            if (!confirmChk.checked) {
              errBox.textContent = tr.publishConfirmCheck;
              errBox.classList.remove('hidden');
              return;
            }
            try {
              await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(item.contentType) + '/' + encodeURIComponent(item.contentId) + '/publish', {
                method: 'POST',
                body: JSON.stringify({ confirmPublish: true, summary: summaryInp.value.trim() })
              });
              closeModal();
              subTab = 'published';
              showToast(tr.publishedToast);
              await rerender();
            } catch (err) {
              errBox.textContent = err.message || baseTr.errGeneric;
              errBox.classList.remove('hidden');
            }
          }
        }, [
          el('p', { className: 'mono', text: item.contentType + ' / ' + item.displayName + ' (v' + item.version + ')' }),
          el('label', { className: 'field' }, [el('span', { text: tr.publishSummaryLbl }), summaryInp]),
          el('label', { style: 'display:flex;align-items:center;gap:8px;' }, [confirmChk, el('span', { text: tr.publishConfirmCheck })]),
          errBox,
          el('div', { className: 'actions-row' }, [
            el('button', { type: 'submit', className: 'btn btn-success', text: tr.publishBtn }),
            el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: closeModal })
          ])
        ]);
        openModal(tr.publishConfirmTitle, form);
      }

      const items = wfRes.items || [];

      if (subTab === 'drafts' || subTab === 'previews' || subTab === 'approved' || subTab === 'published') {
        const filtered = items.filter((it) => {
          if (subTab === 'drafts') return it.workflowStatus === 'DRAFT' || it.workflowStatus === 'UNPUBLISHED' || it.workflowStatus === 'ROLLED_BACK';
          if (subTab === 'previews') return it.workflowStatus === 'PREVIEW_READY';
          if (subTab === 'approved') return it.workflowStatus === 'APPROVED';
          return it.workflowStatus === 'PUBLISHED';
        });

        const rows = filtered.length === 0
          ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: baseTr.noData }))]
          : filtered.map((it) => {
              const actions = [];
              if (subTab === 'drafts') {
                actions.push(
                  el('button', { type: 'button', className: 'btn btn-secondary btn-sm', text: tr.openPreviewBtn, onclick: () => openOwnerPreviewModal(it) }),
                  el('button', {
                    type: 'button', className: 'btn btn-primary btn-sm', text: tr.startTestingBtn,
                    onclick: async () => {
                      await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/start-testing', { method: 'POST', body: '{}' });
                      subTab = 'testing'; showToast(tr.savedToast); await rerender();
                    }
                  }),
                  el('button', { type: 'button', className: 'btn btn-ghost btn-sm', text: tr.editDraftBtn, onclick: () => openEditDraftModal(it) })
                );
              } else if (subTab === 'previews') {
                actions.push(
                  el('button', { type: 'button', className: 'btn btn-secondary btn-sm', text: tr.openPreviewBtn, onclick: () => openOwnerPreviewModal(it) }),
                  el('button', {
                    type: 'button', className: 'btn btn-primary btn-sm', text: tr.startTestingBtn,
                    onclick: async () => {
                      await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/start-testing', { method: 'POST', body: '{}' });
                      subTab = 'testing'; showToast(tr.savedToast); await rerender();
                    }
                  }),
                  el('button', {
                    type: 'button', className: 'btn btn-ghost btn-sm', text: tr.returnToDraftBtn,
                    onclick: async () => {
                      await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/return-to-draft', { method: 'POST', body: '{}' });
                      subTab = 'drafts'; showToast(tr.savedToast); await rerender();
                    }
                  })
                );
              } else if (subTab === 'approved') {
                actions.push(
                  el('button', { type: 'button', className: 'btn btn-success btn-sm', text: tr.publishBtn, onclick: () => openConfirmPublishModal(it) }),
                  el('button', { type: 'button', className: 'btn btn-danger btn-sm', text: tr.rejectBtn, onclick: () => openRejectModal(it) }),
                  el('button', { type: 'button', className: 'btn btn-ghost btn-sm', text: tr.editDraftBtn, onclick: () => openEditDraftModal(it) })
                );
              } else {
                if (it.contentType === 'map' || it.contentType === 'announcement') {
                  actions.push(el('button', {
                    type: 'button', className: 'btn btn-danger btn-sm', text: tr.unpublishBtn,
                    onclick: async () => {
                      const ep = it.contentType === 'map' ? 'maps' : 'announcements';
                      await apiFetch('/admin/api/content/' + ep + '/' + encodeURIComponent(it.contentId) + '/status', {
                        method: 'POST', body: JSON.stringify({ status: 'unpublished', reason: 'Owner unpublish' })
                      });
                      showToast(tr.savedToast); await rerender();
                    }
                  }));
                }
              }

              return el('tr', null, [
                el('td', { text: it.displayName }),
                el('td', { className: 'mono', text: it.contentType }),
                el('td', { className: 'mono', text: 'v' + it.version }),
                el('td', null, el('span', { className: 'pill ' + statusPillClass(it.workflowStatus), text: it.workflowStatus })),
                el('td', { className: 'mono', text: fmtDate(it.updatedAt) }),
                el('td', null, el('div', { style: 'display:flex;gap:6px;flex-wrap:wrap;' }, actions))
              ]);
            });

        container.appendChild(el('div', { className: 'card' }, [
          el('div', { className: 'table-wrap' }, el('table', null, [
            el('thead', null, el('tr', null, [
              el('th', { text: tr.colName }),
              el('th', { text: tr.colType }),
              el('th', { text: tr.colVersion }),
              el('th', { text: baseTr.colStatus }),
              el('th', { text: baseTr.colDates }),
              el('th', { text: baseTr.colActions })
            ])),
            el('tbody', null, rows)
          ]))
        ]));
      } else if (subTab === 'testing') {
        const testingItems = items.filter((it) => it.workflowStatus === 'TESTING');
        const rows = testingItems.length === 0
          ? [el('tr', null, el('td', { colSpan: 10, className: 'muted', text: baseTr.noData }))]
          : testingItems.map((it) => el('tr', null, [
              el('td', { text: it.displayName }),
              el('td', { className: 'mono', text: 'v' + it.version }),
              el('td', { className: 'mono', text: it.downloadStatus }),
              el('td', { className: 'mono', text: it.sha256Verified ? 'VERIFIED' : 'PENDING/FAIL' }),
              el('td', { className: 'mono', text: it.compatibilityOk ? ('OK (v' + it.minClientVersion + '+)') : 'CHECK' }),
              el('td', { className: 'mono', text: it.mapLoadStatus }),
              el('td', { className: 'mono', text: it.assetValidationStatus }),
              el('td', null, el('span', { className: 'pill ' + statusPillClass(it.testStatus), text: it.testStatus })),
              el('td', { className: 'mono', style: 'color:#ff7b7b;max-width:180px;', text: it.testError || it.rejectedReason || '-' }),
              el('td', null, el('div', { style: 'display:flex;gap:5px;flex-wrap:wrap;' }, [
                el('button', { type: 'button', className: 'btn btn-secondary btn-sm', text: tr.openPreviewBtn, onclick: () => openOwnerPreviewModal(it) }),
                el('button', {
                  type: 'button', className: 'btn btn-secondary btn-sm', text: tr.startTestingBtn,
                  onclick: async () => {
                    await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/start-testing', { method: 'POST', body: '{}' });
                    showToast(tr.savedToast); await rerender();
                  }
                }),
                el('button', { type: 'button', className: 'btn btn-primary btn-sm', text: tr.markTestCompleteBtn, onclick: () => openCompleteTestModal(it) }),
                ...(it.testStatus === 'PASSED' ? [
                  el('button', {
                    type: 'button', className: 'btn btn-success btn-sm', text: tr.approveBtn,
                    onclick: async () => {
                      await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/approve', { method: 'POST', body: '{}' });
                      subTab = 'approved'; showToast(tr.approvedToast); await rerender();
                    }
                  })
                ] : []),
                el('button', { type: 'button', className: 'btn btn-danger btn-sm', text: tr.rejectBtn, onclick: () => openRejectModal(it) }),
                el('button', {
                  type: 'button', className: 'btn btn-ghost btn-sm', text: tr.returnToDraftBtn,
                  onclick: async () => {
                    await apiFetch('/admin/api/content/workflow/' + encodeURIComponent(it.contentType) + '/' + encodeURIComponent(it.contentId) + '/return-to-draft', { method: 'POST', body: '{}' });
                    subTab = 'drafts'; showToast(tr.savedToast); await rerender();
                  }
                })
              ]))
            ]));

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.tabTesting }),
          el('div', { className: 'table-wrap' }, el('table', null, [
            el('thead', null, el('tr', null, [
              el('th', { text: tr.colName }),
              el('th', { text: tr.colVersion }),
              el('th', { text: tr.colDownload }),
              el('th', { text: tr.colSha }),
              el('th', { text: tr.colCompat }),
              el('th', { text: tr.colMapLoad }),
              el('th', { text: tr.colAssetVal }),
              el('th', { text: tr.colTestResult }),
              el('th', { text: tr.colError }),
              el('th', { text: baseTr.colActions })
            ])),
            el('tbody', null, rows)
          ]))
        ]));
      } else if (subTab === 'maps') {
        const keyInp = el('input', { type: 'text', placeholder: 'sky_gauntlet_01', required: 'required' });
        const minVerInp = el('input', { type: 'number', value: '1', min: '1', max: '999999' });
        const nameFaInp = el('input', { type: 'text', required: 'required', placeholder: 'مسیر آسمان ۱' });
        const nameEnInp = el('input', { type: 'text', required: 'required', placeholder: 'Sky Gauntlet 1' });
        const descFaInp = el('input', { type: 'text', placeholder: 'مسیر پرش و سر خوردن' });
        const descEnInp = el('input', { type: 'text', placeholder: 'High-altitude parkour route' });
        const jsonArea = el('textarea', { rows: '10', className: 'mono', required: 'required' });
        jsonArea.value = sampleParkourJson();
        keyInp.value = 'sky_gauntlet_01';
        const errDiv = el('div', { className: 'alert alert-danger hidden' });

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.uploadMapTitle }),
          el('div', { className: 'alert alert-info', text: tr.draftOnlyNote }),
          el('form', {
            className: 'form-stack',
            onsubmit: async (e) => {
              e.preventDefault(); errDiv.classList.add('hidden');
              try {
                await apiFetch('/admin/api/content/maps', {
                  method: 'POST',
                  body: JSON.stringify({
                    mapKey: keyInp.value.trim(),
                    minClientVersion: Number.parseInt(minVerInp.value || '1', 10),
                    displayNameFa: nameFaInp.value.trim(),
                    displayNameEn: nameEnInp.value.trim(),
                    descriptionFa: descFaInp.value.trim(),
                    descriptionEn: descEnInp.value.trim(),
                    mapJsonText: jsonArea.value
                  })
                });
                subTab = 'drafts'; showToast(tr.savedToast); await rerender();
              } catch (err) { errDiv.textContent = err.message || baseTr.errGeneric; errDiv.classList.remove('hidden'); }
            }
          }, [
            el('div', { className: 'toolbar' }, [
              el('button', { type: 'button', className: 'btn btn-secondary btn-sm', text: tr.loadParkourTemplate, onclick: () => { jsonArea.value = sampleParkourJson(); keyInp.value = 'sky_gauntlet_01'; } }),
              el('button', { type: 'button', className: 'btn btn-secondary btn-sm', text: tr.loadShooterTemplate, onclick: () => { jsonArea.value = sampleShooterJson(); keyInp.value = 'foundry_arena_01'; } })
            ]),
            el('div', { className: 'grid-2' }, [
              el('label', { className: 'field' }, [el('span', { text: tr.mapKeyLbl }), keyInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.minClientLbl }), minVerInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.nameFaLbl }), nameFaInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.nameEnLbl }), nameEnInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.descFaLbl }), descFaInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.descEnLbl }), descEnInp])
            ]),
            el('label', { className: 'field' }, [el('span', { text: tr.mapJsonLbl }), jsonArea]),
            errDiv,
            el('button', { type: 'submit', className: 'btn btn-primary', text: tr.saveMapBtn })
          ])
        ]));
      } else if (subTab === 'announcements') {
        const imageAssets = assetsRes.assets.filter((a) => a.kind === 'banner_image' || a.kind === 'icon');
        const kindSel = el('select', null, [
          el('option', { value: 'news', text: tr.kindNews }),
          el('option', { value: 'update', text: tr.kindUpdate }),
          el('option', { value: 'event', text: tr.kindEvent })
        ]);
        const titleFaInp = el('input', { type: 'text', required: 'required' });
        const titleEnInp = el('input', { type: 'text', required: 'required' });
        const bodyFaInp = el('textarea', { rows: '3', required: 'required' });
        const bodyEnInp = el('textarea', { rows: '3', required: 'required' });
        const bannerSel = el('select', null, [
          el('option', { value: '', text: tr.noBanner }),
          ...imageAssets.map((a) => el('option', { value: a.id, text: a.name + ' (' + Math.round(a.byteSize / 1024) + 'KB)' }))
        ]);
        const startsInp = el('input', { type: 'datetime-local' });
        const endsInp = el('input', { type: 'datetime-local' });
        const prioInp = el('input', { type: 'number', value: '10', min: '-100', max: '100' });
        const minVerInp = el('input', { type: 'number', value: '1', min: '1' });
        const errDiv = el('div', { className: 'alert alert-danger hidden' });

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.createAnnTitle }),
          el('div', { className: 'alert alert-info', text: tr.draftOnlyNote }),
          el('form', {
            className: 'form-stack',
            onsubmit: async (e) => {
              e.preventDefault(); errDiv.classList.add('hidden');
              try {
                const startsAt = startsInp.value ? Date.parse(startsInp.value) : null;
                const endsAt = endsInp.value ? Date.parse(endsInp.value) : null;
                await apiFetch('/admin/api/content/announcements', {
                  method: 'POST',
                  body: JSON.stringify({
                    kind: kindSel.value,
                    titleFa: titleFaInp.value.trim(),
                    titleEn: titleEnInp.value.trim(),
                    bodyFa: bodyFaInp.value.trim(),
                    bodyEn: bodyEnInp.value.trim(),
                    bannerAssetId: bannerSel.value || null,
                    startsAt: Number.isFinite(startsAt) ? startsAt : null,
                    endsAt: Number.isFinite(endsAt) ? endsAt : null,
                    priority: Number.parseInt(prioInp.value || '0', 10),
                    minClientVersion: Number.parseInt(minVerInp.value || '1', 10)
                  })
                });
                subTab = 'drafts'; showToast(tr.savedToast); await rerender();
              } catch (err) { errDiv.textContent = err.message || baseTr.errGeneric; errDiv.classList.remove('hidden'); }
            }
          }, [
            el('div', { className: 'grid-2' }, [
              el('label', { className: 'field' }, [el('span', { text: tr.annKindLbl }), kindSel]),
              el('label', { className: 'field' }, [el('span', { text: tr.bannerAssetLbl }), bannerSel]),
              el('label', { className: 'field' }, [el('span', { text: tr.titleFaLbl }), titleFaInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.titleEnLbl }), titleEnInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.bodyFaLbl }), bodyFaInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.bodyEnLbl }), bodyEnInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.startsAtLbl }), startsInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.endsAtLbl }), endsInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.priorityLbl }), prioInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.minClientLbl }), minVerInp])
            ]),
            errDiv,
            el('button', { type: 'submit', className: 'btn btn-primary', text: tr.saveAnnBtn })
          ])
        ]));
      } else if (subTab === 'assets') {
        const nameInp = el('input', { type: 'text', required: 'required', placeholder: 'season-banner' });
        const kindSel = el('select', null, [
          el('option', { value: 'banner_image', text: tr.assetKindBanner }),
          el('option', { value: 'icon', text: tr.assetKindIcon })
        ]);
        const fileInp = el('input', { type: 'file', accept: 'image/png,image/jpeg,image/webp', required: 'required' });
        const errDiv = el('div', { className: 'alert alert-danger hidden' });

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.uploadAssetTitle }),
          el('div', { className: 'alert alert-warn', text: tr.r2Note }),
          el('form', {
            className: 'form-stack',
            onsubmit: async (e) => {
              e.preventDefault(); errDiv.classList.add('hidden');
              try {
                const file = fileInp.files && fileInp.files[0];
                if (!file) throw new Error('Select a valid PNG/JPEG/WEBP image.');
                const dataBase64 = await fileToBase64(file);
                await apiFetch('/admin/api/content/assets', {
                  method: 'POST',
                  body: JSON.stringify({ name: nameInp.value.trim(), kind: kindSel.value, dataBase64 })
                });
                subTab = 'drafts'; showToast(tr.savedToast); await rerender();
              } catch (err) { errDiv.textContent = err.message || baseTr.errGeneric; errDiv.classList.remove('hidden'); }
            }
          }, [
            el('div', { className: 'grid-2' }, [
              el('label', { className: 'field' }, [el('span', { text: tr.assetNameLbl }), nameInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.assetKindLbl }), kindSel])
            ]),
            el('label', { className: 'field' }, [el('span', { text: tr.assetFileLbl }), fileInp]),
            errDiv,
            el('button', { type: 'submit', className: 'btn btn-primary', text: tr.uploadAssetBtn })
          ])
        ]));

        const assetRows = assetsRes.assets.length === 0
          ? [el('tr', null, el('td', { colSpan: 6, className: 'muted', text: baseTr.noData }))]
          : assetsRes.assets.map((a) => el('tr', null, [
              el('td', { text: a.name }),
              el('td', { className: 'mono', text: a.kind + ' (' + a.mimeType + ')' }),
              el('td', { text: Math.round(a.byteSize / 1024) + ' KB' }),
              el('td', { className: 'mono', text: a.storageBackend.toUpperCase() }),
              el('td', { className: 'mono', text: a.sha256.slice(0, 12) + '...' }),
              el('td', null, el('div', { style: 'display:flex;gap:6px;' }, [
                el('button', {
                  type: 'button', className: 'btn btn-secondary btn-sm', text: tr.openPreviewBtn,
                  onclick: () => openOwnerPreviewModal({ contentType: 'asset', contentId: a.id, displayName: a.name, version: 1 })
                }),
                el('button', {
                  type: 'button', className: 'btn btn-danger btn-sm', text: tr.deleteBtn,
                  onclick: async () => {
                    try {
                      await apiFetch('/admin/api/content/assets/' + encodeURIComponent(a.id), { method: 'DELETE' });
                      showToast(tr.deletedToast); await rerender();
                    } catch (err) { showToast(err.message || baseTr.errGeneric); }
                  }
                })
              ]))
            ]));

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.assetsListTitle }),
          el('div', { className: 'table-wrap' }, el('table', null, [
            el('thead', null, el('tr', null, [
              el('th', { text: tr.assetNameLbl }),
              el('th', { text: 'Type' }),
              el('th', { text: 'Size' }),
              el('th', { text: 'Backend' }),
              el('th', { text: 'SHA-256' }),
              el('th', { text: baseTr.colActions })
            ])),
            el('tbody', null, assetRows)
          ]))
        ]));
      } else if (subTab === 'config') {
        const cfg = cfgRes.config;
        const pubParkourMaps = mapsRes.maps.filter((m) => m.status === 'published' && m.mode === 'parkour');
        const pubShooterMaps = mapsRes.maps.filter((m) => m.status === 'published' && m.mode === 'shooter');
        const fireInp = el('input', { type: 'number', step: '0.005', min: '0.10', max: '0.40', value: String(cfg.pistolFireIntervalSec) });
        const magInp = el('input', { type: 'number', step: '1', min: '8', max: '24', value: String(cfg.pistolMagSize) });
        const reloadInp = el('input', { type: 'number', step: '0.05', min: '0.90', max: '2.50', value: String(cfg.pistolReloadTimeSec) });
        const moveInp = el('input', { type: 'number', step: '0.05', min: '0.80', max: '1.35', value: String(cfg.playerMoveSpeedMult) });
        const jumpInp = el('input', { type: 'number', step: '0.05', min: '0.85', max: '1.25', value: String(cfg.playerJumpMult) });
        const reactInp = el('input', { type: 'number', step: '0.05', min: '0.70', max: '1.50', value: String(cfg.enemyReactionMult) });
        const spreadInp = el('input', { type: 'number', step: '0.05', min: '0.60', max: '1.60', value: String(cfg.enemySpreadMult) });
        const pkSel = el('select', null, [
          el('option', { value: 'default', text: tr.builtinDefault }),
          ...pubParkourMaps.map((m) => el('option', { value: m.mapKey, text: m.mapKey + ' - ' + (lang === 'fa' ? m.displayNameFa : m.displayNameEn) }))
        ]); pkSel.value = cfg.activeParkourMapKey || 'default';
        const shSel = el('select', null, [
          el('option', { value: 'default', text: tr.builtinDefault }),
          ...pubShooterMaps.map((m) => el('option', { value: m.mapKey, text: m.mapKey + ' - ' + (lang === 'fa' ? m.displayNameFa : m.displayNameEn) }))
        ]); shSel.value = cfg.activeShooterMapKey || 'default';
        const noticeFaInp = el('input', { type: 'text', maxlength: '160', value: cfg.maintenanceNoticeFa || '' });
        const noticeEnInp = el('input', { type: 'text', maxlength: '160', value: cfg.maintenanceNoticeEn || '' });
        const noteInp = el('input', { type: 'text', maxlength: '180', placeholder: 'Season 1 balance tuning' });
        const errDiv = el('div', { className: 'alert alert-danger hidden' });

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.configTitle }),
          el('div', { className: 'alert alert-info', text: tr.draftOnlyNote }),
          el('form', {
            className: 'form-stack',
            onsubmit: async (e) => {
              e.preventDefault(); errDiv.classList.add('hidden');
              try {
                await apiFetch('/admin/api/content/config', {
                  method: 'POST',
                  body: JSON.stringify({
                    note: noteInp.value.trim() || 'Draft balance update',
                    config: {
                      pistolFireIntervalSec: Number(fireInp.value),
                      pistolMagSize: Number.parseInt(magInp.value, 10),
                      pistolReloadTimeSec: Number(reloadInp.value),
                      playerMoveSpeedMult: Number(moveInp.value),
                      playerJumpMult: Number(jumpInp.value),
                      enemyReactionMult: Number(reactInp.value),
                      enemySpreadMult: Number(spreadInp.value),
                      activeParkourMapKey: pkSel.value,
                      activeShooterMapKey: shSel.value,
                      maintenanceNoticeFa: noticeFaInp.value.trim(),
                      maintenanceNoticeEn: noticeEnInp.value.trim()
                    }
                  })
                });
                subTab = 'drafts'; showToast(tr.savedToast); await rerender();
              } catch (err) { errDiv.textContent = err.message || baseTr.errGeneric; errDiv.classList.remove('hidden'); }
            }
          }, [
            el('div', { className: 'grid-2' }, [
              el('label', { className: 'field' }, [el('span', { text: tr.fireIntervalLbl }), fireInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.magSizeLbl }), magInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.reloadTimeLbl }), reloadInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.moveMultLbl }), moveInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.jumpMultLbl }), jumpInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.enemyReactionLbl }), reactInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.enemySpreadLbl }), spreadInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.activeParkourMapLbl }), pkSel]),
              el('label', { className: 'field' }, [el('span', { text: tr.activeShooterMapLbl }), shSel]),
              el('label', { className: 'field' }, [el('span', { text: tr.configNoteLbl }), noteInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.noticeFaLbl }), noticeFaInp]),
              el('label', { className: 'field' }, [el('span', { text: tr.noticeEnLbl }), noticeEnInp])
            ]),
            errDiv,
            el('button', { type: 'submit', className: 'btn btn-primary', text: tr.saveConfigBtn })
          ])
        ]));
      } else {
        const relRows = relRes.releases.length === 0
          ? [el('tr', null, el('td', { colSpan: 7, className: 'muted', text: baseTr.noData }))]
          : relRes.releases.map((r) => el('tr', null, [
              el('td', { className: 'mono', text: 'v' + r.releaseVersion }),
              el('td', { text: r.summary }),
              el('td', { className: 'mono', text: 'maps:' + r.mapsCount + ' / anns:' + r.announcementsCount }),
              el('td', { className: 'mono', text: r.createdByUsername }),
              el('td', { text: fmtDate(r.createdAt) }),
              el('td', null, el('span', {
                className: 'pill ' + (r.isActive ? 'pill-ok' : r.status === 'rolled_back' ? 'pill-warn' : 'pill-info'),
                text: r.isActive ? tr.activeBadge : r.status === 'rolled_back' ? tr.rolledBackBadge : tr.publishedBadge
              })),
              el('td', null, r.isActive
                ? el('span', { className: 'muted', text: '-' })
                : el('button', {
                    type: 'button',
                    className: 'btn btn-danger btn-sm',
                    text: tr.rollbackBtn,
                    onclick: () => {
                      const reasonInp = el('input', { type: 'text', required: 'required', minlength: '3', maxlength: '180' });
                      const errBox = el('div', { className: 'alert alert-danger hidden' });
                      const modalForm = el('form', {
                        className: 'form-stack',
                        onsubmit: async (ev) => {
                          ev.preventDefault(); errBox.classList.add('hidden');
                          try {
                            await apiFetch('/admin/api/content/releases/' + r.releaseVersion + '/rollback', {
                              method: 'POST', body: JSON.stringify({ reason: reasonInp.value.trim() })
                            });
                            closeModal(); showToast(tr.rollbackToast); await rerender();
                          } catch (err) { errBox.textContent = err.message || baseTr.errGeneric; errBox.classList.remove('hidden'); }
                        }
                      }, [
                        el('p', { className: 'mono', text: 'Target: v' + r.releaseVersion + ' — ' + r.summary }),
                        el('label', { className: 'field' }, [el('span', { text: tr.rollbackReasonLbl }), reasonInp]),
                        errBox,
                        el('div', { className: 'actions-row' }, [
                          el('button', { type: 'submit', className: 'btn btn-danger', text: baseTr.confirmAction }),
                          el('button', { type: 'button', className: 'btn btn-ghost', text: baseTr.cancel, onclick: closeModal })
                        ])
                      ]);
                      openModal(tr.rollbackModalTitle, modalForm);
                    }
                  }))
            ]));

        container.appendChild(el('div', { className: 'card' }, [
          el('h3', { className: 'card-title', text: tr.releasesTitle }),
          el('div', { className: 'table-wrap' }, el('table', null, [
            el('thead', null, el('tr', null, [
              el('th', { text: 'Release' }),
              el('th', { text: 'Summary' }),
              el('th', { text: 'Items' }),
              el('th', { text: 'Owner' }),
              el('th', { text: baseTr.colDates }),
              el('th', { text: baseTr.colStatus }),
              el('th', { text: baseTr.colActions })
            ])),
            el('tbody', null, relRows)
          ]))
        ]));
      }
    }
  };
})();
`;

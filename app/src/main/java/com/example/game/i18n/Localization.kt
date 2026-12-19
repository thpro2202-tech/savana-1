package com.example.game.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GraphicsPreset
import com.example.game.tutorial.ParkourTutorialStep
import com.example.game.tutorial.ShooterTutorialStep
import java.util.Locale

enum class AppLanguage(
  val code: String,
  val nativeLabel: String,
  val isRtl: Boolean,
) {
  PERSIAN(code = "fa", nativeLabel = "فارسی", isRtl = true),
  ENGLISH(code = "en", nativeLabel = "English", isRtl = false);

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PERSIAN
  }
}

data class TutorialStepStrings(
  val title: String,
  val instruction: String,
  val actionHint: String,
)

data class AppStrings(
  val language: AppLanguage,
  // Title / Menu
  val gameTitleFirstWord: String,
  val gameTitleSecondWord: String,
  val gameTitleFull: String,
  val selectGameMode: String,
  val modeOneHeader: String,
  val shooterTitle: String,
  val shooterSubtitle: String,
  val parkourTitle: String,
  val parkourSubtitle: String,
  val difficultyHeading: String,
  val play: String,
  val back: String,
  val settings: String,
  val close: String,
  // Difficulty & Presets
  val difficultyEasy: String,
  val difficultyNormal: String,
  val difficultyHard: String,
  val presetLow: String,
  val presetMedium: String,
  val presetHigh: String,
  // Pause / Defeated / Course Complete
  val paused: String,
  val resume: String,
  val resetRun: String,
  val mainMenu: String,
  val eliminatedBanner: String,
  val koSummary: (koCount: Int, difficultyLabel: String) -> String,
  val respawningIn: (secondsLabel: String) -> String,
  val courseClear: String,
  val newBestTime: String,
  val bestTimePrefix: (timeText: String) -> String,
  val playAgain: String,
  // Settings
  val languageLabel: String,
  val enemyDifficultyLabel: String,
  val graphicsLabel: String,
  val lookSensitivityLabel: String,
  val adsSensitivityLabel: String,
  val buttonScaleLabel: String,
  val hudOpacityLabel: String,
  val soundVolumeLabel: String,
  val showFpsLabel: String,
  val parkourTimerLabel: String,
  val invertYLabel: String,
  val hapticsLabel: String,
  val replayTutorialLabel: String,
  // HUD
  val oneShotBadge: String,
  val fpsSuffix: (fps: Int) -> String,
  val koBadge: (koCount: Int) -> String,
  val shieldBadge: String,
  val targetedBadge: String,
  val opticBadge: String,
  val reloadingLabel: String,
  val weaponDisplayName: String,
  val btnShootFire: String,
  val btnShootAds: String,
  val btnReload: String,
  val btnSlide: String,
  val btnJump: String,
  val checkpointBadge: (current: Int, total: Int) -> String,
  val personalBestBadge: (timeText: String) -> String,
  // Accessibility contentDescriptions
  val descPause: String,
  val descCheckpointRespawn: String,
  val descShootOrAds: String,
  // Tutorials
  val welcomeEyebrow: String,
  val welcomeShooterDesc: String,
  val welcomeParkourDesc: String,
  val startTutorial: String,
  val skip: String,
  val next: String,
  val done: String,
  val guideTapFire: String,
  val guideHoldDragAds: String,
  val guideReleaseFire: String,
  val tutorialCompleteTitle: String,
  val tutorialCompleteShooterBody: String,
  val tutorialCompleteParkourBody: String,
  val playModeButton: (modeLabel: String) -> String,
  val tryParkourTutorialButton: String,
  // Loading & Error screens
  val loadingTitle: String,
  val loadingSubtitle: String,
  val errorTitle: String,
  val errorBodyPrefix: String,
  val retry: String,
  // Dynamic simulation hints & course sections
  val sectionBeginner: String,
  val sectionIntermediate: String,
  val sectionAdvanced: String,
  val sectionFinale: String,
  val sectionComplete: String,
  val hintCheckpoint: String,
  val hintRespawned: String,
  val hintSlide: String,
  val hintSlideJump: String,
  val hintVault: String,
  val hintBullseye: String,
  val hintHeadshotKo: String,
  val hintEliminated: String,
  val hintAmmoFull: String,
  val hintCheckpointPrefix: (num: Int, sectionName: String) -> String,
  val hintFinishPrefix: (sectionName: String) -> String,
  val shooterSteps: Map<ShooterTutorialStep, TutorialStepStrings>,
  val parkourSteps: Map<ParkourTutorialStep, TutorialStepStrings>,
  // Online, Auth, Leaderboard & Multiplayer
  val onlineTitle: String,
  val onlineSubtitle: String,
  val accountTitle: String,
  val signIn: String,
  val register: String,
  val logout: String,
  val usernameLabel: String,
  val passwordLabel: String,
  val displayNameLabel: String,
  val bioLabel: String,
  val avatarAccentLabel: String,
  val signedInAs: (name: String) -> String,
  val offlineSessionBadge: String,
  val syncCloudSave: String,
  val cloudSyncedMsg: String,
  val editProfile: String,
  val saveProfile: String,
  val statsSummaryHeading: String,
  val matchesPlayedLabel: String,
  val onlineStatusOnline: String,
  val onlineStatusOffline: String,
  val onlineStatusChecking: String,
  val onlineStatusUnconfigured: String,
  val pingLabel: (ms: Int) -> String,
  val serverDiagnosticsTitle: String,
  val serverUrlLabel: String,
  val applyServerUrl: String,
  val resetServerUrl: String,
  val testConnection: String,
  val playOfflineButton: String,
  val freeTierUsageLabel: String,
  val dbConnectedLabel: String,
  val dbDisconnectedLabel: String,
  val leaderboardTitle: String,
  val tabKills: String,
  val tabWins: String,
  val tabScore: String,
  val tabParkour: String,
  val tabMatchHistory: String,
  val rankLabel: String,
  val playerLabel: String,
  val killsLabel: String,
  val deathsLabel: String,
  val winsLabel: String,
  val headshotsLabel: String,
  val scoreLabel: String,
  val bestTimeLabel: String,
  val noDataYet: String,
  val multiplayerTitle: String,
  val createRoom: String,
  val joinRoom: String,
  val joinByCode: String,
  val roomCodeLabel: String,
  val roomTitleLabel: String,
  val publicRoomLabel: String,
  val privateRoomLabel: String,
  val maxPlayersLabel: String,
  val targetKillsLabel: String,
  val publicRoomsHeading: String,
  val noPublicRooms: String,
  val refresh: String,
  val readyButton: String,
  val notReadyButton: String,
  val startMatchButton: String,
  val leaveRoomButton: String,
  val waitingForHost: String,
  val needTwoPlayers: String,
  val hostBadge: String,
  val readyBadge: String,
  val connectedBadge: String,
  val disconnectedBadge: String,
  val reconnectingBanner: String,
  val disconnectedBanner: String,
  val authRequiredOnline: String,
  val serverUnavailableHint: String,
  val matchResultsTitle: String,
  val winnerBanner: (name: String) -> String,
  val placementLabel: String,
  val playAgainLobby: String,
  val exitToMenu: String,
  val leaveMatchButton: String,
  val winBadge: String,
  val lossBadge: String,
) {
  fun difficultyLabel(diff: EnemyDifficulty): String = when (diff) {
    EnemyDifficulty.EASY -> difficultyEasy
    EnemyDifficulty.NORMAL -> difficultyNormal
    EnemyDifficulty.HARD -> difficultyHard
  }

  fun presetLabel(preset: GraphicsPreset): String = when (preset) {
    GraphicsPreset.LOW -> presetLow
    GraphicsPreset.MEDIUM -> presetMedium
    GraphicsPreset.HIGH -> presetHigh
  }

  fun modeLabel(mode: GameMode): String = when (mode) {
    GameMode.SHOOTER -> shooterTitle
    GameMode.PARKOUR -> parkourTitle
    GameMode.MULTIPLAYER -> onlineTitle
  }

  fun shooterStep(step: ShooterTutorialStep): TutorialStepStrings =
    shooterSteps.getValue(step)

  fun parkourStep(step: ParkourTutorialStep): TutorialStepStrings =
    parkourSteps.getValue(step)

  fun localizeCourseSection(section: String): String = when (section.trim().uppercase(Locale.US)) {
    "BEGINNER" -> sectionBeginner
    "INTERMEDIATE" -> sectionIntermediate
    "ADVANCED" -> sectionAdvanced
    "FINALE" -> sectionFinale
    "COMPLETE" -> sectionComplete
    else -> section
  }

  fun localizeStatusHint(rawHint: String): String {
    val trimmed = rawHint.trim()
    return when (trimmed) {
      "BEGINNER" -> sectionBeginner
      "CHECKPOINT" -> hintCheckpoint
      "RESPAWNED" -> hintRespawned
      "SLIDE" -> hintSlide
      "SLIDE-JUMP" -> hintSlideJump
      "VAULT" -> hintVault
      "BULLSEYE" -> hintBullseye
      "HEADSHOT KO" -> hintHeadshotKo
      "ELIMINATED" -> hintEliminated
      "AMMO FULL" -> hintAmmoFull
      else -> {
        val parts = trimmed.split("//", limit = 2)
        if (parts.size == 2) {
          val left = parts[0].trim()
          val right = localizeCourseSection(parts[1].trim())
          when {
            left.startsWith("CP ", ignoreCase = true) -> {
              val cpNum = left.removePrefix("CP ").trim().toIntOrNull()
              if (cpNum != null) hintCheckpointPrefix(cpNum, right) else "$left // $right"
            }
            left.equals("FINISH", ignoreCase = true) -> hintFinishPrefix(right)
            else -> "$left // $right"
          }
        } else {
          localizeDigits(trimmed, language)
        }
      }
    }
  }
}

val PersianStrings = AppStrings(
  language = AppLanguage.PERSIAN,
  gameTitleFirstWord = "ساوانا",
  gameTitleSecondWord = "استرایک",
  gameTitleFull = "ساوانا استرایک",
  selectGameMode = "انتخاب حالت بازی",
  modeOneHeader = "حالت ۱ // تپانچه P9X اپتیک",
  shooterTitle = "تیراندازی",
  shooterSubtitle = "نبرد • نشانه اپتیک • هوش مصنوعی",
  parkourTitle = "پارکور",
  parkourSubtitle = "مسیر موانع • رکورد زمان",
  difficultyHeading = "سطح دشواری",
  play = "شروع بازی",
  back = "بازگشت",
  settings = "تنظیمات",
  close = "بستن",
  difficultyEasy = "آسان",
  difficultyNormal = "معمولی",
  difficultyHard = "سخت",
  presetLow = "ضعیف",
  presetMedium = "متوسط",
  presetHigh = "بالا",
  paused = "توقف بازی",
  resume = "ادامه بازی",
  resetRun = "شروع مجدد",
  mainMenu = "منوی اصلی",
  eliminatedBanner = "شما حذف شدید",
  koSummary = { koCount, difficultyLabel ->
    "حذف‌ها: ${localizeDigits(koCount.toString(), AppLanguage.PERSIAN)}  //  $difficultyLabel"
  },
  respawningIn = { secondsLabel ->
    "بازگشت به بازی در ${localizeDigits(secondsLabel, AppLanguage.PERSIAN)} ثانیه"
  },
  courseClear = "مسیر با موفقیت پایان یافت",
  newBestTime = "رکورد جدید ثبت شد",
  bestTimePrefix = { timeText -> "بهترین زمان: $timeText" },
  playAgain = "بازی مجدد",
  languageLabel = "زبان بازی",
  enemyDifficultyLabel = "سطح دشواری دشمنان",
  graphicsLabel = "کیفیت گرافیک",
  lookSensitivityLabel = "حساسیت دوربین",
  adsSensitivityLabel = "حساسیت نشانه اپتیک",
  buttonScaleLabel = "اندازه دکمه‌ها",
  hudOpacityLabel = "شفافیت رابط کاربری",
  soundVolumeLabel = "صدای بازی",
  showFpsLabel = "نمایش نرخ فریم",
  parkourTimerLabel = "تایمر پارکور",
  invertYLabel = "وارونه‌سازی محور عمودی",
  hapticsLabel = "لرزش لمسی",
  replayTutorialLabel = "پخش مجدد آموزش",
  oneShotBadge = "تک‌تیر",
  fpsSuffix = { fps -> "${localizeDigits(fps.toString(), AppLanguage.PERSIAN)} فریم" },
  koBadge = { koCount -> "حذف ${localizeDigits(koCount.toString(), AppLanguage.PERSIAN)}" },
  shieldBadge = "محافظ",
  targetedBadge = "تحت هدف",
  opticBadge = "نشانه اپتیک",
  reloadingLabel = "در حال خشاب‌گذاری",
  weaponDisplayName = "تپانچه P9X اپتیک",
  btnShootFire = "شلیک",
  btnShootAds = "نشانه",
  btnReload = "خشاب",
  btnSlide = "سر",
  btnJump = "پرش",
  checkpointBadge = { current, total ->
    "ایستگاه ${localizeDigits(current.toString(), AppLanguage.PERSIAN)} از ${localizeDigits(total.toString(), AppLanguage.PERSIAN)}"
  },
  personalBestBadge = { timeText -> "رکورد $timeText" },
  descPause = "توقف بازی",
  descCheckpointRespawn = "بازگشت به آخرین ایستگاه",
  descShootOrAds = "ضربه برای شلیک، نگه داشتن برای نشانه اپتیک",
  welcomeEyebrow = "خوش آمدید // اولین اجرا",
  welcomeShooterDesc = "میدان نبرد با تپانچه P9X اپتیک، نشانه‌گیری با نگه داشتن و کشیدن، خشاب‌گذاری و دشمنان پارکورکار.",
  welcomeParkourDesc = "مسیر خالص موانع با رمپ‌ها، پرش‌ها، سر خوردن از زیر موانع، ایستگاه‌های ذخیره و تایمر رکوردگیری.",
  startTutorial = "شروع آموزش",
  skip = "رد کردن",
  next = "بعدی",
  done = "پایان",
  guideTapFire = "ضربه = شلیک",
  guideHoldDragAds = "نگه دار + بکش = نشانه",
  guideReleaseFire = "رها کن = شلیک",
  tutorialCompleteTitle = "آموزش کامل شد",
  tutorialCompleteShooterBody = "آماده نبرد هستید. حرکت کنید، سر بخورید، با ضربه یا کشیدن شلیک کنید و به‌موقع خشاب بگذارید.",
  tutorialCompleteParkourBody = "آماده حرکت هستید. بدوید، بپرید، از زیر موانع سر بخورید و بهترین زمان خود را ثبت کنید.",
  playModeButton = { modeLabel -> "شروع $modeLabel" },
  tryParkourTutorialButton = "آموزش پارکور",
  loadingTitle = "در حال آماده‌سازی میدان",
  loadingSubtitle = "لطفاً چند لحظه صبر کنید...",
  errorTitle = "خطا در راه‌اندازی گرافیک",
  errorBodyPrefix = "نمایش سه‌بعدی با خطا روبه‌رو شد: ",
  retry = "تلاش مجدد",
  sectionBeginner = "مبتدی",
  sectionIntermediate = "متوسط",
  sectionAdvanced = "پیشرفته",
  sectionFinale = "بخش پایانی",
  sectionComplete = "پایان مسیر",
  hintCheckpoint = "ایستگاه ذخیره ثبت شد",
  hintRespawned = "بازگشت به میدان",
  hintSlide = "سر خوردن",
  hintSlideJump = "پرش با سر خوردن",
  hintVault = "عبور از مانع",
  hintBullseye = "اصابت دقیق به هدف",
  hintHeadshotKo = "حذف با اصابت به سر",
  hintEliminated = "دشمن حذف شد",
  hintAmmoFull = "مهمات پر شد",
  hintCheckpointPrefix = { num, sectionName ->
    "ایستگاه ${localizeDigits(num.toString(), AppLanguage.PERSIAN)} // $sectionName"
  },
  hintFinishPrefix = { sectionName -> "خط پایان // $sectionName" },
  shooterSteps = mapOf(
    ShooterTutorialStep.MOVE to TutorialStepStrings(
      title = "حرکت در میدان",
      instruction = "جوی‌استیک مجازی را بکشید تا حرکت کنید. حالت دویدن به‌صورت خودکار فعال است.",
      actionHint = "برای ادامه حرکت کنید",
    ),
    ShooterTutorialStep.JUMP to TutorialStepStrings(
      title = "پرش از موانع",
      instruction = "دکمه پرش را لمس کنید تا از روی موانع و شکاف‌ها بپرید.",
      actionHint = "دکمه پرش را لمس کنید",
    ),
    ShooterTutorialStep.SLIDE to TutorialStepStrings(
      title = "سر خوردن",
      instruction = "هنگام دویدن دکمه سر را لمس کنید تا از گذرگاه‌های کوتاه عبور کنید.",
      actionHint = "دکمه سر را لمس کنید",
    ),
    ShooterTutorialStep.SHOOT_ADS to TutorialStepStrings(
      title = "شلیک و نشانه اپتیک",
      instruction = "با ضربه سریع یک تیر شلیک کنید. ۲۰۰ میلی‌ثانیه نگه دارید تا وارد نشانه اپتیک شوید، با همان انگشت بکشید و برای شلیک رها کنید.",
      actionHint = "ضربه بزنید یا نگه دارید، بکشید و رها کنید",
    ),
    ShooterTutorialStep.RELOAD to TutorialStepStrings(
      title = "تعویض خشاب",
      instruction = "دکمه خشاب را لمس کنید تا خشاب جدید جایگزین شود.",
      actionHint = "دکمه خشاب را لمس کنید",
    ),
  ),
  parkourSteps = mapOf(
    ParkourTutorialStep.MOVE to TutorialStepStrings(
      title = "دویدن در مسیر",
      instruction = "جوی‌استیک را بکشید تا در مسیر بدوید. دویدن سریع به‌طور خودکار فعال است.",
      actionHint = "برای ادامه حرکت کنید",
    ),
    ParkourTutorialStep.JUMP to TutorialStepStrings(
      title = "پرش روی سکوها",
      instruction = "دکمه پرش را لمس کنید تا بین سکوهای معلق به‌دقت بپرید.",
      actionHint = "دکمه پرش را لمس کنید",
    ),
    ParkourTutorialStep.SLIDE to TutorialStepStrings(
      title = "عبور از موانع کوتاه",
      instruction = "دکمه سر را لمس کنید تا از زیر تیرک‌های هشدار سر بخورید.",
      actionHint = "دکمه سر را لمس کنید",
    ),
    ParkourTutorialStep.RAMP to TutorialStepStrings(
      title = "رمپ‌ها و سطوح شیب‌دار",
      instruction = "مستقیم از روی رمپ‌های نارنجی بالا بدوید تا به سکوهای بالایی برسید.",
      actionHint = "از رمپ بالا بروید یا بعدی را بزنید",
    ),
    ParkourTutorialStep.CHECKPOINT to TutorialStepStrings(
      title = "ایستگاه‌های ذخیره",
      instruction = "روی صفحات نارنجی درخشان بروید تا مسیر ذخیره شود. با سقوط به آخرین ایستگاه برمی‌گردید.",
      actionHint = "به ایستگاه ۱ برسید یا بعدی را بزنید",
    ),
    ParkourTutorialStep.FINISH to TutorialStepStrings(
      title = "خط پایان",
      instruction = "از دروازه سبز پایان عبور کنید تا مسیر کامل شود و بهترین زمان شما ثبت گردد.",
      actionHint = "برای شروع، پایان را لمس کنید",
    ),
  ),
  onlineTitle = "نبرد آنلاین",
  onlineSubtitle = "اتاق ۲ تا ۴ نفره • تک‌تیر",
  accountTitle = "حساب کاربری",
  signIn = "ورود",
  register = "ثبت‌نام",
  logout = "خروج از حساب",
  usernameLabel = "نام کاربری",
  passwordLabel = "رمز عبور",
  displayNameLabel = "نام نمایشی",
  bioLabel = "معرفی کوتاه",
  avatarAccentLabel = "رنگ نشان",
  signedInAs = { name -> "وارد شده: $name" },
  offlineSessionBadge = "نشست آفلاین ذخیره شده",
  syncCloudSave = "همگام‌سازی ابری",
  cloudSyncedMsg = "ذخیره ابری با موفقیت همگام شد",
  editProfile = "ویرایش پروفایل",
  saveProfile = "ذخیره تغییرات",
  statsSummaryHeading = "آمار آنلاین شما",
  matchesPlayedLabel = "مسابقات",
  onlineStatusOnline = "متصل",
  onlineStatusOffline = "آفلاین",
  onlineStatusChecking = "بررسی...",
  onlineStatusUnconfigured = "آدرس سرور؟",
  pingLabel = { ms -> "${localizeDigits(ms.toString(), AppLanguage.PERSIAN)} ms" },
  serverDiagnosticsTitle = "وضعیت اتصال و سرور",
  serverUrlLabel = "آدرس Worker سرور",
  applyServerUrl = "اعمال آدرس",
  resetServerUrl = "پیش‌فرض",
  testConnection = "تست اتصال",
  playOfflineButton = "بازی آفلاین",
  freeTierUsageLabel = "مصرف روزانه رایگان",
  dbConnectedLabel = "دیتابیس D1 متصل است",
  dbDisconnectedLabel = "دیتابیس D1 متصل نیست",
  leaderboardTitle = "جدول رتبه‌بندی",
  tabKills = "حذف‌ها",
  tabWins = "بردها",
  tabScore = "امتیاز",
  tabParkour = "پارکور",
  tabMatchHistory = "تاریخچه",
  rankLabel = "رتبه",
  playerLabel = "بازیکن",
  killsLabel = "حذف",
  deathsLabel = "مرگ",
  winsLabel = "برد",
  headshotsLabel = "هدشات",
  scoreLabel = "امتیاز",
  bestTimeLabel = "بهترین زمان",
  noDataYet = "هنوز رکوردی ثبت نشده است",
  multiplayerTitle = "میدان نبرد آنلاین ۲ تا ۴ نفره",
  createRoom = "ساخت اتاق",
  joinRoom = "ورود به اتاق",
  joinByCode = "ورود با کد",
  roomCodeLabel = "کد ۶ کاراکتری اتاق",
  roomTitleLabel = "نام اتاق",
  publicRoomLabel = "عمومی",
  privateRoomLabel = "خصوصی",
  maxPlayersLabel = "ظرفیت",
  targetKillsLabel = "هدف حذف",
  publicRoomsHeading = "اتاق‌های عمومی فعال",
  noPublicRooms = "اتاق فعالی پیدا نشد — یک اتاق بسازید",
  refresh = "بروزرسانی",
  readyButton = "آماده‌ام",
  notReadyButton = "لغو آمادگی",
  startMatchButton = "شروع مسابقه",
  leaveRoomButton = "خروج از اتاق",
  waitingForHost = "در انتظار شروع توسط میزبان...",
  needTwoPlayers = "حداقل ۲ بازیکن متصل لازم است",
  hostBadge = "میزبان",
  readyBadge = "آماده",
  connectedBadge = "متصل",
  disconnectedBadge = "قطع",
  reconnectingBanner = "در حال اتصال مجدد به سرور...",
  disconnectedBanner = "اتصال با سرور مسابقه قطع شد",
  authRequiredOnline = "برای ورود به اتاق‌های آنلاین ابتدا وارد حساب خود شوید",
  serverUnavailableHint = "سرور آنلاین در دسترس نیست. حالت‌های تیراندازی و پارکور آفلاین همیشه فعال هستند.",
  matchResultsTitle = "پایان مسابقه آنلاین",
  winnerBanner = { name -> "برنده: $name" },
  placementLabel = "رتبه",
  playAgainLobby = "بازگشت به لابی",
  exitToMenu = "منوی اصلی",
  leaveMatchButton = "خروج از مسابقه",
  winBadge = "برد",
  lossBadge = "باخت",
)

val EnglishStrings = AppStrings(
  language = AppLanguage.ENGLISH,
  gameTitleFirstWord = "SAVANNA",
  gameTitleSecondWord = "STRIKE",
  gameTitleFull = "SAVANNA STRIKE",
  selectGameMode = "SELECT GAME MODE",
  modeOneHeader = "MODE 1 // P9X OPTIC",
  shooterTitle = "SHOOTER",
  shooterSubtitle = "COMBAT • OPTIC • AI",
  parkourTitle = "PARKOUR",
  parkourSubtitle = "OBSTACLES • TIMED",
  difficultyHeading = "DIFFICULTY",
  play = "PLAY",
  back = "BACK",
  settings = "SETTINGS",
  close = "Close",
  difficultyEasy = "EASY",
  difficultyNormal = "NORMAL",
  difficultyHard = "HARD",
  presetLow = "LOW",
  presetMedium = "MEDIUM",
  presetHigh = "HIGH",
  paused = "PAUSED",
  resume = "RESUME",
  resetRun = "RESET RUN",
  mainMenu = "MENU",
  eliminatedBanner = "YOU ARE ELIMINATED",
  koSummary = { koCount, difficultyLabel -> "KO  $koCount  //  $difficultyLabel" },
  respawningIn = { secondsLabel -> "RESPAWNING IN ${secondsLabel}s" },
  courseClear = "COURSE CLEAR",
  newBestTime = "NEW BEST TIME",
  bestTimePrefix = { timeText -> "BEST  $timeText" },
  playAgain = "PLAY AGAIN",
  languageLabel = "LANGUAGE",
  enemyDifficultyLabel = "ENEMY DIFFICULTY",
  graphicsLabel = "GRAPHICS",
  lookSensitivityLabel = "LOOK SENSITIVITY",
  adsSensitivityLabel = "OPTIC ADS SENSITIVITY",
  buttonScaleLabel = "BUTTON SCALE",
  hudOpacityLabel = "HUD OPACITY",
  soundVolumeLabel = "SOUND VOLUME",
  showFpsLabel = "SHOW FPS",
  parkourTimerLabel = "PARKOUR TIMER",
  invertYLabel = "INVERT Y-AXIS",
  hapticsLabel = "HAPTICS",
  replayTutorialLabel = "REPLAY TUTORIAL",
  oneShotBadge = "1-SHOT",
  fpsSuffix = { fps -> "$fps FPS" },
  koBadge = { koCount -> "KO $koCount" },
  shieldBadge = "SHIELD",
  targetedBadge = "TARGETED",
  opticBadge = "OPTIC",
  reloadingLabel = "RELOADING",
  weaponDisplayName = "P9X OPTIC",
  btnShootFire = "FIRE",
  btnShootAds = "ADS",
  btnReload = "RLD",
  btnSlide = "SLD",
  btnJump = "JMP",
  checkpointBadge = { current, total -> "CP $current / $total" },
  personalBestBadge = { timeText -> "PB $timeText" },
  descPause = "Pause",
  descCheckpointRespawn = "Respawn at checkpoint",
  descShootOrAds = "Tap to fire, hold to aim",
  welcomeEyebrow = "WELCOME // FIRST LAUNCH",
  welcomeShooterDesc = "Combat arena with P9X optic pistol, hold-to-ADS aiming, reload, and parkour AI enemies.",
  welcomeParkourDesc = "Pure obstacle course with ramps, jump gaps, slide beams, checkpoints, and optional timer.",
  startTutorial = "START TUTORIAL",
  skip = "SKIP",
  next = "NEXT",
  done = "DONE",
  guideTapFire = "TAP = FIRE",
  guideHoldDragAds = "HOLD + DRAG = ADS AIM",
  guideReleaseFire = "RELEASE = FIRE",
  tutorialCompleteTitle = "TUTORIAL COMPLETE",
  tutorialCompleteShooterBody = "You are ready for combat. Move, slide, tap or hold-drag-release ADS, and reload cleanly.",
  tutorialCompleteParkourBody = "You are ready to run, jump, slide, and chase your best time on the obstacle course.",
  playModeButton = { modeLabel -> "PLAY $modeLabel" },
  tryParkourTutorialButton = "PARKOUR TUTORIAL",
  loadingTitle = "PREPARING ARENA",
  loadingSubtitle = "Loading 3D world and shaders...",
  errorTitle = "GRAPHICS ERROR",
  errorBodyPrefix = "Unable to initialize 3D view: ",
  retry = "RETRY",
  sectionBeginner = "BEGINNER",
  sectionIntermediate = "INTERMEDIATE",
  sectionAdvanced = "ADVANCED",
  sectionFinale = "FINALE",
  sectionComplete = "COMPLETE",
  hintCheckpoint = "CHECKPOINT",
  hintRespawned = "RESPAWNED",
  hintSlide = "SLIDE",
  hintSlideJump = "SLIDE-JUMP",
  hintVault = "VAULT",
  hintBullseye = "BULLSEYE",
  hintHeadshotKo = "HEADSHOT KO",
  hintEliminated = "ELIMINATED",
  hintAmmoFull = "AMMO FULL",
  hintCheckpointPrefix = { num, sectionName -> "CP $num // $sectionName" },
  hintFinishPrefix = { sectionName -> "FINISH // $sectionName" },
  shooterSteps = mapOf(
    ShooterTutorialStep.MOVE to TutorialStepStrings(
      title = ShooterTutorialStep.MOVE.title,
      instruction = ShooterTutorialStep.MOVE.instruction,
      actionHint = ShooterTutorialStep.MOVE.actionHint,
    ),
    ShooterTutorialStep.JUMP to TutorialStepStrings(
      title = ShooterTutorialStep.JUMP.title,
      instruction = ShooterTutorialStep.JUMP.instruction,
      actionHint = ShooterTutorialStep.JUMP.actionHint,
    ),
    ShooterTutorialStep.SLIDE to TutorialStepStrings(
      title = ShooterTutorialStep.SLIDE.title,
      instruction = ShooterTutorialStep.SLIDE.instruction,
      actionHint = ShooterTutorialStep.SLIDE.actionHint,
    ),
    ShooterTutorialStep.SHOOT_ADS to TutorialStepStrings(
      title = ShooterTutorialStep.SHOOT_ADS.title,
      instruction = ShooterTutorialStep.SHOOT_ADS.instruction,
      actionHint = ShooterTutorialStep.SHOOT_ADS.actionHint,
    ),
    ShooterTutorialStep.RELOAD to TutorialStepStrings(
      title = ShooterTutorialStep.RELOAD.title,
      instruction = ShooterTutorialStep.RELOAD.instruction,
      actionHint = ShooterTutorialStep.RELOAD.actionHint,
    ),
  ),
  parkourSteps = mapOf(
    ParkourTutorialStep.MOVE to TutorialStepStrings(
      title = ParkourTutorialStep.MOVE.title,
      instruction = ParkourTutorialStep.MOVE.instruction,
      actionHint = ParkourTutorialStep.MOVE.actionHint,
    ),
    ParkourTutorialStep.JUMP to TutorialStepStrings(
      title = ParkourTutorialStep.JUMP.title,
      instruction = ParkourTutorialStep.JUMP.instruction,
      actionHint = ParkourTutorialStep.JUMP.actionHint,
    ),
    ParkourTutorialStep.SLIDE to TutorialStepStrings(
      title = ParkourTutorialStep.SLIDE.title,
      instruction = ParkourTutorialStep.SLIDE.instruction,
      actionHint = ParkourTutorialStep.SLIDE.actionHint,
    ),
    ParkourTutorialStep.RAMP to TutorialStepStrings(
      title = ParkourTutorialStep.RAMP.title,
      instruction = ParkourTutorialStep.RAMP.instruction,
      actionHint = ParkourTutorialStep.RAMP.actionHint,
    ),
    ParkourTutorialStep.CHECKPOINT to TutorialStepStrings(
      title = ParkourTutorialStep.CHECKPOINT.title,
      instruction = ParkourTutorialStep.CHECKPOINT.instruction,
      actionHint = ParkourTutorialStep.CHECKPOINT.actionHint,
    ),
    ParkourTutorialStep.FINISH to TutorialStepStrings(
      title = ParkourTutorialStep.FINISH.title,
      instruction = ParkourTutorialStep.FINISH.instruction,
      actionHint = ParkourTutorialStep.FINISH.actionHint,
    ),
  ),
  onlineTitle = "ONLINE",
  onlineSubtitle = "2–4 PLAYERS • 1-SHOT",
  accountTitle = "ACCOUNT",
  signIn = "SIGN IN",
  register = "REGISTER",
  logout = "SIGN OUT",
  usernameLabel = "USERNAME",
  passwordLabel = "PASSWORD",
  displayNameLabel = "DISPLAY NAME",
  bioLabel = "BIO",
  avatarAccentLabel = "BADGE ACCENT",
  signedInAs = { name -> "SIGNED IN: $name" },
  offlineSessionBadge = "OFFLINE SESSION CACHED",
  syncCloudSave = "SYNC CLOUD SAVE",
  cloudSyncedMsg = "Cloud save synchronized",
  editProfile = "EDIT PROFILE",
  saveProfile = "SAVE PROFILE",
  statsSummaryHeading = "ONLINE STATS",
  matchesPlayedLabel = "MATCHES",
  onlineStatusOnline = "ONLINE",
  onlineStatusOffline = "OFFLINE",
  onlineStatusChecking = "CHECKING...",
  onlineStatusUnconfigured = "NO SERVER",
  pingLabel = { ms -> "$ms ms" },
  serverDiagnosticsTitle = "NETWORK DIAGNOSTICS",
  serverUrlLabel = "CLOUDFLARE WORKER URL",
  applyServerUrl = "APPLY URL",
  resetServerUrl = "RESET",
  testConnection = "TEST HEALTH",
  playOfflineButton = "PLAY OFFLINE",
  freeTierUsageLabel = "FREE TIER USAGE (TODAY)",
  dbConnectedLabel = "D1 DATABASE CONNECTED",
  dbDisconnectedLabel = "D1 DATABASE DISCONNECTED",
  leaderboardTitle = "LEADERBOARD",
  tabKills = "KILLS",
  tabWins = "WINS",
  tabScore = "SCORE",
  tabParkour = "PARKOUR",
  tabMatchHistory = "HISTORY",
  rankLabel = "RANK",
  playerLabel = "PLAYER",
  killsLabel = "KILLS",
  deathsLabel = "DEATHS",
  winsLabel = "WINS",
  headshotsLabel = "HEADSHOTS",
  scoreLabel = "SCORE",
  bestTimeLabel = "BEST TIME",
  noDataYet = "No records yet",
  multiplayerTitle = "ONLINE ARENA (2–4 PLAYERS)",
  createRoom = "CREATE ROOM",
  joinRoom = "JOIN",
  joinByCode = "JOIN BY CODE",
  roomCodeLabel = "6-CHAR ROOM CODE",
  roomTitleLabel = "ROOM TITLE",
  publicRoomLabel = "PUBLIC",
  privateRoomLabel = "PRIVATE",
  maxPlayersLabel = "MAX PLAYERS",
  targetKillsLabel = "TARGET KILLS",
  publicRoomsHeading = "ACTIVE PUBLIC ROOMS",
  noPublicRooms = "No active public rooms — create one",
  refresh = "REFRESH",
  readyButton = "READY",
  notReadyButton = "UNREADY",
  startMatchButton = "START MATCH",
  leaveRoomButton = "LEAVE ROOM",
  waitingForHost = "Waiting for host to start...",
  needTwoPlayers = "Need at least 2 connected players",
  hostBadge = "HOST",
  readyBadge = "READY",
  connectedBadge = "ONLINE",
  disconnectedBadge = "OFFLINE",
  reconnectingBanner = "Reconnecting to match server...",
  disconnectedBanner = "Disconnected from match server",
  authRequiredOnline = "Sign in to join online rooms and sync your profile",
  serverUnavailableHint = "Server unavailable. Offline Shooter & Parkour remain ready anytime.",
  matchResultsTitle = "MATCH RESULTS",
  winnerBanner = { name -> "WINNER: $name" },
  placementLabel = "PLACE",
  playAgainLobby = "BACK TO LOBBY",
  exitToMenu = "MAIN MENU",
  leaveMatchButton = "LEAVE MATCH",
  winBadge = "WIN",
  lossBadge = "LOSS",
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
  AppLanguage.PERSIAN -> PersianStrings
  AppLanguage.ENGLISH -> EnglishStrings
}

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

/**
 * Converts ASCII digits 0..9 to Persian numerals ۰..۹ when [language] is [AppLanguage.PERSIAN].
 */
fun localizeDigits(input: String, language: AppLanguage): String {
  if (language != AppLanguage.PERSIAN) return input
  val sb = StringBuilder(input.length)
  for (ch in input) {
    if (ch in '0'..'9') {
      sb.append(PERSIAN_DIGITS[ch - '0'])
    } else {
      sb.append(ch)
    }
  }
  return sb.toString()
}

fun formatCourseTime(seconds: Float, language: AppLanguage): String {
  val clamped = seconds.coerceAtLeast(0f)
  val totalHundredths = (clamped * 100f).toInt()
  val mins = totalHundredths / 6000
  val secs = (totalHundredths % 6000) / 100
  val hundredths = totalHundredths % 100
  val formatted = String.format(Locale.US, "%02d:%02d.%02d", mins, secs, hundredths)
  return localizeDigits(formatted, language)
}

fun formatPercent(value: Float, language: AppLanguage): String {
  val pct = "${(value * 100).toInt()}%"
  return localizeDigits(pct, language)
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.PERSIAN }
val LocalStrings = staticCompositionLocalOf { PersianStrings }

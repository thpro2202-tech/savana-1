package com.example.game.input

/**
 * Snapshot emitted on each simulation tick by [SmartShootController].
 * [fireShot] is guaranteed to be true at most once per press cycle.
 * When [firedWhileAiming] is true, the shot MUST be fired using the aimed ADS state
 * BEFORE transitioning [isAiming] back to false.
 */
data class ShootAction(
  val fireShot: Boolean = false,
  val firedWhileAiming: Boolean = false,
  val isAiming: Boolean = false,
  val pointerDown: Boolean = false,
  val holdTimerMs: Long = 0L,
  val shotTriggered: Boolean = false,
)

/**
 * Deterministic, thread-safe pointer/touch state machine for the dual-function SHOOT button:
 * - Tracks: pointerDown, holdTimer, isAiming, shotTriggered, pointerId.
 * - Quick tap (< 200ms): fires exactly ONE hipfire shot on release; never enters ADS.
 * - Hold (>= 200ms): enters ADS mode while held; on release, fires exactly ONE aimed shot
 *   using the active ADS camera state BEFORE exiting ADS smoothly.
 * - Cancel (pointercancel / touch interruption / pause / dispose): clears state safely with no shot
 *   and prevents stuck ADS.
 * - Multitouch safe: ignores down/up/cancel events from any pointerId other than the active one.
 */
class SmartShootController(
  private val holdToAdsMs: Long = DEFAULT_HOLD_TO_ADS_MS,
  private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
  companion object {
    const val DEFAULT_HOLD_TO_ADS_MS = 200L
    const val NO_POINTER = -1L
  }

  private val lock = Any()
  private var pointerDown = false
  private var pointerId = NO_POINTER
  private var pressStartMs = 0L
  private var holdTimerMs = 0L
  private var isAiming = false
  private var shotTriggered = false
  private var pendingShot = false
  private var pendingShotAimed = false

  val isPointerDown: Boolean
    get() = synchronized(lock) { pointerDown }

  val isAdsActive: Boolean
    get() = synchronized(lock) { isAiming }

  val activePointerId: Long
    get() = synchronized(lock) { pointerId }

  val hasShotTriggered: Boolean
    get() = synchronized(lock) { shotTriggered }

  /** Call when a pointer presses down on the SHOOT button. */
  fun onDown(id: Long = 0L): Boolean {
    synchronized(lock) {
      if (pointerDown) return false
      pointerDown = true
      pointerId = id
      pressStartMs = nowMs()
      holdTimerMs = 0L
      isAiming = false
      shotTriggered = false
      pendingShot = false
      pendingShotAimed = false
      return true
    }
  }

  /**
   * Call when the active SHOOT pointer is released normally (even outside button bounds).
   * Always queues exactly ONE shot (aimed if held >= [holdToAdsMs] or already aiming),
   * and returns true if this release queued the shot.
   */
  fun onUp(id: Long = pointerId): Boolean {
    synchronized(lock) {
      if (!pointerDown || id != pointerId) return false

      holdTimerMs = (nowMs() - pressStartMs).coerceAtLeast(0L)
      val wasAiming = isAiming || holdTimerMs >= holdToAdsMs

      val shouldFire = !shotTriggered
      if (shouldFire) {
        shotTriggered = true
        pendingShot = true
        pendingShotAimed = wasAiming
      }

      // Reset pointer & aiming state (caller fires pendingShot using pendingShotAimed FIRST)
      pointerDown = false
      pointerId = NO_POINTER
      holdTimerMs = 0L
      isAiming = false
      return shouldFire
    }
  }

  /**
   * Call on pointercancel, touch interruption, view disposal, pause, or menu return.
   * Immediately clears pointer & ADS state without firing.
   */
  fun onCancel(id: Long = NO_POINTER) {
    synchronized(lock) {
      if (id != NO_POINTER && id != pointerId) return
      pointerDown = false
      pointerId = NO_POINTER
      holdTimerMs = 0L
      isAiming = false
      shotTriggered = false
      pendingShot = false
      pendingShotAimed = false
    }
  }

  /**
   * Advances holdTimer on each simulation tick, enters ADS once held >= [holdToAdsMs],
   * and emits any queued release shot exactly once with its aimed flag preserved.
   */
  fun step(): ShootAction {
    synchronized(lock) {
      if (pointerDown) {
        holdTimerMs = (nowMs() - pressStartMs).coerceAtLeast(0L)
        if (!isAiming && holdTimerMs >= holdToAdsMs) {
          isAiming = true
        }
      }

      val fire = pendingShot
      val aimed = pendingShotAimed
      pendingShot = false
      pendingShotAimed = false

      return ShootAction(
        fireShot = fire,
        firedWhileAiming = aimed,
        isAiming = isAiming,
        pointerDown = pointerDown,
        holdTimerMs = holdTimerMs,
        shotTriggered = shotTriggered,
      )
    }
  }
}

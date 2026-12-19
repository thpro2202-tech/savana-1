package com.example.game.tutorial

import com.example.game.model.GameMode
import com.example.game.model.HudSnapshot

enum class TutorialHighlight {
  NONE,
  JOYSTICK,
  JUMP,
  SLIDE,
  SHOOT,
  RELOAD,
  CHECKPOINT,
  TIMER,
}

data class TutorialStepInfo(
  val index: Int,
  val total: Int,
  val mode: GameMode,
  val title: String,
  val instruction: String,
  val actionHint: String,
  val highlight: TutorialHighlight,
  val showNextButton: Boolean = false,
  val showAdsGuideChips: Boolean = false,
)

enum class ShooterTutorialStep(
  val title: String,
  val instruction: String,
  val actionHint: String,
  val highlight: TutorialHighlight,
  val showNextButton: Boolean = false,
  val showAdsGuideChips: Boolean = false,
) {
  MOVE(
    title = "MOVEMENT",
    instruction = "Drag the virtual joystick to move. Always-run is active automatically.",
    actionHint = "MOVE TO CONTINUE",
    highlight = TutorialHighlight.JOYSTICK,
  ),
  JUMP(
    title = "JUMP",
    instruction = "Tap the jump button to leap over obstacles and gaps.",
    actionHint = "TAP JMP",
    highlight = TutorialHighlight.JUMP,
  ),
  SLIDE(
    title = "SLIDE",
    instruction = "Tap the slide button while running to duck through low passages.",
    actionHint = "TAP SLD",
    highlight = TutorialHighlight.SLIDE,
  ),
  SHOOT_ADS(
    title = "FIRE & OPTIC ADS",
    instruction = "Tap to fire one shot. Hold 200ms to enter ADS, drag the same finger to aim, and release to fire.",
    actionHint = "TAP OR HOLD -> DRAG -> RELEASE",
    highlight = TutorialHighlight.SHOOT,
    showNextButton = true,
    showAdsGuideChips = true,
  ),
  RELOAD(
    title = "RELOAD",
    instruction = "Tap the reload button to swap in a fresh magazine.",
    actionHint = "TAP RLD",
    highlight = TutorialHighlight.RELOAD,
  ),
}

enum class ParkourTutorialStep(
  val title: String,
  val instruction: String,
  val actionHint: String,
  val highlight: TutorialHighlight,
  val showNextButton: Boolean = false,
) {
  MOVE(
    title = "RUNNING",
    instruction = "Drag the joystick to sprint across the course. Always-run is active automatically.",
    actionHint = "MOVE TO CONTINUE",
    highlight = TutorialHighlight.JOYSTICK,
  ),
  JUMP(
    title = "PLATFORM JUMPS",
    instruction = "Tap JMP to leap cleanly between floating platforms.",
    actionHint = "TAP JMP",
    highlight = TutorialHighlight.JUMP,
  ),
  SLIDE(
    title = "SLIDE OBSTACLES",
    instruction = "Tap SLD to slide beneath low hazard beams.",
    actionHint = "TAP SLD",
    highlight = TutorialHighlight.SLIDE,
  ),
  RAMP(
    title = "RAMPS",
    instruction = "Run straight up orange ramps to build elevation and reach upper decks.",
    actionHint = "CLIMB A RAMP OR TAP NEXT",
    highlight = TutorialHighlight.NONE,
    showNextButton = true,
  ),
  CHECKPOINT(
    title = "CHECKPOINTS",
    instruction = "Touch glowing orange pads to save progress. Falling respawns at your latest checkpoint.",
    actionHint = "REACH CP 1 OR TAP NEXT",
    highlight = TutorialHighlight.CHECKPOINT,
    showNextButton = true,
  ),
  FINISH(
    title = "FINISH LINE",
    instruction = "Cross the green Finish portal to complete the course and record your best time.",
    actionHint = "TAP NEXT TO START",
    highlight = TutorialHighlight.TIMER,
    showNextButton = true,
  ),
}

/**
 * Lightweight, pure-Kotlin tutorial state machine.
 * Tracks Shooter and Parkour tutorial progression independently without altering gameplay physics.
 */
class TutorialTracker {
  var activeMode: GameMode? = null
    private set
  var stepIndex: Int = 0
    private set
  var isCompletedModalVisible: Boolean = false
    private set
  var completedMode: GameMode? = null
    private set
  var stepJustCompleted: Boolean = false
    private set

  private var moveAccumFrames = 0
  private var rampStartY: Float? = null

  val isActive: Boolean get() = activeMode != null && !isCompletedModalVisible

  fun start(mode: GameMode) {
    activeMode = mode
    stepIndex = 0
    isCompletedModalVisible = false
    completedMode = null
    stepJustCompleted = false
    moveAccumFrames = 0
    rampStartY = null
  }

  fun clear() {
    activeMode = null
    stepIndex = 0
    isCompletedModalVisible = false
    completedMode = null
    stepJustCompleted = false
    moveAccumFrames = 0
    rampStartY = null
  }

  fun dismissComplete() {
    isCompletedModalVisible = false
    activeMode = null
    completedMode = null
    stepJustCompleted = false
  }

  fun currentStepInfo(): TutorialStepInfo? {
    val mode = activeMode ?: return null
    if (isCompletedModalVisible) return null
    return if (mode == GameMode.SHOOTER) {
      val steps = ShooterTutorialStep.entries
      val step = steps.getOrNull(stepIndex) ?: return null
      TutorialStepInfo(
        index = stepIndex,
        total = steps.size,
        mode = mode,
        title = step.title,
        instruction = step.instruction,
        actionHint = step.actionHint,
        highlight = step.highlight,
        showNextButton = step.showNextButton,
        showAdsGuideChips = step.showAdsGuideChips,
      )
    } else {
      val steps = ParkourTutorialStep.entries
      val step = steps.getOrNull(stepIndex) ?: return null
      TutorialStepInfo(
        index = stepIndex,
        total = steps.size,
        mode = mode,
        title = step.title,
        instruction = step.instruction,
        actionHint = step.actionHint,
        highlight = step.highlight,
        showNextButton = step.showNextButton,
      )
    }
  }

  /** Returns the completed [GameMode] if skipping finishes the tutorial. */
  fun skip(): GameMode? {
    val mode = activeMode ?: return null
    activeMode = null
    isCompletedModalVisible = false
    completedMode = null
    stepJustCompleted = false
    return mode
  }

  /** Advances to the next step; returns the [GameMode] if the tutorial just completed. */
  fun next(): GameMode? {
    val mode = activeMode ?: return null
    val total = if (mode == GameMode.SHOOTER) {
      ShooterTutorialStep.entries.size
    } else {
      ParkourTutorialStep.entries.size
    }
    stepJustCompleted = false
    moveAccumFrames = 0
    rampStartY = null
    return if (stepIndex + 1 >= total) {
      completedMode = mode
      isCompletedModalVisible = true
      mode
    } else {
      stepIndex++
      null
    }
  }

  fun onMove(mx: Float, my: Float): GameMode? {
    val mode = activeMode ?: return null
    if (isCompletedModalVisible) return null
    val isMoveStep = stepIndex == 0
    if (!isMoveStep) return null
    if (mx * mx + my * my > 0.08f) {
      moveAccumFrames++
      if (moveAccumFrames >= 4) {
        return advanceWithFeedback()
      }
    }
    return null
  }

  fun onJump(): GameMode? {
    val mode = activeMode ?: return null
    if (isCompletedModalVisible) return null
    val match = if (mode == GameMode.SHOOTER) {
      ShooterTutorialStep.entries.getOrNull(stepIndex) == ShooterTutorialStep.JUMP
    } else {
      ParkourTutorialStep.entries.getOrNull(stepIndex) == ParkourTutorialStep.JUMP
    }
    return if (match) advanceWithFeedback() else null
  }

  fun onSlide(): GameMode? {
    val mode = activeMode ?: return null
    if (isCompletedModalVisible) return null
    val match = if (mode == GameMode.SHOOTER) {
      ShooterTutorialStep.entries.getOrNull(stepIndex) == ShooterTutorialStep.SLIDE
    } else {
      ParkourTutorialStep.entries.getOrNull(stepIndex) == ParkourTutorialStep.SLIDE
    }
    return if (match) advanceWithFeedback() else null
  }

  fun onShootReleased(): GameMode? {
    if (activeMode != GameMode.SHOOTER || isCompletedModalVisible) return null
    val match = ShooterTutorialStep.entries.getOrNull(stepIndex) == ShooterTutorialStep.SHOOT_ADS
    return if (match) advanceWithFeedback() else null
  }

  fun onReload(): GameMode? {
    if (activeMode != GameMode.SHOOTER || isCompletedModalVisible) return null
    val match = ShooterTutorialStep.entries.getOrNull(stepIndex) == ShooterTutorialStep.RELOAD
    return if (match) advanceWithFeedback() else null
  }

  fun onHudSnapshot(hud: HudSnapshot): GameMode? {
    val mode = activeMode ?: return null
    if (isCompletedModalVisible || hud.mode != mode) return null
    if (mode == GameMode.PARKOUR) {
      when (ParkourTutorialStep.entries.getOrNull(stepIndex)) {
        ParkourTutorialStep.RAMP -> {
          val base = rampStartY ?: hud.playerY.also { rampStartY = it }
          if (hud.playerY - base >= 0.45f) {
            return advanceWithFeedback()
          }
        }
        ParkourTutorialStep.CHECKPOINT -> {
          if (hud.checkpointIndex >= 1) {
            return advanceWithFeedback()
          }
        }
        else -> Unit
      }
    }
    return null
  }

  private fun advanceWithFeedback(): GameMode? {
    stepJustCompleted = true
    return next()
  }
}

package com.example.game.content

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

@JsonClass(generateAdapter = true)
data class RemoteSpawnDto(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
  val yawDeg: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class RemoteGroundPlaneDto(
  val minX: Float = -20f,
  val minZ: Float = -20f,
  val maxX: Float = 20f,
  val maxZ: Float = 20f,
  val y: Float = 0f,
  val texId: String = "ARENA_FLOOR",
  val uvScale: Float = 0.25f,
)

@JsonClass(generateAdapter = true)
data class RemoteBoxDto(
  val minX: Float = 0f,
  val minY: Float = 0f,
  val minZ: Float = 0f,
  val maxX: Float = 1f,
  val maxY: Float = 1f,
  val maxZ: Float = 1f,
  val texId: String = "ROOF_DECK",
  val uvScale: Float = 0.32f,
  val blocksPlayer: Boolean = true,
  val blocksBullets: Boolean = true,
  val decorative: Boolean = false,
  val tint: List<Float> = listOf(1f, 1f, 1f),
)

@JsonClass(generateAdapter = true)
data class RemoteRampDto(
  val minX: Float = 0f,
  val maxX: Float = 1f,
  val minZ: Float = 0f,
  val maxZ: Float = 1f,
  val startY: Float = 0f,
  val endY: Float = 1f,
  val axis: String = "Z-",
  val texId: String = "ACCENT_ORANGE",
  val uvScale: Float = 0.35f,
)

@JsonClass(generateAdapter = true)
data class RemoteCheckpointDto(
  val index: Int = 0,
  val label: String = "CP",
  val section: String = "BEGINNER",
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
  val respawnYawDeg: Float = 0f,
  val halfSizeX: Float = 2.6f,
  val halfSizeZ: Float = 2.6f,
  val isFinish: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class RemoteTargetDto(
  val id: Int = 0,
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
  val facingYawDeg: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class RemoteAmmoPadDto(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class RemoteNavNodeDto(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
  val zone: String = "node",
)

@JsonClass(generateAdapter = true)
data class RemoteNavEdgeDto(
  val from: Int = 0,
  val to: Int = 0,
  val move: String = "RUN",
  val weightMult: Float = 1.0f,
  val jumpPeakExtraY: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class RemoteNavGraphDto(
  val nodes: List<RemoteNavNodeDto> = emptyList(),
  val edges: List<RemoteNavEdgeDto> = emptyList(),
  val enemySpawnNodes: List<Int> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RemoteMapBundleDto(
  val schemaVersion: Int = 1,
  val mapKey: String = "",
  val mode: String = "parkour",
  val halfW: Float = 30f,
  val halfL: Float = 30f,
  val playerSpawn: RemoteSpawnDto = RemoteSpawnDto(),
  val hasVoidFall: Boolean = true,
  val voidFallY: Float = -3.8f,
  val includeGroundZero: Boolean = false,
  val groundPlanes: List<RemoteGroundPlaneDto> = emptyList(),
  val boxes: List<RemoteBoxDto> = emptyList(),
  val ramps: List<RemoteRampDto> = emptyList(),
  val checkpoints: List<RemoteCheckpointDto> = emptyList(),
  val targets: List<RemoteTargetDto> = emptyList(),
  val ammoPads: List<RemoteAmmoPadDto> = emptyList(),
  val navGraph: RemoteNavGraphDto? = null,
)

object RemoteMapValidator {
  const val SUPPORTED_SCHEMA_VERSION = 1
  private val ALLOWED_TEX = setOf(
    "WHITE",
    "ARENA_FLOOR",
    "WALL_CONCRETE",
    "ROOF_DECK",
    "ACCENT_ORANGE",
    "HAZARD_SLIDE",
    "STEEL_DARK",
  )
  private val ALLOWED_AXES = setOf("X+", "X-", "Z+", "Z-")
  private val ALLOWED_NAV_MOVES = setOf("RUN", "JUMP", "SLIDE", "DROP")

  fun parseAndValidate(jsonText: String, moshi: Moshi): Result<RemoteMapBundleDto> {
    if (jsonText.length > 512 * 1024) {
      return Result.failure(IllegalArgumentException("Map JSON exceeds 512 KB cap."))
    }
    val adapter = moshi.adapter(RemoteMapBundleDto::class.java)
    val parsed = runCatching { adapter.fromJson(jsonText) }.getOrElse {
      return Result.failure(IllegalArgumentException("Invalid map JSON: ${it.message}"))
    } ?: return Result.failure(IllegalArgumentException("Empty map bundle"))

    return validate(parsed)
  }

  fun validate(bundle: RemoteMapBundleDto): Result<RemoteMapBundleDto> {
    if (bundle.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
      return Result.failure(IllegalArgumentException("Unsupported map schemaVersion=${bundle.schemaVersion}"))
    }
    if (!bundle.mapKey.matches(Regex("^[a-z0-9_-]{2,32}$")) || bundle.mapKey == "default") {
      return Result.failure(IllegalArgumentException("Invalid mapKey: ${bundle.mapKey}"))
    }
    if (bundle.mode != "parkour" && bundle.mode != "shooter") {
      return Result.failure(IllegalArgumentException("Unsupported map mode: ${bundle.mode}"))
    }
    if (!bundle.halfW.isFinite() || bundle.halfW !in 14f..90f || !bundle.halfL.isFinite() || bundle.halfL !in 14f..90f) {
      return Result.failure(IllegalArgumentException("Invalid map bounds halfW/halfL"))
    }
    val sp = bundle.playerSpawn
    if (!sp.x.isFinite() || !sp.y.isFinite() || !sp.z.isFinite() ||
      sp.x !in (-bundle.halfW + 0.5f)..(bundle.halfW - 0.5f) ||
      sp.z !in (-bundle.halfL + 0.5f)..(bundle.halfL - 0.5f)
    ) {
      return Result.failure(IllegalArgumentException("playerSpawn outside map bounds"))
    }
    if (bundle.boxes.isEmpty() || bundle.boxes.size > 600) {
      return Result.failure(IllegalArgumentException("boxes count must be 1..600"))
    }
    if (bundle.ramps.size > 80 || bundle.groundPlanes.size > 100 || bundle.checkpoints.size > 32 || bundle.targets.size > 64 || bundle.ammoPads.size > 16) {
      return Result.failure(IllegalArgumentException("Map primitive count exceeds engine limits"))
    }

    for (gp in bundle.groundPlanes) {
      if (!gp.minX.isFinite() || !gp.maxX.isFinite() || !gp.minZ.isFinite() || !gp.maxZ.isFinite() || !gp.y.isFinite() ||
        gp.minX >= gp.maxX || gp.minZ >= gp.maxZ || gp.texId !in ALLOWED_TEX
      ) {
        return Result.failure(IllegalArgumentException("Invalid groundPlane definition"))
      }
    }

    for (bx in bundle.boxes) {
      if (!bx.minX.isFinite() || !bx.maxX.isFinite() || !bx.minY.isFinite() || !bx.maxY.isFinite() ||
        !bx.minZ.isFinite() || !bx.maxZ.isFinite() ||
        bx.minX >= bx.maxX || bx.minY >= bx.maxY || bx.minZ >= bx.maxZ ||
        bx.texId !in ALLOWED_TEX
      ) {
        return Result.failure(IllegalArgumentException("Invalid box geometry or texId=${bx.texId}"))
      }
    }

    for (rp in bundle.ramps) {
      if (!rp.minX.isFinite() || !rp.maxX.isFinite() || !rp.minZ.isFinite() || !rp.maxZ.isFinite() ||
        !rp.startY.isFinite() || !rp.endY.isFinite() ||
        rp.minX >= rp.maxX || rp.minZ >= rp.maxZ ||
        rp.axis !in ALLOWED_AXES || rp.texId !in ALLOWED_TEX
      ) {
        return Result.failure(IllegalArgumentException("Invalid ramp geometry"))
      }
    }

    if (bundle.mode == "parkour" && bundle.checkpoints.none { it.isFinish }) {
      return Result.failure(IllegalArgumentException("Parkour map missing finish checkpoint"))
    }

    bundle.navGraph?.let { ng ->
      if (ng.nodes.isEmpty() || ng.nodes.size > 128 || ng.edges.size > 512) {
        return Result.failure(IllegalArgumentException("Invalid navGraph size"))
      }
      for (e in ng.edges) {
        if (e.from !in ng.nodes.indices || e.to !in ng.nodes.indices || e.move !in ALLOWED_NAV_MOVES) {
          return Result.failure(IllegalArgumentException("Invalid navGraph edge"))
        }
      }
    }

    return Result.success(bundle)
  }
}

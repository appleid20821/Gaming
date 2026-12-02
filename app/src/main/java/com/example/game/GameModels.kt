package com.example.game

import androidx.compose.ui.graphics.Color

enum class GameScreen {
  TITLE,
  SELECT,
  PLAYING,
  PAUSED,
  GAMEOVER,
  FATALITY,
  REDEEM,
  VICTORY,
}

enum class EnemyType {
  BLIGHT_CAP,
  BRIAR_WISP,
  GLOOM_KNIGHT,
  ASH_REVENANT,
  EMBER_IMP,
  PUMPKIN_GHOUL,
  LANTERN_PHANTOM,
  FROST_THRALL,
}

enum class PickupType {
  SOUL,
  ELIXIR,
  SHROOM,
}

data class TreeDecor(
  val x: Float,
  val y: Float,
  val height: Float,
  val variant: Int,
)

data class Afterimage(
  val x: Float,
  val y: Float,
  val facing: Int,
  var life: Float,
)

class PlayerState {
  var x = 40f
  var y = 160f
  val w = 12f
  val h = 20f
  var vx = 0f
  var vy = 0f
  var facing = 1
  var onGround = false
  var coyoteTimer = 0f
  var jumpBuffer = 0f
  var hp = 5
  val maxHp = 5
  var mana = 100f
  val maxMana = 100f
  var invuln = 0f
  var dashTimer = 0f
  var dashCooldown = 0f
  var castCooldown = 0f
  var shieldActive = false
  var shieldTimer = 12f
  var runFrame = 0f
  val afterimages = mutableListOf<Afterimage>()
}

data class CompanionState(
  val id: String,
  var x: Float,
  var y: Float,
  var cd: Float = 0f,
  var autoTimer: Float = 0f,
)

data class EnemyState(
  val type: EnemyType,
  var x: Float,
  var y: Float,
  val baseY: Float,
  val w: Float,
  val h: Float,
  var vx: Float,
  var vy: Float,
  var hp: Int,
  val maxHp: Int,
  val stomp: Boolean = true,
  var t: Float = 0f,
  var shootCd: Float = 1.8f,
  var freeze: Float = 0f,
  var dead: Boolean = false,
)

data class HazardPillar(
  val x: Float,
  val y: Float,
  var timer: Float,
  var active: Float,
  val color: Color,
)

data class DragonBreathFlame(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  var radius: Float,
  var life: Float,
  val maxLife: Float,
  val coreColor: Color,
  val outerColor: Color,
)

class DragonBossState(
  val type: DragonBossType,
  var x: Float,
  var y: Float,
) {
  val w = 52f
  val h = 50f
  var hp = type.maxHp
  val maxHp = type.maxHp
  var phase = 1
  var timer = 1.4f
  var targetX = x
  var targetY = y
  var facing = -1
  var flash = 0f
  var defeated = false
  var wingPhase = 0f

  // Dedicated mouth-opening & fire-breathing animation state
  var mouthOpen = 0f
  var telegraphTimer = 0f
  var breathTimer = 0f
  var breathTargetAngle = 3.14159f
  var fireEmitAccum = 0f

  val hazards = mutableListOf<HazardPillar>()
  val breathFlames = mutableListOf<DragonBreathFlame>()

  fun mouthWorldX(): Float = if (facing < 0) x + 4f else x + w - 4f
  fun mouthWorldY(): Float = y + 20f + mouthOpen * 3f
}

data class Projectile(
  val fromPlayer: Boolean,
  val kind: String,
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  val dmg: Int,
  var life: Float,
  val color: Color,
  val coreColor: Color = Color.White,
  val homing: Boolean = false,
  val explosive: Boolean = false,
  val radius: Float = 3.5f,
)

data class Pickup(
  val type: PickupType,
  val x: Float,
  val y: Float,
  var t: Float,
  var taken: Boolean = false,
)

data class Particle(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  val color: Color,
  var life: Float,
  val maxLife: Float,
  val size: Float,
  val gravity: Float,
)

data class FloatingText(
  var x: Float,
  var y: Float,
  val text: String,
  val color: Color,
  var life: Float = 1.0f,
)

data class AmbientMote(
  var x: Float,
  var y: Float,
  val vx: Float,
  val vy: Float,
  val size: Float,
  var t: Float,
)

data class Checkpoint(
  val x: Float,
  val y: Float,
  var active: Boolean = false,
)

data class ExitPortal(
  val x: Float,
  val y: Float,
)

data class HudSnapshot(
  val screen: GameScreen = GameScreen.TITLE,
  val currentStage: String = "1-1",
  val stageTitle: String = "Weeping Courtyard",
  val seasonId: Int = 1,
  val seasonName: String = "Cursed Spring",
  val isDayMode: Boolean = false,
  val currentWeapon: WitchWeapon = WitchWeapon.WITCH_BOLT,
  val unlockedWeaponCount: Int = 1,
  val hp: Int = 5,
  val maxHp: Int = 5,
  val mana: Float = 100f,
  val maxMana: Float = 100f,
  val shieldActive: Boolean = false,
  val score: Int = 0,
  val souls: Int = 0,
  val activeCompanions: List<CompanionState> = emptyList(),
  val selectedCompIdx: Int = 0,
  val debugAllCompanions: Boolean = false,
  val bossName: String? = null,
  val bossSubtitle: String? = null,
  val bossHp: Int = 0,
  val bossMaxHp: Int = 1,
  val bossPhase: Int = 1,
  val bossColor: Color = Color(0xFFE84A84),
  val bannerText: String = "",
  val bannerVisible: Boolean = false,
  val redeemBoss: DragonBossType = DragonBossType.THORN_WYRM,
  val fatalityTimer: Float = 0f,
  val selectSeasonIdx: Int = 0,
  val selectStageIdx: Int = 0,
)

package com.pagefold.reader.kit

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 材质种类，决定面板怎么画。玻璃 = 半透明叠一层加亮边；磨砂 = 实色加颗粒；科幻 = 切角描边加扫描线；纸墨 = 素面。 */
enum class Mat { GLASS, FROST, HUD, PAPER }

/** 一整套视觉皮肤。所有界面只读这里，任何地方不写死颜色。 */
data class Skin(
    val key: String,
    val label: String,
    val tagline: String,
    val dark: Boolean,
    val mat: Mat,

    val ground: Color,
    val spotA: Color,
    val spotB: Color,
    val spotC: Color,

    val panel: Color,
    val panelLift: Color,
    val panelSink: Color,
    val hair: Color,
    val hairSoft: Color,

    val ink: Color,
    val inkDim: Color,
    val inkFaint: Color,

    val flame: Color,
    val onFlame: Color,
    val flameGhost: Color,

    val ok: Color,
    val warn: Color,
    val bad: Color,

    val rBig: Dp,
    val rCard: Dp,
    val rChip: Dp,

    val titleFont: FontFamily,
    val numFont: FontFamily,

    val grain: Float,
    val scan: Boolean,
    val cut: Boolean,
    /** 光斑强度倍数，0 = 不画。 */
    val spot: Float = 1f,
) {
    val accentSoft: Color get() = flame.copy(alpha = if (dark) 0.16f else 0.12f)
    /** 浮层底下的那层「压暗」。不用黑。 */
    val scrim: Color get() = ground.copy(alpha = if (dark) 0.80f else 0.74f)

    /** 不透明底。盖住下层的构件用它。 */
    val surface: Color
        get() = when (mat) {
            Mat.GLASS -> if (dark) Color(0xFF12151C) else Color(0xFFEDF0F6)
            Mat.FROST -> panel
            Mat.HUD -> if (dark) Color(0xFF070C0E) else Color(0xFFEAF1F1)
            Mat.PAPER -> panel
        }

    /** 不透明底上的抬升层：卡片、输入框、选中项。 */
    val surfaceHi: Color
        get() = when (mat) {
            Mat.GLASS -> if (dark) Color(0xFF1A1F29) else Color(0xFFF7F9FC)
            Mat.FROST -> panelLift
            Mat.HUD -> if (dark) Color(0xFF0D1417) else Color(0xFFF2F8F8)
            Mat.PAPER -> panelLift
        }
}

private val SANS = FontFamily.SansSerif
private val SERIF = FontFamily.Serif
private val MONO = FontFamily.Monospace

// ────────────────────────────────────────────────────────────────
// 玻璃
// ────────────────────────────────────────────────────────────────
val GlassNight = Skin(
    key = "glass_night", label = "玻璃 · 夜航", tagline = "深空蓝的透光面板",
    dark = true, mat = Mat.GLASS,
    ground = Color(0xFF1B2232),
    spotA = Color(0xFF3A54C8), spotB = Color(0xFF0E6E70), spotC = Color(0xFF6B2E8E),
    panel = Color(0xFFFFFFFF).copy(alpha = 0.055f),
    panelLift = Color(0xFFFFFFFF).copy(alpha = 0.095f),
    panelSink = Color(0xFF000000).copy(alpha = 0.25f),
    hair = Color(0xFFFFFFFF).copy(alpha = 0.13f),
    hairSoft = Color(0xFFFFFFFF).copy(alpha = 0.06f),
    ink = Color(0xFFF0F3FA), inkDim = Color(0xFF97A1B8), inkFaint = Color(0xFF6F7A92),
    flame = Color(0xFF6FC6F0), onFlame = Color(0xFF04121C),
    flameGhost = Color(0xFF6FC6F0).copy(alpha = 0.14f),
    ok = Color(0xFF5BD6A0), warn = Color(0xFFF0C25E), bad = Color(0xFFF0705E),
    rBig = 30.dp, rCard = 20.dp, rChip = 12.dp,
    titleFont = SANS, numFont = SANS, grain = 0f, scan = false, cut = false, spot = 0.72f,
)

val GlassDawn = GlassNight.copy(
    key = "glass_dawn", label = "玻璃 · 晨雾", tagline = "奶白通透的柔光",
    dark = false, mat = Mat.GLASS,
    ground = Color(0xFFE1E5EF),
    spotA = Color(0xFFBDD5FF), spotB = Color(0xFFB9EAE4), spotC = Color(0xFFE2D6FF),
    panel = Color(0xFFFFFFFF).copy(alpha = 0.50f),
    panelLift = Color(0xFFFFFFFF).copy(alpha = 0.72f),
    panelSink = Color(0xFF5B6B8C).copy(alpha = 0.10f),
    hair = Color(0xFFFFFFFF).copy(alpha = 0.90f),
    hairSoft = Color(0xFF2C3A50).copy(alpha = 0.08f),
    ink = Color(0xFF101B29), inkDim = Color(0xFF5A6880), inkFaint = Color(0xFF6D7582),
    flame = Color(0xFF1C6FD0), onFlame = Color(0xFFFFFFFF),
    flameGhost = Color(0xFF1C6FD0).copy(alpha = 0.12f),
    ok = Color(0xFF1E8E62), warn = Color(0xFF9A6B12), bad = Color(0xFFC04434),
    grain = 0f,
)

// ────────────────────────────────────────────────────────────────
// 磨砂
// ────────────────────────────────────────────────────────────────
val FrostSlate = Skin(
    key = "frost_slate", label = "磨砂 · 石墨", tagline = "哑光岩面，颗粒手感",
    dark = true, mat = Mat.FROST,
    ground = Color(0xFF1F2124),
    spotA = Color(0xFF2A2C31), spotB = Color(0xFF1F2126), spotC = Color(0xFF2E2A26),
    panel = Color(0xFF2A2D31),
    panelLift = Color(0xFF34383D),
    panelSink = Color(0xFF181A1D),
    hair = Color(0xFF3B4046), hairSoft = Color(0xFF2E3237),
    ink = Color(0xFFEBEBE9), inkDim = Color(0xFF9C9D9B), inkFaint = Color(0xFF777978),
    flame = Color(0xFFC9A96E), onFlame = Color(0xFF1A1408),
    flameGhost = Color(0xFFC9A96E).copy(alpha = 0.15f),
    ok = Color(0xFF6FBE8C), warn = Color(0xFFD9A85C), bad = Color(0xFFD9705F),
    rBig = 18.dp, rCard = 14.dp, rChip = 10.dp,
    titleFont = SANS, numFont = MONO, grain = 0.024f, scan = false, cut = false, spot = 0.5f,
)

val FrostBone = FrostSlate.copy(
    key = "frost_bone", label = "磨砂 · 骨白", tagline = "砂岩色的纸质触感",
    dark = false, mat = Mat.FROST,
    ground = Color(0xFFE7E4DE),
    spotA = Color(0xFFF2EFE9), spotB = Color(0xFFDED9D0), spotC = Color(0xFFEFE9DD),
    panel = Color(0xFFEFECE6),
    panelLift = Color(0xFFF4F1EB),
    panelSink = Color(0xFFD6D0C8),
    hair = Color(0xFFD3CDC2), hairSoft = Color(0xFFE2DDD4),
    ink = Color(0xFF1D1C1A), inkDim = Color(0xFF65625D), inkFaint = Color(0xFF77736D),
    flame = Color(0xFF8A6A34), onFlame = Color(0xFFFFFBF2),
    flameGhost = Color(0xFF8A6A34).copy(alpha = 0.12f),
    ok = Color(0xFF3F7A55), warn = Color(0xFF8A6A22), bad = Color(0xFFA34732),
    grain = 0.022f,
)

// ────────────────────────────────────────────────────────────────
// 科幻
// ────────────────────────────────────────────────────────────────
val HudVoid = Skin(
    key = "hud_void", label = "科幻 · 深空", tagline = "切角舱体，扫描线",
    dark = true, mat = Mat.HUD,
    ground = Color(0xFF15242C),
    spotA = Color(0xFF08383A), spotB = Color(0xFF0A2436), spotC = Color(0xFF06403A),
    panel = Color(0xFF1C2E38),
    panelLift = Color(0xFF223843),
    panelSink = Color(0xFF101C24),
    hair = Color(0xFF2D5A5F), hairSoft = Color(0xFF254349),
    ink = Color(0xFFCBEFF0), inkDim = Color(0xFF8AB4B8), inkFaint = Color(0xFF558188),
    flame = Color(0xFF2FE3C8), onFlame = Color(0xFF00120F),
    flameGhost = Color(0xFF2FE3C8).copy(alpha = 0.13f),
    ok = Color(0xFF2FE3C8), warn = Color(0xFFF0B23E), bad = Color(0xFFFF5C61),
    rBig = 4.dp, rCard = 3.dp, rChip = 2.dp,
    titleFont = MONO, numFont = MONO, grain = 0f, scan = true, cut = true, spot = 0.5f,
)

val HudLab = HudVoid.copy(
    key = "hud_lab", label = "科幻 · 净室", tagline = "白得晃眼",
    dark = false, mat = Mat.HUD,
    ground = Color(0xFFDEE7E7),
    spotA = Color(0xFFD3EAE7), spotB = Color(0xFFD8E8F1), spotC = Color(0xFFE6F0E9),
    panel = Color(0xFFEAF2F2),
    panelLift = Color(0xFFF2F8F8),
    panelSink = Color(0xFFD4E1E1),
    hair = Color(0xFFB7D5D3), hairSoft = Color(0xFFD0E4E2),
    ink = Color(0xFF07201F), inkDim = Color(0xFF4A6C6B), inkFaint = Color(0xFF617978),
    flame = Color(0xFF0B8C7C), onFlame = Color(0xFFFFFFFF),
    flameGhost = Color(0xFF0B8C7C).copy(alpha = 0.11f),
    ok = Color(0xFF0B8C7C), warn = Color(0xFF9A6A10), bad = Color(0xFFB23A32),
    grain = 0f,
)

// ────────────────────────────────────────────────────────────────
// 纸墨
// ────────────────────────────────────────────────────────────────
val PaperInk = Skin(
    key = "paper_ink", label = "纸墨 · 宣", tagline = "一张宣纸，半边砑光",
    dark = false, mat = Mat.PAPER,
    ground = Color(0xFFEAE4D8),
    spotA = Color(0xFFFAF5EA), spotB = Color(0xFFEDE4D2), spotC = Color(0xFFF6EFE2),
    panel = Color(0xFFF2ECE0),
    panelLift = Color(0xFFF8F2E8),
    panelSink = Color(0xFFE1D8C6),
    hair = Color(0xFFDDD2BC), hairSoft = Color(0xFFEDE5D5),
    ink = Color(0xFF221C15), inkDim = Color(0xFF6B6152), inkFaint = Color(0xFF7C7365),
    flame = Color(0xFFA63D28), onFlame = Color(0xFFFFF8F2),
    flameGhost = Color(0xFFA63D28).copy(alpha = 0.10f),
    ok = Color(0xFF3E6B47), warn = Color(0xFF8A6410), bad = Color(0xFF9E3222),
    rBig = 8.dp, rCard = 6.dp, rChip = 4.dp,
    titleFont = SERIF, numFont = SERIF, grain = 0.022f, scan = false, cut = false, spot = 0f,
)

val PaperNight = PaperInk.copy(
    key = "paper_night", label = "纸墨 · 夜读", tagline = "油灯离纸三寸",
    dark = true, mat = Mat.PAPER,
    ground = Color(0xFF24201A),
    spotA = Color(0xFF251E15), spotB = Color(0xFF1A1611), spotC = Color(0xFF2A2018),
    panel = Color(0xFF2C261D),
    panelLift = Color(0xFF352E24),
    panelSink = Color(0xFF1B1813),
    hair = Color(0xFF443A2D), hairSoft = Color(0xFF342C22),
    ink = Color(0xFFE7DCC7), inkDim = Color(0xFF9C8F79), inkFaint = Color(0xFF837767),
    flame = Color(0xFFD98554), onFlame = Color(0xFF1A0F06),
    flameGhost = Color(0xFFD98554).copy(alpha = 0.14f),
    ok = Color(0xFF7FB98A), warn = Color(0xFFD6A659), bad = Color(0xFFD0715B),
    grain = 0.026f,
)

/** 四套主题，每套含明暗两个变体。界面只认这 4 个 key。 */
enum class ThemeId(val key: String, val label: String, val tagline: String, val light: Skin, val dark: Skin) {
    GLASS("glass", "玻璃", "玻璃质感，体验不一样的感觉", GlassDawn, GlassNight),
    FROST("frost", "磨砂", "旧石阶淋过雨，指腹上留一层砂", FrostBone, FrostSlate),
    HUD("hud", "科幻", "未来的感觉现在体验", HudLab, HudVoid),
    PAPER("paper", "纸墨", "体验书籍的感觉", PaperInk, PaperNight);

    fun skin(dark: Boolean) = if (dark) this.dark else this.light

    companion object {
        fun of(key: String?): ThemeId = entries.firstOrNull { it.key == key } ?: PAPER
    }
}

val LocalSkin = staticCompositionLocalOf { GlassNight }

/** 尺寸刻度，全局统一。 */
object Sz {
    val gutter: Dp = 20.dp
    val cardPad: Dp = 18.dp
    val gap: Dp = 12.dp
    val gapL: Dp = 20.dp
    val rowMin: Dp = 52.dp
    val tap: Dp = 48.dp
    const val body: Int = 15
    const val bodyL: Int = 16
    const val label: Int = 13
    const val micro: Int = 11
    const val h1: Int = 30
    const val h2: Int = 22
    const val hero: Int = 38
}

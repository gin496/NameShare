package com.example.nameshareapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.nameshareapp.data.CardTint

@Immutable
data class AvatarTintColors(
    val background: Color,
    val ink: Color,
    val rim: Color
)

@Immutable
data class NameShareColors(
    val isDark: Boolean,
    val bgSystem: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val groupSurface: Color,
    val groupInSheet: Color,
    val statusBannerBg: Color,
    val statusBannerBorder: Color,
    val surfaceL3: Color,
    val fillSubtle: Color,
    val fillTertiary: Color,
    val separator: Color,
    val separatorStrong: Color,
    val glassChrome: Color,
    val glassSheet: Color,
    val glassDrawer: Color,
    val cardTopEdge: Color,
    val sheetTopEdge: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val nfcNeutralInk: Color,
    /** The only accent: active states, switches and primary actions. */
    val accent: Color,
    /** The accent for text. Darker in light mode so small labels stay readable. */
    val accentText: Color,
    /** The accent behind white text. */
    val accentFill: Color,
    val accentTint: Color,
    val accentBorder: Color,
    val appleRed: Color,
    val appleRedTint: Color,
    /** Red behind white text. */
    val destructiveFill: Color,
    val cardRing: Color,
    val scrim: Color,
    val scrimStrong: Color,
    val switchOff: Color,
    val toastBg: Color,
    val toastText: Color,
    private val tintSlate: AvatarTintColors,
    private val tintSage: AvatarTintColors,
    private val tintSand: AvatarTintColors,
    private val tintSky: AvatarTintColors,
    private val tintGraphite: AvatarTintColors
) {
    fun avatarTint(tint: CardTint): AvatarTintColors = when (tint) {
        CardTint.SLATE -> tintSlate
        CardTint.SAGE -> tintSage
        CardTint.SAND -> tintSand
        CardTint.SKY -> tintSky
        CardTint.GRAPHITE -> tintGraphite
    }
}

val LightNameShareColors = NameShareColors(
    isDark = false,
    bgSystem = Color(0xFFF2F2F7),
    cardSurface = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFFFFFFF),
    groupSurface = Color(0xFFFFFFFF),
    groupInSheet = Color(0xFFFFFFFF),
    statusBannerBg = Color(0xFFFFFFFF),
    statusBannerBorder = Color(0x143C3C43),
    surfaceL3 = Color(0x1F767680),
    fillSubtle = Color(0x1F767680),
    fillTertiary = Color(0x2E767680),
    separator = Color(0x2E3C3C43),
    separatorStrong = Color(0x383C3C43),
    glassChrome = Color(0xFAF2F2F7),
    glassSheet = Color(0xFFF2F2F7),
    glassDrawer = Color(0xFFF2F2F7),
    cardTopEdge = Color(0x143C3C43),
    sheetTopEdge = Color(0x143C3C43),
    label = Color(0xFF000000),
    labelSecondary = Color(0xD13C3C43),
    labelTertiary = Color(0xB33C3C43),
    nfcNeutralInk = Color(0xD13C3C43),
    accent = Color(0xFF007AFF),
    accentText = Color(0xFF0066D6),
    accentFill = Color(0xFF0066D6),
    accentTint = Color(0x1A007AFF),
    accentBorder = Color(0x40007AFF),
    appleRed = Color(0xFFD70015),
    appleRedTint = Color(0x14D70015),
    destructiveFill = Color(0xFFD70015),
    cardRing = Color(0x143C3C43),
    scrim = Color(0x47000000),
    scrimStrong = Color(0x66000000),
    switchOff = Color(0x70787880),
    toastBg = Color(0xE61C1C1E),
    toastText = Color(0xFFFFFFFF),
    tintSlate = AvatarTintColors(Color(0xFFE5E5EA), Color(0xFF3A3A3C), Color(0x14000000)),
    tintSage = AvatarTintColors(Color(0xFFDCEAD8), Color(0xFF24532D), Color(0x14000000)),
    tintSand = AvatarTintColors(Color(0xFFF2E6D8), Color(0xFF6B4423), Color(0x14000000)),
    tintSky = AvatarTintColors(Color(0xFFDCE8F5), Color(0xFF1D4B7A), Color(0x14000000)),
    tintGraphite = AvatarTintColors(Color(0xFFEAE6F2), Color(0xFF4A3B6B), Color(0x14000000))
)

/**
 * Depth comes from stepped neutral surfaces, not shadows: background #000000, grouped rows
 * #1C1C1E, elevated cards #2C2C2E, active controls and modals #3A3A3C.
 */
val DarkNameShareColors = NameShareColors(
    isDark = true,
    bgSystem = Color(0xFF000000),
    cardSurface = Color(0xFF2C2C2E),
    cardElevated = Color(0xFF3A3A3C),
    groupSurface = Color(0xFF1C1C1E),
    groupInSheet = Color(0xFF2C2C2E),
    statusBannerBg = Color(0xFF1C1C1E),
    statusBannerBorder = Color(0x14FFFFFF),
    surfaceL3 = Color(0xFF3A3A3C),
    fillSubtle = Color(0x38767680),
    fillTertiary = Color(0x52767680),
    separator = Color(0x1AFFFFFF),
    separatorStrong = Color(0x1FFFFFFF),
    glassChrome = Color(0xF5000000),
    glassSheet = Color(0xFF1C1C1E),
    glassDrawer = Color(0xFF1C1C1E),
    cardTopEdge = Color(0x1AFFFFFF),
    sheetTopEdge = Color(0x1AFFFFFF),
    label = Color(0xFFFFFFFF),
    labelSecondary = Color(0x99EBEBF5),
    labelTertiary = Color(0x61EBEBF5),
    nfcNeutralInk = Color(0x99EBEBF5),
    accent = Color(0xFF409CFF),
    accentText = Color(0xFF409CFF),
    accentFill = Color(0xFF0A6CDF),
    accentTint = Color(0x24409CFF),
    accentBorder = Color(0x47409CFF),
    appleRed = Color(0xFFFF6961),
    appleRedTint = Color(0x29FF453A),
    destructiveFill = Color(0xFFD92D20),
    cardRing = Color(0x14FFFFFF),
    scrim = Color(0x7A000000),
    scrimStrong = Color(0x9E000000),
    switchOff = Color(0xFF5A5A5E),
    toastBg = Color(0xEBEBEBF5),
    toastText = Color(0xFF000000),
    tintSlate = AvatarTintColors(Color(0xFF6E6E73), Color(0xFFFFFFFF), Color(0x29FFFFFF)),
    tintSage = AvatarTintColors(Color(0xFF4A7C59), Color(0xFFEAF7EE), Color(0x29FFFFFF)),
    tintSand = AvatarTintColors(Color(0xFF8C6D46), Color(0xFFFDF6EC), Color(0x29FFFFFF)),
    tintSky = AvatarTintColors(Color(0xFF4A729E), Color(0xFFEBF4FF), Color(0x29FFFFFF)),
    tintGraphite = AvatarTintColors(Color(0xFF6E5D8A), Color(0xFFF3EEFA), Color(0x29FFFFFF))
)

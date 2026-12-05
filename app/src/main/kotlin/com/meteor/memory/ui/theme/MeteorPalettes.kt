package com.meteor.memory.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/**
 * One accent role: a hue, the soft fill to put behind it, and the ink that
 * stays readable on that fill.
 *
 * [base] is for glyphs, icons and small solid fills; [container] is the pastel
 * that carries a chip or an icon tile; [onContainer] is text drawn on that
 * pastel. Every pair in every palette clears WCAG AA — see the contrast note
 * on [MeteorPalette].
 */
@Immutable
data class Accent(val base: Color, val container: Color, val onContainer: Color)

/**
 * The six accent roles a palette exposes, cool to warm.
 *
 * Material's scheme has one accent per emphasis level and nothing beyond that,
 * so a diary that wants a *palette* rather than a single hue has nowhere to put
 * it. These roles are that palette: they tint categories, list rows, icon tiles
 * and chart segments, and they cycle in [all] order so neighbouring items never
 * share a hue.
 *
 * Hues are spread around the wheel but share one saturation and lightness
 * register per mode, which is what makes them read as a family rather than as
 * unrelated stickers.
 */
@Immutable
data class MeteorAccents(
    val sky: Accent,
    val teal: Accent,
    val sage: Accent,
    val amber: Accent,
    val coral: Accent,
    val iris: Accent,
) {
    /** Category cycling order; index with `ordinal % size`. */
    val all: List<Accent> = listOf(sky, teal, sage, amber, coral, iris)

    /** The role at [index], wrapping — safe for any integer. */
    fun at(index: Int): Accent = all[((index % all.size) + all.size) % all.size]

    companion object {
        /**
         * Accents derived from a Material You scheme.
         *
         * Material You provides no fourth hue, so the palette is built from the
         * three the wallpaper did provide: [sky] is `primary`, [teal] is
         * `secondary`, [coral] is `tertiary`, and the remaining three are
         * rotations of those hues in HSL. Rotating in HSL keeps the wallpaper's
         * own saturation and lightness, so the derived hues sit in the same
         * register as the real ones instead of looking bolted on.
         */
        internal fun fromScheme(scheme: ColorScheme): MeteorAccents {
            fun rotated(degrees: Float, source: Accent): Accent {
                val hsl = FloatArray(3)
                ColorUtils.colorToHSL(source.base.toArgb(), hsl)
                hsl[0] = (hsl[0] + degrees + 360f) % 360f
                return source.copy(base = Color(ColorUtils.HSLToColor(hsl)))
            }
            val primary = Accent(scheme.primary, scheme.primaryContainer, scheme.onPrimaryContainer)
            val secondary = Accent(scheme.secondary, scheme.secondaryContainer, scheme.onSecondaryContainer)
            val tertiary = Accent(scheme.tertiary, scheme.tertiaryContainer, scheme.onTertiaryContainer)
            return MeteorAccents(
                sky = primary,
                teal = secondary,
                sage = rotated(120f, primary),
                amber = rotated(180f, tertiary),
                coral = tertiary,
                iris = rotated(-40f, tertiary),
            )
        }
    }
}

/**
 * A complete colour set: one scheme per mode plus the accent roles that go
 * with it.
 *
 * A palette is data only. Which one is active is decided by [MeteorPaletteId],
 * and how it reaches the UI is [MeteorTheme]'s job — no screen names a palette.
 */
@Immutable
data class MeteorPalette(
    val light: ColorScheme,
    val dark: ColorScheme,
    val lightAccents: MeteorAccents,
    val darkAccents: MeteorAccents,
) {
    fun scheme(darkTheme: Boolean): ColorScheme = if (darkTheme) dark else light

    fun accents(darkTheme: Boolean): MeteorAccents = if (darkTheme) darkAccents else lightAccents
}

/**
 * The palettes the app ships.
 *
 * Each one is a lead hue plus two partners and six accent roles. They differ in
 * mood, not in structure: every palette fills the same roles, so switching
 * [MeteorTheme]'s `palette` argument re-tints the whole app without any screen
 * knowing a switch happened.
 *
 * The id is the stable key. Never rename one; add a new entry instead.
 */
enum class MeteorPaletteId {
    /** Cool blue lead, teal and terracotta partners. The app icon's hue family. */
    MIST_BLUE,

    /** Warm terracotta lead with amber and teal partners. */
    CORAL_DAWN,

    /** Green lead with a cool teal partner and an amber third. */
    FOREST,

    /** Violet lead with a teal partner and a rose third. */
    DUSK_VIOLET,

    /** Cyan-blue lead with a sea-green partner and a terracotta third. */
    OCEAN,

    /** Restrained slate lead with a gold partner and a jade third. */
    INK_GOLD,
    ;

    /** The palette this id resolves to. */
    val palette: MeteorPalette
        get() = when (this) {
            MIST_BLUE -> MistBlue
            CORAL_DAWN -> CoralDawn
            FOREST -> Forest
            DUSK_VIOLET -> DuskViolet
            OCEAN -> Ocean
            INK_GOLD -> InkGold
        }

    companion object {
        /** The palette a build with no explicit choice uses. */
        val Default: MeteorPaletteId = MIST_BLUE

        /** Resolves a persisted id, falling back to [Default] for unknown values. */
        fun fromName(name: String?): MeteorPaletteId =
            entries.firstOrNull { it.name == name } ?: Default
    }
}

/*
 * Contrast note for every palette below.
 *
 * The values were generated, not eyeballed: each palette was solved so that
 * every text-bearing pair clears its bar, then all 71 pairs were re-measured.
 * The bars are WCAG AA (4.5:1) for accents and secondary ink, and 7:1 for
 * primary ink and for `onContainer` text on its fill. Measured minimums across
 * all six palettes:
 *
 * - light accent on surface: 4.76:1 or better
 * - dark accent on surface:  6.52:1 or better
 * - onContainer on its fill: 7.00:1 or better
 * - body ink on any surface: 7.00:1 or better
 *
 * Because the values are solved rather than tuned, regenerating a palette means
 * re-running the solver — hand-editing one colour silently invalidates the
 * guarantees above for that palette.
 */

private val MistBlue = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFF3B589B),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9E0F2),
        onPrimaryContainer = Color(0xFF1C2D54),
        secondary = Color(0xFF307E79),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9F2F1),
        onSecondaryContainer = Color(0xFF1C5450),
        tertiary = Color(0xFF9F5738),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2E0D9),
        onTertiaryContainer = Color(0xFF542D1C),
        background = Color(0xFFFAFBFC),
        onBackground = Color(0xFF1C263B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1C263B),
        surfaceVariant = Color(0xFFEFF1F4),
        onSurfaceVariant = Color(0xFF525F7A),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF6F7F9),
        surfaceContainer = Color(0xFFF1F3F6),
        surfaceContainerHigh = Color(0xFFECEEF3),
        surfaceContainerHighest = Color(0xFFE5E9EF),
        outline = Color(0xFF8A94A8),
        outlineVariant = Color(0xFFD4DBE8),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF9CAFDE),
        onPrimary = Color(0xFF141D34),
        primaryContainer = Color(0xFF2B395A),
        onPrimaryContainer = Color(0xFFD9E0F2),
        secondary = Color(0xFF9CDED9),
        onSecondary = Color(0xFF143432),
        secondaryContainer = Color(0xFF2B5A56),
        onSecondaryContainer = Color(0xFFE7F7F6),
        tertiary = Color(0xFFDEAF9C),
        onTertiary = Color(0xFF341D14),
        tertiaryContainer = Color(0xFF5A392B),
        onTertiaryContainer = Color(0xFFF2E0D9),
        background = Color(0xFF0F141C),
        onBackground = Color(0xFFE6E9F0),
        surface = Color(0xFF141924),
        onSurface = Color(0xFFE6E9F0),
        surfaceVariant = Color(0xFF1F2737),
        onSurfaceVariant = Color(0xFFACB6C8),
        surfaceContainerLowest = Color(0xFF0B0E14),
        surfaceContainerLow = Color(0xFF171E2B),
        surfaceContainer = Color(0xFF1B2232),
        surfaceContainerHigh = Color(0xFF20293C),
        surfaceContainerHighest = Color(0xFF253046),
        outline = Color(0xFF7E89A0),
        outlineVariant = Color(0xFF303A50),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF3B589B),
            container = Color(0xFFD9E0F2),
            onContainer = Color(0xFF1C2D54),
        ),
        teal = Accent(
            base = Color(0xFF307E79),
            container = Color(0xFFD9F2F1),
            onContainer = Color(0xFF1C5450),
        ),
        sage = Accent(
            base = Color(0xFF4B7D41),
            container = Color(0xFFDDF2D9),
            onContainer = Color(0xFF25541C),
        ),
        amber = Accent(
            base = Color(0xFF916C2A),
            container = Color(0xFFF2E9D9),
            onContainer = Color(0xFF54401C),
        ),
        coral = Accent(
            base = Color(0xFFA25939),
            container = Color(0xFFF2E0D9),
            onContainer = Color(0xFF542D1C),
        ),
        iris = Accent(
            base = Color(0xFF6F509B),
            container = Color(0xFFE3D9F2),
            onContainer = Color(0xFF331C54),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF9CAFDE),
            container = Color(0xFF2F3C5B),
            onContainer = Color(0xFFD9E0F2),
        ),
        teal = Accent(
            base = Color(0xFF9CDED9),
            container = Color(0xFF2F5B58),
            onContainer = Color(0xFFEBF8F7),
        ),
        sage = Accent(
            base = Color(0xFFA7DE9C),
            container = Color(0xFF365B2F),
            onContainer = Color(0xFFE9F7E7),
        ),
        amber = Accent(
            base = Color(0xFFDEC69C),
            container = Color(0xFF5B4B2F),
            onContainer = Color(0xFFF3EADA),
        ),
        coral = Accent(
            base = Color(0xFFDEAF9C),
            container = Color(0xFF5B3C2F),
            onContainer = Color(0xFFF2E0D9),
        ),
        iris = Accent(
            base = Color(0xFFB79CDE),
            container = Color(0xFF412F5B),
            onContainer = Color(0xFFE3D9F2),
        ),
    ),
)

private val CoralDawn = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFFA24739),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF2DCD9),
        onPrimaryContainer = Color(0xFF54241C),
        secondary = Color(0xFF96642C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF2E6D9),
        onSecondaryContainer = Color(0xFF543A1C),
        tertiary = Color(0xFF337E7C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD9F2F1),
        onTertiaryContainer = Color(0xFF1C5452),
        background = Color(0xFFFCFBFA),
        onBackground = Color(0xFF3B271C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF3B271C),
        surfaceVariant = Color(0xFFF5F1EF),
        onSurfaceVariant = Color(0xFF7A6152),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAF7F6),
        surfaceContainer = Color(0xFFF6F3F1),
        surfaceContainerHigh = Color(0xFFF3EEEB),
        surfaceContainerHighest = Color(0xFFEFE9E5),
        outline = Color(0xFFA8958A),
        outlineVariant = Color(0xFFE8DBD4),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFDEA49C),
        onPrimary = Color(0xFF341814),
        primaryContainer = Color(0xFF5A312B),
        onPrimaryContainer = Color(0xFFF2DCD9),
        secondary = Color(0xFFDEBF9C),
        onSecondary = Color(0xFF342514),
        secondaryContainer = Color(0xFF5A442B),
        onSecondaryContainer = Color(0xFFF2E6D9),
        tertiary = Color(0xFF9CDEDC),
        onTertiary = Color(0xFF143433),
        tertiaryContainer = Color(0xFF2B5A58),
        onTertiaryContainer = Color(0xFFE7F7F6),
        background = Color(0xFF1C140F),
        onBackground = Color(0xFFF0E9E6),
        surface = Color(0xFF241A14),
        onSurface = Color(0xFFF0E9E6),
        surfaceVariant = Color(0xFF37281F),
        onSurfaceVariant = Color(0xFFC8B6AC),
        surfaceContainerLowest = Color(0xFF140E0B),
        surfaceContainerLow = Color(0xFF2B1E17),
        surfaceContainer = Color(0xFF32231B),
        surfaceContainerHigh = Color(0xFF3C2A20),
        surfaceContainerHighest = Color(0xFF463125),
        outline = Color(0xFFA08A7E),
        outlineVariant = Color(0xFF503C30),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFFA24739),
            container = Color(0xFFF2DCD9),
            onContainer = Color(0xFF54241C),
        ),
        teal = Accent(
            base = Color(0xFF337E7C),
            container = Color(0xFFD9F2F1),
            onContainer = Color(0xFF1C5452),
        ),
        sage = Accent(
            base = Color(0xFF577D3E),
            container = Color(0xFFE3F2D9),
            onContainer = Color(0xFF32541C),
        ),
        amber = Accent(
            base = Color(0xFF8F6C26),
            container = Color(0xFFF2EAD9),
            onContainer = Color(0xFF54411C),
        ),
        coral = Accent(
            base = Color(0xFFA63F50),
            container = Color(0xFFF2D9DD),
            onContainer = Color(0xFF541C25),
        ),
        iris = Accent(
            base = Color(0xFF8F4D79),
            container = Color(0xFFF2D9EA),
            onContainer = Color(0xFF541C41),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFFDEA49C),
            container = Color(0xFF5B352F),
            onContainer = Color(0xFFF2DCD9),
        ),
        teal = Accent(
            base = Color(0xFF9CDEDC),
            container = Color(0xFF2F5B59),
            onContainer = Color(0xFFEDF9F8),
        ),
        sage = Accent(
            base = Color(0xFFB6DE9C),
            container = Color(0xFF405B2F),
            onContainer = Color(0xFFEFF8EA),
        ),
        amber = Accent(
            base = Color(0xFFDEC89C),
            container = Color(0xFF5B4C2F),
            onContainer = Color(0xFFF3EBDA),
        ),
        coral = Accent(
            base = Color(0xFFDE9CA7),
            container = Color(0xFF5B2F36),
            onContainer = Color(0xFFF2D9DD),
        ),
        iris = Accent(
            base = Color(0xFFDE9CC8),
            container = Color(0xFF5B2F4C),
            onContainer = Color(0xFFF2D9EA),
        ),
    ),
)

private val Forest = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFF397F5A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9F2E5),
        onPrimaryContainer = Color(0xFF1C5436),
        secondary = Color(0xFF347B89),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9EEF2),
        onSecondaryContainer = Color(0xFF1C4B54),
        tertiary = Color(0xFF956A2B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2E8D9),
        onTertiaryContainer = Color(0xFF543E1C),
        background = Color(0xFFFBFCFB),
        onBackground = Color(0xFF1C3B26),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1C3B26),
        surfaceVariant = Color(0xFFF0F4F1),
        onSurfaceVariant = Color(0xFF4C7259),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F9F7),
        surfaceContainer = Color(0xFFF2F6F3),
        surfaceContainerHigh = Color(0xFFECF2EE),
        surfaceContainerHighest = Color(0xFFE6EEE9),
        outline = Color(0xFF8AA894),
        outlineVariant = Color(0xFFD4E8DB),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF9CDEBA),
        onPrimary = Color(0xFF143423),
        primaryContainer = Color(0xFF2B5A41),
        onPrimaryContainer = Color(0xFFE2F5EB),
        secondary = Color(0xFF9CD3DE),
        onSecondary = Color(0xFF142E34),
        secondaryContainer = Color(0xFF2B525A),
        onSecondaryContainer = Color(0xFFD9EEF2),
        tertiary = Color(0xFFDEC39C),
        onTertiary = Color(0xFF342714),
        tertiaryContainer = Color(0xFF5A472B),
        onTertiaryContainer = Color(0xFFF2E8D9),
        background = Color(0xFF0F1C14),
        onBackground = Color(0xFFE6F0E9),
        surface = Color(0xFF142419),
        onSurface = Color(0xFFE6F0E9),
        surfaceVariant = Color(0xFF1F3727),
        onSurfaceVariant = Color(0xFFACC8B6),
        surfaceContainerLowest = Color(0xFF0B140E),
        surfaceContainerLow = Color(0xFF172B1E),
        surfaceContainer = Color(0xFF1B3222),
        surfaceContainerHigh = Color(0xFF203C29),
        surfaceContainerHighest = Color(0xFF254630),
        outline = Color(0xFF7EA089),
        outlineVariant = Color(0xFF30503A),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF397F59),
            container = Color(0xFFD9F2E5),
            onContainer = Color(0xFF1C5436),
        ),
        teal = Accent(
            base = Color(0xFF327785),
            container = Color(0xFFD9EEF2),
            onContainer = Color(0xFF1C4B54),
        ),
        sage = Accent(
            base = Color(0xFF557D3B),
            container = Color(0xFFE3F2D9),
            onContainer = Color(0xFF32541C),
        ),
        amber = Accent(
            base = Color(0xFF8E6D29),
            container = Color(0xFFF2EAD9),
            onContainer = Color(0xFF54411C),
        ),
        coral = Accent(
            base = Color(0xFF9B553B),
            container = Color(0xFFF2E0D9),
            onContainer = Color(0xFF542B1C),
        ),
        iris = Accent(
            base = Color(0xFF5E5298),
            container = Color(0xFFDDD9F2),
            onContainer = Color(0xFF251C54),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF9CDEBA),
            container = Color(0xFF2F5B43),
            onContainer = Color(0xFFE7F7EE),
        ),
        teal = Accent(
            base = Color(0xFF9CD3DE),
            container = Color(0xFF2F545B),
            onContainer = Color(0xFFDDF0F4),
        ),
        sage = Accent(
            base = Color(0xFFB6DE9C),
            container = Color(0xFF405B2F),
            onContainer = Color(0xFFEFF8EA),
        ),
        amber = Accent(
            base = Color(0xFFDEC89C),
            container = Color(0xFF5B4C2F),
            onContainer = Color(0xFFF3EBDA),
        ),
        coral = Accent(
            base = Color(0xFFDEAD9C),
            container = Color(0xFF5B3B2F),
            onContainer = Color(0xFFF2E0D9),
        ),
        iris = Accent(
            base = Color(0xFFA79CDE),
            container = Color(0xFF362F5B),
            onContainer = Color(0xFFDDD9F2),
        ),
    ),
)

private val DuskViolet = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFF61409C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2D9F2),
        onPrimaryContainer = Color(0xFF311C54),
        secondary = Color(0xFF347B89),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9EEF2),
        onSecondaryContainer = Color(0xFF1C4B54),
        tertiary = Color(0xFF9C4066),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2D9E3),
        onTertiaryContainer = Color(0xFF541C33),
        background = Color(0xFFFBFAFC),
        onBackground = Color(0xFF251C3B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF251C3B),
        surfaceVariant = Color(0xFFF1EFF4),
        onSurfaceVariant = Color(0xFF5E527A),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F6F9),
        surfaceContainer = Color(0xFFF3F1F6),
        surfaceContainerHigh = Color(0xFFEEECF2),
        surfaceContainerHighest = Color(0xFFE8E6EE),
        outline = Color(0xFF938AA8),
        outlineVariant = Color(0xFFDAD4E8),
    ),
    dark = darkColorScheme(
        primary = Color(0xFFB49CDE),
        onPrimary = Color(0xFF1F1434),
        primaryContainer = Color(0xFF3C2B5A),
        onPrimaryContainer = Color(0xFFE2D9F2),
        secondary = Color(0xFF9CD3DE),
        onSecondary = Color(0xFF142E34),
        secondaryContainer = Color(0xFF2B525A),
        onSecondaryContainer = Color(0xFFD9EEF2),
        tertiary = Color(0xFFDE9CB7),
        onTertiary = Color(0xFF341421),
        tertiaryContainer = Color(0xFF5A2B3E),
        onTertiaryContainer = Color(0xFFF2D9E3),
        background = Color(0xFF130F1C),
        onBackground = Color(0xFFE9E6F0),
        surface = Color(0xFF191424),
        onSurface = Color(0xFFE9E6F0),
        surfaceVariant = Color(0xFF261F37),
        onSurfaceVariant = Color(0xFFB5ACC8),
        surfaceContainerLowest = Color(0xFF0D0B14),
        surfaceContainerLow = Color(0xFF1D172B),
        surfaceContainer = Color(0xFF221B32),
        surfaceContainerHigh = Color(0xFF28203C),
        surfaceContainerHighest = Color(0xFF2F2546),
        outline = Color(0xFF887EA0),
        outlineVariant = Color(0xFF393050),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF5F3E98),
            container = Color(0xFFE2D9F2),
            onContainer = Color(0xFF311C54),
        ),
        teal = Accent(
            base = Color(0xFF327785),
            container = Color(0xFFD9EEF2),
            onContainer = Color(0xFF1C4B54),
        ),
        sage = Accent(
            base = Color(0xFF387D66),
            container = Color(0xFFD9F2EA),
            onContainer = Color(0xFF1C5441),
        ),
        amber = Accent(
            base = Color(0xFF8B6E28),
            container = Color(0xFFF2EBD9),
            onContainer = Color(0xFF54431C),
        ),
        coral = Accent(
            base = Color(0xFF9C4066),
            container = Color(0xFFF2D9E3),
            onContainer = Color(0xFF541C33),
        ),
        iris = Accent(
            base = Color(0xFF405696),
            container = Color(0xFFD9DFF2),
            onContainer = Color(0xFF1C2A54),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFFB49CDE),
            container = Color(0xFF3F2F5B),
            onContainer = Color(0xFFE2D9F2),
        ),
        teal = Accent(
            base = Color(0xFF9CD3DE),
            container = Color(0xFF2F545B),
            onContainer = Color(0xFFDDF0F4),
        ),
        sage = Accent(
            base = Color(0xFF9CDEC8),
            container = Color(0xFF2F5B4C),
            onContainer = Color(0xFFEAF8F3),
        ),
        amber = Accent(
            base = Color(0xFFDECA9C),
            container = Color(0xFF5B4E2F),
            onContainer = Color(0xFFF4EEDF),
        ),
        coral = Accent(
            base = Color(0xFFDE9CB7),
            container = Color(0xFF5B2F41),
            onContainer = Color(0xFFF2D9E3),
        ),
        iris = Accent(
            base = Color(0xFF9CACDE),
            container = Color(0xFF2F3A5B),
            onContainer = Color(0xFFD9DFF2),
        ),
    ),
)

private val Ocean = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFF307891),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9EBF2),
        onPrimaryContainer = Color(0xFF1C4554),
        secondary = Color(0xFF307F6F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9F2ED),
        onSecondaryContainer = Color(0xFF1C5449),
        tertiary = Color(0xFF9F6138),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2E3D9),
        onTertiaryContainer = Color(0xFF54321C),
        background = Color(0xFFFAFBFC),
        onBackground = Color(0xFF1C303B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1C303B),
        surfaceVariant = Color(0xFFEFF3F4),
        onSurfaceVariant = Color(0xFF516C79),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF6F8F9),
        surfaceContainer = Color(0xFFF1F4F6),
        surfaceContainerHigh = Color(0xFFECF0F3),
        surfaceContainerHighest = Color(0xFFE5ECEF),
        outline = Color(0xFF8A9EA8),
        outlineVariant = Color(0xFFD4E1E8),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF9CCCDE),
        onPrimary = Color(0xFF142B34),
        primaryContainer = Color(0xFF2B4D5A),
        onPrimaryContainer = Color(0xFFD9EBF2),
        secondary = Color(0xFF9CDED1),
        onSecondary = Color(0xFF14342D),
        secondaryContainer = Color(0xFF2B5A50),
        onSecondaryContainer = Color(0xFFE5F6F3),
        tertiary = Color(0xFFDEB69C),
        onTertiary = Color(0xFF342014),
        tertiaryContainer = Color(0xFF5A3E2B),
        onTertiaryContainer = Color(0xFFF2E3D9),
        background = Color(0xFF0F181C),
        onBackground = Color(0xFFE6ECF0),
        surface = Color(0xFF141F24),
        onSurface = Color(0xFFE6ECF0),
        surfaceVariant = Color(0xFF1F2F37),
        onSurfaceVariant = Color(0xFFACBFC8),
        surfaceContainerLowest = Color(0xFF0B1114),
        surfaceContainerLow = Color(0xFF17242B),
        surfaceContainer = Color(0xFF1B2A32),
        surfaceContainerHigh = Color(0xFF20323C),
        surfaceContainerHighest = Color(0xFF253B46),
        outline = Color(0xFF7E94A0),
        outlineVariant = Color(0xFF304550),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF307891),
            container = Color(0xFFD9EBF2),
            onContainer = Color(0xFF1C4554),
        ),
        teal = Accent(
            base = Color(0xFF307E6F),
            container = Color(0xFFD9F2ED),
            onContainer = Color(0xFF1C5449),
        ),
        sage = Accent(
            base = Color(0xFF3B7D51),
            container = Color(0xFFD9F2E1),
            onContainer = Color(0xFF1C542F),
        ),
        amber = Accent(
            base = Color(0xFF916C2A),
            container = Color(0xFFF2E9D9),
            onContainer = Color(0xFF54401C),
        ),
        coral = Accent(
            base = Color(0xFF9F5D38),
            container = Color(0xFFF2E2D9),
            onContainer = Color(0xFF54311C),
        ),
        iris = Accent(
            base = Color(0xFF3E6498),
            container = Color(0xFFD9E3F2),
            onContainer = Color(0xFF1C3354),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF9CCCDE),
            container = Color(0xFF2F4F5B),
            onContainer = Color(0xFFD9EBF2),
        ),
        teal = Accent(
            base = Color(0xFF9CDED1),
            container = Color(0xFF2F5B52),
            onContainer = Color(0xFFEAF8F5),
        ),
        sage = Accent(
            base = Color(0xFF9CDEB2),
            container = Color(0xFF2F5B3E),
            onContainer = Color(0xFFE7F7EC),
        ),
        amber = Accent(
            base = Color(0xFFDEC69C),
            container = Color(0xFF5B4B2F),
            onContainer = Color(0xFFF3EADA),
        ),
        coral = Accent(
            base = Color(0xFFDEB49C),
            container = Color(0xFF5B3F2F),
            onContainer = Color(0xFFF2E2D9),
        ),
        iris = Accent(
            base = Color(0xFF9CB7DE),
            container = Color(0xFF2F415B),
            onContainer = Color(0xFFD9E3F2),
        ),
    ),
)

private val InkGold = MeteorPalette(
    light = lightColorScheme(
        primary = Color(0xFF445874),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD9E3F2),
        onPrimaryContainer = Color(0xFF1C3354),
        secondary = Color(0xFF8F6D2A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF2EAD9),
        onSecondaryContainer = Color(0xFF54411C),
        tertiary = Color(0xFF3B7D72),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD9F2EE),
        onTertiaryContainer = Color(0xFF1C544B),
        background = Color(0xFFFCFBFB),
        onBackground = Color(0xFF3B311C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF3B311C),
        surfaceVariant = Color(0xFFF4F3F0),
        onSurfaceVariant = Color(0xFF73684D),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF9F8F7),
        surfaceContainer = Color(0xFFF6F4F2),
        surfaceContainerHigh = Color(0xFFF2F0EC),
        surfaceContainerHighest = Color(0xFFEEECE6),
        outline = Color(0xFFA89F8A),
        outlineVariant = Color(0xFFE8E2D4),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF9CB7DE),
        onPrimary = Color(0xFF142134),
        primaryContainer = Color(0xFF2B3E5A),
        onPrimaryContainer = Color(0xFFD9E3F2),
        secondary = Color(0xFFDEC89C),
        onSecondary = Color(0xFF342914),
        secondaryContainer = Color(0xFF5A4A2B),
        onSecondaryContainer = Color(0xFFF2EAD9),
        tertiary = Color(0xFF9CDED3),
        onTertiary = Color(0xFF14342E),
        tertiaryContainer = Color(0xFF2B5A52),
        onTertiaryContainer = Color(0xFFE5F6F3),
        background = Color(0xFF1C180F),
        onBackground = Color(0xFFF0EDE6),
        surface = Color(0xFF241F14),
        onSurface = Color(0xFFF0EDE6),
        surfaceVariant = Color(0xFF37301F),
        onSurfaceVariant = Color(0xFFC8C0AC),
        surfaceContainerLowest = Color(0xFF14110B),
        surfaceContainerLow = Color(0xFF2B2517),
        surfaceContainer = Color(0xFF322B1B),
        surfaceContainerHigh = Color(0xFF3C3320),
        surfaceContainerHighest = Color(0xFF463C25),
        outline = Color(0xFFA0967E),
        outlineVariant = Color(0xFF504630),
    ),
    lightAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF445874),
            container = Color(0xFFD9E3F2),
            onContainer = Color(0xFF1C3354),
        ),
        teal = Accent(
            base = Color(0xFF3B7D72),
            container = Color(0xFFD9F2EE),
            onContainer = Color(0xFF1C544B),
        ),
        sage = Accent(
            base = Color(0xFF557B42),
            container = Color(0xFFE1F2D9),
            onContainer = Color(0xFF2F541C),
        ),
        amber = Accent(
            base = Color(0xFF8F6C26),
            container = Color(0xFFF2EAD9),
            onContainer = Color(0xFF54411C),
        ),
        coral = Accent(
            base = Color(0xFF9F5A38),
            container = Color(0xFFF2E1D9),
            onContainer = Color(0xFF542F1C),
        ),
        iris = Accent(
            base = Color(0xFF8C4F78),
            container = Color(0xFFF2D9EA),
            onContainer = Color(0xFF541C41),
        ),
    ),
    darkAccents = MeteorAccents(
        sky = Accent(
            base = Color(0xFF9CB7DE),
            container = Color(0xFF2F415B),
            onContainer = Color(0xFFD9E3F2),
        ),
        teal = Accent(
            base = Color(0xFF9CDED3),
            container = Color(0xFF2F5B54),
            onContainer = Color(0xFFEAF8F5),
        ),
        sage = Accent(
            base = Color(0xFFB2DE9C),
            container = Color(0xFF3E5B2F),
            onContainer = Color(0xFFEEF8EA),
        ),
        amber = Accent(
            base = Color(0xFFDEC89C),
            container = Color(0xFF5B4C2F),
            onContainer = Color(0xFFF3EBDA),
        ),
        coral = Accent(
            base = Color(0xFFDEB29C),
            container = Color(0xFF5B3E2F),
            onContainer = Color(0xFFF2E1D9),
        ),
        iris = Accent(
            base = Color(0xFFDE9CC8),
            container = Color(0xFF5B2F4C),
            onContainer = Color(0xFFF2D9EA),
        ),
    ),
)

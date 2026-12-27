package dev.dailysecuritynews.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/**
 * The green-phosphor terminal palette, transcribed from `src/render/palette.ts`.
 *
 * **This is a hand-maintained mirror with no compiler tie to the CSS.** It is
 * the same drift risk `docs/app.md` §4 describes for the Kotlin models versus
 * `src/types.ts`: nothing here fails to build when the site's stylesheet
 * changes. A palette change on the site has to be repeated here by hand, or
 * the app quietly stops matching the product it is a second reader for.
 *
 * Dark only — `docs/design.md` §2. Reading comes before atmosphere: no scanline
 * overlay, no heading glow, and no blinking cursor.
 */
internal object Terminal {
    /** `--bg` */
    val bg = Color(0xFF080B08)

    /** `--fg` */
    val fg = Color(0xFFC9F5D5)

    /** `--bright` */
    val bright = Color(0xFF7DFFA4)

    /** `--muted` */
    val muted = Color(0xFF6AA87F)

    /** `--dim` */
    val dim = Color(0xFF4A7F5E)

    /** `--rule` */
    val rule = Color(0xFF1E3327)

    /** `--link` */
    val link = Color(0xFF79DFFF)

    /** `--warn` */
    val warn = Color(0xFFFFB642)

    /** `--warn-bg` */
    val warnBg = Color(0xFF1E1505)

    /** `--warn-fg` */
    val warnFg = Color(0xFFFFDCA6)

    /** `--note` */
    val note = Color(0xFF79DFFF)

    /** `--note-bg` */
    val noteBg = Color(0xFF06181F)
}

private val TerminalColorScheme = darkColorScheme(
    background = Terminal.bg,
    onBackground = Terminal.fg,
    surface = Terminal.bg,
    onSurface = Terminal.fg,
    surfaceVariant = Terminal.bg,
    onSurfaceVariant = Terminal.muted,
    primary = Terminal.bright,
    onPrimary = Terminal.bg,
    secondary = Terminal.link,
    onSecondary = Terminal.bg,
    outline = Terminal.dim,
    outlineVariant = Terminal.rule,
    error = Terminal.warn,
    onError = Terminal.bg,
    errorContainer = Terminal.warnBg,
    onErrorContainer = Terminal.warnFg,
    tertiaryContainer = Terminal.noteBg,
    onTertiaryContainer = Terminal.note,
)

/**
 * Every style in [base], monospaced. `docs/design.md` §2 says "monospace
 * throughout", and a style missed here keeps the platform sans face silently —
 * which is why this is exhaustive rather than a subset of the styles the app
 * happens to use today.
 *
 * [FontFamily.Monospace] resolves to each platform's own monospace face. No
 * font file is bundled: that is a large binary for something both platforms
 * already ship.
 */
internal fun monospaceTypography(base: Typography = Typography()): Typography = base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = FontFamily.Monospace),
    displayMedium = base.displayMedium.copy(fontFamily = FontFamily.Monospace),
    displaySmall = base.displaySmall.copy(fontFamily = FontFamily.Monospace),
    headlineLarge = base.headlineLarge.copy(fontFamily = FontFamily.Monospace),
    headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.Monospace),
    headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.Monospace),
    titleLarge = base.titleLarge.copy(fontFamily = FontFamily.Monospace),
    titleMedium = base.titleMedium.copy(fontFamily = FontFamily.Monospace),
    titleSmall = base.titleSmall.copy(fontFamily = FontFamily.Monospace),
    bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.Monospace),
    bodyMedium = base.bodyMedium.copy(fontFamily = FontFamily.Monospace),
    bodySmall = base.bodySmall.copy(fontFamily = FontFamily.Monospace),
    labelLarge = base.labelLarge.copy(fontFamily = FontFamily.Monospace),
    labelMedium = base.labelMedium.copy(fontFamily = FontFamily.Monospace),
    labelSmall = base.labelSmall.copy(fontFamily = FontFamily.Monospace),
)

@Composable
fun DailySecurityNewsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TerminalColorScheme,
        typography = monospaceTypography(),
        content = content,
    )
}

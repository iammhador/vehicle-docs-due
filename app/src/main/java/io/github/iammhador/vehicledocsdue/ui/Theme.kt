package io.github.iammhador.vehicledocsdue.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.iammhador.vehicledocsdue.R
import io.github.iammhador.vehicledocsdue.domain.PaperStatus
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.*
import java.util.Currency
import java.util.Locale

/** Every colour of the app outside the drawings. It follows the phone's light or dark setting. */
object Ink {
    /** Set before anything is drawn. Being state, a change redraws everything that used a colour. */
    var dark by mutableStateOf(false)
    private fun pick(light: Long, night: Long) = Color(if (dark) night else light)
    val paper get() = pick(0xFFF3F5F2, 0xFF0F1512)
    val card get() = pick(0xFFFFFFFF, 0xFF19211D)
    val soft get() = pick(0xFFE6EAE5, 0xFF26302B)
    val text get() = pick(0xFF17211D, 0xFFE8EDE9)
    val onText get() = pick(0xFFFFFFFF, 0xFF0F1512)
    val quiet get() = pick(0xFF53605A, 0xFFA7B3AC)
    val line get() = pick(0xFFDDE2DC, 0xFF2E3933)
    val outline get() = pick(0xFF7B8781, 0xFF74817A)
    val orange get() = pick(0xFFB84A00, 0xFFFFB07A)
    val onOrange get() = pick(0xFFFFFFFF, 0xFF2B1400)
    val orangeSoft get() = pick(0xFFFBE7D8, 0xFF4A2A10)
    val orangeText get() = pick(0xFF7A3000, 0xFFFFD0AE)
    val greenSoft get() = pick(0xFFDCEFE4, 0xFF143527)
    val yellowSoft get() = pick(0xFFFFF0C2, 0xFF3A2E0B)
    val redSoft get() = pick(0xFFFBE1DE, 0xFF47191A)
    val blueSoft get() = pick(0xFFDFEAF7, 0xFF17304C)
    val greenText get() = pick(0xFF0A5C3A, 0xFF8FD9B0)
    val yellowText get() = pick(0xFF6B4A00, 0xFFFFD769)
    val redText get() = pick(0xFF8C1D18, 0xFFFFB4AB)
    val blueText get() = pick(0xFF12497F, 0xFFA9CBF3)
    val alarm get() = pick(0xFFB3261E, 0xFFFFB4AB)
    val bar get() = pick(0xFF8FA098, 0xFF5E6D65)
    // The same by day and by night: the road sign, number plates and the wallet.
    val green = Color(0xFF0B6B43); val yellow = Color(0xFFFFC629); val red = Color(0xFFB3261E); val blue = Color(0xFF1559A8); val plate = Color(0xFF17211D)
    val scrim = Color(0x7317211D)
    val leather = Color(0xFF4A2A1B); val stitch = Color(0xFF7A5038); val onLeather = Color(0xFFFFF3E4); val onLeatherQuiet = Color(0xFFE7CDB6)
    val beam = Color(0xFF6E7A80); val beamLight = Color(0xFFA9B3B8)
    val asphalt = Color(0xFF3A4147); val roadLine = Color(0xFFE9ECE8); val photoGround = Color(0xFF111614)
}

/** Solid colours are only for the road sign, the paper page and small round marks. Everything else uses soft with softText. */
fun PaperStatus.colour() = when (this) { PaperStatus.VALID -> Ink.green; PaperStatus.SOON -> Ink.yellow; PaperStatus.EXPIRED -> Ink.red; PaperStatus.NONE -> Ink.blue }
fun PaperStatus.soft() = when (this) { PaperStatus.VALID -> Ink.greenSoft; PaperStatus.SOON -> Ink.yellowSoft; PaperStatus.EXPIRED -> Ink.redSoft; PaperStatus.NONE -> Ink.blueSoft }
fun PaperStatus.softText() = when (this) { PaperStatus.VALID -> Ink.greenText; PaperStatus.SOON -> Ink.yellowText; PaperStatus.EXPIRED -> Ink.redText; PaperStatus.NONE -> Ink.blueText }
fun PaperStatus.on() = if (this == PaperStatus.SOON) Color(0xFF231A05) else Color.White
fun PaperStatus.icon() = when (this) { PaperStatus.VALID -> R.drawable.ic_check; PaperStatus.SOON -> R.drawable.ic_clock; PaperStatus.EXPIRED -> R.drawable.ic_warning; PaperStatus.NONE -> R.drawable.ic_plus }

/** One per kind of paper, only for the thin edge of a card. */
val CardColours = listOf(Color(0xFF24508C), Color(0xFF0F6A5A), Color(0xFF6A4080), Color(0xFF8A3350), Color(0xFF7A4E22), Color(0xFF465562))

/** Anek for Latin, Bangla and Hindi, Readex Pro for Arabic. Android picks the file by app language. One weight only. */
val Display = FontFamily(Font(R.font.display, FontWeight.SemiBold))
/** Digits of equal width, for days, money and distances. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    Ink.dark = androidx.compose.foundation.isSystemInDarkTheme()
    val colours = (if (Ink.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Ink.orange, onPrimary = Ink.onOrange, primaryContainer = Ink.orangeSoft, onPrimaryContainer = Ink.orangeText,
        secondary = Ink.text, onSecondary = Ink.onText, secondaryContainer = Ink.orangeSoft, onSecondaryContainer = Ink.orangeText,
        background = Ink.paper, onBackground = Ink.text, surface = Ink.paper, onSurface = Ink.text, surfaceVariant = Ink.soft, onSurfaceVariant = Ink.quiet,
        surfaceContainer = Ink.card, surfaceContainerHigh = Ink.card, surfaceContainerHighest = Ink.card, surfaceContainerLow = Ink.card, surfaceContainerLowest = Ink.card,
        surfaceTint = Color.Transparent, outline = Ink.outline, outlineVariant = Ink.line, error = Ink.alarm, onError = Ink.onText, inverseSurface = Ink.text, inverseOnSurface = Ink.onText, scrim = Ink.scrim,
    )
    // No letter spacing: it breaks Bangla, Hindi and Arabic words.
    fun style(family: FontFamily, weight: FontWeight, size: Int, line: Int) = TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    fun d(size: Int, line: Int) = style(Display, FontWeight.SemiBold, size, line)
    fun s(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = style(FontFamily.Default, weight, size, line)
    MaterialTheme(colours, typography = Typography(
        displayLarge = d(64, 76), displayMedium = d(40, 52), displaySmall = d(32, 42), headlineLarge = d(28, 38), headlineMedium = d(22, 30), headlineSmall = d(20, 28),
        titleLarge = d(18, 26), titleMedium = d(17, 24), titleSmall = d(15, 22),
        bodyLarge = s(16, 24), bodyMedium = s(15, 22), bodySmall = s(13, 18),
        labelLarge = s(15, 20, FontWeight.SemiBold), labelMedium = s(13, 18, FontWeight.SemiBold), labelSmall = s(12, 16, FontWeight.Medium),
    ), shapes = Shapes(extraSmall = R12, small = R12,
        medium = R12, large = R16, extraLarge = R16)) { androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides Ink.text, content = content) }
}
val R8 = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
val R12 = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
val R16 = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)

/** False with very large text: then whatever stands at the end of a row moves under the text. */
@Composable fun roomy() = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f

/** Follows the phone's "remove animations" setting. */
@Composable
fun rememberMoving(simple: Boolean): Boolean {
    val c = LocalContext.current
    val scale = remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
    return !simple && scale > 0f
}

/** Local dates, numbers and money. */
class Say(val locale: Locale) {
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withDecimalStyle(DecimalStyle.of(locale))
    private val month = DateTimeFormatter.ofPattern("LLL", locale)
    val lang: String get() = locale.language
    fun date(d: LocalDate): String = date.format(d)
    fun month(m: YearMonth): String = month.format(m)
    fun number(n: Double, places: Int = 1): String = NumberFormat.getInstance(locale).apply { maximumFractionDigits = places }.format(n)
    fun number(n: Int): String = NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = true }.format(n)
    /** For text fields: no thousands marks, so it can be read back. */
    fun plain(n: Double, places: Int = 2): String = NumberFormat.getInstance(locale).apply { maximumFractionDigits = places; isGroupingUsed = false }.format(n)
    fun money(minor: Long, code: String): String = money(minor / 100.0, code)
    fun money(v: Double, code: String): String = NumberFormat.getCurrencyInstance(locale).apply {
        try { currency = Currency.getInstance(code) } catch (e: IllegalArgumentException) { }
        // English has no short sign for many currencies: borrow the one its own country uses, such as ৳.
        val own = signs.getOrPut(code) { ownSign(code) }
        if (this is DecimalFormat && currency?.getSymbol(locale) == code) decimalFormatSymbols = decimalFormatSymbols.apply { currencySymbol = own }
        val whole = BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().scale() <= 0
        minimumFractionDigits = if (whole) 0 else 2; maximumFractionDigits = 2
    }.format(v)
}

private val signs = java.util.concurrent.ConcurrentHashMap<String, String>()
private fun ownSign(code: String): String = Locale.getAvailableLocales().asSequence().filter { it.country.length == 2 && it.language != "en" }
    .filter { try { Currency.getInstance(it)?.currencyCode == code } catch (e: IllegalArgumentException) { false } }
    .map { Currency.getInstance(code).getSymbol(it) }.firstOrNull { it.length == 1 } ?: "$code\u00A0"

/** Light icons in the status bar while something dark is behind them: a night sky, or a page in the dark theme. */
@Composable
fun DarkBars(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(dark) {
        val w = (view.context as? android.app.Activity)?.window ?: return@DisposableEffect onDispose { }
        val bars = androidx.core.view.WindowCompat.getInsetsController(w, view)
        bars.isAppearanceLightStatusBars = !dark
        onDispose { bars.isAppearanceLightStatusBars = !Ink.dark }
    }
}

@Composable
fun rememberSay(): Say { val l = LocalConfiguration.current.locales[0]; return remember(l) { Say(l) } }

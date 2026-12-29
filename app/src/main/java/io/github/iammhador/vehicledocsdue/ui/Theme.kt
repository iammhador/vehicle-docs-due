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

object Ink {
    val paper = Color(0xFFFFF9EF); val card = Color(0xFFFFFFFF); val soft = Color(0xFFF5ECDD)
    val text = Color(0xFF1D1A16); val quiet = Color(0xFF675F54); val line = Color(0xFFE7DBC7)
    val orange = Color(0xFFCB430B); val orangeSoft = Color(0xFFFFE4D3)
    val green = Color(0xFF0B6B43); val yellow = Color(0xFFFFC629); val red = Color(0xFFB3261E); val blue = Color(0xFF1559A8)
    val greenSoft = Color(0xFFDDF3E4); val yellowSoft = Color(0xFFFFF0C2); val redSoft = Color(0xFFFFE0DB); val blueSoft = Color(0xFFDFEDFC)
}

fun PaperStatus.colour() = when (this) { PaperStatus.VALID -> Ink.green; PaperStatus.SOON -> Ink.yellow; PaperStatus.EXPIRED -> Ink.red; PaperStatus.NONE -> Ink.blue }
fun PaperStatus.soft() = when (this) { PaperStatus.VALID -> Ink.greenSoft; PaperStatus.SOON -> Ink.yellowSoft; PaperStatus.EXPIRED -> Ink.redSoft; PaperStatus.NONE -> Ink.blueSoft }
fun PaperStatus.on() = if (this == PaperStatus.SOON) Color(0xFF231A05) else Color.White
fun PaperStatus.icon() = when (this) { PaperStatus.VALID -> R.drawable.ic_check; PaperStatus.SOON -> R.drawable.ic_clock; PaperStatus.EXPIRED -> R.drawable.ic_warning; PaperStatus.NONE -> R.drawable.ic_plus }

val CardColours = listOf(Color(0xFF1F5FBF), Color(0xFF0E7C66), Color(0xFF7A3FB0), Color(0xFFB23A6B), Color(0xFF9A4B12), Color(0xFF3B4657))

/** Baloo, a rounded heavy face with its own Bangla, Hindi and Arabic versions, chosen by app language. */
val Display = FontFamily(Font(R.font.display, FontWeight.ExtraBold))

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colours = lightColorScheme(
        primary = Ink.orange, onPrimary = Color.White, primaryContainer = Ink.orangeSoft, onPrimaryContainer = Ink.text,
        secondary = Ink.text, onSecondary = Color.White, secondaryContainer = Ink.orangeSoft, onSecondaryContainer = Ink.text,
        background = Ink.paper, onBackground = Ink.text, surface = Ink.paper, onSurface = Ink.text, surfaceVariant = Ink.soft, onSurfaceVariant = Ink.quiet,
        surfaceContainer = Ink.card, surfaceContainerHigh = Ink.card, surfaceContainerHighest = Ink.soft, surfaceContainerLow = Ink.card, surfaceTint = Ink.card,
        outline = Color(0xFF8A7F70), outlineVariant = Ink.line, error = Ink.red,
    )
    val d = Typography()
    fun big(size: Int, line: Int) = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = size.sp, lineHeight = line.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    MaterialTheme(colours, typography = d.copy(
        displayLarge = big(72, 78), displayMedium = big(46, 52), headlineLarge = big(32, 38), headlineMedium = big(26, 32),
        titleLarge = big(21, 27), titleMedium = big(18, 24),
        bodyLarge = d.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp), bodyMedium = d.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
        labelLarge = d.labelLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    ), content = content)
}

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

/** Light icons in the status bar while something dark is behind them. */
@Composable
fun DarkBars(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(dark) {
        val w = (view.context as? android.app.Activity)?.window ?: return@DisposableEffect onDispose { }
        val bars = androidx.core.view.WindowCompat.getInsetsController(w, view)
        bars.isAppearanceLightStatusBars = !dark
        onDispose { bars.isAppearanceLightStatusBars = true }
    }
}

@Composable
fun rememberSay(): Say { val l = LocalConfiguration.current.locales[0]; return remember(l) { Say(l) } }

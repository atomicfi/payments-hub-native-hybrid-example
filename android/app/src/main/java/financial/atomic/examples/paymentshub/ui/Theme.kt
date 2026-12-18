package financial.atomic.examples.paymentshub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The app's colors, the same as the iOS example's. Text uses Material's type scale. */
object Brand {
  /** Text. */
  val Ink = Color(0xFF0B0E1E)
  /** A row's second line, such as a payment's date. */
  val Secondary = Color(0xFF555555)
  /** Captions under logos. */
  val Tertiary = Color(0xFF6F737D)
  val Chevron = Color(0xFF9DA1AB)
  /** Links and icons. */
  val Green = Color(0xFF038203)
  val Page = Color(0xFFF2F2F2)
  /** The pale green behind a Just for you card's logo. */
  val GreenTint = Color(0xFFEEF6EA)
  val Separator = Color(0xFFEEF0F3)
  val Border = Color(0xFFDCDEE3)
  val Warning = Color(0xFFB25E09)
  val Danger = Color(0xFFC2324A)
  val Success = Color(0xFF1E7F4F)

  /**
   * The green bar at the top of each screen: a gradient from [HeaderStart] under the status bar to
   * [HeaderEnd] 44dp below it, then [HeaderEnd] to the bar's foot.
   */
  val HeaderStart = Color(0xFF62AE41)
  val HeaderEnd = Color(0xFF398022)
}

@Composable
fun BrandTheme(content: @Composable () -> Unit) {
  MaterialTheme(
      colorScheme =
          lightColorScheme(
              primary = Brand.Green,
              onPrimary = Color.White,
              secondary = Brand.Ink,
              onSecondary = Color.White,
              background = Brand.Page,
              onBackground = Brand.Ink,
              surface = Color.White,
              onSurface = Brand.Ink,
              surfaceVariant = Brand.Page,
              onSurfaceVariant = Brand.Secondary,
              surfaceContainer = Color.White,
              surfaceContainerHigh = Color.White,
              surfaceContainerLow = Color.White,
              outline = Brand.Border,
              outlineVariant = Brand.Separator,
              error = Brand.Danger,
          ),
      content = content,
  )
}

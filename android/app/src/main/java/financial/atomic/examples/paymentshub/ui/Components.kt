package financial.atomic.examples.paymentshub.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The green bar at the top of each screen: a back button if [onBack] is set, the title in the
 * middle and [trailing] on the right, centred in the 79dp below the status bar. It reaches under
 * the status bar.
 */
@Composable
fun AppHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
  val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
  val gradientEnd = statusBar + with(LocalDensity.current) { 44.dp.toPx() }
  Box(
      Modifier.fillMaxWidth()
          // Past endY the gradient keeps its last color.
          .background(
              Brush.verticalGradient(
                  listOf(Brand.HeaderStart, Brand.HeaderEnd), startY = 0f, endY = gradientEnd))
          .statusBarsPadding()
          .height(79.dp)
          .padding(horizontal = 10.dp)) {
        Text(
            title,
            Modifier.align(Alignment.Center).padding(horizontal = 56.dp).semantics { heading() },
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onBack != null) {
          IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.ChevronLeft, contentDescription = "Back", tint = Color.White)
          }
        }
        Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
      }
}

/**
 * A section's title. A [trailing] link sits at the end of a hairline, as Popular subscriptions'
 * View all does.
 */
@Composable
fun SectionHeader(title: String, trailing: (@Composable () -> Unit)? = null) {
  Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(title, color = Brand.Ink, fontSize = 20.sp, lineHeight = 26.sp, maxLines = 1)
    if (trailing != null) {
      HorizontalDivider(Modifier.weight(1f), color = Brand.Border)
      trailing()
    }
  }
}

/**
 * A white card. [bordered] gives it a hairline, as the Popular subscriptions grid has; otherwise it
 * has a soft shadow, as the Recurring payments list has.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      color = Color.White,
      border = if (bordered) BorderStroke(1.dp, Brand.Border) else null,
      shadowElevation = if (bordered) 0.dp else 1.dp,
  ) {
    Column(content = content)
  }
}

/** Puts a hairline between the rows of a [Card]. */
@Composable
fun <T> CardRows(items: List<T>, row: @Composable (T) -> Unit) {
  items.forEachIndexed { index, item ->
    if (index > 0) HorizontalDivider(color = Brand.Separator)
    row(item)
  }
}

/** A colored label with a dot. */
@Composable
fun StatusBadge(text: String, color: Color) {
  Row(
      modifier =
          Modifier.background(color.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
              .padding(horizontal = 10.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(Modifier.size(6.dp).background(color, CircleShape))
    Text(
        text, color = color, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
fun Spinner(description: String) {
  CircularProgressIndicator(
      modifier = Modifier.size(20.dp).semantics { contentDescription = description },
      color = Brand.Green,
      trackColor = Brand.Separator,
      strokeWidth = 2.5.dp,
  )
}

/** Stands in for rows that are still loading, so the card doesn't jump when they arrive. */
@Composable
fun LoadingRows(count: Int = 2) {
  val pulse = rememberInfiniteTransition(label = "LoadingRows")
  val alpha by
      pulse.animateFloat(
          initialValue = 1f,
          targetValue = 0.45f,
          animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
          label = "LoadingRows",
      )
  val loading = Modifier.semantics { contentDescription = "Loading" }
  Column(loading.graphicsLayer { this.alpha = alpha }) {
    CardRows(List(count) { it }) { index ->
      Row(
          Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(13.dp),
      ) {
        Box(Modifier.size(40.dp).background(Brand.Separator, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val shape = RoundedCornerShape(6.dp)
          Box(
              Modifier.size(width = if (index == 0) 150.dp else 120.dp, height = 14.dp)
                  .background(Brand.Separator, shape))
          Box(Modifier.size(width = 80.dp, height = 12.dp).background(Brand.Separator, shape))
        }
      }
    }
  }
}

/** The line under a row's name. */
@Composable
fun Subtitle(text: String, color: Color = Brand.Secondary) {
  Text(text, color = color, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
}

/** The arrow at the end of a row that opens something. */
@Composable
fun Chevron() {
  Icon(
      Icons.ChevronRight,
      contentDescription = null,
      tint = Brand.Chevron,
      modifier = Modifier.size(20.dp),
  )
}

/** Line icons drawn here, so the app needs no icon library. */
object Icons {
  val ChevronLeft =
      line("ChevronLeft") {
        moveTo(15f, 6f)
        lineTo(9f, 12f)
        lineTo(15f, 18f)
      }
  val ChevronRight =
      line("ChevronRight") {
        moveTo(9f, 6f)
        lineTo(15f, 12f)
        lineTo(9f, 18f)
      }
  /** Eight teeth around a ring, and the hole in the middle. */
  val Gear =
      line("Gear", width = 1.6f) {
        val teeth = 8
        val outer = 10f
        val inner = 7.6f
        fun point(radius: Float, degrees: Double) =
            (12 + radius * cos(degrees * PI / 180)).toFloat() to
                (12 + radius * sin(degrees * PI / 180)).toFloat()
        val (startX, startY) = point(inner, -16.0)
        moveTo(startX, startY)
        for (i in 0 until teeth) {
          val center = 360.0 * i / teeth
          point(outer, center - 10).let { (x, y) -> lineTo(x, y) }
          point(outer, center + 10).let { (x, y) -> arcTo(outer, outer, 0f, false, true, x, y) }
          point(inner, center + 16).let { (x, y) -> lineTo(x, y) }
          point(inner, center + 360.0 / teeth - 16).let { (x, y) ->
            arcTo(inner, inner, 0f, false, true, x, y)
          }
        }
        close()
        moveTo(15.2f, 12f)
        arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 12f)
        arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 12f)
        close()
      }
  val PlusCircle =
      line("PlusCircle", width = 1.5f) {
        moveTo(21f, 12f)
        arcTo(9f, 9f, 0f, true, true, 3f, 12f)
        arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        close()
        moveTo(12f, 8f)
        verticalLineTo(16f)
        moveTo(8f, 12f)
        horizontalLineTo(16f)
      }
  val Search =
      line("Search") {
        moveTo(18f, 11f)
        arcTo(7f, 7f, 0f, true, true, 4f, 11f)
        arcTo(7f, 7f, 0f, true, true, 18f, 11f)
        close()
        moveTo(16f, 16f)
        lineTo(20f, 20f)
      }

  private fun line(name: String, width: Float = 2f, block: PathBuilder.() -> Unit): ImageVector =
      ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
          .path(
              stroke = SolidColor(Color.Black),
              strokeLineWidth = width,
              strokeLineCap = StrokeCap.Round,
              strokeLineJoin = StrokeJoin.Round,
              pathBuilder = block,
          )
          .build()
}

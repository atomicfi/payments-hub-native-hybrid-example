package financial.atomic.examples.paymentshub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import financial.atomic.examples.paymentshub.ui.Brand
import financial.atomic.examples.paymentshub.ui.Card
import financial.atomic.transact.api.Branding
import financial.atomic.transact.api.Company

/**
 * Up to eight merchants in a grid of four columns, as Popular subscriptions shows them. Tapping one
 * connects it, and it spins until Transact opens.
 */
@Composable
fun MerchantGrid(companies: List<Company>, opening: String?, onConnect: (Company) -> Unit) {
  Card(bordered = true) {
    Column(
        Modifier.padding(start = 7.dp, end = 7.dp, top = 20.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      companies.take(8).chunked(4).forEach { row ->
        Row {
          row.forEach { MerchantTile(it, opening, Modifier.weight(1f), onConnect) }
          repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

@Composable
private fun MerchantTile(
    company: Company,
    opening: String?,
    modifier: Modifier,
    onConnect: (Company) -> Unit,
) {
  Column(
      modifier = modifier.clickable(enabled = opening == null) { onConnect(company) },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      CompanyLogo(company.name, company.branding, 46.dp)
      if (opening == company.id) {
        CircularProgressIndicator(
            modifier = Modifier.size(46.dp).semantics { contentDescription = "Opening" },
            color = Brand.Green,
            trackColor = Color.Transparent,
            strokeWidth = 3.dp,
        )
      }
    }
    Text(
        company.name.uppercase(),
        color = Brand.Tertiary,
        textAlign = TextAlign.Center,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.02.em,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * The company's logo on its background color, as the web Payments Hub draws it. Shows the initial
 * when there's no logo or it doesn't load.
 */
@Composable
fun CompanyLogo(name: String, branding: Branding?, size: Dp) {
  val background =
      parseColor(branding?.logo?.backgroundColor) ?: parseColor(branding?.color) ?: Brand.Green
  val url = branding?.logo?.url
  var failed by remember(url) { mutableStateOf(false) }
  Box(
      modifier = Modifier.size(size).clip(CircleShape).background(background),
      contentAlignment = Alignment.Center,
  ) {
    if (url == null || failed) {
      Text(
          name.take(1).uppercase(),
          color = if (background.luminance() > 0.6f) Brand.Ink else Color.White,
          fontSize = (size.value * 0.4f).sp,
          fontWeight = FontWeight.Bold,
      )
    } else {
      AsyncImage(
          model = url,
          contentDescription = null,
          modifier = Modifier.fillMaxSize().padding(size * 0.18f),
          onError = { failed = true },
      )
    }
  }
}

private fun parseColor(hex: String?): Color? =
    hex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }

/** A company's row: its logo, name and a line under it, and what goes on the right. */
@Composable
fun AccountRow(
    name: String,
    branding: Branding?,
    modifier: Modifier = Modifier,
    subtitle: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
  Row(
      modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    CompanyLogo(name, branding, 40.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
          name,
          color = Brand.Ink,
          fontSize = 17.sp,
          lineHeight = 22.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      subtitle()
    }
    trailing()
  }
}

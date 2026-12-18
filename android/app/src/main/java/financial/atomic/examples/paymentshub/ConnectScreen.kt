package financial.atomic.examples.paymentshub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import financial.atomic.examples.paymentshub.ui.Brand
import financial.atomic.examples.paymentshub.ui.Card
import financial.atomic.examples.paymentshub.ui.CardRows
import financial.atomic.examples.paymentshub.ui.Chevron
import financial.atomic.examples.paymentshub.ui.Icons
import financial.atomic.examples.paymentshub.ui.SectionHeader
import financial.atomic.examples.paymentshub.ui.Spinner
import financial.atomic.examples.paymentshub.ui.StatusBadge
import financial.atomic.examples.paymentshub.ui.AppHeader
import financial.atomic.transact.api.Account
import financial.atomic.transact.api.Company
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** Add a payment: popular subscriptions, or search results as you type. */
@Composable
fun ConnectScreen(
    popular: List<Company>,
    searchResults: SearchResults?,
    accounts: List<Account>,
    opening: String?,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onConnect: (Company) -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }

  // Searches once typing pauses.
  LaunchedEffect(query) {
    if (query.isNotBlank()) {
      delay(300.milliseconds)
      onSearch(query.trim())
    }
  }

  Column(Modifier.fillMaxSize().background(Brand.Page).imePadding()) {
    AppHeader("Add a payment", onBack = onBack)

    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      item {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search merchants", color = Brand.Chevron, fontSize = 17.sp) },
            leadingIcon = {
              Icon(
                  Icons.Search,
                  contentDescription = null,
                  Modifier.size(20.dp),
                  tint = Brand.Tertiary,
              )
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = Brand.Green,
                    unfocusedBorderColor = Brand.Border,
                    cursorColor = Brand.Green,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
      }

      if (query.isNotBlank()) {
        // Only results for the text in the field now.
        val found = searchResults?.takeIf { it.query == query.trim() }
        val companies = found?.companies
        item {
          if (!companies.isNullOrEmpty()) {
            Card { CardRows(companies) { ResultRow(it, opening, onConnect) } }
          } else {
            val note =
                when {
                  found == null -> "Searching…"
                  companies == null -> "Couldn't search merchants."
                  else -> "No merchants match “${query.trim()}”."
                }
            Text(note, color = Brand.Secondary, fontSize = 15.sp)
          }
        }
      } else if (popular.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader("Popular subscriptions")
            MerchantGrid(popular, opening, onConnect)
          }
        }
      }

      if (accounts.isEmpty()) item { Spacer(Modifier.navigationBarsPadding()) }
    }

    if (accounts.isNotEmpty()) YourMerchants(accounts)
  }
}

@Composable
private fun ResultRow(company: Company, opening: String?, onConnect: (Company) -> Unit) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(enabled = opening == null) { onConnect(company) }
              .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    CompanyLogo(company.name, company.branding, 40.dp)
    Text(
        company.name,
        Modifier.weight(1f),
        color = Brand.Ink,
        fontSize = 17.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (opening == company.id) Spinner("Opening") else Chevron()
  }
}

/** The accounts the user has connected, as the web Payments Hub's drawer shows them. */
@Composable
private fun YourMerchants(accounts: List<Account>) {
  Surface(
      shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
      color = Color.White,
      shadowElevation = 12.dp,
  ) {
    Column(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.align(Alignment.CenterHorizontally)
              .size(width = 36.dp, height = 4.dp)
              .background(Brand.Border, RoundedCornerShape(999.dp)))
      Text("Your merchants", color = Brand.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      Column(
          Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        accounts.forEach { account ->
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CompanyLogo(account.company.name, account.company.branding, 40.dp)
            Text(
                account.company.name,
                Modifier.weight(1f),
                color = Brand.Ink,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when {
              account.processing -> StatusBadge("In progress", Brand.Warning)
              account.isConnected -> StatusBadge("Connected", Brand.Success)
              account.isDisconnected -> StatusBadge("Disconnected", Brand.Danger)
              else -> StatusBadge("Not connected", Brand.Tertiary)
            }
          }
        }
      }
    }
  }
}

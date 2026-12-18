package financial.atomic.examples.paymentshub

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import financial.atomic.examples.paymentshub.ui.Brand
import financial.atomic.examples.paymentshub.ui.Card
import financial.atomic.examples.paymentshub.ui.CardRows
import financial.atomic.examples.paymentshub.ui.Chevron
import financial.atomic.examples.paymentshub.ui.Icons
import financial.atomic.examples.paymentshub.ui.LoadingRows
import financial.atomic.examples.paymentshub.ui.SectionHeader
import financial.atomic.examples.paymentshub.ui.Spinner
import financial.atomic.examples.paymentshub.ui.Subtitle
import financial.atomic.examples.paymentshub.ui.AppHeader
import financial.atomic.transact.api.Account
import financial.atomic.transact.api.Company
import financial.atomic.transact.api.Suggestion
import java.math.BigDecimal

/**
 * The dashboard: this month's total, the user's recurring payments, cards just for them and
 * popular subscriptions to add. Tapping a payment opens its account's page in Transact. The gear
 * opens Settings, with the token, the test credentials and the activity log.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    accounts: List<Account>,
    suggestions: List<Suggestion>,
    featured: List<Company>,
    accountsRead: Boolean,
    accountsFailed: Boolean,
    loaded: Boolean,
    testMerchants: List<Company>,
    popular: List<Company>,
    events: List<Event>,
    refreshing: Boolean,
    opening: String?,
    token: String,
    pastedToken: Boolean,
    onUseToken: (String?) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (Account) -> Unit,
    onConnect: (companyId: String) -> Unit,
    onAddPayment: () -> Unit,
) {
  var settingsOpen by rememberSaveable { mutableStateOf(false) }
  // The user's accounts, and a row for each test merchant they haven't linked. Until accounts are
  // read, there's no telling which those are.
  val payments =
      if (accountsRead) recurringPayments(accounts, pinned = testMerchants) else emptyList()

  Column(Modifier.fillMaxSize().background(Brand.Page)) {
    AppHeader("Payments Hub") {
      IconButton(onClick = { settingsOpen = true }) {
        Icon(
            Icons.Gear,
            contentDescription = "Settings",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
      }
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.weight(1f),
    ) {
      Column(
          Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .navigationBarsPadding()
              .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 32.dp)
              .animateContentSize(),
          verticalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        Summary(
            total = if (accountsRead) monthlyTotal(payments) else null,
            enabled = token.isNotEmpty(),
            onAddPayment,
        )
        Recurring(
            payments, token.isEmpty(), accountsFailed, loaded, opening, onOpen, onConnect, onRetry)
        val forYou = forYouCards(suggestions, accounts, featured)
        // A card opens the user's account or a sign-in, so it needs the accounts too.
        if (accountsRead && forYou.isNotEmpty()) {
          JustForYou(forYou, opening) { card ->
            // A card opens its account's page, like a payment does, or the company's sign-in.
            val account = card.accountId?.let { id -> accounts.find { it.id == id } }
            if (account != null) onOpen(account) else card.companyId?.let(onConnect)
          }
        }
        if (popular.isNotEmpty()) {
          Column(
              Modifier.padding(top = 8.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SectionHeader("Popular subscriptions") {
              Text(
                  "View all",
                  Modifier.clickable(role = Role.Button, onClick = onAddPayment),
                  color = Brand.Green,
                  fontSize = 16.sp,
              )
            }
            MerchantGrid(popular, opening) { onConnect(it.id) }
          }
        }
      }
    }
  }

  if (settingsOpen) {
    SettingsSheet(
        token = token,
        pasted = pastedToken,
        events = events,
        onUseToken = {
          settingsOpen = false
          onUseToken(it)
        },
        onDismiss = { settingsOpen = false },
    )
  }
}

/**
 * This month's total, and the way to add a payment. The total is blank until accounts are read, so
 * a read that failed doesn't show as $0.00.
 */
@Composable
private fun Summary(total: BigDecimal?, enabled: Boolean, onAddPayment: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text("This month,", color = Brand.Ink, fontSize = 16.sp, lineHeight = 22.sp)
      Text(
          total?.let(::money) ?: " ",
          color = Brand.Ink,
          fontSize = 22.sp,
          lineHeight = 28.sp,
          fontWeight = FontWeight.Bold,
      )
    }
    Row(
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onAddPayment)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val color = if (enabled) Brand.Green else Brand.Chevron
      Text("Add a payment", color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium)
      Icon(
          Icons.PlusCircle,
          contentDescription = null,
          tint = color,
          modifier = Modifier.size(24.dp),
      )
    }
  }
}

/** The Recurring payments card: one row per account, with an aggregator's bills as one row. */
@Composable
private fun Recurring(
    payments: List<RecurringPayment>,
    noToken: Boolean,
    failed: Boolean,
    loaded: Boolean,
    opening: String?,
    onOpen: (Account) -> Unit,
    onConnect: (companyId: String) -> Unit,
    onRetry: () -> Unit,
) {
  Card {
    Text(
        if (payments.isEmpty()) "Recurring payments" else "Recurring payments • ${payments.size}",
        Modifier.padding(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = if (payments.isEmpty()) 0.dp else 4.dp,
        ),
        color = Brand.Ink,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
    )
    when {
      noToken -> Note("Tap the gear to paste a token, or set PUBLIC_TOKEN in Settings.kt.")
      failed -> {
        Note("Couldn't read your accounts. The activity log in Settings has the error.")
        Text(
            "Try again",
            Modifier.clickable(role = Role.Button, onClick = onRetry)
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
            color = Brand.Green,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
      }
      // Placeholders until the first read, so the empty state doesn't flash first.
      !loaded -> LoadingRows()
      payments.isEmpty() ->
          Note("Nothing yet. Add a payment, or pick one of the popular subscriptions below.")
      else -> CardRows(payments) { PaymentRow(it, opening, onOpen, onConnect) }
    }
  }
}

@Composable
private fun Note(text: String) {
  Text(
      text,
      Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 18.dp),
      color = Brand.Secondary,
      fontSize = 15.sp,
      lineHeight = 21.sp,
  )
}

/**
 * One row of Recurring payments: the company, the payment's date or state, and the amount. A
 * connected account opens its page. A row to link opens the company's sign-in in Transact.
 */
@Composable
private fun PaymentRow(
    payment: RecurringPayment,
    opening: String?,
    onOpen: (Account) -> Unit,
    onConnect: (companyId: String) -> Unit,
) {
  val account = payment.account
  val processing = account?.processing == true
  val busy = processing || opening == payment.companyId
  AccountRow(
      payment.name,
      payment.branding,
      modifier =
          if (account != null && account.isConnected) {
            Modifier.clickable { onOpen(account) }
          } else {
            Modifier.clickable(enabled = opening == null && !processing, role = Role.Button) {
              onConnect(payment.companyId)
            }
          },
      subtitle = {
        when {
          processing -> Subtitle("In progress", Brand.Warning)
          account?.isDisconnected == true -> Subtitle("Disconnected", Brand.Danger)
          payment.needsLink -> Subtitle("Not linked")
          payment.paused -> Subtitle("Paused", Brand.Warning)
          // "Jan 5 · Visa ••1111": the bill's date and the card that pays it.
          payment.dueDate != null ->
              Subtitle(listOfNotNull(monthDay(payment.dueDate), payment.card).joinToString(" · "))
          payment.noBillLine != null -> Subtitle(payment.noBillLine)
        }
      },
  ) {
    if (busy) {
      Spinner(if (processing) "In progress" else "Opening")
    } else if (payment.needsLink) {
      LinkPill()
    } else {
      Row(verticalAlignment = Alignment.CenterVertically) {
        payment.amount?.let {
          Text(money(it), color = Brand.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(Modifier.size(8.dp))
        }
        Chevron()
      }
    }
  }
}

/** Cards that scroll sideways, edge to edge. */
@Composable
private fun JustForYou(cards: List<ForYouCard>, opening: String?, onOpen: (ForYouCard) -> Unit) {
  Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
        "Just for you",
        color = Brand.Ink,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
    )
    Row(
        // The page's side padding moves inside the row, so the cards scroll to the screen's edge.
        Modifier.layout { measurable, constraints ->
              val inset = 16.dp.roundToPx()
              val placeable =
                  measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + inset * 2))
              layout(constraints.maxWidth, placeable.height) { placeable.place(-inset, 0) }
            }
            .horizontalScroll(rememberScrollState())
            // Every card as tall as the tallest.
            .height(IntrinsicSize.Max)
            // Room for the cards' shadow.
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      cards.forEach { card ->
        val busy = card.accountId == null && opening == card.companyId
        ForYouCardView(card, busy, enabled = opening == null) { onOpen(card) }
      }
    }
  }
}

/** One Just for you card: the company's logo on pale green, then what the card offers. */
@Composable
private fun ForYouCardView(card: ForYouCard, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
  Surface(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.width(228.dp).fillMaxHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color.White,
      shadowElevation = 1.dp,
  ) {
    Column {
      Row(
          Modifier.fillMaxWidth()
              .background(Brand.GreenTint)
              .padding(horizontal = 16.dp, vertical = 20.dp)) {
            CompanyLogo(card.name, card.branding, 44.dp)
          }
      Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Text(
            card.title,
            color = Brand.Ink,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        card.description?.takeIf { it.isNotEmpty() }?.let {
          Text(
              it,
              Modifier.padding(top = 6.dp),
              color = Brand.Secondary,
              fontSize = 15.sp,
              lineHeight = 20.sp,
          )
        }
        Spacer(Modifier.height(16.dp))
        if (busy) {
          Spinner("Opening")
        } else {
          Text(card.cta, color = Brand.Green, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
      }
    }
  }
}

/** What a row that needs linking shows in place of its amount. The whole row is the button. */
@Composable
private fun LinkPill() {
  Text(
      "Link",
      Modifier.background(Brand.Green, CircleShape).padding(horizontal = 18.dp, vertical = 7.dp),
      color = Color.White,
      fontSize = 15.sp,
      fontWeight = FontWeight.Medium,
  )
}

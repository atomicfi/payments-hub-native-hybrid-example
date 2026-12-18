package financial.atomic.examples.paymentshub

import financial.atomic.transact.api.Account
import financial.atomic.transact.api.Branding
import financial.atomic.transact.api.Company
import financial.atomic.transact.api.PaymentMethod
import financial.atomic.transact.api.Suggestion
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Text the screens show, worded as the web Payments Hub words it.

fun money(amount: BigDecimal): String = NumberFormat.getCurrencyInstance(Locale.US).format(amount)

fun monthDay(date: Date): String = SimpleDateFormat("MMM d", Locale.US).format(date)

/**
 * One row of Recurring payments: an account, or for an aggregator, all it bills for. A test
 * merchant the user hasn't linked has a row with no [account].
 */
class RecurringPayment(
    val account: Account?,
    /** The company the user signs in to, to link this row. */
    val companyId: String,
    val name: String,
    val branding: Branding?,
    /** What's due, or null when there's no bill. */
    val amount: BigDecimal?,
    /** The part of [amount] that's charged this calendar month, for the dashboard's total. */
    val thisMonth: BigDecimal,
    val dueDate: Date?,
    val paused: Boolean,
    /** "Basic plan. No bill due.", for a bill with no amount or date. */
    val noBillLine: String?,
    /** The card the bill is paid with, as "Visa ••1111". */
    val card: String?,
) {
  /**
   * True when the user has to sign in before this row is a payment: there's no account yet, it
   * never finished connecting, or its connection broke.
   */
  val needsLink: Boolean
    get() = account == null || (!account.isConnected && !account.processing)
}

/**
 * The accounts as Recurring payments rows, soonest first, then rows with no date. Each of [pinned]
 * without an account gets a row too, so the user can link it.
 */
fun recurringPayments(
    accounts: List<Account>,
    pinned: List<Company> = emptyList(),
): List<RecurringPayment> {
  val linked = accounts.map { it.company.id }.toSet()
  val unlinked =
      pinned
          .filter { it.id !in linked }
          .map {
            RecurringPayment(
                account = null,
                companyId = it.id,
                name = it.name,
                branding = it.branding,
                amount = null,
                thisMonth = BigDecimal.ZERO,
                dueDate = null,
                paused = false,
                noBillLine = null,
                card = null,
            )
          }
  return (accounts.map(::recurringPayment) + unlinked)
      .sortedWith(compareBy({ it.dueDate ?: Date(Long.MAX_VALUE) }, { it.name }))
}

private fun recurringPayment(account: Account): RecurringPayment =
    if (account.isAggregator) {
      val expenses = account.dashboardExpenses
      val billed = expenses.filter { !it.isPaused && !it.hasNoBill }
      // The bill that's due first. One with no date comes last.
      val next = billed.minWithOrNull(compareBy(nullsLast()) { it.dueDate })
      RecurringPayment(
          account = account,
          companyId = account.company.id,
          name = account.company.name,
          branding = account.company.branding,
          amount = billed.takeIf { it.isNotEmpty() }?.sumOf { it.amount },
          thisMonth = billed.filter { it.isChargedThisMonth }.sumOf { it.amount },
          dueDate = next?.dueDate,
          paused = expenses.isNotEmpty() && expenses.all { it.isPaused },
          noBillLine = if (billed.isEmpty()) "No bill due." else null,
          card = cardLabel(next?.paymentMethod),
      )
    } else {
      // An account with one bill of its own, or none yet.
      val expense = account.expenses.firstOrNull()
      val billed = expense?.takeIf { !it.hasNoBill }
      RecurringPayment(
          account = account,
          companyId = account.company.id,
          name = account.company.name,
          branding = account.company.branding,
          amount = billed?.amount,
          thisMonth = billed?.takeIf { it.isChargedThisMonth }?.amount ?: BigDecimal.ZERO,
          dueDate = billed?.dueDate,
          paused = expense?.isPaused == true,
          noBillLine = expense?.takeIf { it.hasNoBill }?.let(::noBillLine),
          card = cardLabel(expense?.paymentMethod),
      )
    }

/**
 * "Visa ••1111": the card's brand and last four digits. A payment method doesn't say who issued
 * the card.
 */
fun cardLabel(method: PaymentMethod?): String? {
  if (method == null) return null
  val lastFour = method.lastFour
  if (!lastFour.isNullOrEmpty()) {
    return "${method.brand ?: if (method.type == "card") "Card" else "Account"} ••$lastFour"
  }
  return method.description?.takeIf { it.isNotEmpty() }
}

/** A Just for you card. It opens an account's page, or a company's sign-in. */
class ForYouCard(
    val id: String,
    val title: String,
    val description: String?,
    /** The button's text, such as "Check it out". */
    val cta: String,
    /** The company whose logo the card shows. */
    val name: String,
    val branding: Branding?,
    /** The account whose page the card opens. Null opens [companyId]'s sign-in instead. */
    val accountId: String?,
    val companyId: String?,
)

/** One of the app's own Just for you cards, about the company named [company]. */
class FeaturedCard(val company: String, val title: String, val description: String)

/** The app's own Just for you cards. */
val FeaturedCards =
    listOf(
        FeaturedCard(
            "Google",
            "Find hidden subscriptions inside Google",
            "Apps and services billed through Google, one by one.",
        ),
        FeaturedCard(
            "Amazon",
            "See inside your Amazon orders",
            "Every order, Subscribe & Save and Prime, line by line.",
        ),
    )

/**
 * Just for you: Atomic's suggestions first, then the app's own cards for the [featured] companies.
 * One of those opens the user's account with the company, or its sign-in when there's none. A
 * company a suggestion already covers gets no card of the app's.
 */
fun forYouCards(
    suggestions: List<Suggestion>,
    accounts: List<Account>,
    featured: List<Company>,
): List<ForYouCard> {
  val fromAtomic =
      suggestions.mapNotNull { suggestion ->
        // A suggestion can name its company and its account in separate references.
        val references = suggestion.references
        val accountRef =
            references.mapNotNull { it.account }.firstOrNull { it.isConnected != false }
        val referenced = accountRef?.let { ref -> accounts.find { it.id == ref.id } }
        val company = references.firstNotNullOfOrNull { it.company } ?: referenced?.company
        val companyId =
            company?.id
                ?: references.firstNotNullOfOrNull { it.account?.companyId }
                ?: suggestion.action.bill?.companyId
        // With no account named, the card opens the one the user already has with the company.
        val accountId =
            accountRef?.id ?: accounts.find { it.company.id == companyId && it.isConnected }?.id
        // A suggestion with nothing to open has no card.
        if (accountId == null && companyId == null) return@mapNotNull null
        ForYouCard(
            id = suggestion.identifier,
            title = suggestion.text.listTitle,
            description = suggestion.text.listDescription,
            cta = suggestion.text.cta,
            name = company?.name ?: suggestion.text.listTitle,
            branding = company?.branding,
            accountId = accountId,
            companyId = companyId,
        )
      }
  val covered = fromAtomic.mapNotNull { it.companyId }.toSet()
  val written =
      FeaturedCards.mapNotNull { card ->
        val company = featured.find { it.name == card.company } ?: return@mapNotNull null
        if (company.id in covered) return@mapNotNull null
        val account = accounts.find { it.company.id == company.id && it.isConnected }
        ForYouCard(
            id = "featured-${company.id}",
            title = card.title,
            description = card.description,
            cta = "Check it out",
            name = company.name,
            branding = company.branding,
            accountId = account?.id,
            companyId = company.id,
        )
      }
  return fromAtomic + written
}

/**
 * The total under "This month,": what the rows are charged this calendar month, leaving out paused
 * and unlinked ones.
 */
fun monthlyTotal(payments: List<RecurringPayment>): BigDecimal =
    payments.filter { !it.paused && !it.needsLink }.sumOf { it.thisMonth }

/** "Now", "4 min" or "2 hr", for the activity log. */
fun ago(time: Long, now: Long): String {
  val minutes = (now - time) / 60_000
  return when {
    minutes < 1 -> "Now"
    minutes < 60 -> "$minutes min"
    else -> "${minutes / 60} hr"
  }
}

private fun daysFromToday(date: Date): Int {
  fun startOfDay(millis: Long) =
      Calendar.getInstance()
          .apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
          }
          .timeInMillis
  val days = (startOfDay(date.time) - startOfDay(System.currentTimeMillis())) / 86_400_000.0
  return days.roundToInt()
}

private fun isThisMonth(date: Date): Boolean {
  val then = Calendar.getInstance().apply { time = date }
  val now = Calendar.getInstance()
  return then[Calendar.YEAR] == now[Calendar.YEAR] && then[Calendar.MONTH] == now[Calendar.MONTH]
}

/** "Basic plan. No bill due.", for an expense with no amount or due date. */
fun noBillLine(expense: Account.Expense): String =
    expense.plans?.firstOrNull()?.description?.let { "$it plan. No bill due." } ?: "No bill due."

/** An expense with nothing to pay yet, which shows its plan instead of $0.00. */
val Account.Expense.hasNoBill: Boolean
  get() = amount.signum() == 0 && dueDate == null

val Account.Expense.isPaused: Boolean
  get() = plans?.firstOrNull()?.status == "paused"

/**
 * True for a bill charged in the current calendar month: a monthly bill, whatever its next date, or
 * any other bill whose next date is this month. A yearly bill counts only in the month it's due.
 */
val Account.Expense.isChargedThisMonth: Boolean
  get() = billingCycle.equals("monthly", ignoreCase = true) || dueDate?.let(::isThisMonth) == true

/**
 * An account whose row adds up its bills under its own name. It has more than one bill, or its bill
 * is for another company, such as a channel billed through an app store. The web Payments Hub
 * totals an account with several expenses the same way.
 */
val Account.isAggregator: Boolean
  get() = expenses.size > 1 || expenses.any { it.company != null && it.company?.id != company.id }

/**
 * An aggregator's bills that the dashboard adds up. Like the web, it leaves out a bill dated more
 * than a year from today. A bill with no date stays in.
 */
val Account.dashboardExpenses: List<Account.Expense>
  get() = expenses.filter { it.dueDate?.let { due -> abs(daysFromToday(due)) < 365 } ?: true }

/**
 * True once a sign-in finishes. An account is `initial` before that, such as when the user closed
 * Transact during sign-in, and `disconnected` when a connection it had stops working.
 */
val Account.isConnected: Boolean
  get() = connectionStatus == "connected"

val Account.isDisconnected: Boolean
  get() = connectionStatus == "disconnected"

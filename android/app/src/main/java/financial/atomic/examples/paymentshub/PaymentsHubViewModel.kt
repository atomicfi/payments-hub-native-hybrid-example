package financial.atomic.examples.paymentshub

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import financial.atomic.transact.Config
import financial.atomic.transact.Config.TaskStatusUpdate.TaskStatus
import financial.atomic.transact.TransactResponse
import financial.atomic.transact.TransactSession
import financial.atomic.transact.api.Account
import financial.atomic.transact.api.Company
import financial.atomic.transact.api.Suggestion
import financial.atomic.transact.api.TransactApiException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

/** https://docs.atomicfi.com/paylink/guides/test-merchants#available-test-merchants */
private val TestMerchantNames = listOf("Mocky Subscription", "Mocky Aggregator", "Mocky Shopping")

/** A line in the activity log, and when it happened. */
class Event(val text: String, val time: Long = System.currentTimeMillis())

/** A search's query, and the companies it found, or null if it failed. */
class SearchResults(val query: String, val companies: List<Company>?)

/**
 * A Payments Hub that starts in your own screens, built on [TransactSession]. The app lists the
 * user's accounts itself, and Transact shows an account's page on a screen pushed over that list,
 * where the user pauses, cancels or changes a plan.
 *
 * Guide: https://docs.atomicfi.com/products/manage/implementation
 */
class PaymentsHubViewModel(application: Application) : AndroidViewModel(application) {
  private val prefs = application.getSharedPreferences("payments-hub", Context.MODE_PRIVATE)

  /** A token pasted in Settings. It replaces [PUBLIC_TOKEN] until the user switches back. */
  var pastedToken by mutableStateOf(prefs.getString(PASTED_TOKEN, null))
    private set

  /** The token the session uses. */
  val token: String
    get() = pastedToken ?: PUBLIC_TOKEN

  /**
   * Step 1: one session for the token. Keep it: the page it prepares is reused by each push.
   * [Settings.kt](Settings.kt) holds the token and, for testing against a local Transact, its URLs.
   */
  private var session = makeSession(token)

  /**
   * Sign-ins use a session of their own, so the deeplink each one sets stays off the session that
   * prepares account pages.
   */
  private var connectSession = makeSession(token)

  /** Atomic's test merchants, which Recurring payments always lists, linked or not. */
  var testMerchants by mutableStateOf<List<Company>>(emptyList())
    private set

  /** The companies of the app's own Just for you cards, as found in Atomic's catalog. */
  var featured by mutableStateOf<List<Company>>(emptyList())
    private set

  /** The start of the company catalog, for Popular subscriptions. */
  private var catalog by mutableStateOf<List<Company>>(emptyList())

  /**
   * Popular subscriptions: the first eight of the catalog, leaving out the test merchants, which
   * Recurring payments lists.
   */
  val popular: List<Company>
    get() = catalog.filter { it.name !in TestMerchantNames }.take(8)

  /** The latest search's results, with the query they answer. */
  var searchResults by mutableStateOf<SearchResults?>(null)
    private set

  var accounts by mutableStateOf<List<Account>>(emptyList())
    private set

  /**
   * False until accounts have been read for this token. Until then the dashboard can't tell an
   * account the user hasn't linked from one it hasn't read.
   */
  var accountsRead by mutableStateOf(false)
    private set

  /**
   * True when reading accounts failed and none have been read yet, so the dashboard shows the error
   * in their place.
   */
  var accountsFailed by mutableStateOf(false)
    private set

  /** Atomic's suggestions for the user, which head Just for you. */
  var suggestions by mutableStateOf<List<Suggestion>>(emptyList())
    private set

  /** True while a refresh the user sees is reading accounts: a pull, or the read after Transact. */
  var refreshing by mutableStateOf(false)
    private set

  /** False until accounts have been read and the first read of test merchants comes back. */
  val loaded: Boolean
    get() = accountsRead && merchantsRead

  private var merchantsRead by mutableStateOf(false)

  /** True when a merchant read failed. The next [refresh] reads the merchants again. */
  private var merchantsFailed = false

  /** The company whose sign-in is opening, until Transact shows it. */
  var opening by mutableStateOf<String?>(null)
    private set

  /** True from presenting a sign-in until Transact closes. */
  var connecting by mutableStateOf(false)
    private set

  /** What the app has done, oldest first, for the activity log in Settings. */
  val events = mutableStateListOf<Event>()

  private var refreshJob: Job? = null
  private var searchJob: Job? = null
  private var merchantsJob: Job? = null

  init {
    start()
  }

  private fun start() {
    // Callbacks run on the main thread, for sign-ins and for the account pages pushed over the
    // list. Tasks can keep reporting after the user leaves an account's page.
    // https://docs.atomicfi.com/paylink/reference/transact-sdk#event-listeners
    listOf(session, connectSession).forEach {
      it.onTaskStatusUpdate = { update ->
        events += Event("${update.company.name}: ${update.status.name.lowercase()}")
        // A queued or processing task hasn't changed the account yet.
        if (update.status != TaskStatus.PROCESSING && update.status != TaskStatus.QUEUED) refresh()
      }
      it.onLaunch = { opening = null }
      it.onCompletion = { response ->
        events += Event(describe(response))
        closed()
      }
    }
    // Ends a sign-in that closed without onCompletion.
    connectSession.onCleanup = { if (connecting) closed() }
    if (token.isEmpty()) {
      events += Event("Tap the gear to paste a token, or set PUBLIC_TOKEN in Settings.kt")
      accountsRead = true
      merchantsRead = true
    } else {
      events += Event("Created a session")
      refresh()
      loadMerchants()
    }
  }

  /**
   * Step 2: prepare Payments Hub while the user looks at their accounts, so an account's page opens
   * without loading Transact first. The preparation lasts as long as [activity].
   */
  fun prewarm(activity: Activity) {
    if (token.isEmpty()) return
    session.prewarm(
        activity, Config.Scope.PAY_LINK, listOf(Config.Task(operation = Config.Product.MANAGE)))
  }

  /**
   * Step 3: read the user's accounts. Actions run in the background, so this polls while an account
   * is processing. Your server can listen for webhooks instead.
   *
   * https://docs.atomicfi.com/paylink/reference/api#accounts__get-accounts
   */
  fun refresh(showProgress: Boolean = false) {
    if (token.isEmpty()) return
    // A merchant read that failed gets another try.
    if (merchantsFailed) loadMerchants()
    val api = session.apiClient
    refreshJob?.cancel()
    refreshJob =
        viewModelScope.launch {
          refreshing = showProgress
          var failures = 0
          while (true) {
            try {
              accounts = api.getAccounts(hideDisabledActions = true)
              accountsRead = true
              accountsFailed = false
              failures = 0
              // Suggestions only add cards to Just for you, so the dashboard carries on without
              // them.
              try {
                suggestions = api.getSuggestions(hideDisabledActions = true)
              } catch (_: TransactApiException) {}
            } catch (e: TransactApiException) {
              events += Event("Couldn't read accounts: ${e.describe()}")
              // The dashboard keeps accounts it has already read. With none, it shows the error
              // instead.
              accountsFailed = !accountsRead
              failures++
            }
            refreshing = false
            // Polls while an account is processing, and waits longer after each failed read.
            if (accounts.none { it.processing } && failures == 0) return@launch
            if (failures > 3) return@launch
            delay(5.seconds * (1 shl failures))
          }
        }
  }

  /**
   * Reads accounts again after the first read failed. The dashboard shows its placeholders until
   * this read answers.
   */
  fun retry() {
    accountsFailed = false
    refresh()
  }

  /**
   * Step 4: open an account's page in Transact, on a screen pushed over the list. The user takes
   * actions there, and Transact's own controls return to the list.
   */
  fun open(activity: Activity, account: Account) {
    session.push(
        activity, Config.Deeplink(step = Config.Deeplink.Step.ACCOUNT, accountId = account.id))
  }

  /**
   * Connect an account. Transact opens at the company's sign-in page, where the user signs in. With
   * Atomic's test merchants, sign in as `test-good`.
   *
   * https://docs.atomicfi.com/paylink/guides/connect-accounts
   */
  fun connect(activity: Activity, companyId: String) {
    if (connecting) return
    // The tapped merchant shows progress until Transact is on screen.
    opening = companyId
    connecting = true
    connectSession.config.deeplink =
        Config.Deeplink(step = Config.Deeplink.Step.LOGIN_COMPANY, companyId = companyId)
    // A sheet over the dashboard. Account pages, by contrast, push full screen.
    connectSession.present(
        activity,
        Config.Scope.PAY_LINK,
        listOf(Config.Task(product = Config.Product.PRESENT)),
        Config.PresentationStyle.FORM_SHEET,
    )
  }

  /**
   * Find a company to connect, by search. Before the user types, the connect screen offers
   * [popular].
   *
   * https://docs.atomicfi.com/paylink/reference/api#company__company-search
   */
  fun search(query: String) {
    val api = session.apiClient
    // Cancels the last search, so its response can't replace this one's.
    searchJob?.cancel()
    searchJob =
        viewModelScope.launch {
          val companies =
              try {
                api.searchCompanies(query, scopes = listOf("pay-link"))
              } catch (e: TransactApiException) {
                events += Event("Couldn't search companies: ${e.describe()}")
                null
              }
          searchResults = SearchResults(query, companies)
        }
  }

  /**
   * Reads the test merchants, for Recurring payments, the start of the catalog, for Popular
   * subscriptions, and the companies of the app's own Just for you cards.
   *
   * https://docs.atomicfi.com/paylink/reference/api#company__company-search
   */
  private fun loadMerchants() {
    val api = session.apiClient
    merchantsFailed = false
    merchantsJob =
        viewModelScope.launch {
          var failed = false
          // In a supervisorScope, a failed read only throws where it's awaited. Without one it
          // also fails this coroutine, and the uncaught exception crashes the app.
          supervisorScope {
            val tests = async { api.searchCompanies("Mocky", scopes = listOf("pay-link")) }
            // More than eight, so there are eight left once the test merchants are left out.
            val page = async { api.getCompanies(limit = 12) }
            try {
              val found = tests.await()
              testMerchants =
                  TestMerchantNames.mapNotNull { name -> found.find { it.name == name } }
            } catch (e: TransactApiException) {
              events += Event("Couldn't find the test merchants: ${e.describe()}")
              failed = true
            }
            try {
              catalog = page.await().companies
            } catch (e: TransactApiException) {
              events += Event("Couldn't read the company catalog: ${e.describe()}")
              failed = true
            }
          }
          merchantsRead = true
          // Just for you can wait, so these come after the dashboard has what it needs. A company
          // an earlier read found isn't looked up again.
          for (name in FeaturedCards.map { it.company }) {
            if (featured.any { it.name == name }) continue
            try {
              val matches = api.searchCompanies(name, scopes = listOf("pay-link"))
              matches.find { it.name == name }?.let { featured += it }
            } catch (e: TransactApiException) {
              events += Event("Couldn't find $name: ${e.describe()}")
              failed = true
            }
          }
          merchantsFailed = failed
        }
  }

  /**
   * Switches to [newToken], or back to [PUBLIC_TOKEN] when it's null, and starts over with a
   * session for it. A pasted token is kept on this device.
   */
  fun useToken(activity: Activity, newToken: String?) {
    val pasted = newToken?.trim()?.takeIf { it.isNotEmpty() && it != PUBLIC_TOKEN }
    // Putting null removes the key.
    prefs.edit().putString(PASTED_TOKEN, pasted).apply()
    pastedToken = pasted
    // The old sessions stop reporting to this screen.
    listOf(session, connectSession).forEach {
      it.onTaskStatusUpdate = null
      it.onLaunch = null
      it.onCompletion = null
      it.onCleanup = null
    }
    refreshJob?.cancel()
    searchJob?.cancel()
    merchantsJob?.cancel()
    accounts = emptyList()
    suggestions = emptyList()
    testMerchants = emptyList()
    featured = emptyList()
    catalog = emptyList()
    searchResults = null
    accountsRead = false
    accountsFailed = false
    merchantsRead = false
    merchantsFailed = false
    refreshing = false
    opening = null
    connecting = false
    events.clear()
    session = makeSession(token)
    connectSession = makeSession(token)
    start()
    prewarm(activity)
  }

  /** Transact closed. Reads accounts where the user can see it, since they've likely changed. */
  private fun closed() {
    connecting = false
    opening = null
    refresh(showProgress = true)
  }

  private fun describe(response: TransactResponse): String =
      when (response) {
        is TransactResponse.Finished -> "Finished task ${response.taskId}"
        // Back from an account's page closes Transact without a reason.
        is TransactResponse.Closed ->
            response.reason?.takeUnless { it == "unknown" }?.let { "Closed: $it" }
                ?: "Back from Transact"
        is TransactResponse.Error -> "Transact error: ${response.errorCode}"
      }

  private fun TransactApiException.describe(): String =
      if (this is TransactApiException.Http) "HTTP $statusCode ${serverMessage.orEmpty()}"
      else message.orEmpty()
}

private const val PASTED_TOKEN = "pastedToken"

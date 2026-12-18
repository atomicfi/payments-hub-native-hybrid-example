package financial.atomic.examples.paymentshub

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import financial.atomic.examples.paymentshub.ui.Brand
import financial.atomic.examples.paymentshub.ui.BrandTheme

class MainActivity : ComponentActivity() {
  private val viewModel: PaymentsHubViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Light status bar icons, over each screen's green header.
    enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
    // Payments Hub loads while the user reads their accounts, so the first account opens quickly.
    viewModel.prewarm(this)
    setContent { BrandTheme { PaymentsHubApp(viewModel, this) } }
  }

  override fun onRestart() {
    super.onRestart()
    // Back from an account's page in Transact, where the user may have changed it.
    viewModel.refresh(showProgress = true)
  }
}

private enum class Screen {
  Accounts,
  Connect,
}

@Composable
private fun PaymentsHubApp(viewModel: PaymentsHubViewModel, activity: Activity) {
  var screen by rememberSaveable { mutableStateOf(Screen.Accounts) }
  BackHandler(enabled = screen == Screen.Connect) { screen = Screen.Accounts }

  // Connecting from the connect screen stays there until Transact closes, then shows the dashboard.
  var connectingFromConnect by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(viewModel.connecting) {
    if (viewModel.connecting) {
      connectingFromConnect = screen == Screen.Connect
    } else if (connectingFromConnect) {
      connectingFromConnect = false
      screen = Screen.Accounts
    }
  }

  AnimatedContent(
      targetState = screen,
      modifier = Modifier.fillMaxSize().background(Brand.Page),
      // The new screen fades in over the old one, sliding from the side it comes from.
      transitionSpec = {
        val from = if (targetState > initialState) 1 else -1
        fadeIn(tween(250)) + slideInHorizontally(tween(300)) { from * it / 8 } togetherWith
            ExitTransition.KeepUntilTransitionsFinished
      },
      label = "Screen",
  ) { target ->
    when (target) {
      Screen.Accounts ->
          AccountsScreen(
              accounts = viewModel.accounts,
              suggestions = viewModel.suggestions,
              featured = viewModel.featured,
              accountsRead = viewModel.accountsRead,
              accountsFailed = viewModel.accountsFailed,
              loaded = viewModel.loaded,
              testMerchants = viewModel.testMerchants,
              popular = viewModel.popular,
              events = viewModel.events,
              refreshing = viewModel.refreshing,
              opening = viewModel.opening,
              token = viewModel.token,
              pastedToken = viewModel.pastedToken != null,
              onUseToken = { viewModel.useToken(activity, it) },
              onRefresh = { viewModel.refresh(showProgress = true) },
              onRetry = viewModel::retry,
              onOpen = { viewModel.open(activity, it) },
              onConnect = { viewModel.connect(activity, it) },
              onAddPayment = { screen = Screen.Connect },
          )
      Screen.Connect ->
          ConnectScreen(
              popular = viewModel.popular,
              searchResults = viewModel.searchResults,
              accounts = viewModel.accounts,
              opening = viewModel.opening,
              onBack = { screen = Screen.Accounts },
              onSearch = viewModel::search,
              onConnect = { viewModel.connect(activity, it.id) },
          )
    }
  }
}

package financial.atomic.examples.paymentshub

import financial.atomic.transact.Config
import financial.atomic.transact.TransactSession

/**
 * The public token your server gets from `POST /access-token`. Replace this with your token, or set
 * `atomic.publicToken` in `android/local.properties`. The token's `identifier` is the user whose
 * accounts the app shows. A token pasted in Settings, behind the dashboard's gear, replaces this
 * one until you switch back.
 *
 * Never put your API key or secret in an app. https://docs.atomicfi.com/reference/api#access-token
 */
val PUBLIC_TOKEN: String = BuildConfig.ATOMIC_PUBLIC_TOKEN

/**
 * Builds the session, with Transact in the app's look: its green on Transact's buttons, in light
 * mode like the app's own screens. The SDK picks sandbox or production from the token. To test against a Transact
 * you run yourself, set `atomic.transactUrl` and `atomic.apiUrl` in `local.properties`.
 */
fun makeSession(token: String): TransactSession {
  val session =
      if (BuildConfig.ATOMIC_TRANSACT_URL.isEmpty()) TransactSession(token)
      else
          TransactSession(
              token,
              Config.Environment.CUSTOM,
              environmentURL = BuildConfig.ATOMIC_TRANSACT_URL,
              apiURL = BuildConfig.ATOMIC_API_URL,
          )
  session.config.theme = Config.Theme(brandColor = "#038203", dark = false)
  return session
}

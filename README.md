# Payments Hub examples

Two sample apps, one for Android and one for iOS, that build Atomic's Payments Hub into an app's own screens with the Transact SDK. Each app draws a dashboard in its own screens: this month's total, the user's recurring payments, cards just for them, and popular subscriptions to add. Tapping a payment opens that account's Payments Hub page in Transact, where the user can pause, cancel or change a plan. Transact opens like any other screen in the app, and Back returns to the dashboard.

There's no backend. The app uses a public token that you paste in.

## What the apps do

1. Create a `TransactSession` with the public token, and theme it with the app's green (`brandColor` `#038203`) in light mode, so Transact's own buttons match the app.
2. Call `prewarm` while the user reads their accounts, so Transact has already loaded when they tap one.
3. Read the accounts and Atomic's suggestions with the session's `apiClient`.
4. Open an account's page in Transact: `session.push` on Android, `TransactDestination` in a SwiftUI `NavigationStack` on iOS.
5. Connect one of Atomic's test merchants, so there's an account to open. Its sign-in opens as a sheet over the dashboard: `FORM_SHEET` on Android, `.formSheet` on iOS. An account's page, by contrast, opens full screen.

The Android code is in [`android/app/src/main/java/financial/atomic/examples/paymentshub`](android/app/src/main/java/financial/atomic/examples/paymentshub), with the SDK calls in `PaymentsHubViewModel.kt`. The iOS code is in [`ios/PaymentsHub`](ios/PaymentsHub), with the SDK calls in `PaymentsHubModel.swift` and the `TransactDestination` in `AccountsView.swift`.

## SDK versions

| Platform | Package | Version |
| --- | --- | --- |
| Android | `financial.atomic:transact` from Maven Central | 3.29.0 |
| iOS | `AtomicTransact` from [`atomicfi/atomic-transact-ios`](https://github.com/atomicfi/atomic-transact-ios), through Swift Package Manager | 3.39.0 |

These are the first releases with `push`, `TransactDestination` and `prewarm`. Older versions don't build these apps.

## Get a public token

Your server creates the token with `POST /access-token`, using your API key and secret. Never put the key or secret in the app.

```sh
curl -X POST https://sandbox-api.atomicfi.com/access-token \
  -H 'Content-Type: application/json' \
  -H "x-api-key: $ATOMIC_API_KEY" \
  -H "x-api-secret: $ATOMIC_API_SECRET" \
  -d '{"identifier": "payments-hub-user-1"}'
```

Use `https://api.atomicfi.com` for production keys. The `identifier` is the user whose accounts the app shows. To start over with no accounts, create a token with a new identifier. Tokens expire, so create a new one if Transact reports an expired session.

Then give the app the token, in code or on screen:

- **In code, Android:** set `atomic.publicToken=<token>` in `android/local.properties`, or replace `PUBLIC_TOKEN` in `Settings.kt`.
- **In code, iOS:** set `codeToken` in `ios/PaymentsHub/Settings.swift`.
- **On screen, both apps:** tap the gear at the top right of the dashboard and paste a token under **Public token**. The app starts a new session for it and keeps it on the device, in place of the token in code, until you tap **Use the token in Settings.kt** (**Settings.swift** on iOS) in the same place. This is the quickest way to try another user without rebuilding.

There's no environment to set. A sandbox token starts with `test-`, and both SDKs use the sandbox API for it.

The same Settings sheet lists the test merchants and credentials, and an activity log of what the app has done.

## Test merchants

**Recurring payments** always lists **Mocky Subscription**, **Mocky Aggregator** and **Mocky Shopping**. One the user hasn't linked reads **Not linked** and has a **Link** button, which opens its sign-in in Transact. Sign in with any password and one of these usernames:

| Username | The account starts |
| --- | --- |
| `test-good` | subscribed |
| `test-pending-cancel` | cancelling at the end of the period |
| `test-cancelled` | cancelled |
| `test-pending-pause` | pausing at the end of the period |
| `test-paused` | paused |
| `test-auth-expired`, `test-system-unavailable`, `test-unexpected-response`, `test-action-failed` | failing, for testing errors |

Then tap the payment under **Recurring payments** and try **Pause** or **Cancel**. More detail: https://docs.atomicfi.com/paylink/guides/test-merchants

## Run the Android app

You need JDK 17 and the Android SDK with API 36.

```sh
cd android
./gradlew :app:installDebug
```

Or open `android` in Android Studio and run `app`.

## Run the iOS app

You need Xcode 26.1 or later.

1. Open `ios/PaymentsHub.xcodeproj`. Xcode fetches the SDK package.
2. Choose your team under **Signing & Capabilities**.
3. Run the **PaymentsHub** scheme.

From the command line:

```sh
cd ios
xcodebuild -project PaymentsHub.xcodeproj -scheme PaymentsHub \
  -destination 'platform=iOS Simulator,name=iPhone 17' build
```

## How the two platforms differ

- On iOS, the account's page is pushed onto the app's own `NavigationStack`. On Android, the SDK opens it as a new activity, which is how an Android app pushes a screen. On both, Transact's own close and back buttons leave the page, and the app adds no back button of its own. Android's system Back also goes to Transact.
- Leaving an account's page with Transact's **Return to …** closes Transact and its page. On Android, the SDK then prepares another page in the background. On iOS, the app calls `prewarm` again from the session's `onCleanup`. Either way, the next account opens as quickly as the first.
- An aggregator, such as Mocky Aggregator, shows as one row under **Recurring payments**, with the total of the bills it pays. Its page lists those subscriptions and their actions. **This month** adds up the bills charged this calendar month: every monthly bill, and any other bill, such as a yearly one, that's due this month. It leaves out paused bills and accounts not linked yet.
- Each payment's date is followed by the card that pays it, such as **Jan 5 · Visa ••1111**. A payment method has the card's brand and last four digits, but not who issued it.
- **Just for you** starts with Atomic's suggestions from `getSuggestions`. Atomic has none for the test users, so each app adds cards of its own: hidden subscriptions inside **Apple** on iOS, or **Google** on Android, and **Amazon** orders. A card opens the user's account with that company, or the company's sign-in if they have none. Transact has no page of just Amazon orders yet, so the Amazon card opens the account's own page.
- The iOS app starts from a UIKit scene delegate, in `PaymentsHubApp.swift`, so that its root controller can set the status bar: light over the green header, dark over Transact's white page. SwiftUI can't set it while a screen hides the navigation bar. The Android app sets light status bar icons when it turns on edge-to-edge.

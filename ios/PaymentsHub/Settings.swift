import AtomicTransact
import Foundation

enum Settings {
    /// The public token your server gets from `POST /access-token`. Replace the empty string with your
    /// token. The token's `identifier` is the user whose accounts the app shows. A token pasted in
    /// Settings, behind the dashboard's gear, replaces this one until you switch back.
    ///
    /// Never put your API key or secret in an app. https://docs.atomicfi.com/reference/api#access-token
    static let codeToken = ""

    /// A token pasted in Settings, kept for this install. In the Simulator you can also set it:
    /// `xcrun simctl spawn booted defaults write financial.atomic.examples.paymentshub atomic.publicToken <token>`
    static var pastedToken: String? {
        get { local(pastedTokenKey) }
        set { UserDefaults.standard.set(newValue, forKey: pastedTokenKey) }
    }

    /// The token the app uses: a pasted one, or ``codeToken``.
    static var publicToken: String { pastedToken ?? codeToken }

    /// Leave this as `.production`: the SDK uses sandbox for a sandbox token, one that starts with
    /// `test-`, whatever this says. To test against a Transact you run yourself, use a production
    /// token with `.custom(transactPath: "http://localhost:4545", apiPath: "https://api.atomicfi.com")`.
    /// A sandbox token ignores `.custom` too, and opens hosted Transact.
    static let environment: TransactEnvironment = {
        if let transact = local("atomic.transactUrl"), let api = local("atomic.apiUrl") {
            return .custom(transactPath: transact, apiPath: api)
        }
        return .production
    }()

    /// A session for `token`, with Transact in the app's look: its green on Transact's buttons, in
    /// light mode like the app's own screens.
    @MainActor static func makeSession(_ token: String) -> TransactSession {
        let session = TransactSession(publicToken: token, environment: environment)
        session.config.theme = AtomicConfig.Theme(brandColor: "#038203", overlayColor: nil, dark: .light)
        return session
    }

    private static let pastedTokenKey = "atomic.publicToken"

    /// A value set for this install, so testing doesn't need it in the source.
    private static func local(_ key: String) -> String? {
        UserDefaults.standard.string(forKey: key).flatMap { $0.isEmpty ? nil : $0 }
    }
}

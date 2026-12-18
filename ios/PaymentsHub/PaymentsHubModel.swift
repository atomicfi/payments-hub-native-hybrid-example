import AtomicTransact
import Observation
import UIKit

/// https://docs.atomicfi.com/paylink/guides/test-merchants#available-test-merchants
private let testMerchantNames = ["Mocky Subscription", "Mocky Aggregator", "Mocky Shopping"]

/// A line in the activity log, and when it happened.
struct Event: Identifiable {
    let id = UUID()
    let text: String
    var time = Date()
}

/// A search's query, and the companies it found, or nil if it failed.
struct SearchResults {
    let query: String
    let companies: [TransactAPI.Company]?
}

/// A Payments Hub that starts in your own screens, built on ``TransactSession``. The app lists the
/// user's accounts itself, and Transact shows an account's page in the app's navigation stack, where
/// the user pauses, cancels or changes a plan.
///
/// Guide: https://docs.atomicfi.com/products/manage/implementation
@MainActor @Observable
final class PaymentsHubModel {
    /// The token the session uses: one pasted in Settings, or ``Settings/codeToken``.
    private(set) var token = Settings.publicToken
    /// Whether ``token`` was pasted in the app.
    private(set) var tokenPasted = Settings.pastedToken != nil

    /// Step 1: one session for the token. Keep it: the page it prepares is reused by each destination.
    private(set) var session: TransactSession
    /// Sign-ins use a session of their own, so the deeplink each one sets stays off the session that
    /// prepares account pages.
    @ObservationIgnored private var connectSession: TransactSession

    private(set) var accounts: [TransactAPI.Account] = []
    /// False until accounts have been read for this token. Until then the dashboard can't tell an
    /// account the user hasn't linked from one it hasn't read.
    private(set) var accountsRead = false
    /// True when reading accounts failed and none have been read yet, so the dashboard shows the
    /// error in their place.
    private(set) var accountsFailed = false
    /// Atomic's suggestions for the user, which head Just for you.
    private(set) var suggestions: [TransactAPI.Suggestion] = []
    /// Atomic's test merchants, which Recurring payments always lists, linked or not.
    private(set) var testMerchants: [TransactAPI.Company] = []
    /// The companies of the app's own Just for you cards, as found in Atomic's catalog.
    private(set) var featured: [TransactAPI.Company] = []
    /// The first companies in Atomic's catalog, for Popular subscriptions.
    private(set) var catalog: [TransactAPI.Company] = []
    /// The latest search's results, with the query they answer.
    private(set) var searchResults: SearchResults?
    /// The company whose sign-in is opening, until Transact shows it.
    private(set) var opening: String?
    /// True from presenting a sign-in until Transact closes.
    private(set) var connecting = false
    /// What the app has done, oldest first, for the activity log in Settings.
    private(set) var events: [Event] = []

    private var merchantsRead = false
    /// True when a merchant read failed. The next ``refresh()`` reads the merchants again.
    private var merchantsFailed = false
    /// False until accounts have been read and the first read of test merchants comes back.
    var loaded: Bool { accountsRead && merchantsRead }

    /// Popular subscriptions: the first eight of the catalog, leaving out the test merchants, which
    /// Recurring payments lists.
    var popular: [TransactAPI.Company] {
        Array(catalog.filter { !testMerchantNames.contains($0.name) }.prefix(8))
    }

    @ObservationIgnored private var refreshTask: Task<Void, Never>?
    @ObservationIgnored private var searchTask: Task<Void, Never>?
    @ObservationIgnored private var merchantsTask: Task<Void, Never>?

    init() {
        session = Settings.makeSession(Settings.publicToken)
        connectSession = Settings.makeSession(Settings.publicToken)
        start()
    }

    private func start() {
        // Callbacks run on the main thread, for sign-ins and for account pages. Tasks can keep
        // reporting after the user leaves an account's page.
        // https://docs.atomicfi.com/paylink/reference/transact-sdk#event-listeners
        for each in [session, connectSession] {
            each.onTaskStatusUpdate = { [weak self] update in
                self?.events.append(Event(text: "\(update.company.name): \(update.status.rawValue)"))
                if update.status != .processing && update.status != .queued { self?.refresh() }
            }
            each.onLaunch = { [weak self] in self?.opening = nil }
            each.onCompletion = { [weak self] response in
                self?.events.append(Event(text: describe(response)))
                self?.closed()
            }
        }
        // Ends a sign-in that closed without onCompletion.
        connectSession.onCleanup = { [weak self] in if self?.connecting == true { self?.closed() } }
        // Transact's Close tears down an account page's web view, and the prepared page with it.
        // Back keeps it. Prepare another, so the next account opens as fast as the first.
        session.onCleanup = { [weak self] in Task { self?.prewarm() } }

        if token.isEmpty {
            events.append(Event(text: "Tap the gear to paste a token, or set codeToken in Settings.swift"))
            accountsRead = true
            merchantsRead = true
        }
        else {
            events.append(Event(text: "Created a session"))
            refresh()
            loadMerchants()
        }
    }

    /// Step 2: prepare Payments Hub while the user looks at their accounts, so an account's page
    /// opens without loading Transact first.
    func prewarm() {
        guard !token.isEmpty else { return }
        session.prewarm(scope: .payLink, tasks: [.init(operation: .manage)])
    }

    /// Step 3: read the user's accounts. Actions run in the background, so this polls while an
    /// account is processing. Your server can listen for webhooks instead.
    ///
    /// https://docs.atomicfi.com/paylink/reference/api#accounts__get-accounts
    func refresh() {
        guard !token.isEmpty else { return }
        // A merchant read that failed gets another try.
        if merchantsFailed { loadMerchants() }
        refreshTask?.cancel()
        refreshTask = Task { [weak self] in
            var failures = 0
            while let self, !Task.isCancelled {
                if await read() { failures = 0 } else { failures += 1 }
                if !accounts.contains(where: \.processing) && failures == 0 { return }
                if failures > 3 { return }
                try? await Task.sleep(for: .seconds(5 * (1 << failures)))
            }
        }
    }

    /// Reads accounts once, for pull to refresh, then polls as ``refresh()`` does. Merchant reads that
    /// failed run again too.
    func refreshNow() async {
        guard !token.isEmpty else { return }
        refreshTask?.cancel()
        _ = await read()
        refresh()
    }

    /// Reads accounts again after the first read failed. The dashboard shows its placeholder until
    /// this read answers.
    func retry() {
        accountsFailed = false
        refresh()
    }

    private func read() async -> Bool {
        do {
            let read = try await session.apiClient.getAccounts(hideDisabledActions: true)
            // A cancelled read is for an older refresh or another token, so it changes nothing.
            guard !Task.isCancelled else { return false }
            accounts = read
            accountsRead = true
            accountsFailed = false
            // Suggestions only add cards to Just for you, so the dashboard carries on without them.
            if let found = try? await session.apiClient.getSuggestions(hideDisabledActions: true) { suggestions = found }
            return true
        }
        catch {
            guard !Task.isCancelled else { return false }
            events.append(Event(text: "Couldn't read accounts: \(describe(error))"))
            // The dashboard keeps accounts it has already read. With none, it shows the error instead.
            accountsFailed = !accountsRead
            return false
        }
    }

    /// Connect an account. Transact opens at the company's sign-in page, where the user signs in.
    /// With Atomic's test merchants, sign in as `test-good`.
    ///
    /// https://docs.atomicfi.com/paylink/guides/connect-accounts
    func connect(companyId: String) {
        guard !connecting, let source = UIApplication.shared.topViewController else { return }
        // The tapped merchant shows progress until Transact is on screen.
        opening = companyId
        connecting = true
        connectSession.config.deeplink = .step(.loginCompany(companyId: companyId))
        // A sheet over the dashboard. Account pages, by contrast, push full screen.
        connectSession.present(from: source, presentationStyle: .formSheet, scope: .payLink, tasks: [.init(product: .present)])
    }

    /// Find a company to connect, by search.
    ///
    /// https://docs.atomicfi.com/paylink/reference/api#company__company-search
    func search(_ query: String) {
        searchTask?.cancel()
        searchTask = Task { [weak self] in
            guard let self else { return }
            do {
                let companies = try await session.apiClient.searchCompanies(query: query, scopes: ["pay-link"])
                guard !Task.isCancelled else { return }
                searchResults = SearchResults(query: query, companies: companies)
            }
            catch {
                guard !Task.isCancelled else { return }
                events.append(Event(text: "Couldn't search companies: \(describe(error))"))
                searchResults = SearchResults(query: query, companies: nil)
            }
        }
    }

    /// Reads the test merchants, for Recurring payments, the start of the catalog, for Popular
    /// subscriptions, and the companies of the app's own Just for you cards.
    ///
    /// https://docs.atomicfi.com/paylink/reference/api#company__company-search
    private func loadMerchants() {
        let api = session.apiClient
        merchantsFailed = false
        // A token switch cancels this, and what a cancelled read found is for the old session.
        merchantsTask = Task {
            var failed = false
            async let tests = api.searchCompanies(query: "Mocky", scopes: ["pay-link"])
            // More than eight, so there are eight left once the test merchants are left out.
            async let page = api.getCompanies(limit: 12)
            do {
                let found = try await tests
                guard !Task.isCancelled else { return }
                testMerchants = testMerchantNames.compactMap { name in found.first { $0.name == name } }
            }
            catch {
                guard !Task.isCancelled else { return }
                events.append(Event(text: "Couldn't find the test merchants: \(describe(error))"))
                failed = true
            }
            do {
                let companies = try await page.companies
                guard !Task.isCancelled else { return }
                catalog = companies
            }
            catch {
                guard !Task.isCancelled else { return }
                events.append(Event(text: "Couldn't read the company catalog: \(describe(error))"))
                failed = true
            }
            merchantsRead = true
            // Just for you can wait, so these come after the dashboard has what it needs. A company
            // an earlier read found isn't looked up again.
            for name in featuredCards.map(\.company) where !featured.contains(where: { $0.name == name }) {
                do {
                    let matches = try await api.searchCompanies(query: name, scopes: ["pay-link"])
                    guard !Task.isCancelled else { return }
                    if let company = matches.first(where: { $0.name == name }) { featured.append(company) }
                }
                catch {
                    guard !Task.isCancelled else { return }
                    events.append(Event(text: "Couldn't find \(name): \(describe(error))"))
                    failed = true
                }
            }
            merchantsFailed = failed
        }
    }

    /// Switches to `newToken`, or back to ``Settings/codeToken`` when it's nil, and starts over with
    /// a session for it. A pasted token is kept for this install.
    func useToken(_ newToken: String?) {
        let pasted = newToken?.trimmingCharacters(in: .whitespacesAndNewlines)
        Settings.pastedToken = pasted.flatMap { $0.isEmpty || $0 == Settings.codeToken ? nil : $0 }
        token = Settings.publicToken
        tokenPasted = Settings.pastedToken != nil
        // The old sessions stop reporting to this screen.
        for each in [session, connectSession] {
            each.onTaskStatusUpdate = nil
            each.onLaunch = nil
            each.onCompletion = nil
            each.onCleanup = nil
        }
        refreshTask?.cancel()
        searchTask?.cancel()
        merchantsTask?.cancel()
        accounts = []
        suggestions = []
        testMerchants = []
        featured = []
        catalog = []
        searchResults = nil
        accountsRead = false
        accountsFailed = false
        merchantsRead = false
        merchantsFailed = false
        opening = nil
        connecting = false
        events = []
        session = Settings.makeSession(token)
        connectSession = Settings.makeSession(token)
        start()
        prewarm()
    }

    /// Transact closed. Reads accounts, since they've likely changed.
    private func closed() {
        connecting = false
        opening = nil
        refresh()
    }
}

private func describe(_ response: TransactResponse) -> String {
    switch response {
    case .finished(let data): return "Finished task \(data.taskId ?? "")"
    // Back from an account's page closes Transact without a reason.
    case .closed(let data): return data.reason.flatMap { $0 == "unknown" ? nil : "Closed: \($0)" } ?? "Back from Transact"
    case .error(let error): return "Transact error: \(error)"
    case .transactDismissed: return "Transact dismissed"
    }
}

/// What went wrong with a read, for the activity log: "HTTP 401 Invalid token", as the Android app
/// words it. The SDK's errors don't describe themselves, so `localizedDescription` gives only a number.
private func describe(_ error: any Error) -> String {
    switch error {
    case TransactAPI.TransactAPIError.httpError(let statusCode, let response):
        return ["HTTP \(statusCode)", response.message].compactMap(\.self).joined(separator: " ")
    case TransactAPI.TransactAPIError.networkError(let underlying):
        return underlying.localizedDescription
    case TransactAPI.TransactAPIError.decodingError(let underlying, _):
        // Without the response's body, which can be long.
        return ["Couldn't decode the response", underlying.map { "\($0)" }].compactMap(\.self).joined(separator: ": ")
    default:
        return "\(error)"
    }
}

extension UIApplication {
    /// The screen on top, to present Transact from.
    fileprivate var topViewController: UIViewController? {
        let window = connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows).first(where: \.isKeyWindow)
        var top = window?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}

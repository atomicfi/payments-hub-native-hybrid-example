import AtomicTransact
import Foundation

// Text the screens show, worded as the web Payments Hub words it.

private let usLocale = Locale(identifier: "en_US")

func money(_ amount: Decimal) -> String {
    amount.formatted(.currency(code: "USD").locale(usLocale))
}

func monthDay(_ date: Date) -> String {
    let formatter = DateFormatter()
    formatter.locale = usLocale
    formatter.dateFormat = "MMM d"
    return formatter.string(from: date)
}

/// A row of the dashboard's Recurring payments list: an account's bill, or an aggregator's bills added
/// up under its own name, such as Apple.
struct RecurringPayment: Identifiable {
    var id: String { account?.id ?? companyId }
    /// The user's account, or nil for a test merchant they haven't linked yet.
    let account: TransactAPI.Account?
    /// The company the user signs in to, to link this row.
    let companyId: String
    let name: String
    let branding: TransactAPI.Branding?
    /// What's due, or nil when there's no bill.
    let amount: Decimal?
    /// The part of ``amount`` that's charged this calendar month, for the dashboard's total.
    let thisMonth: Decimal
    let dueDate: Date?
    let paused: Bool
    /// "Basic plan. No bill due.", for a bill with no amount or date.
    let noBillLine: String?
    /// The card the bill is paid with, as "Visa ••1111".
    let card: String?

    /// True when the user has to sign in before this row is a payment: there's no account yet, it
    /// never finished connecting, or its connection broke.
    var needsLink: Bool {
        guard let account else { return true }
        return !account.isConnected && !account.processing
    }
}

/// The accounts as Recurring payments rows, soonest first, then rows with no date. Each of
/// `pinned` without an account gets a row too, so the user can link it.
func recurringPayments(_ accounts: [TransactAPI.Account], pinned: [TransactAPI.Company] = []) -> [RecurringPayment] {
    let linked = Set(accounts.map(\.company.id))
    let unlinked = pinned.filter { !linked.contains($0.id) }.map { company in
        RecurringPayment(
            account: nil, companyId: company.id, name: company.name, branding: company.branding,
            amount: nil, thisMonth: 0, dueDate: nil, paused: false, noBillLine: nil, card: nil)
    }
    return (accounts.map(row) + unlinked)
        .sorted { ($0.dueDate ?? .distantFuture, $0.name) < ($1.dueDate ?? .distantFuture, $1.name) }
}

private func row(_ account: TransactAPI.Account) -> RecurringPayment {
    if account.isAggregator {
        let expenses = account.dashboardExpenses
        let billed = expenses.filter { !$0.isPaused && !$0.hasNoBill }
        // The bill that's due first. One with no date comes last.
        let next = billed.min { ($0.dueDate ?? .distantFuture) < ($1.dueDate ?? .distantFuture) }
        return RecurringPayment(
            account: account,
            companyId: account.company.id,
            name: account.company.name,
            branding: account.company.branding,
            amount: billed.isEmpty ? nil : billed.reduce(0) { $0 + $1.amount },
            thisMonth: billed.filter(\.isChargedThisMonth).reduce(0) { $0 + $1.amount },
            dueDate: next?.dueDate,
            paused: !expenses.isEmpty && expenses.allSatisfy(\.isPaused),
            noBillLine: billed.isEmpty ? "No bill due." : nil,
            card: cardLabel(next?.paymentMethod))
    }
    // An account with one bill of its own, or none yet.
    let expense = account.expenses.first
    let billed = expense.flatMap { $0.hasNoBill ? nil : $0 }
    return RecurringPayment(
        account: account,
        companyId: account.company.id,
        name: account.company.name,
        branding: account.company.branding,
        amount: billed?.amount,
        thisMonth: billed.flatMap { $0.isChargedThisMonth ? $0.amount : nil } ?? 0,
        dueDate: billed?.dueDate,
        paused: expense?.isPaused ?? false,
        noBillLine: expense.flatMap { $0.hasNoBill ? $0.noBillLine : nil },
        card: cardLabel(expense?.paymentMethod))
}

/// "Visa ••1111": the card's brand and last four digits. A payment method doesn't say who issued the
/// card.
func cardLabel(_ method: TransactAPI.PaymentMethod?) -> String? {
    guard let method else { return nil }
    if let lastFour = method.lastFour, !lastFour.isEmpty {
        return "\(method.brand ?? (method.type == "card" ? "Card" : "Account")) ••\(lastFour)"
    }
    return method.description.flatMap { $0.isEmpty ? nil : $0 }
}

/// A Just for you card. It opens an account's page, or a company's sign-in.
struct ForYouCard: Identifiable {
    let id: String
    let title: String
    let description: String?
    /// The button's text, such as "Check it out".
    let cta: String
    /// The company whose logo the card shows.
    let name: String
    let branding: TransactAPI.Branding?
    /// The account whose page the card opens. Nil opens ``companyId``'s sign-in instead.
    let accountId: String?
    let companyId: String?
}

/// The app's own Just for you cards, under the name of the company each one is about.
let featuredCards: [(company: String, title: String, description: String)] = [
    ("Apple", "Find hidden subscriptions inside Apple", "Apps and services billed through Apple, one by one."),
    ("Amazon", "See inside your Amazon orders", "Every order, Subscribe & Save and Prime, line by line."),
]

/// Just for you: Atomic's suggestions first, then the app's own cards for the `featured` companies.
/// One of those opens the user's account with the company, or its sign-in when there's none. A
/// company a suggestion already covers gets no card of the app's.
func forYouCards(
    _ suggestions: [TransactAPI.Suggestion], _ accounts: [TransactAPI.Account], featured: [TransactAPI.Company]
) -> [ForYouCard] {
    let fromAtomic = suggestions.compactMap { suggestion -> ForYouCard? in
        // A suggestion can name its company and its account in separate references.
        let references = suggestion.references
        let accountRef = references.compactMap(\.account).first { $0.isConnected != false }
        let referenced = accountRef.flatMap { ref in accounts.first { $0.id == ref.id } }
        let company = references.compactMap(\.company).first ?? referenced?.company
        let companyId = company?.id
            ?? references.compactMap(\.account?.companyId).first
            ?? suggestion.action.bill?.companyId
        // With no account named, the card opens the one the user already has with the company.
        let accountId = accountRef?.id ?? accounts.first { $0.company.id == companyId && $0.isConnected }?.id
        // A suggestion with nothing to open has no card.
        guard accountId != nil || companyId != nil else { return nil }
        return ForYouCard(
            id: suggestion.identifier,
            title: suggestion.text.listTitle,
            description: suggestion.text.listDescription,
            cta: suggestion.text.cta,
            name: company?.name ?? suggestion.text.listTitle,
            branding: company?.branding,
            accountId: accountId,
            companyId: companyId)
    }
    let covered = Set(fromAtomic.compactMap(\.companyId))
    let written = featuredCards.compactMap { card -> ForYouCard? in
        guard let company = featured.first(where: { $0.name == card.company }), !covered.contains(company.id) else {
            return nil
        }
        let account = accounts.first { $0.company.id == company.id && $0.isConnected }
        return ForYouCard(
            id: "featured-\(company.id)", title: card.title, description: card.description, cta: "Check it out",
            name: company.name, branding: company.branding, accountId: account?.id, companyId: company.id)
    }
    return fromAtomic + written
}

/// The total under "This month,": what the rows are charged this calendar month, leaving out paused
/// and unlinked ones.
func monthlyTotal(_ payments: [RecurringPayment]) -> Decimal {
    payments.filter { !$0.paused && !$0.needsLink }.map(\.thisMonth).reduce(0, +)
}

/// "Now", "4 min" or "2 hr", for the activity log.
func ago(_ time: Date, now: Date) -> String {
    let minutes = Int(now.timeIntervalSince(time) / 60)
    if minutes < 1 { return "Now" }
    if minutes < 60 { return "\(minutes) min" }
    return "\(minutes / 60) hr"
}

private func daysFromToday(_ date: Date) -> Int {
    let calendar = Calendar.current
    return calendar.dateComponents([.day], from: calendar.startOfDay(for: .now), to: calendar.startOfDay(for: date)).day ?? 0
}

extension TransactAPI.Account.Expense {
    /// An expense with nothing to pay yet, which shows its plan instead of $0.00.
    var hasNoBill: Bool { amount == 0 && dueDate == nil }

    var isPaused: Bool { plans?.first?.status == "paused" }

    /// True for a bill charged in the current calendar month: a monthly bill, whatever its next date,
    /// or any other bill whose next date is this month. A yearly bill counts only in the month it's due.
    var isChargedThisMonth: Bool {
        if billingCycle?.lowercased() == "monthly" { return true }
        return dueDate.map { Calendar.current.isDate($0, equalTo: .now, toGranularity: .month) } ?? false
    }

    /// "Basic plan. No bill due.", for an expense with no amount or due date.
    var noBillLine: String { plans?.first.map { "\($0.description) plan. No bill due." } ?? "No bill due." }
}

extension TransactAPI.Account {
    /// True once a sign-in finishes. An account is `initial` before that, and `disconnected` when a
    /// connection it had stops working.
    var isConnected: Bool { connectionStatus == "connected" }

    var isDisconnected: Bool { connectionStatus == "disconnected" }

    /// An account whose row adds up its bills under its own name. It has more than one bill, or its
    /// bill is for another company, such as a channel billed through an app store. The web Payments Hub
    /// totals an account with several expenses the same way.
    var isAggregator: Bool {
        expenses.count > 1 || expenses.contains { $0.company.map { $0.id != company.id } ?? false }
    }

    /// An aggregator's bills that the dashboard adds up. Like the web, it leaves out a bill dated more
    /// than a year from today. A bill with no date stays in.
    var dashboardExpenses: [Expense] {
        expenses.filter { expense in expense.dueDate.map { abs(daysFromToday($0)) < 365 } ?? true }
    }
}

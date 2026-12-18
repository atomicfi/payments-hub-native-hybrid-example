import AtomicTransact
import SwiftUI

/// The screens the dashboard pushes besides an account's page.
enum Route: Hashable {
    case connect
}

/// The dashboard: this month's total, the user's recurring payments, cards just
/// for them and popular subscriptions to add. Tapping a payment opens its account's page in Transact
/// (step 4).
struct AccountsView: View {
    @State private var model = PaymentsHubModel()
    @State private var settingsOpen = false

    var body: some View {
        // The user's accounts, and a row for each test merchant they haven't linked. Until accounts
        // are read, there's no telling which those are.
        let payments = model.accountsRead ? recurringPayments(model.accounts, pinned: model.testMerchants) : []
        let forYou = forYouCards(model.suggestions, model.accounts, featured: model.featured)
        NavigationStack {
            VStack(spacing: 0) {
                AppHeader(title: "Payments Hub") {
                    Button {
                        settingsOpen = true
                    } label: {
                        Image(systemName: "gearshape").font(.system(size: 22)).frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Settings")
                }
                ScrollView {
                    VStack(alignment: .leading, spacing: 24) {
                        summary(payments)
                        recurring(payments)
                        // A card opens the user's account or a sign-in, so it needs the accounts too.
                        if model.accountsRead && !forYou.isEmpty { justForYou(forYou) }
                        if !model.popular.isEmpty { popular }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 24)
                    .padding(.bottom, 32)
                }
                .refreshable { await model.refreshNow() }
            }
            .background(Brand.page)
            .toolbar(.hidden, for: .navigationBar)
            .statusBarStyle(.lightContent)
            .sheet(isPresented: $settingsOpen) { SettingsSheet(model: model) }
            .navigationDestination(for: AtomicConfig.Deeplink.self) { deeplink in
                TransactDestination(session: model.session, deeplink: deeplink)
                    // Transact's own controls leave an account's page.
                    .toolbar(.hidden, for: .navigationBar)
                    .navigationBarBackButtonHidden()
                    // Dark icons over Transact's white page.
                    .statusBarStyle(.darkContent)
                    // Back from an account's page, where the user may have changed it.
                    .onDisappear { model.refresh() }
            }
            .navigationDestination(for: Route.self) { _ in ConnectView(model: model) }
        }
        .task { model.prewarm() }
    }

    /// This month's total, and the way to add a payment.
    private func summary(_ payments: [RecurringPayment]) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 0) {
                Text("This month,").appFont(16)
                // Blank until accounts are read, so a read that failed doesn't show as $0.00.
                Text(model.accountsRead ? money(monthlyTotal(payments)) : " ").appFont(22, .bold)
            }
            .foregroundStyle(Brand.ink)
            Spacer(minLength: 12)
            NavigationLink(value: Route.connect) {
                HStack(spacing: 8) {
                    Text("Add a payment").appFont(16, .medium)
                    Image(systemName: "plus.circle").font(.system(size: 22, weight: .light))
                }
                .foregroundStyle(Brand.green)
            }
            .disabled(model.token.isEmpty)
        }
    }

    private func recurring(_ payments: [RecurringPayment]) -> some View {
        Card {
            Text(payments.isEmpty ? "Recurring payments" : "Recurring payments • \(payments.count)")
                .appFont(18, .bold)
                .foregroundStyle(Brand.ink)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.top, 16)
                .padding(.bottom, payments.isEmpty ? 0 : 4)
            if model.token.isEmpty {
                note("Tap the gear to paste a token, or set codeToken in Settings.swift.")
            }
            else if model.accountsFailed {
                note("Couldn't read your accounts. The activity log in Settings has the error.")
                Button("Try again") { model.retry() }
                    .appFont(16, .medium)
                    .foregroundStyle(Brand.green)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 18)
            }
            else if !model.loaded {
                // A placeholder until the first read, so the empty state doesn't flash first.
                ProgressView().tint(Brand.green).padding(32)
            }
            else if payments.isEmpty {
                note("Nothing yet. Add a payment, or pick one of the popular subscriptions below.")
            }
            else {
                CardRows(items: payments) { row($0) }
            }
        }
    }

    private func note(_ text: String) -> some View {
        Text(text)
            .appFont(15)
            .foregroundStyle(Brand.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.top, 6)
            .padding(.bottom, 18)
    }

    /// A connected account opens its page. A row to link opens the company's sign-in in Transact.
    @ViewBuilder private func row(_ payment: RecurringPayment) -> some View {
        if let account = payment.account, account.isConnected {
            NavigationLink(value: AtomicConfig.Deeplink.step(.account(accountId: account.id))) {
                PaymentRow(payment: payment, busy: account.processing)
            }
            .buttonStyle(RowButtonStyle())
        }
        else {
            Button {
                model.connect(companyId: payment.companyId)
            } label: {
                PaymentRow(
                    payment: payment,
                    busy: payment.account?.processing == true || model.opening == payment.companyId)
            }
            .buttonStyle(RowButtonStyle())
            .disabled(model.opening != nil || payment.account?.processing == true)
        }
    }

    /// Cards that scroll sideways, edge to edge.
    private func justForYou(_ cards: [ForYouCard]) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Just for you").appFont(22, .bold).foregroundStyle(Brand.ink)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 12) {
                    ForEach(cards) { forYouCard($0) }
                }
                // Every card as tall as the tallest.
                .fixedSize(horizontal: false, vertical: true)
                .scrollTargetLayout()
                .padding(.horizontal, 16)
                // Room for the cards' shadow.
                .padding(.vertical, 4)
            }
            .scrollTargetBehavior(.viewAligned)
            .padding(.horizontal, -16)
            .padding(.vertical, -4)
        }
        .padding(.top, 8)
    }

    /// A card opens its account's page, like a payment does, or the company's sign-in.
    @ViewBuilder private func forYouCard(_ card: ForYouCard) -> some View {
        if let accountId = card.accountId {
            NavigationLink(value: AtomicConfig.Deeplink.step(.account(accountId: accountId))) {
                ForYouCardView(card: card, busy: false)
            }
            .buttonStyle(.plain)
        }
        else if let companyId = card.companyId {
            Button {
                model.connect(companyId: companyId)
            } label: {
                ForYouCardView(card: card, busy: model.opening == companyId)
            }
            .buttonStyle(.plain)
            .disabled(model.opening != nil)
        }
    }

    private var popular: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "Popular subscriptions") {
                NavigationLink(value: Route.connect) {
                    Text("View all").appFont(16).foregroundStyle(Brand.green)
                }
                .disabled(model.token.isEmpty)
            }
            MerchantGrid(companies: model.popular, opening: model.opening) { model.connect(companyId: $0.id) }
        }
        .padding(.top, 8)
    }
}

/// One row of Recurring payments: the company, the payment's date or state, and the amount.
private struct PaymentRow: View {
    let payment: RecurringPayment
    let busy: Bool

    var body: some View {
        AccountRow(name: payment.name, branding: payment.branding) {
            line
        } trailing: {
            if busy {
                Spinner()
            }
            else if payment.needsLink {
                LinkPill()
            }
            else {
                if let amount = payment.amount {
                    Text(money(amount)).appFont(16, .bold).foregroundStyle(Brand.ink)
                }
                Chevron()
            }
        }
    }

    @ViewBuilder private var line: some View {
        if let account = payment.account, account.processing {
            RowLine("In progress", Brand.warning)
        }
        else if let account = payment.account, account.isDisconnected {
            RowLine("Disconnected", Brand.danger)
        }
        else if payment.needsLink {
            RowLine("Not linked")
        }
        else if payment.paused {
            RowLine("Paused", Brand.warning)
        }
        else if let due = payment.dueDate {
            // "Jan 5 · Visa ••1111": the bill's date and the card that pays it.
            RowLine([monthDay(due), payment.card].compactMap(\.self).joined(separator: " · "))
        }
        else if let noBill = payment.noBillLine {
            RowLine(noBill)
        }
    }
}

/// One Just for you card: the company's logo on pale green, then what the card offers.
private struct ForYouCardView: View {
    let card: ForYouCard
    let busy: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            CompanyLogo(name: card.name, branding: card.branding, size: 44)
                .padding(.horizontal, 16)
                .padding(.vertical, 20)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Brand.greenTint)
            VStack(alignment: .leading, spacing: 0) {
                Text(card.title).appFont(18, .medium).foregroundStyle(Brand.ink)
                if let description = card.description, !description.isEmpty {
                    Text(description).appFont(15).foregroundStyle(Brand.secondary).padding(.top, 6)
                }
                Group {
                    if busy { Spinner() } else { Text(card.cta).appFont(16, .medium).foregroundStyle(Brand.green) }
                }
                .padding(.top, 16)
            }
            .multilineTextAlignment(.leading)
            .padding(.horizontal, 16)
            .padding(.top, 16)
            .padding(.bottom, 20)
        }
        .frame(width: 228)
        .frame(maxHeight: .infinity, alignment: .top)
        .background(.white)
        // Rounds the pale green band's top corners too.
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .shadow(color: .black.opacity(0.06), radius: 3, y: 1)
        .contentShape(RoundedRectangle(cornerRadius: 16))
    }
}

/// What a row that needs linking shows in place of its amount. The whole row is the button.
private struct LinkPill: View {
    var body: some View {
        Text("Link")
            .appFont(15, .medium)
            .foregroundStyle(.white)
            .padding(.horizontal, 18)
            .padding(.vertical, 7)
            .background(Brand.green, in: Capsule())
    }
}

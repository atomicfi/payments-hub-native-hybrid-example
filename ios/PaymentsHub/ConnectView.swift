import AtomicTransact
import SwiftUI

/// Finds a merchant to connect: popular subscriptions, or search results as you type. Connecting
/// stays here until Transact closes, then goes back to the dashboard.
struct ConnectView: View {
    let model: PaymentsHubModel

    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    private var trimmed: String { query.trimmingCharacters(in: .whitespaces) }

    var body: some View {
        VStack(spacing: 0) {
            AppHeader(title: "Add a payment", back: { dismiss() })
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    searchField
                    if !trimmed.isEmpty {
                        results
                    }
                    else if !model.popular.isEmpty {
                        VStack(alignment: .leading, spacing: 12) {
                            SectionHeader("Popular subscriptions")
                            MerchantGrid(companies: model.popular, opening: model.opening) { model.connect(companyId: $0.id) }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 24)
            }

            if !model.accounts.isEmpty { YourMerchants(accounts: model.accounts) }
        }
        .background(Brand.page)
        .toolbar(.hidden, for: .navigationBar)
        .statusBarStyle(.lightContent)
        // Searches once typing pauses.
        .task(id: trimmed) {
            guard !trimmed.isEmpty else { return }
            try? await Task.sleep(for: .milliseconds(300))
            guard !Task.isCancelled else { return }
            model.search(trimmed)
        }
        .onChange(of: model.connecting) { wasConnecting, connecting in
            if wasConnecting && !connecting { dismiss() }
        }
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Brand.tertiary)
            TextField("Search merchants", text: $query)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .foregroundStyle(Brand.ink)
        }
        .appFont(16)
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .background(.white, in: RoundedRectangle(cornerRadius: 12))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Brand.border))
    }

    @ViewBuilder private var results: some View {
        // Only results for the text in the field now.
        let found = model.searchResults.flatMap { $0.query == trimmed ? $0 : nil }
        if let companies = found?.companies, !companies.isEmpty {
            Card {
                CardRows(items: companies) { company in
                    Button {
                        model.connect(companyId: company.id)
                    } label: {
                        HStack(spacing: 13) {
                            CompanyLogo(name: company.name, branding: company.branding, size: 40)
                            Text(company.name).appFont(17).foregroundStyle(Brand.ink).lineLimit(1)
                            Spacer(minLength: 8)
                            if model.opening == company.id { Spinner() } else { Chevron() }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 14)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(RowButtonStyle())
                    .disabled(model.opening != nil)
                }
            }
        }
        else {
            Text(note(found)).appFont(15).foregroundStyle(Brand.secondary)
        }
    }

    /// What stands in for the results when there are none to list.
    private func note(_ found: SearchResults?) -> String {
        guard let found else { return "Searching…" }
        if found.companies == nil { return "Couldn't search merchants." }
        return "No merchants match “\(trimmed)”."
    }
}

/// The accounts the user has connected, as the web Payments Hub's drawer shows them.
private struct YourMerchants: View {
    let accounts: [TransactAPI.Account]

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Capsule().fill(Brand.border).frame(width: 36, height: 4).frame(maxWidth: .infinity)
            Text("Your merchants").appFont(16, .bold).foregroundStyle(Brand.ink)
            ScrollView {
                VStack(spacing: 12) {
                    ForEach(accounts) { account in
                        HStack(spacing: 12) {
                            CompanyLogo(name: account.company.name, branding: account.company.branding, size: 40)
                            Text(account.company.name).appFont(16).foregroundStyle(Brand.ink).lineLimit(1)
                            Spacer(minLength: 0)
                            status(account)
                        }
                    }
                }
            }
            .frame(maxHeight: 160)
            .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 24)
        .padding(.top, 12)
        .padding(.bottom, 24)
        .background {
            UnevenRoundedRectangle(topLeadingRadius: 20, topTrailingRadius: 20)
                .fill(.white)
                .shadow(color: .black.opacity(0.1), radius: 12)
                .ignoresSafeArea(edges: .bottom)
        }
    }

    @ViewBuilder private func status(_ account: TransactAPI.Account) -> some View {
        if account.processing {
            StatusBadge(text: "In progress", color: Brand.warning)
        }
        else if account.isConnected {
            StatusBadge(text: "Connected", color: Brand.success)
        }
        else if account.isDisconnected {
            StatusBadge(text: "Disconnected", color: Brand.danger)
        }
        else {
            StatusBadge(text: "Not connected", color: Brand.tertiary)
        }
    }
}

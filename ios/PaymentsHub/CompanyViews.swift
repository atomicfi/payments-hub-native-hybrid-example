import AtomicTransact
import SwiftUI

// Views of Atomic's companies: a logo, a row, and the grid of merchants to connect.

/// The company's logo on its background color, as the web Payments Hub draws it. Shows the initial
/// when there's no logo or it doesn't load.
struct CompanyLogo: View {
    let name: String
    let branding: TransactAPI.Branding?
    let size: CGFloat

    var body: some View {
        ZStack {
            Circle().fill(Color(css: branding?.logo?.backgroundColor) ?? Color(css: branding?.color) ?? Brand.green)
            if let url = branding?.logo?.url.flatMap(URL.init(string:)) {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFit().padding(size * 0.18)
                    }
                    else if phase.error != nil {
                        initial
                    }
                }
            }
            else {
                initial
            }
        }
        .frame(width: size, height: size)
    }

    private var initial: some View {
        Text(name.prefix(1).uppercased()).appFont(size * 0.4, .bold).foregroundStyle(.white)
    }
}

/// A company's row: its logo, name and a line under it, and what goes on the right.
struct AccountRow<Line: View, Trailing: View>: View {
    let name: String
    let branding: TransactAPI.Branding?
    @ViewBuilder var line: Line
    @ViewBuilder var trailing: Trailing

    var body: some View {
        HStack(spacing: 13) {
            CompanyLogo(name: name, branding: branding, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(name).appFont(17).foregroundStyle(Brand.ink).lineLimit(1)
                line
            }
            Spacer(minLength: 8)
            trailing
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .contentShape(Rectangle())
    }
}

/// Up to eight merchants in a grid of four columns, as Popular subscriptions shows them. Tapping one
/// connects it, and it spins until Transact opens.
struct MerchantGrid: View {
    let companies: [TransactAPI.Company]
    let opening: String?
    let onConnect: (TransactAPI.Company) -> Void

    var body: some View {
        Card(bordered: true) {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 0, alignment: .top), count: 4), spacing: 20) {
                ForEach(companies.prefix(8)) { company in
                    Button {
                        onConnect(company)
                    } label: {
                        VStack(spacing: 9) {
                            ZStack {
                                CompanyLogo(name: company.name, branding: company.branding, size: 46)
                                if opening == company.id { ProgressView().tint(.white) }
                            }
                            Text(company.name.uppercased())
                                .appFont(11)
                                .tracking(0.2)
                                .foregroundStyle(Brand.tertiary)
                                .multilineTextAlignment(.center)
                                .lineLimit(2)
                        }
                        .frame(maxWidth: .infinity)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .disabled(opening != nil)
                }
            }
            .padding(.horizontal, 7)
            .padding(.top, 20)
            .padding(.bottom, 22)
        }
    }
}

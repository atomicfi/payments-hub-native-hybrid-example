import SwiftUI

// The pieces the app's screens are built from: the header, cards, and what goes in a row.

/// The green bar at the top of each screen: a back button if `back` is set, the title in the middle
/// and `trailing` on the right. It reaches under the status bar. Screens hide the system navigation
/// bar for it, which on iOS 26 and later would draw the gradient flat and put glass behind the back
/// button.
struct AppHeader<Trailing: View>: View {
    let title: String
    var back: (() -> Void)? = nil
    @ViewBuilder var trailing: Trailing

    /// The design's bar below the status bar, in points: the gradient's 44, then 35 of its last
    /// color. The title and buttons sit in the middle of it.
    private let gradientHeight: CGFloat = 44
    private let bandHeight: CGFloat = 35

    var body: some View {
        row
            .frame(height: gradientHeight + bandHeight)
            .frame(maxWidth: .infinity)
            .foregroundStyle(.white)
            .background {
                VStack(spacing: 0) {
                    Brand.header
                    Brand.headerEnd.frame(height: bandHeight)
                }
                .ignoresSafeArea(edges: .top)
            }
    }

    private var row: some View {
        ZStack {
            Text(title)
                .appFont(16, .bold)
                .lineLimit(1)
                .padding(.horizontal, 56)
                .accessibilityAddTraits(.isHeader)
            HStack(spacing: 0) {
                if let back {
                    Button(action: back) {
                        Image(systemName: "chevron.left").font(.system(size: 20, weight: .medium)).frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Back")
                }
                Spacer(minLength: 0)
                trailing
            }
            .padding(.horizontal, 12)
        }
    }
}

extension AppHeader where Trailing == EmptyView {
    init(title: String, back: (() -> Void)? = nil) {
        self.init(title: title, back: back) { EmptyView() }
    }
}

/// A white card. `bordered` gives it a hairline, as the Popular subscriptions grid has; otherwise it
/// has a soft shadow, as the Recurring payments list has.
struct Card<Content: View>: View {
    var bordered = false
    @ViewBuilder var content: Content

    var body: some View {
        VStack(spacing: 0) { content }
            .frame(maxWidth: .infinity)
            .background(.white, in: RoundedRectangle(cornerRadius: 16))
            .overlay {
                if bordered { RoundedRectangle(cornerRadius: 16).stroke(Brand.border) }
            }
            .shadow(color: .black.opacity(bordered ? 0 : 0.06), radius: 3, y: 1)
    }
}

/// Puts a hairline between the rows of a ``Card``.
struct CardRows<Item: Identifiable, Row: View>: View {
    let items: [Item]
    @ViewBuilder let row: (Item) -> Row

    var body: some View {
        ForEach(items) { item in
            if item.id != items.first?.id { Rectangle().fill(Brand.separator).frame(height: 1) }
            row(item)
        }
    }
}

/// A section's title. A trailing link sits at the end of a hairline, as Popular subscriptions' View
/// all does.
struct SectionHeader<Trailing: View>: View {
    let title: String
    /// Nil for a title with nothing after it.
    private let trailing: Trailing?

    init(title: String, @ViewBuilder trailing: () -> Trailing) {
        self.title = title
        self.trailing = trailing()
    }

    var body: some View {
        HStack(spacing: 12) {
            Text(title).appFont(20).foregroundStyle(Brand.ink).lineLimit(1).layoutPriority(1)
            if let trailing {
                Rectangle().fill(Brand.border).frame(height: 1)
                trailing
            }
            else {
                Spacer(minLength: 0)
            }
        }
    }
}

extension SectionHeader where Trailing == EmptyView {
    init(_ title: String) {
        self.title = title
        trailing = nil
    }
}

/// A colored label with a dot.
struct StatusBadge: View {
    let text: String
    let color: Color

    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(color).frame(width: 6, height: 6)
            Text(text).appFont(12, .medium)
        }
        .foregroundStyle(color)
        .padding(.horizontal, 10)
        .padding(.vertical, 3)
        .background(color.opacity(0.12), in: Capsule())
    }
}

struct Spinner: View {
    var body: some View {
        ProgressView().tint(Brand.green)
    }
}

struct Chevron: View {
    var body: some View {
        Image(systemName: "chevron.right").font(.system(size: 14, weight: .medium)).foregroundStyle(Brand.chevron)
    }
}

/// The line under a row's name.
struct RowLine: View {
    let text: String
    let color: Color

    init(_ text: String, _ color: Color = Brand.secondary) {
        self.text = text
        self.color = color
    }

    var body: some View {
        Text(text).appFont(14).foregroundStyle(color).lineLimit(1)
    }
}

/// Greys a row while it's pressed.
struct RowButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.background(configuration.isPressed ? Brand.page : .clear)
    }
}

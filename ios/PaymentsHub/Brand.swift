import SwiftUI

// The app's colors, the same as the Android example's.

enum Brand {
    /// Text.
    static let ink = Color(hex: 0x0B0E1E)
    /// A row's second line, such as a payment's date.
    static let secondary = Color(hex: 0x555555)
    /// Captions under logos.
    static let tertiary = Color(hex: 0x6F737D)
    static let chevron = Color(hex: 0x9DA1AB)
    /// Links and icons.
    static let green = Color(hex: 0x038203)
    static let page = Color(hex: 0xF2F2F2)
    /// The pale green behind a Just for you card's logo.
    static let greenTint = Color(hex: 0xEEF6EA)
    static let separator = Color(hex: 0xEEF0F3)
    static let border = Color(hex: 0xDCDEE3)
    static let warning = Color(hex: 0xB25E09)
    static let danger = Color(hex: 0xC2324A)
    static let success = Color(hex: 0x1E7F4F)

    /// The green bar at the top of each screen, from under the status bar to the foot of the title
    /// row. The band below the row is `headerEnd`, the gradient's last color.
    static let header = LinearGradient(
        colors: [Color(hex: 0x62AE41), headerEnd], startPoint: .top, endPoint: .bottom)
    static let headerEnd = Color(hex: 0x398022)
}

extension View {
    /// The system font, `size` points at the default text size. Like the system's text styles, it
    /// grows and shrinks with the user's text size setting, such as Larger Text.
    func appFont(_ size: CGFloat, _ weight: Font.Weight = .regular) -> some View {
        modifier(AppFont(size: size, weight: weight))
    }
}

private struct AppFont: ViewModifier {
    /// `Font.system(size:)` alone stays the same size whatever the text size setting, so the size
    /// scales with `.body` here.
    @ScaledMetric private var size: CGFloat
    let weight: Font.Weight

    init(size: CGFloat, weight: Font.Weight) {
        _size = ScaledMetric(wrappedValue: size, relativeTo: .body)
        self.weight = weight
    }

    func body(content: Content) -> some View {
        content.font(.system(size: size, weight: weight))
    }
}

extension Color {
    init(hex: UInt32) {
        self.init(
            .sRGB, red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
    }

    /// A CSS color such as `#1A1A2E`, or nil.
    init?(css: String?) {
        guard let css, css.hasPrefix("#"), css.count == 7, let value = UInt32(css.dropFirst(), radix: 16) else { return nil }
        self.init(hex: value)
    }
}

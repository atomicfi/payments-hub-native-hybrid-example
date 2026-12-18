import SwiftUI

/// What the gear opens: the token the app uses, Atomic's test credentials, and what the app has done.
/// They're for trying the example, so they stay off the app's own screens. A pasted token lets you try another
/// user without rebuilding.
struct SettingsSheet: View {
    let model: PaymentsHubModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 28) {
                HStack {
                    Text("Settings").appFont(22, .bold).foregroundStyle(Brand.ink)
                    Spacer()
                    Button("Done") { dismiss() }.appFont(16, .medium).foregroundStyle(Brand.green)
                }
                section("Public token") { TokenSection(model: model) }
                section("Test merchants and credentials") { TestCredentials() }
                if !model.events.isEmpty {
                    section("Activity") { Card(bordered: true) { ActivityLog(events: model.events) } }
                }
            }
            .padding(24)
        }
        .background(Brand.page)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title).appFont(18, .bold).foregroundStyle(Brand.ink)
            content()
        }
    }
}

/// Where the token came from, and a field to paste another.
private struct TokenSection: View {
    let model: PaymentsHubModel
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(source).appFont(15).foregroundStyle(Brand.secondary)
            if !model.token.isEmpty {
                Text(masked(model.token))
                    .font(.system(size: 13, design: .monospaced))
                    .foregroundStyle(Brand.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(.white, in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Brand.border))
            }
            HStack(spacing: 10) {
                TextField("Paste a public token", text: $text)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .appFont(15)
                PasteButton(payloadType: String.self) { strings in
                    text = strings.first ?? ""
                }
                .buttonBorderShape(.capsule)
                .labelStyle(.titleOnly)
                .tint(Brand.green)
            }
            .padding(.leading, 16)
            .padding(.trailing, 8)
            .padding(.vertical, 8)
            .background(.white, in: RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Brand.border))

            Button {
                model.useToken(text)
                dismiss()
            } label: {
                Text("Use this token").appFont(16, .bold).frame(maxWidth: .infinity, minHeight: 48)
            }
            .buttonStyle(.borderedProminent)
            .buttonBorderShape(.capsule)
            .tint(Brand.green)
            .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

            if model.tokenPasted {
                Button {
                    model.useToken(nil)
                    dismiss()
                } label: {
                    Text(Settings.codeToken.isEmpty ? "Remove the pasted token" : "Use the token in Settings.swift")
                        .appFont(16, .bold)
                        .frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
                .tint(Brand.ink)
            }

            Text("Your server creates tokens with POST /access-token. A new token starts a new session, and a pasted one stays on this device.")
                .appFont(13)
                .foregroundStyle(Brand.secondary)
        }
    }

    private var source: String {
        if model.token.isEmpty { return "There's no token yet. Paste one, or set codeToken in Settings.swift." }
        if model.tokenPasted { return "Pasted in this app. It replaces the token in Settings.swift until you switch back." }
        return "From Settings.swift."
    }
}

/// Which test merchant to pick and what to sign in as.
private struct TestCredentials: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(
                "**Mocky Subscription** (one monthly plan), **Mocky Aggregator** (subscriptions billed through an app store) or **Mocky Shopping** (orders plus a subscription)."
            )
            Text(
                "Sign in as `test-good` with any password. Other usernames set a starting state: `test-pending-cancel`, `test-cancelled`, `test-pending-pause`, `test-paused`, or a failure such as `test-action-failed`."
            )
            Text(
                "On a real merchant that uses TrueAuth, type `test-good` with no password and wait a moment. It runs as Mocky Subscription under that merchant's name."
            )
            Text("[All test merchants and credentials](https://docs.atomicfi.com/paylink/guides/test-merchants#available-test-merchants)")
                .appFont(14, .bold)
        }
        .appFont(14)
        .foregroundStyle(Brand.ink)
        .tint(Brand.green)
        .fixedSize(horizontal: false, vertical: true)
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.white, in: RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Brand.border))
    }
}

/// The activity log as a timeline, newest first.
private struct ActivityLog: View {
    let events: [Event]

    var body: some View {
        // Ticks so "Now" turns into minutes.
        TimelineView(.periodic(from: .now, by: 30)) { context in
            let newest = Array(events.reversed())
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(newest.enumerated()), id: \.element.id) { index, event in
                    let last = index == newest.count - 1
                    HStack(alignment: .top, spacing: 12) {
                        Circle()
                            .fill(index == 0 ? Brand.green : Brand.chevron)
                            .frame(width: 10, height: 10)
                            .padding(.top, 5)
                        Text(event.text).appFont(14).foregroundStyle(Brand.ink)
                        Spacer(minLength: 0)
                        Text(ago(event.time, now: context.date)).appFont(12).foregroundStyle(Brand.tertiary)
                    }
                    .padding(.bottom, last ? 0 : 14)
                    // The line that joins the dots.
                    .background(alignment: .topLeading) {
                        if newest.count > 1 {
                            Rectangle()
                                .fill(Brand.border)
                                .frame(width: 2)
                                .frame(maxHeight: last ? 10 : .infinity, alignment: .top)
                                .padding(.top, index == 0 ? 10 : 0)
                                .offset(x: 4)
                        }
                    }
                }
            }
            .padding(16)
        }
    }
}

/// The last four characters, which tell tokens apart without showing them.
private func tail(_ token: String) -> String { "••" + token.suffix(4) }

private func masked(_ token: String) -> String {
    token.count <= 12 ? tail(token) : "\(token.prefix(8))…\(token.suffix(4))"
}

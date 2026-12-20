import SwiftUI

/// Shows the sentence being read, centred, on sepia paper. The font size is the largest that lets the whole
/// sentence fit, and the lines are broken by `LineBreaker`.
struct SentenceDisplay: View {
    let text: String
    let emptyNote: String

    var body: some View {
        GeometryReader { geo in
            ZStack {
                Color(Theme.paper)
                if text.isEmpty {
                    Text(emptyNote)
                        .font(SentenceFont.swiftUI(size: 17))
                        .italic()
                        .foregroundColor(Color(Theme.muted))
                        .multilineTextAlignment(.center)
                        .padding(24)
                } else {
                    let r = SentenceLayout.layout(text, width: geo.size.width, height: geo.size.height)
                    VStack(spacing: 0) {
                        ForEach(Array(r.lines.enumerated()), id: \.offset) { _, line in
                            Text(line)
                                .font(SentenceFont.swiftUI(size: r.size))
                                .foregroundColor(Color(Theme.ink))
                                .lineLimit(1)
                                .fixedSize()
                                .frame(height: r.size * 1.45)
                        }
                    }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(text)
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .clipped()
        }
    }
}

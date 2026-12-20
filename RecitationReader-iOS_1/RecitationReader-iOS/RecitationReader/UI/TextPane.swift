import SwiftUI

/// Plain text documents (docx, epub, txt, ...) as scrolling paragraphs with the current sentence highlighted.
struct TextPane: View {
    @ObservedObject var model: ReaderModel
    let index: TextIndex

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    ForEach(0..<index.paragraphStart.count, id: \.self) { i in
                        row(i).id(i)
                    }
                }
                .padding(16)
            }
            .background(Color(Theme.paper))
            .onChange(of: model.scrollTick) { _ in
                guard model.hlStart >= 0 else { return }
                let p = index.paragraphOf(model.hlStart)
                withAnimation(.easeInOut(duration: 0.25)) {
                    proxy.scrollTo(p, anchor: UnitPoint(x: 0.5, y: 0.3))
                }
            }
        }
    }

    private func row(_ i: Int) -> some View {
        let s = index.paragraphStart[i]
        let e = index.paragraphEnd[i]
        let para = (index.text as NSString).substring(with: NSRange(location: s, length: e - s))
        var attr = AttributedString(para)
        if model.hlStart >= 0 && model.hlStart < e && model.hlEnd > s {
            let a = max(model.hlStart, s) - s
            let b = min(model.hlEnd, e) - s
            if let r = Range(NSRange(location: a, length: b - a), in: attr) {
                attr[r].backgroundColor = Color(Theme.skyFill)
            }
        }
        return Text(attr)
            .font(.system(size: 17, design: .serif))
            .foregroundColor(Color(Theme.body))
            .lineSpacing(5)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture { model.jump(toWord: index.wordAt(s)) }
    }
}

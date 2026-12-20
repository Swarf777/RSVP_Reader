import PDFKit
import SwiftUI
import UniformTypeIdentifiers

struct ContentView: View {
    @StateObject private var model = ReaderModel()
    @Environment(\.scenePhase) private var scenePhase
    @State private var showImporter = false
    @State private var showSettings = false
    @State private var showBookmarks = false

    var body: some View {
        ZStack {
            Color(Theme.chrome).ignoresSafeArea()
            VStack(spacing: 0) {
                if !model.presentation {
                    TopBar(model: model, open: { showImporter = true }, marks: { showBookmarks = true },
                           settings: { showSettings = true })
                    ProgressSlider(model: model)
                    Text(model.statusText)
                        .font(.caption)
                        .foregroundColor(Color(Theme.muted))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 14)
                        .padding(.bottom, 2)
                }
                Panes(model: model)
                if !model.presentation {
                    PaceLine(live: model.live)
                }
                if !model.presentation || model.transportVisible {
                    TransportBar(model: model, openDocument: { showImporter = true })
                }
            }
        }
        .statusBarHidden(model.presentation)
        .persistentSystemOverlays(model.presentation ? .hidden : .automatic)
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.item], allowsMultipleSelection: false) { result in
            if case .success(let urls) = result, let url = urls.first {
                model.load(url: url)
            }
        }
        .sheet(isPresented: $showSettings) { SettingsSheet(model: model) }
        .sheet(isPresented: $showBookmarks) { BookmarksSheet(model: model) }
        .alert("Recitation Reader", isPresented: Binding(
            get: { model.errorMessage != nil },
            set: { if !$0 { model.errorMessage = nil } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(model.errorMessage ?? "")
        }
        .onChange(of: scenePhase) { phase in
            if phase != .active {
                model.appBecameInactive()
                model.saveLast()
            }
        }
    }
}

// MARK: - pieces

private struct TopBar: View {
    @ObservedObject var model: ReaderModel
    let open: () -> Void
    let marks: () -> Void
    let settings: () -> Void

    var body: some View {
        HStack(spacing: 6) {
            Button("Open", action: open).buttonStyle(.bordered)
            Text(model.title)
                .font(.subheadline)
                .foregroundColor(Color(Theme.muted))
                .lineLimit(1)
                .truncationMode(.middle)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button("Marks", action: marks).buttonStyle(.bordered)
            Button("Settings", action: settings).buttonStyle(.bordered)
            Button("Present") { model.setPresentation(true) }.buttonStyle(.bordered)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
    }
}

private struct ProgressSlider: View {
    @ObservedObject var model: ReaderModel

    var body: some View {
        if model.sentenceCount > 1 {
            Slider(
                value: Binding(get: { Double(model.current) }, set: { model.seek(Int($0.rounded())) }),
                in: 0...Double(model.sentenceCount - 1), step: 1
            )
            .padding(.horizontal, 14)
        }
    }
}

private struct Panes: View {
    @ObservedObject var model: ReaderModel

    var body: some View {
        GeometryReader { geo in
            let landscape = geo.size.width > geo.size.height
            let docVisible = model.showDoc && model.paneKind != .none
            let sentence = SentenceDisplay(text: model.sentenceText, emptyNote: model.emptyNote)
                .onTapGesture {
                    if model.presentation { model.transportVisible.toggle() }
                }
            if landscape {
                HStack(spacing: 0) {
                    sentence.frame(width: docVisible ? geo.size.width * 0.44 : geo.size.width)
                    if docVisible { DocPane(model: model) }
                }
            } else {
                VStack(spacing: 0) {
                    sentence.frame(height: docVisible ? geo.size.height * 0.42 : geo.size.height)
                    if docVisible { DocPane(model: model) }
                }
            }
        }
    }
}

private struct DocPane: View {
    @ObservedObject var model: ReaderModel

    var body: some View {
        switch model.paneKind {
        case .pdf:
            PdfRepresentable(controller: model.pdf)
        case .text:
            if let t = model.textIndex { TextPane(model: model, index: t) } else { Color.clear }
        case .none:
            Color.clear
        }
    }
}

private struct PaceLine: View {
    @ObservedObject var live: LiveStats

    var body: some View {
        Text("Now \(live.wpmNow) wpm  ·  Average \(live.wpmAverage) wpm  ·  \(live.seconds / 60):\(String(format: "%02d", live.seconds % 60))  ·  \(live.sentences) sentences")
            .font(.caption)
            .foregroundColor(Color(Theme.muted))
            .padding(.top, 2)
    }
}

private struct TransportBar: View {
    @ObservedObject var model: ReaderModel
    let openDocument: () -> Void

    var body: some View {
        HStack(spacing: 6) {
            button("Back") { model.step(-1) }
            button("Retry") { model.retry() }
            button(model.playing ? "Pause" : "Listen", prominent: true) {
                if model.sentenceCount == 0 { openDocument() } else { model.togglePlay() }
            }
            button("Next") { model.step(1) }
            button("Mark") { model.bookmarkHere() }
            if model.presentation {
                button("Exit") { model.setPresentation(false) }
            }
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 8)
    }

    @ViewBuilder
    private func button(_ label: String, prominent: Bool = false, action: @escaping () -> Void) -> some View {
        if prominent {
            Button(action: action) { Text(label).frame(maxWidth: .infinity, minHeight: 36) }
                .buttonStyle(.borderedProminent)
        } else {
            Button(action: action) { Text(label).frame(maxWidth: .infinity, minHeight: 36) }
                .buttonStyle(.bordered)
        }
    }
}

// MARK: - sheets

private struct SettingsSheet: View {
    @ObservedObject var model: ReaderModel
    @ObservedObject var live: LiveStats
    @Environment(\.dismiss) private var dismiss

    init(model: ReaderModel) {
        self.model = model
        self.live = model.live
    }

    var body: some View {
        NavigationView {
            Form {
                Section("Document") {
                    Toggle("Show document", isOn: $model.showDoc)
                    Toggle("Sepia pages", isOn: $model.sepia)
                    Toggle("Highlight sentence (sky blue)", isOn: $model.highlightOn)
                    Toggle("Auto-scroll", isOn: $model.autoScroll)
                }
                Section("Recitation") {
                    VStack(alignment: .leading) {
                        Text("Sensitivity: \(model.sensitivity)")
                        Slider(value: Binding(get: { Double(model.sensitivity) }, set: { model.sensitivity = Int($0.rounded()) }),
                               in: 1...10, step: 1)
                    }
                    VStack(alignment: .leading) {
                        Text("Pause that ends a sentence: \(model.pauseMs) ms")
                        Slider(value: Binding(get: { Double(model.pauseMs) }, set: { model.pauseMs = Int($0.rounded()) }),
                               in: 300...2000, step: 100)
                    }
                }
                Section("Test the microphone") {
                    ProgressView(value: live.level)
                    Text(live.micState)
                    Text("Speech bursts heard: \(live.heard)")
                    Button(model.testing ? "Stop test" : "Test mic") { model.toggleTest() }
                    Button("Reset statistics") { model.resetStats() }
                }
                Section {
                    Text("Sentence font: \(SentenceFont.displayName). Everything stays on this device.")
                        .font(.footnote)
                        .foregroundColor(.secondary)
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        if model.testing { model.toggleTest() }
                        dismiss()
                    }
                }
            }
        }
    }
}

private struct BookmarksSheet: View {
    @ObservedObject var model: ReaderModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationView {
            Group {
                if model.bookmarks.isEmpty {
                    Text("No bookmarks yet. Press Mark to add one.")
                        .foregroundColor(.secondary)
                        .padding()
                } else {
                    List {
                        ForEach(model.bookmarks) { b in
                            Button(b.label) {
                                model.jump(toWord: b.word)
                                dismiss()
                            }
                        }
                        .onDelete { model.removeBookmarks(at: $0) }
                    }
                }
            }
            .navigationTitle("Marks")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Clear all") { model.clearBookmarks() }.disabled(model.bookmarks.isEmpty)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

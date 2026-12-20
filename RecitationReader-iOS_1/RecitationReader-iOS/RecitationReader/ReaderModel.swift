import AVFoundation
import Combine
import PDFKit
import SwiftUI

/// Live numbers shown while reading and in the settings sheet. Kept apart from `ReaderModel` so that the fast
/// updates redraw only the small views that show them.
final class LiveStats: ObservableObject {
    @Published var wpmNow = 0
    @Published var wpmAverage = 0
    @Published var seconds = 0
    @Published var sentences = 0
    @Published var level = 0.0 // 0...1 for the meter
    @Published var micState = "Microphone off"
    @Published var heard = 0
}

struct Bookmark: Codable, Identifiable {
    let word: Int
    let label: String
    var id: Int { word }
}

/// Everything the screens need: the open document, the recitation engine, the microphone, and the settings.
/// All of it is used from the main thread only.
final class ReaderModel: ObservableObject {
    enum PaneKind { case none, pdf, text }

    // MARK: document state
    @Published var title = "No document open"
    @Published var sentenceText = ""
    @Published var current = 0
    @Published var sentenceCount = 0
    @Published var statusText = ""
    @Published var paneKind = PaneKind.none
    @Published var textIndex: TextIndex?
    @Published var busy = false
    @Published var errorMessage: String?
    @Published var bookmarks: [Bookmark] = []
    /// UTF-16 range of the current sentence in the text view (-1 = none), and a counter that asks it to scroll.
    @Published var hlStart = -1
    @Published var hlEnd = -1
    @Published var scrollTick = 0

    // MARK: transport state
    @Published var playing = false
    @Published var presentation = false
    @Published var transportVisible = true
    @Published var testing = false

    // MARK: settings (persisted)
    private let defaults = UserDefaults.standard
    @Published var showDoc: Bool { didSet { defaults.set(showDoc, forKey: "showDoc") } }
    @Published var sepia: Bool {
        didSet {
            defaults.set(sepia, forKey: "sepia")
            pdf.sepia = sepia
        }
    }
    @Published var highlightOn: Bool {
        didSet {
            defaults.set(highlightOn, forKey: "highlightOn")
            pdf.highlightOn = highlightOn
            showCurrent()
        }
    }
    @Published var autoScroll: Bool { didSet { defaults.set(autoScroll, forKey: "autoScroll") } }
    @Published var sensitivity: Int {
        didSet {
            defaults.set(sensitivity, forKey: "sensitivity")
            detector.setSensitivity(sensitivity)
        }
    }
    @Published var pauseMs: Int {
        didSet {
            defaults.set(pauseMs, forKey: "pauseMs")
            detector.setMinPauseMs(pauseMs)
        }
    }

    // MARK: collaborators
    let live = LiveStats()
    let pdf = PdfController()
    private let detector = PauseDetector()
    private let mic = MicCapture()
    private let stats = PaceStats()
    private let engine = ReciteEngine(sentences: Sentences.build([]))
    private var sentences: Sentences?
    private var docKey = ""
    private var wordCount = 0
    private var currentFile: URL?
    private var graceItem: DispatchWorkItem?
    private var timer: Timer?
    private var pendingPlay = false

    var emptyNote: String {
        "Open a document, then press Listen\nand read the sentence aloud."
            + (SentenceFont.isMerriweather ? "" : "\n\nMerriweather was not found, so this is \(SentenceFont.displayName).\nSee Resources/Fonts/README.txt in the project to add it.")
    }

    init() {
        let d = UserDefaults.standard
        showDoc = d.object(forKey: "showDoc") as? Bool ?? true
        sepia = d.object(forKey: "sepia") as? Bool ?? true
        highlightOn = d.object(forKey: "highlightOn") as? Bool ?? true
        autoScroll = d.object(forKey: "autoScroll") as? Bool ?? true
        sensitivity = d.object(forKey: "sensitivity") as? Int ?? 5
        pauseMs = d.object(forKey: "pauseMs") as? Int ?? 800
        pdf.sepia = sepia
        pdf.highlightOn = highlightOn
        detector.setSensitivity(sensitivity)
        detector.setMinPauseMs(pauseMs)
        detector.listener = { [weak self] _, _, voiced in
            DispatchQueue.main.async { self?.onSpeech(voiced) }
        }
        engine.onSentenceDone = { [weak self] words in self?.stats.sentence(wordCount: words) }
        pdf.onWordTapped = { [weak self] word in self?.jump(toWord: word) }
        NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) {
            [weak self] _ in
            self?.pause()
        }
        timer = Timer.scheduledTimer(withTimeInterval: 0.15, repeats: true) { [weak self] _ in self?.tick() }
    }

    deinit {
        timer?.invalidate()
    }

    // MARK: - loading documents

    func load(url: URL) {
        stopEverything()
        busy = true
        title = "Opening…"
        let scoped = url.startAccessingSecurityScopedResource()
        let previous = currentFile
        DispatchQueue.global(qos: .userInitiated).async { [weak self] in
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let name = url.lastPathComponent
                let ext = url.pathExtension.lowercased()
                let tmp = FileManager.default.temporaryDirectory
                    .appendingPathComponent("doc-\(UUID().uuidString).\(ext.isEmpty ? "txt" : ext)")
                try FileManager.default.copyItem(at: url, to: tmp)
                if let p = previous { try? FileManager.default.removeItem(at: p) }
                let attrs = try? FileManager.default.attributesOfItem(atPath: tmp.path)
                let size = (attrs?[.size] as? NSNumber)?.intValue ?? 0
                let key = "\(name)|\(size)"

                var pdfSource: PdfSource?
                var index: TextIndex?
                let words: [String]
                if ext == "pdf" {
                    let src = try PdfLoader.read(url: tmp) { page, total in
                        DispatchQueue.main.async { self?.title = "Reading PDF… page \(page) of \(total)" }
                    }
                    pdfSource = src
                    words = src.doc.words
                } else {
                    let idx = TextIndex.build(try TextExtractor.extract(tmp, ext: ext))
                    index = idx
                    words = idx.words
                }
                if words.isEmpty {
                    throw TextExtractor.ExtractError(errorDescription: "No readable text was found in this file.")
                }
                let sentences = Sentences.build(words)
                let finalPdf = pdfSource
                let finalText = index
                DispatchQueue.main.async {
                    self?.onLoaded(name: name, key: key, file: tmp, sentences: sentences, pdf: finalPdf, text: finalText)
                }
            } catch {
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    self.busy = false
                    self.title = self.docKey.isEmpty ? "No document open" : self.title
                    self.errorMessage = error.localizedDescription
                }
            }
        }
    }

    private func onLoaded(name: String, key: String, file: URL, sentences s: Sentences, pdf src: PdfSource?, text: TextIndex?) {
        pdf.close()
        if let src = src {
            pdf.open(src)
            textIndex = nil
            paneKind = .pdf
            wordCount = src.doc.words.count
        } else if let t = text {
            textIndex = t
            paneKind = .text
            wordCount = t.words.count
        }
        currentFile = file
        sentences = s
        docKey = key
        title = name
        busy = false
        let saved = defaults.integer(forKey: "pos_" + key)
        engine.setSentences(s, start: s.sentenceOf(min(max(0, saved), max(0, wordCount - 1))))
        stats.reset()
        sentenceCount = s.count
        bookmarks = loadBookmarks()
        showCurrent()
    }

    // MARK: - transport

    func togglePlay() {
        if playing { pause() } else { play() }
    }

    func play() {
        guard sentences != nil else { return }
        engine.restartIfFinished()
        ensureMic { [weak self] ok in
            guard let self = self, ok else { return }
            self.playing = true
            self.stats.start()
            self.detector.discardCurrent()
            UIApplication.shared.isIdleTimerDisabled = true
            self.showCurrent()
        }
    }

    func pause() {
        if !playing { return }
        playing = false
        graceItem?.cancel()
        stats.stop()
        if mic.isOpen && !testing { mic.stop() }
        UIApplication.shared.isIdleTimerDisabled = false
        saveLast()
    }

    func stopEverything() {
        pause()
        if testing { toggleTest() }
    }

    /// Jumps to a sentence and starts it afresh (speech heard so far no longer counts).
    func seek(_ target: Int) {
        guard sentences != nil else { return }
        graceItem?.cancel()
        engine.seek(target)
        detector.discardCurrent()
        showCurrent()
    }

    func step(_ delta: Int) { seek(engine.current + delta) }

    /// Re-arms the current sentence after a mistake: what has been heard for it so far is forgotten.
    func retry() { seek(engine.current) }

    func jump(toWord word: Int) {
        if let s = sentences { seek(s.sentenceOf(word)) }
    }

    // MARK: - microphone

    private func ensureMic(_ done: @escaping (Bool) -> Void) {
        switch MicCapture.permission {
        case .granted:
            done(startMic())
        case .undetermined:
            MicCapture.requestPermission { [weak self] granted in
                guard let self = self else { return }
                if granted {
                    done(self.startMic())
                } else {
                    self.errorMessage = "Recitation Reader needs the microphone to hear when you finish a sentence. Nothing is recorded or sent anywhere."
                    done(false)
                }
            }
        case .denied:
            errorMessage = "Microphone access is turned off. Turn it on in Settings > Recitation Reader > Microphone."
            done(false)
        }
    }

    private func startMic() -> Bool {
        if mic.isOpen { return true }
        do {
            try mic.start(detector: detector)
            return true
        } catch {
            testing = false
            errorMessage = "Could not open the microphone: \(error.localizedDescription)"
            return false
        }
    }

    func toggleTest() {
        if testing {
            testing = false
            if !playing { mic.stop() }
        } else {
            ensureMic { [weak self] ok in
                guard let self = self, ok else { return }
                self.live.heard = 0
                self.testing = true
            }
        }
    }

    // MARK: - recitation

    private func onSpeech(_ voiced: Int64) {
        if !playing {
            if testing { live.heard += 1 }
            return
        }
        handle(engine.onSpeech(voiced: voiced))
    }

    private func graceFired() {
        if playing { handle(engine.onGrace(speaking: detector.isSpeaking)) }
    }

    private func handle(_ outcome: ReciteEngine.Outcome?) {
        guard let outcome = outcome else { return }
        switch outcome {
        case .waiting:
            graceItem?.cancel()
            let item = DispatchWorkItem { [weak self] in self?.graceFired() }
            graceItem = item
            DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(ReciteEngine.graceMs), execute: item)
        case .advanced:
            graceItem?.cancel()
            showCurrent()
        case .finished:
            graceItem?.cancel()
            pause()
            statusText = "End of text."
        }
    }

    // MARK: - display

    func showCurrent() {
        guard let s = sentences, s.count > 0 else { return }
        let cur = engine.current
        current = cur
        sentenceCount = s.count
        sentenceText = s.text(cur)
        statusText = String(format: "Sentence %d of %d   |   %d%%   |   %d words", cur + 1, s.count,
                            100 * (cur + 1) / s.count, s.wordCount(cur))
        switch paneKind {
        case .pdf:
            pdf.setHighlight(first: highlightOn ? s.first(cur) : -1, last: s.last(cur), scroll: autoScroll)
        case .text:
            if let t = textIndex, highlightOn {
                hlStart = t.start[s.first(cur)]
                hlEnd = t.end[s.last(cur)]
            } else {
                hlStart = -1
                hlEnd = -1
            }
            if autoScroll { scrollTick += 1 }
        case .none:
            break
        }
    }

    private func tick() {
        let sec = Int(stats.activeMs / 1000)
        live.wpmNow = Int(stats.currentWpm)
        live.wpmAverage = Int(stats.meanWpm)
        live.seconds = sec
        live.sentences = stats.sentences
        live.level = min(1, max(0, (detector.levelDb + 70) / 70))
        live.micState = mic.isOpen ? detector.stateLabel : "Microphone off"
    }

    func resetStats() {
        stats.reset()
        tick()
    }

    // MARK: - bookmarks and position

    func saveLast() {
        guard let s = sentences, !docKey.isEmpty, s.count > 0 else { return }
        defaults.set(s.first(engine.current), forKey: "pos_" + docKey)
    }

    private func loadBookmarks() -> [Bookmark] {
        guard let data = defaults.data(forKey: "bm_" + docKey),
              let list = try? JSONDecoder().decode([Bookmark].self, from: data) else { return [] }
        return list
    }

    private func saveBookmarks() {
        if let data = try? JSONEncoder().encode(bookmarks) { defaults.set(data, forKey: "bm_" + docKey) }
    }

    func bookmarkHere() {
        guard let s = sentences else { return }
        let cur = engine.current
        var preview = s.text(cur)
        if preview.count > 60 { preview = String(preview.prefix(60)) + "…" }
        bookmarks.removeAll { $0.word == s.first(cur) }
        bookmarks.append(Bookmark(word: s.first(cur), label: "Sentence \(cur + 1): \(preview)"))
        bookmarks.sort { $0.word < $1.word }
        saveBookmarks()
    }

    func removeBookmarks(at offsets: IndexSet) {
        bookmarks.remove(atOffsets: offsets)
        saveBookmarks()
    }

    func clearBookmarks() {
        bookmarks = []
        saveBookmarks()
    }

    // MARK: - presentation mode

    func setPresentation(_ on: Bool) {
        presentation = on
        transportVisible = true
    }

    /// The app is leaving the foreground: stop listening so the microphone is released.
    func appBecameInactive() {
        pause()
        if testing { toggleTest() }
    }
}

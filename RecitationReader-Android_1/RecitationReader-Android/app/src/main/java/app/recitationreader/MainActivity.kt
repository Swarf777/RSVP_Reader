package app.recitationreader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.recitationreader.audio.MicListener
import app.recitationreader.io.Library
import app.recitationreader.io.PdfReader
import app.recitationreader.io.TextExtractor
import app.recitationreader.logic.PaceStats
import app.recitationreader.logic.PauseDetector
import app.recitationreader.logic.ReciteEngine
import app.recitationreader.logic.ReciteEngine.Outcome
import app.recitationreader.logic.Sentences
import app.recitationreader.logic.TextIndex
import app.recitationreader.ui.Fonts
import app.recitationreader.ui.HighlightPane
import app.recitationreader.ui.PdfPagesView
import app.recitationreader.ui.SentenceView
import app.recitationreader.ui.TextPagesView
import app.recitationreader.ui.Theme
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Recitation Reader: shows one sentence at a time, large and clear, and highlights it in the document. The next
 * sentence appears when the reader has said the current one and paused.
 */
class MainActivity : AppCompatActivity() {

    // ---- model
    private var sent: Sentences? = null
    private var docKey = ""
    private var docName = ""
    private var pane: HighlightPane? = null
    private var paneView: View? = null
    private var wordsOfDoc: Int = 0

    private val engine = ReciteEngine(Sentences.build(emptyList()))
    private val detector = PauseDetector()
    private val mic = MicListener(detector)
    private val stats = PaceStats()
    private lateinit var library: Library

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    // ---- state
    private var playing = false
    private var testing = false
    private var testHeard = 0
    private var presentation = false
    private var transportShown = true
    private var pendingPlay = false

    // ---- settings (persisted)
    private var showDoc = true
    private var sepia = true
    private var highlightOn = true
    private var autoScroll = true
    private var sensitivity = 5
    private var pauseMs = 800

    // ---- views
    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var statusView: TextView
    private lateinit var paceView: TextView
    private lateinit var seek: SeekBar
    private lateinit var content: LinearLayout
    private lateinit var sentenceView: SentenceView
    private lateinit var docFrame: FrameLayout
    private lateinit var transport: LinearLayout
    private lateinit var listenBtn: Button
    private var updatingSeek = false
    private var fontIsMerriweather = false

    private var settingsMeter: ProgressBar? = null
    private var settingsState: TextView? = null
    private var settingsHeard: TextView? = null

    private val density get() = resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load(uri)
    }
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (pendingPlay) play() else if (testing) ensureMic()
        } else {
            testing = false
            Toast.makeText(this, R.string.mic_denied, Toast.LENGTH_LONG).show()
        }
        pendingPlay = false
    }

    private val grace = Runnable {
        if (playing) handle(engine.onGrace(detector.isSpeaking))
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateLive()
            main.postDelayed(this, 150)
        }
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = Library(this)
        showDoc = library.getBool("showDoc", true)
        sepia = library.getBool("sepia", true)
        highlightOn = library.getBool("highlightOn", true)
        autoScroll = library.getBool("autoScroll", true)
        sensitivity = library.getInt("sensitivity", 5)
        pauseMs = library.getInt("pauseMs", 800)
        syncDetector()
        detector.listener = PauseDetector.Listener { _, _, voiced -> main.post { onSpeech(voiced) } }
        engine.onSentenceDone = { stats.sentence(it) }

        buildUi()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (presentation) setPresentation(false) else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        val data = intent?.data
        if (savedInstanceState == null && intent?.action == Intent.ACTION_VIEW && data != null) load(data)
    }

    override fun onResume() {
        super.onResume()
        main.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(ticker)
        if (playing) pause()
        if (testing) toggleTest()
        saveLast()
    }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
        mic.stop()
        io.shutdownNow()
        (paneView as? PdfPagesView)?.close()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyOrientation()
    }

    // ------------------------------------------------------------------ UI construction

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(8), 0, dp(8), 0)
        setOnClickListener { onClick() }
    }

    private fun buildUi() {
        val font = Fonts.sentenceFont(this)
        fontIsMerriweather = font.isMerriweather

        WindowCompat.setDecorFitsSystemWindows(window, false)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.CHROME)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        topBar.addView(button(getString(R.string.open)) { openDoc.launch(arrayOf("*/*")) })
        titleView = TextView(this).apply {
            text = getString(R.string.no_document)
            setTextColor(Theme.MUTED)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setPadding(dp(8), 0, dp(8), 0)
        }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(button(getString(R.string.marks)) { showBookmarks() })
        topBar.addView(button(getString(R.string.settings)) { showSettings() })
        topBar.addView(button(getString(R.string.present)) { setPresentation(true) })
        root.addView(topBar)

        seek = SeekBar(this).apply {
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && !updatingSeek) seekTo(p)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        root.addView(seek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        statusView = TextView(this).apply {
            setTextColor(Theme.MUTED)
            textSize = 12f
            setPadding(dp(12), 0, dp(12), dp(2))
        }
        root.addView(statusView)

        sentenceView = SentenceView(this, font.typeface)
        sentenceView.emptyNote = getString(R.string.empty_note) + if (font.isMerriweather) "" else "\n\n" + getString(R.string.font_note)
        sentenceView.setOnClickListener {
            if (presentation) {
                transportShown = !transportShown
                transport.visibility = if (transportShown) View.VISIBLE else View.GONE
            }
        }
        docFrame = FrameLayout(this)
        content = LinearLayout(this)
        content.addView(sentenceView)
        content.addView(docFrame)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        applyOrientation()

        paceView = TextView(this).apply {
            setTextColor(Theme.MUTED)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(2), dp(8), 0)
        }
        root.addView(paceView)

        transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        fun add(b: Button) = transport.addView(b, LinearLayout.LayoutParams(0, dp(52), 1f))
        add(button(getString(R.string.back)) { step(-1) })
        add(button(getString(R.string.retry)) { retry() })
        listenBtn = button(getString(R.string.listen)) { togglePlay() }
        add(listenBtn)
        add(button(getString(R.string.next)) { step(1) })
        add(button(getString(R.string.mark)) { bookmarkHere() })
        root.addView(transport)

        setContentView(root)
        updateStatus()
        updateLive()
    }

    /** Sentence above the document on phones held upright, side by side otherwise. */
    private fun applyOrientation() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        content.orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        fun lp(weight: Float) =
            if (landscape) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight)
            else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight)
        val docVisible = showDoc && pane != null
        sentenceView.layoutParams = lp(if (docVisible) 1f else 2f)
        docFrame.layoutParams = lp(if (docVisible) 1.3f else 0.0001f)
        docFrame.visibility = if (docVisible) View.VISIBLE else View.GONE
    }

    // ------------------------------------------------------------------ loading documents

    private fun load(uri: Uri) {
        stopEverything()
        titleView.text = getString(R.string.opening)
        val resolver = contentResolver
        io.execute {
            try {
                var name = "document"
                var size = 0L
                resolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (ni >= 0) name = c.getString(ni) ?: name
                        if (si >= 0) size = c.getLong(si)
                    }
                }
                val ext = TextExtractor.extension(name)
                val file = File(cacheDir, "current.${ext.ifEmpty { "txt" }}")
                resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                    ?: throw java.io.IOException("The file could not be opened.")
                val key = "$name|${file.length().takeIf { it > 0 } ?: size}"

                val pdfDoc = if (ext == "pdf") {
                    PdfReader.read(this, file) { page, total ->
                        main.post { titleView.text = getString(R.string.reading_pdf, page, total) }
                    }
                } else null
                val textIndex = if (pdfDoc == null) TextIndex.build(TextExtractor.extract(file, ext)) else null
                val words: List<String> = pdfDoc?.words ?: textIndex!!.words
                if (words.isEmpty()) throw java.io.IOException("No readable text was found in this file.")
                val sentences = Sentences.build(words)
                main.post { onLoaded(name, key, file, sentences, pdfDoc, textIndex) }
            } catch (e: Throwable) {
                main.post {
                    titleView.text = if (docName.isEmpty()) getString(R.string.no_document) else docName
                    showError(getString(R.string.cannot_open), e.message ?: e.toString())
                }
            }
        }
    }

    private fun onLoaded(
        name: String, key: String, file: File, sentences: Sentences,
        pdf: app.recitationreader.logic.PdfDoc?, text: TextIndex?
    ) {
        (paneView as? PdfPagesView)?.close()
        docFrame.removeAllViews()
        val view: View
        if (pdf != null) {
            val v = PdfPagesView(this, file, pdf)
            v.sepia = sepia
            v.highlightOn = highlightOn
            pane = v
            view = v
        } else {
            val v = TextPagesView(this, text!!)
            pane = v
            view = v
        }
        paneView = view
        pane?.onWordTapped = { word -> sent?.let { seekTo(it.sentenceOf(word)) } }
        docFrame.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        sent = sentences
        wordsOfDoc = if (pdf != null) pdf.words.size else text!!.words.size
        docName = name
        docKey = key
        titleView.text = name
        titleView.setTextColor(Theme.BODY)
        val start = sentences.sentenceOf(library.lastWord(key).coerceIn(0, maxOf(0, wordsOfDoc - 1)))
        engine.setSentences(sentences, start)
        stats.reset()
        seek.max = maxOf(0, sentences.count - 1)
        applyOrientation()
        showCurrent()
    }

    private fun showError(title: String, message: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton(android.R.string.ok, null).show()
    }

    // ------------------------------------------------------------------ transport

    private fun togglePlay() {
        if (sent == null) {
            openDoc.launch(arrayOf("*/*"))
            return
        }
        if (playing) pause() else play()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun ensureMic(): Boolean {
        if (!hasMicPermission()) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        if (mic.isOpen) return true
        return try {
            mic.start()
            true
        } catch (e: Exception) {
            testing = false
            showError(getString(R.string.microphone), e.message ?: e.toString())
            false
        }
    }

    private fun play() {
        if (sent == null) return
        if (!hasMicPermission()) {
            pendingPlay = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        engine.restartIfFinished()
        if (!ensureMic()) return
        playing = true
        stats.start()
        detector.discardCurrent()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        listenBtn.text = getString(R.string.pause)
        showCurrent()
    }

    private fun pause() {
        playing = false
        main.removeCallbacks(grace)
        stats.stop()
        if (mic.isOpen && !testing) mic.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        listenBtn.text = getString(R.string.listen)
        saveLast()
    }

    private fun stopEverything() {
        if (playing) pause()
        if (testing) toggleTest()
    }

    /** Jumps to a sentence and starts it afresh (speech heard so far no longer counts). */
    private fun seekTo(target: Int) {
        if (sent == null) return
        main.removeCallbacks(grace)
        engine.seek(target)
        detector.discardCurrent()
        showCurrent()
    }

    private fun step(delta: Int) = seekTo(engine.current + delta)

    /** Re-arms the current sentence after a mistake: what has been heard for it so far is forgotten. */
    private fun retry() = seekTo(engine.current)

    private fun toggleTest() {
        if (testing) {
            testing = false
            if (!playing) mic.stop()
        } else {
            testing = true
            testHeard = 0
            if (!ensureMic()) testing = testing && hasMicPermission()
        }
        updateLive()
    }

    // ------------------------------------------------------------------ recitation

    private fun onSpeech(voiced: Long) {
        if (!playing) {
            if (testing) testHeard++
            return
        }
        handle(engine.onSpeech(voiced))
    }

    private fun handle(outcome: Outcome?) {
        when (outcome) {
            Outcome.WAITING -> {
                main.removeCallbacks(grace)
                main.postDelayed(grace, ReciteEngine.GRACE_MS.toLong())
            }
            Outcome.ADVANCED -> {
                main.removeCallbacks(grace)
                showCurrent()
            }
            Outcome.FINISHED -> {
                main.removeCallbacks(grace)
                pause()
                statusView.text = getString(R.string.end_of_text)
            }
            null -> {}
        }
    }

    private fun syncDetector() {
        detector.setSensitivity(sensitivity)
        detector.setMinPauseMs(pauseMs)
    }

    // ------------------------------------------------------------------ display

    private fun showCurrent() {
        val s = sent ?: return
        val cur = engine.current
        sentenceView.sentence = s.text(cur)
        updatingSeek = true
        seek.progress = cur
        updatingSeek = false
        updateStatus()
        pane?.setHighlight(if (highlightOn) s.first(cur) else -1, s.last(cur), autoScroll)
    }

    private fun updateStatus() {
        val s = sent
        statusView.text = if (s == null) "" else String.format(
            Locale.getDefault(), "Sentence %,d of %,d   |   %d%%   |   %d words",
            engine.current + 1, s.count, 100 * (engine.current + 1) / s.count, s.wordCount(engine.current)
        )
    }

    private fun updateLive() {
        val ms = stats.activeMs()
        val sec = ms / 1000
        paceView.text = String.format(
            Locale.getDefault(), "Now %d wpm  ·  Average %d wpm  ·  %d:%02d  ·  %d sentences",
            stats.currentWpm().toInt(), stats.meanWpm().toInt(), sec / 60, sec % 60, stats.sentences
        )
        settingsMeter?.progress = ((detector.levelDb + 70) / 70 * 100).toInt().coerceIn(0, 100)
        settingsState?.text = if (mic.isOpen) detector.stateLabel() else getString(R.string.mic_off)
        settingsHeard?.text = getString(R.string.heard, testHeard)
    }

    private fun saveLast() {
        val s = sent ?: return
        if (docKey.isNotEmpty() && s.count > 0) library.saveLastWord(docKey, s.first(engine.current))
    }

    // ------------------------------------------------------------------ presentation mode

    private fun setPresentation(on: Boolean) {
        presentation = on
        val ctl = WindowInsetsControllerCompat(window, root)
        if (on) {
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            Toast.makeText(this, R.string.presentation_hint, Toast.LENGTH_LONG).show()
        } else {
            ctl.show(WindowInsetsCompat.Type.systemBars())
        }
        val v = if (on) View.GONE else View.VISIBLE
        topBar.visibility = v
        seek.visibility = v
        statusView.visibility = v
        paceView.visibility = v
        transportShown = !on || transportShown
        transport.visibility = if (on && !transportShown) View.GONE else View.VISIBLE
    }

    // ------------------------------------------------------------------ bookmarks

    private fun bookmarkHere() {
        val s = sent ?: return
        val cur = engine.current
        val preview = s.text(cur).let { if (it.length > 60) it.substring(0, 60) + "…" else it }
        library.addBookmark(docKey, Library.Bookmark(s.first(cur), "Sentence ${cur + 1}: $preview"))
        Toast.makeText(this, R.string.bookmarked, Toast.LENGTH_SHORT).show()
    }

    private fun showBookmarks() {
        val s = sent
        if (s == null) {
            Toast.makeText(this, R.string.open_first, Toast.LENGTH_SHORT).show()
            return
        }
        val list = library.bookmarks(docKey)
        if (list.isEmpty()) {
            Toast.makeText(this, R.string.no_bookmarks, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.marks)
            .setItems(list.map { it.label }.toTypedArray()) { _, i -> seekTo(s.sentenceOf(list[i].word)) }
            .setNeutralButton(R.string.clear_all) { _, _ -> library.clearBookmarks(docKey) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------ settings

    private fun showSettings() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, dp(12), 0, 0) }
        fun toggle(t: String, on: Boolean, change: (Boolean) -> Unit) = SwitchCompat(this).apply {
            text = t
            isChecked = on
            setPadding(0, dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, v -> change(v) }
        }

        box.addView(toggle(getString(R.string.show_document), showDoc) {
            showDoc = it; library.putBool("showDoc", it); applyOrientation()
        })
        box.addView(toggle(getString(R.string.sepia_pages), sepia) {
            sepia = it; library.putBool("sepia", it); (paneView as? PdfPagesView)?.sepia = it
        })
        box.addView(toggle(getString(R.string.highlight_sentence), highlightOn) {
            highlightOn = it; library.putBool("highlightOn", it); (paneView as? PdfPagesView)?.highlightOn = it; showCurrent()
        })
        box.addView(toggle(getString(R.string.auto_scroll), autoScroll) {
            autoScroll = it; library.putBool("autoScroll", it)
        })

        val sensLabel = label(getString(R.string.sensitivity, sensitivity))
        box.addView(sensLabel)
        box.addView(SeekBar(this).apply {
            max = 9
            progress = sensitivity - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    sensitivity = p + 1
                    library.putInt("sensitivity", sensitivity)
                    sensLabel.text = getString(R.string.sensitivity, sensitivity)
                    syncDetector()
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        val pauseLabel = label(getString(R.string.sentence_pause, pauseMs))
        box.addView(pauseLabel)
        box.addView(SeekBar(this).apply {
            max = 17 // 300 .. 2000 ms in steps of 100
            progress = (pauseMs - 300) / 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    pauseMs = 300 + p * 100
                    library.putInt("pauseMs", pauseMs)
                    pauseLabel.text = getString(R.string.sentence_pause, pauseMs)
                    syncDetector()
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        box.addView(label(getString(R.string.mic_test_intro)))
        val meter = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val state = TextView(this)
        val heard = TextView(this)
        box.addView(meter)
        box.addView(state)
        box.addView(heard)
        settingsMeter = meter
        settingsState = state
        settingsHeard = heard
        val testBtn = button(getString(if (testing) R.string.stop_test else R.string.test_mic)) {}
        testBtn.setOnClickListener {
            toggleTest()
            testBtn.text = getString(if (testing) R.string.stop_test else R.string.test_mic)
        }
        box.addView(testBtn)
        box.addView(button(getString(R.string.reset_stats)) { stats.reset(); updateLive() })
        box.addView(label(getString(R.string.about_text, if (fontIsMerriweather) "Merriweather" else "system serif")))

        AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton(R.string.done, null)
            .setOnDismissListener {
                settingsMeter = null
                settingsState = null
                settingsHeard = null
                if (testing && !playing) toggleTest()
            }
            .show()
    }
}

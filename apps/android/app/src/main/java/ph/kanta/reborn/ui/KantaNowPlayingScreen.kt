package ph.kanta.reborn.ui

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.components.KantaImageButton
import ph.kanta.reborn.ui.components.KantaProgressBar
import ph.kanta.reborn.ui.components.KantaScreenHeader
import ph.kanta.reborn.ui.components.KantaStepper
import ph.kanta.reborn.ui.components.KantaTransportControls
import java.util.Locale
import kotlin.math.floor

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
class KantaNowPlayingScreen
    @JvmOverloads
    constructor(
        context: Context,
        private val listener: Listener?,
        private val stageView: View? = null,
    ) : LinearLayout(context) {
        interface Listener {
            fun onBack()

            fun onFullscreen()

            fun onPlayPause()

            fun onPrevious()

            fun onNext()

            fun onShuffle()

            fun onRepeat()

            fun onKeyDown()

            fun onKeyUp()

            fun onTempoDown()

            fun onTempoUp()

            fun onFavorite()

            fun onOverflow()
        }

        private val density = context.resources.displayMetrics.density
        private var songTitle = "Nothing playing"
        private var songArtist = "Reserve a song to begin"
        private var currentTime = "0:00"
        private var duration = "—"
        private var progress = 0f
        private var playing = false
        private var key = 0
        private var tempo = 1.0f
        private var titleView: TextView? = null
        private var artistView: TextView? = null
        private var currentTimeView: TextView? = null
        private var durationView: TextView? = null
        private var progressBar: KantaProgressBar? = null
        private var transport: KantaTransportControls? = null
        private lateinit var header: KantaScreenHeader
        private lateinit var info: LinearLayout
        private lateinit var progressRow: LinearLayout
        private lateinit var perfContainer: LinearLayout
        private lateinit var transportViewport: HorizontalScrollView
        private var compact = false
        private var compactPlaySize = 0
        private var keyStepper: KantaStepper? = null
        private var tempoStepper: KantaStepper? = null
        private var lyricLine1: TextView? = null
        private var lyricLine2: TextView? = null
        private var lyricLine3: TextView? = null
        private var lyricLine4: TextView? = null

        init {
            setOrientation(VERTICAL)
            setBackgroundColor(KantaTheme.BG_MAIN)
            build()
        }

        private fun build() {
            header =
                KantaScreenHeader(
                    context,
                    "Now Playing",
                    "Back",
                    "kanta.screen.now-playing.back",
                    { v -> listener?.onBack() },
                )
            val fullscreen =
                header.addAction(
                    "Full screen",
                    "kanta.now-playing.fullscreen",
                    { v -> listener?.onFullscreen() },
                )
            fullscreen.layoutParams?.height = dp(48)
            addView(header)

            val stage = FrameLayout(context)
            stage.setBackground(KantaTheme.stageBackground(context, false))
            val stageParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0)
            stageParams.weight = 1f
            stage.setLayoutParams(stageParams)
            val sv = stageView
            if (sv != null) {
                if (sv.parent is ViewGroup) (sv.parent as ViewGroup).removeView(sv)
                stage.addView(
                    sv,
                    FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
                )
            }

            val lyrics = LinearLayout(context)
            lyrics.setOrientation(VERTICAL)
            lyrics.setGravity(Gravity.CENTER)
            lyrics.setPadding((32 * density).toInt(), 0, (32 * density).toInt(), 0)
            val l1 = lyric("", KantaTheme.TEXT_MUTED, 17f)
            val l2 = lyric("KANTA Karaoke · your stage is ready", KantaTheme.TEXT_PRIMARY, 23f)
            val l3 = lyric("", KantaTheme.TEXT_MUTED, 17f)
            val l4 = lyric("", KantaTheme.TEXT_MUTED, 17f)
            lyricLine1 = l1
            lyricLine2 = l2
            lyricLine3 = l3
            lyricLine4 = l4
            lyrics.addView(l1)
            lyrics.addView(l2)
            lyrics.addView(l3)
            lyrics.addView(l4)
            if (sv == null) {
                val lyricParams =
                    FrameLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT,
                    )
                lyricParams.gravity = Gravity.CENTER
                stage.addView(lyrics, lyricParams)
            } else {
                // StageSurface already owns the selected background, camera/video layers and timed lyrics.
                lyrics.visibility = View.GONE
            }
            // MainActivity owns the only attached live stage. This destination remains a
            // utility projection when no stage view is supplied.
            if (sv != null) addView(stage)

            info = LinearLayout(context)
            info.setOrientation(HORIZONTAL)
            info.setGravity(Gravity.CENTER_VERTICAL)
            info.setPadding(
                (16 * density).toInt(),
                (8 * density).toInt(),
                (16 * density).toInt(),
                (4 * density).toInt(),
            )
            val titleView = TextView(context)
            titleView.setText(songTitle)
            titleView.setTextSize(20f)
            titleView.setTypeface(null, Typeface.BOLD)
            titleView.setTextColor(KantaTheme.TEXT_PRIMARY)
            titleView.setMaxLines(1)
            titleView.setEllipsize(TextUtils.TruncateAt.END)
            this.titleView = titleView
            val artistView = TextView(context)
            artistView.setText(songArtist)
            artistView.setTextSize(14f)
            artistView.setTextColor(KantaTheme.TEXT_SECONDARY)
            artistView.setMaxLines(1)
            artistView.setEllipsize(TextUtils.TruncateAt.END)
            this.artistView = artistView
            val infoCol = LinearLayout(context)
            infoCol.setOrientation(VERTICAL)
            infoCol.setGravity(Gravity.START)
            val colParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            infoCol.setLayoutParams(colParams)
            infoCol.addView(titleView)
            infoCol.addView(artistView)
            info.addView(infoCol)

            // Fixed 48dp action buttons with 8dp gap
            val actionSize = (48 * density).toInt()
            val actionGap = (8 * density).toInt()
            val favorite =
                KantaImageButton(
                    context,
                    R.drawable.kanta_favorite_color,
                    "Favorite song",
                    false,
                )
            favorite.setEnabled(false)
            favorite.setOnClickListener { listener?.onFavorite() }
            val favParams = LinearLayout.LayoutParams(actionSize, actionSize)
            favParams.leftMargin = actionGap
            favorite.setLayoutParams(favParams)
            info.addView(favorite)
            val overflow =
                KantaImageButton(
                    context,
                    R.drawable.kanta_more_color,
                    "More playback options",
                    false,
                )
            overflow.setEnabled(false)
            overflow.setOnClickListener { listener?.onOverflow() }
            val ovParams = LinearLayout.LayoutParams(actionSize, actionSize)
            ovParams.leftMargin = actionGap
            overflow.setLayoutParams(ovParams)
            info.addView(overflow)
            addView(info)

            progressRow = LinearLayout(context)
            progressRow.setOrientation(HORIZONTAL)
            progressRow.setGravity(Gravity.CENTER_VERTICAL)
            progressRow.setPadding(
                (16 * density).toInt(),
                0,
                (16 * density).toInt(),
                (8 * density).toInt(),
            )
            val currentTimeView = TextView(context)
            currentTimeView.setText(currentTime)
            currentTimeView.setTextSize(12f)
            currentTimeView.setTextColor(KantaTheme.TEXT_SECONDARY)
            this.currentTimeView = currentTimeView
            progressRow.addView(currentTimeView)
            val progressBar = KantaProgressBar(context)
            progressBar.setProgress(progress)
            this.progressBar = progressBar
            val pbParams = LinearLayout.LayoutParams(0, (6 * density).toInt())
            pbParams.weight = 1f
            pbParams.leftMargin = (12 * density).toInt()
            pbParams.rightMargin = (12 * density).toInt()
            progressBar.setLayoutParams(pbParams)
            progressRow.addView(progressBar)
            val durationView = TextView(context)
            durationView.setText(duration)
            durationView.setTextSize(12f)
            durationView.setTextColor(KantaTheme.TEXT_SECONDARY)
            this.durationView = durationView
            progressRow.addView(durationView)
            addView(progressRow)

            transport =
                KantaTransportControls(
                    context,
                    object : KantaTransportControls.Listener {
                        override fun onShuffle() {
                            listener?.onShuffle()
                        }

                        override fun onPrevious() {
                            listener?.onPrevious()
                        }

                        override fun onPlayPause() {
                            listener?.onPlayPause()
                        }

                        override fun onNext() {
                            listener?.onNext()
                        }

                        override fun onRepeat() {
                            listener?.onRepeat()
                        }
                    },
                )
            transport!!.setPlaying(playing)
            val tParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            tParams.topMargin = (24 * density).toInt()
            tParams.bottomMargin = (20 * density).toInt()
            transportViewport = HorizontalScrollView(context)
            transportViewport.setFillViewport(true)
            transportViewport.addView(
                transport!!,
                LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
            )
            addView(transportViewport, tParams)

            // Performance controls (Key / Tempo) - responsive container using onMeasure
            val keyCol = LinearLayout(context)
            keyCol.setOrientation(VERTICAL)
            keyCol.setGravity(Gravity.CENTER)
            keyCol.setTag("kanta.now-playing.key")
            val keyLabel = TextView(context)
            keyLabel.setText(R.string.label_key)
            keyLabel.setTextSize(12f)
            keyLabel.setTextColor(KantaTheme.TEXT_SECONDARY)
            val keyStepper = KantaStepper(context)
            keyStepper.setValue(key.toString())
            keyStepper.setOnChangeListener(
                object : KantaStepper.OnChangeListener {
                    override fun onDecrement() {
                        listener?.onKeyDown()
                    }

                    override fun onIncrement() {
                        listener?.onKeyUp()
                    }
                },
            )
            this.keyStepper = keyStepper
            keyCol.addView(keyLabel)
            keyCol.addView(keyStepper)

            val tempoCol = LinearLayout(context)
            tempoCol.setOrientation(VERTICAL)
            tempoCol.setGravity(Gravity.CENTER)
            tempoCol.setTag("kanta.now-playing.tempo")
            val tempoLabel = TextView(context)
            tempoLabel.setText(R.string.label_tempo)
            tempoLabel.setTextSize(12f)
            tempoLabel.setTextColor(KantaTheme.TEXT_SECONDARY)
            val tempoStepper = KantaStepper(context)
            tempoStepper.setValue(String.format(Locale.ROOT, "%.0f%%", tempo * 100f))
            tempoStepper.setOnChangeListener(
                object : KantaStepper.OnChangeListener {
                    override fun onDecrement() {
                        listener?.onTempoDown()
                    }

                    override fun onIncrement() {
                        listener?.onTempoUp()
                    }
                },
            )
            this.tempoStepper = tempoStepper
            tempoCol.addView(tempoLabel)
            tempoCol.addView(tempoStepper)

            // Responsive container: key/tempo sit side by side when the width allows.
            perfContainer =
                object : LinearLayout(context) {
                    private var lastOrientation = -1
                    private var lastGap = 0

                    override fun onMeasure(
                        widthMeasureSpec: Int,
                        heightMeasureSpec: Int,
                    ) {
                        val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
                        val unconstrained = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                        keyCol.measure(unconstrained, unconstrained)
                        tempoCol.measure(unconstrained, unconstrained)
                        val gap = dp(if (compact) 8 else 16)
                        val requiredWidth =
                            keyCol.measuredWidth + tempoCol.measuredWidth +
                                paddingLeft + paddingRight + (if (compact) gap else dp(48))
                        val useHorizontal =
                            availableWidth >=
                                maxOf(
                                    if (compact) 0 else dp(360),
                                    requiredWidth,
                                )
                        val newOrientation = if (useHorizontal) HORIZONTAL else VERTICAL
                        if (newOrientation != lastOrientation || gap != lastGap) {
                            lastOrientation = newOrientation
                            lastGap = gap
                            setOrientation(newOrientation)
                            val colParams = keyCol.layoutParams as LayoutParams
                            colParams.marginEnd = if (useHorizontal) gap else 0
                            colParams.bottomMargin = if (useHorizontal) 0 else gap
                        }
                        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                    }
                }
            perfContainer.setOrientation(VERTICAL)
            perfContainer.setGravity(Gravity.CENTER)
            perfContainer.setPadding(
                (16 * density).toInt(),
                (16 * density).toInt(),
                (16 * density).toInt(),
                (16 * density).toInt(),
            )

            val keyParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            keyParams.bottomMargin = (16 * density).toInt()
            perfContainer.addView(keyCol, keyParams)
            perfContainer.addView(
                tempoCol,
                LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
            )
            addView(perfContainer)
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val shortLandscape = CompactLandscape.applies(this, heightMeasureSpec)
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val playSize = if (shortLandscape) (if (width >= dp(264)) 56 else 48) else 72
            if (shortLandscape != compact || (shortLandscape && playSize != compactPlaySize)) {
                compact = shortLandscape
                compactPlaySize = playSize
                applyCompactLayout(playSize)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        /** Applies the compact/regular insets, margins and play-button size for the current mode. */
        private fun applyCompactLayout(playSize: Int) {
            val inset = dp(if (compact) 8 else 16)
            header.setPadding(inset, dp(if (compact) 0 else 8), inset, dp(if (compact) 0 else 8))
            info.setPadding(inset, dp(if (compact) 2 else 8), inset, dp(if (compact) 0 else 4))
            titleView?.setTextSize(if (compact) 17f else 20f)
            progressRow.setPadding(inset, 0, inset, dp(if (compact) 2 else 8))
            val transportParams = transportViewport.layoutParams as LayoutParams
            transportParams.topMargin = dp(if (compact) 2 else 24)
            transportParams.bottomMargin = dp(if (compact) 4 else 20)
            val t = transport!!
            val play = t.findViewWithTag<View>("kanta.transport.play-pause")!!
            val playParams = play.layoutParams!!
            playParams.width = dp(playSize)
            playParams.height = dp(playSize)
            perfContainer.setPadding(inset, dp(if (compact) 0 else 16), inset, dp(if (compact) 4 else 16))
            t.requestLayout()
        }

        private fun dp(value: Int): Int = Math.round(value * density)

        private fun lyric(
            text: String,
            color: Int,
            sizeSp: Float,
        ): TextView {
            val tv = TextView(context)
            tv.setText(text)
            tv.setTextSize(sizeSp)
            tv.setTextColor(color)
            tv.setTypeface(null, if (sizeSp >= 22f) Typeface.BOLD else Typeface.NORMAL)
            tv.setGravity(Gravity.CENTER)
            tv.setLineSpacing(4f, 1.0f)
            val p = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            p.topMargin = (6 * density).toInt()
            p.bottomMargin = (6 * density).toInt()
            tv.setLayoutParams(p)
            return tv
        }

        fun setSongInfo(
            title: String,
            artist: String,
        ) {
            songTitle = title
            songArtist = artist
            titleView?.setText(title)
            artistView?.setText(artist)
        }

        fun setLyrics(
            l1: String?,
            l2: String?,
            l3: String?,
            l4: String?,
        ) {
            setLyrics(l1, l2, l3, l4, 0f)
        }

        fun setLyrics(
            l1: String?,
            l2: String?,
            l3: String?,
            l4: String?,
            highlightedCharacters: Float,
        ) {
            lyricLine1?.setText(l1 ?: "")
            val line2 = lyricLine2
            if (line2 != null) {
                val line = l2 ?: ""
                val styled = SpannableString(line)
                val end = maxOf(0, minOf(line.length, floor(maxOf(0f, highlightedCharacters)).toInt()))
                if (end > 0) {
                    styled.setSpan(
                        ForegroundColorSpan(KantaTheme.PRIMARY_CYAN),
                        0,
                        end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                }
                line2.setText(styled)
            }
            lyricLine3?.setText(l3 ?: "")
            lyricLine4?.setText(l4 ?: "")
        }

        fun setProgress(p: Float) {
            progress = p
            progressBar?.setProgress(p)
        }

        fun setTimes(
            current: String,
            dur: String,
        ) {
            currentTime = current
            duration = dur
            currentTimeView?.setText(current)
            durationView?.setText(dur)
        }

        fun setPlaying(p: Boolean) {
            if (playing == p) return
            playing = p
            transport?.setPlaying(p)
        }

        fun setTransportCapabilities(canNext: Boolean) {
            val t = transport ?: return
            t.setShuffleEnabled(false)
            t.setPreviousEnabled(false)
            t.setNextEnabled(canNext)
            t.setRepeatEnabled(false)
        }

        fun setKey(k: Int) {
            key = k
            keyStepper?.setValue(if (k > 0) "+" + k else k.toString())
        }

        fun setTempo(t: Float) {
            tempo = t
            tempoStepper?.setValue(String.format(Locale.ROOT, "%.0f%%", t * 100f))
        }
    }

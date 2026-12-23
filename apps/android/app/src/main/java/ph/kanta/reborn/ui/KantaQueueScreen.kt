package ph.kanta.reborn.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ph.kanta.reborn.R
import ph.kanta.reborn.core.ReservationQueue
import ph.kanta.reborn.core.Song
import java.text.Normalizer
import java.util.ArrayList
import java.util.Locale
import java.util.UUID
import java.util.function.ToIntFunction

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
// Unified Up Next split screen: top search pane (capsule + category chips + result
// cards) over the reserved queue pane with the #01 NEXT UP spotlight and drag reorder.
// 1:1 port of the 686-line Java screen; splitting it would break the source-contract pins.
@SuppressLint("ViewConstructor")
@Suppress("LargeClass")
class KantaQueueScreen(
    context: Context,
    private val listener: Listener?,
    private val artworkFor: ToIntFunction<Song>?,
) : LinearLayout(context) {
    interface Listener {
        fun onClear()

        fun onRemove(position: Int)

        fun onItemClicked(position: Int)

        fun onReserve(song: Song)

        fun onPlay(song: Song)

        fun onAddToPlaylist(song: Song)

        /** Committed row order after a drag; the controller re-applies it to the queue. */
        fun onReordered(order: List<UUID>)

        /** Immediate on every keystroke/chip change so a publish rebuild restores the entry. */
        fun onSearchEdited(
            query: String,
            filter: String,
        ) {}

        /** Debounced (200 ms) search + active chip filter. */
        fun onQueryChanged(
            query: String,
            filter: String,
        )
    }

    companion object {
        /** Filters that hide themselves when the library cannot satisfy them. */
        val GENRE_CHIP_IDS = listOf("opm", "pop", "duets", "90s", "rock")

        /** Marks songs already sung this session (re-requests stay legal). */
        const val SANG_PILL = "Sang"
        private const val SEARCH_DEBOUNCE_MS = 200L
        private const val RESERVE_FEEDBACK_MS = 800L
        private const val DRAG_PICKUP_MS = 350L

        // Midnight-navy queue tokens (res/values/colors_kanta_queue.xml); kept as ints so the
        // programmatic build matches the KantaTheme pattern instead of resolving per view.
        private const val BG_RESERVED_PANE: Int = 0xFF080F20.toInt()
        private const val BG_DIVIDER_BAR: Int = 0xFF0A1226.toInt()
        private const val STROKE_SUBTLE: Int = 0xFF1E293B.toInt()
        private const val ACCENT_CYAN: Int = 0xFF38BDF8.toInt()
        private const val ACCENT_CYAN_BRIGHT: Int = 0xFF67E8F9.toInt()
        private const val CHIP_FILL: Int = 0xFF0E172A.toInt()
        private const val CHIP_FILL_ACTIVE: Int = 0xFF16325C.toInt()
        private const val TEXT_SECONDARY: Int = 0xFF94A3B8.toInt()
        private const val TEXT_MUTED: Int = 0xFF64748B.toInt()
        private const val TEXT_CHIP: Int = 0xFFCBD5E1.toInt()
        private const val RESERVE_TEXT: Int = 0xFF041024.toInt()
        private const val ADDED_GREEN: Int = 0xFF22C55E.toInt()

        /** KAR vs MIDI from the media extension — the only format fact the library carries. */
        @JvmStatic
        fun formatPill(song: Song): String {
            val name = song.fileName.lowercase(Locale.ROOT)
            return if (name.endsWith(".mid") || name.endsWith(".midi")) "MIDI" else "KAR"
        }

        /** Best-effort genre from title/artist/file text; null when nothing is detected. */
        @JvmStatic
        fun genrePill(song: Song): String? {
            val hay = haystack(song)
            if (hay.contains("duet") || hay.contains("duo")) return "DUET"
            if (hay.contains("opm") || hay.contains("filipino")) return "OPM"
            if (hay.contains("pop")) return "POP"
            if (hay.contains("90s") || hay.contains("nineties") || hay.contains("1990")) return "90s"
            if (hay.contains("rock")) return "ROCK"
            return null
        }

        /** The single keyword source for the chip filters (queue search + chips). */
        @JvmStatic
        fun genreFilterMatches(
            song: Song,
            filter: String,
        ): Boolean {
            val hay = haystack(song)
            return when (filter) {
                "opm" -> hay.contains("opm") || hay.contains("filipino")
                "pop" -> hay.contains("pop")
                "duets" -> hay.contains("duet") || hay.contains("duo")
                "90s" -> hay.contains("90s") || hay.contains("nineties") || hay.contains("1990")
                "rock" -> hay.contains("rock")
                else -> false
            }
        }

        /** Normalized searchable text for the Up Next chips. */
        @JvmStatic
        fun haystack(song: Song): String {
            val title = song.title + " " + song.artist
            return Normalizer
                .normalize(title, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT) + " " + song.fileName.lowercase(Locale.ROOT)
        }
    }

    private val density = context.resources.displayMetrics.density
    private val mainHandler = Handler(Looper.getMainLooper())
    private val filterIds = ArrayList<String>()
    private val chips = ArrayList<Button>()
    private lateinit var searchInput: EditText
    private lateinit var clearSearch: TextView
    private lateinit var chipRow: LinearLayout
    private lateinit var resultCards: LinearLayout
    private lateinit var resultScroll: ScrollView
    private var pendingResultScrollY = 0
    private lateinit var reservedHeader: TextView
    private lateinit var queueSummary: TextView
    private lateinit var nextUpRows: LinearLayout
    private lateinit var queueRows: LinearLayout
    private var activeFilter = "all"
    private var lastEmitted: String? = null

    /** Library identity the chip availability was computed for (identity-cached scan). */
    private var genreLibrary: List<Song>? = null

    /** Ids of songs already sung this session — result rows show a Sang pill. */
    private var playedIds: Set<String> = emptySet()
    private var pendingSearch: Runnable? = null
    private var pendingDrag: Runnable? = null
    private var dragArmed = false

    init {
        setOrientation(VERTICAL)
        setBackgroundColor(KantaTheme.BG_MAIN)
        build()
    }

    private fun dp(value: Float): Int = (value * density + 0.5f).toInt()

    private fun build() {
        // Top pane: search capsule, category chips and the live result cards (~54%).
        val topPane = LinearLayout(context)
        topPane.setOrientation(VERTICAL)
        topPane.setPadding(dp(16f), dp(10f), dp(16f), dp(6f))

        val capsule = LinearLayout(context)
        capsule.setOrientation(HORIZONTAL)
        capsule.setGravity(Gravity.CENTER_VERTICAL)
        capsule.setPadding(dp(14f), 0, dp(8f), 0)
        capsule.setBackground(KantaLiquidGlass.floatingPill(density))
        capsule.setTag("kanta.queue.search-capsule")
        val searchIcon = ImageView(context)
        searchIcon.setImageResource(R.drawable.kanta_stage_search)
        searchIcon.setContentDescription("")
        searchIcon.setColorFilter(ACCENT_CYAN)
        capsule.addView(searchIcon, LayoutParams(dp(20f), dp(20f)))
        searchInput = EditText(context)
        searchInput.setTag("kanta.queue.search")
        searchInput.setSingleLine(true)
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH)
        searchInput.setHint(R.string.queue_search_hint)
        searchInput.setTextColor(KantaTheme.TEXT_PRIMARY)
        searchInput.setHintTextColor(TEXT_MUTED)
        searchInput.setTextSize(13.5f)
        searchInput.setGravity(Gravity.CENTER_VERTICAL)
        searchInput.setPadding(dp(10f), 0, dp(4f), 0)
        searchInput.setBackground(null)
        // TextWatcher requires all three overrides; only afterTextChanged is used.
        searchInput.addTextChangedListener(
            object : TextWatcher {
                @Suppress("EmptyFunctionBlock")
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                @Suppress("EmptyFunctionBlock")
                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int,
                ) {}

                override fun afterTextChanged(e: Editable?) {
                    clearSearch.visibility = if (e.isNullOrEmpty()) GONE else VISIBLE
                    listener?.onSearchEdited(e.toString(), activeFilter)
                    emitSearchSoon()
                }
            },
        )
        capsule.addView(searchInput, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        clearSearch = TextView(context)
        clearSearch.setText("×")
        clearSearch.setTextSize(20f)
        clearSearch.setTextColor(TEXT_SECONDARY)
        clearSearch.setGravity(Gravity.CENTER)
        clearSearch.setTag("kanta.queue.clear-search")
        clearSearch.setContentDescription(context.getString(R.string.queue_clear_search))
        clearSearch.setOnClickListener {
            searchInput.setText("")
            searchInput.requestFocus()
        }
        clearSearch.visibility = GONE
        capsule.addView(clearSearch, LayoutParams(dp(32f), LayoutParams.MATCH_PARENT))
        topPane.addView(capsule, LayoutParams(LayoutParams.MATCH_PARENT, dp(46f)))

        val chipScroll = HorizontalScrollView(context)
        chipScroll.setScrollbarFadingEnabled(false)
        chipScroll.setHorizontalScrollBarEnabled(false)
        chipScroll.setTag("kanta.queue.chips")
        chipRow = LinearLayout(context)
        chipRow.setOrientation(HORIZONTAL)
        // LinearLayout LP is regenerated to FrameLayout LP by the HorizontalScrollView
        // (checkLayoutParams miss), so the attached child gets identical params.
        val chipRowParams =
            LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        chipScroll.addView(chipRow, chipRowParams)
        addChip(R.string.queue_filter_all, "all")
        addChip(R.string.queue_filter_opm, "opm")
        addChip(R.string.queue_filter_pop, "pop")
        addChip(R.string.queue_filter_duets, "duets")
        addChip(R.string.queue_filter_90s, "90s")
        addChip(R.string.queue_filter_rock, "rock")
        addChip(R.string.queue_filter_favorites, "favorites")
        topPane.addView(chipScroll, chipScrollParams())

        resultScroll = ScrollView(context)
        resultScroll.setFillViewport(true)
        resultScroll.setOverScrollMode(OVER_SCROLL_NEVER)
        resultScroll.setVerticalScrollBarEnabled(false)
        resultScroll.setTag("kanta.queue.results")
        resultCards = LinearLayout(context)
        resultCards.setOrientation(VERTICAL)
        resultCards.setPadding(0, 0, 0, dp(6f))
        // LinearLayout LP is regenerated to FrameLayout LP by the ScrollView
        // (checkLayoutParams miss), so the attached child gets identical params.
        val resultScrollParams =
            LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        resultScroll.addView(resultCards, resultScrollParams)
        topPane.addView(resultScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val topParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.54f)
        topParams.setMargins(0, 0, 0, 0)
        addView(topPane, topParams)

        // Split divider: drag handle pill, live header and Clear All.
        val divider = LinearLayout(context)
        divider.setOrientation(VERTICAL)
        divider.setGravity(Gravity.CENTER_HORIZONTAL)
        divider.setBackgroundColor(BG_DIVIDER_BAR)
        divider.setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
        divider.setTag("kanta.queue.divider")
        val handle = View(context)
        handle.setBackgroundResource(R.drawable.bg_split_handle)
        divider.addView(handle, dividerParams(dp(36f), dp(4f), 0, dp(6f)))
        val dividerRow = LinearLayout(context)
        dividerRow.setOrientation(HORIZONTAL)
        dividerRow.setGravity(Gravity.CENTER_VERTICAL)
        reservedHeader = TextView(context)
        reservedHeader.setTextSize(13.5f)
        reservedHeader.setTypeface(null, Typeface.BOLD)
        reservedHeader.setTextColor(KantaTheme.TEXT_PRIMARY)
        reservedHeader.setLetterSpacing(0.03f)
        reservedHeader.setTag("kanta.queue.header")
        dividerRow.addView(
            reservedHeader,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
            ),
        )
        queueSummary = TextView(context)
        queueSummary.setTextSize(11.5f)
        queueSummary.setTextColor(ACCENT_CYAN)
        queueSummary.setGravity(Gravity.CENTER_VERTICAL)
        queueSummary.setTag("kanta.queue.duration")
        dividerRow.addView(queueSummary, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val clearAll = Button(context)
        clearAll.setText(R.string.queue_clear_all)
        clearAll.setAllCaps(false)
        clearAll.setTextSize(11.5f)
        clearAll.setTextColor(TEXT_SECONDARY)
        clearAll.setBackground(null)
        clearAll.setPadding(dp(8f), 0, dp(8f), 0)
        clearAll.setTag("kanta.queue.clear")
        clearAll.setOnClickListener { listener?.onClear() }
        dividerRow.addView(clearAll, LayoutParams(LayoutParams.WRAP_CONTENT, dp(28f)))
        divider.addView(dividerRow, dividerParams(0, 0, 0, 0))
        addView(divider, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Bottom pane: the reserved setlist (~46%).
        val queuePane = LinearLayout(context)
        queuePane.setOrientation(VERTICAL)
        queuePane.setBackgroundColor(BG_RESERVED_PANE)
        queuePane.setPadding(dp(16f), dp(8f), dp(16f), 0)
        queuePane.setTag("kanta.queue.list")
        nextUpRows = LinearLayout(context)
        nextUpRows.setOrientation(VERTICAL)
        nextUpRows.setTag("kanta.queue.next-up")
        queuePane.addView(nextUpRows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val queueScroll = ScrollView(context)
        queueScroll.setFillViewport(true)
        queueScroll.setOverScrollMode(OVER_SCROLL_NEVER)
        queueScroll.setVerticalScrollBarEnabled(false)
        queueScroll.setTag("kanta.queue.items.scroll")
        queueRows = LinearLayout(context)
        queueRows.setOrientation(VERTICAL)
        queueRows.setTag("kanta.queue.items")
        val queueScrollParams =
            LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        queueScroll.addView(queueRows, queueScrollParams)
        queuePane.addView(queueScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val queueParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.46f)
        addView(queuePane, queueParams)
        setNestedScrollingEnabled(false)

        showEmptyResults()
    }

    private fun chipScrollParams(): LayoutParams {
        val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        params.setMargins(0, dp(8f), 0, dp(6f))
        return params
    }

    private fun dividerParams(
        width: Int,
        height: Int,
        left: Int,
        top: Int,
    ): LayoutParams {
        val params = LayoutParams(width, height)
        params.setMargins(left, top, 0, 0)
        return params
    }

    private fun addChip(
        label: Int,
        id: String,
    ) {
        val chip = Button(context)
        chip.setText(context.getString(label))
        chip.setAllCaps(false)
        chip.setTextSize(11.5f)
        chip.setTypeface(null, Typeface.BOLD)
        chip.setTextColor(TEXT_CHIP)
        chip.setGravity(Gravity.CENTER)
        chip.setPadding(dp(14f), 0, dp(14f), 0)
        chip.setTag("kanta.queue.chip." + id)
        // Every chip except All is hidden until the library proves it matches
        // at least one song: a filter nobody's library can satisfy is noise.
        chip.visibility = if (id == "all") View.VISIBLE else View.GONE
        chip.setOnClickListener { setFilter(id) }
        chips.add(chip)
        filterIds.add(id)
        val chipParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f))
        chipParams.setMargins(0, 0, dp(6f), 0)
        chipRow.addView(chip, chipParams)
    }

    /**
     * Data-driven chips: genre chips (and Favorites) appear only when the
     * current library can satisfy them. The scan is identity-cached on the
     * library list so session publishes do not re-normalize the catalog.
     */
    fun setGenreAvailability(
        library: List<Song>,
        favorites: Collection<String>,
    ) {
        if (library !== genreLibrary) {
            restyleGenreChips(availableGenreIds(library))
            genreLibrary = library
        }
        val favIndex = filterIds.indexOf("favorites")
        if (favIndex >= 0) {
            chips[favIndex].visibility =
                if (favorites.isNotEmpty()) View.VISIBLE else View.GONE
        }
        val activeIndex = filterIds.indexOf(activeFilter)
        if (activeFilter != "all" &&
            (activeIndex < 0 || chips[activeIndex].visibility != View.VISIBLE)
        ) {
            // The active filter lost its chips; fall back to All rather than
            // leaving a hidden filter applied.
            activeFilter = "all"
            restyleChips()
            listener?.onSearchEdited(searchInput.text.toString(), activeFilter)
            emitSearchSoon()
        }
    }

    /** Which genre chips the current library can actually satisfy. */
    private fun availableGenreIds(library: List<Song>): Set<String> {
        val present = HashSet<String>()
        for (song in library) {
            for (id in GENRE_CHIP_IDS) {
                if (id !in present && genreFilterMatches(song, id)) present.add(id)
            }
            if (present.size == GENRE_CHIP_IDS.size) break
        }
        return present
    }

    private fun restyleGenreChips(present: Set<String>) {
        for (i in chips.indices) {
            val id = filterIds[i]
            chips[i].visibility = if (id == "all" || id in present) View.VISIBLE else View.GONE
        }
    }

    /** Songs already sung this session; result rows earn a Sang pill. */
    fun setPlayedIds(ids: Set<String>) {
        playedIds = ids
    }

    private fun setFilter(id: String) {
        if (!filterIds.contains(id) || activeFilter == id) return
        activeFilter = id
        restyleChips()
        listener?.onSearchEdited(searchInput.text.toString(), activeFilter)
        emitSearchSoon()
    }

    private fun restyleChips() {
        for (i in chips.indices) {
            val active = filterIds[i] == activeFilter
            val chip = chips[i]
            chip.setBackground(
                KantaTheme.backgroundDrawable(
                    if (active) CHIP_FILL_ACTIVE else CHIP_FILL,
                    16,
                    if (active) ACCENT_CYAN else STROKE_SUBTLE,
                    1,
                    density,
                ),
            )
            chip.setTextColor(if (active) KantaTheme.TEXT_PRIMARY else TEXT_CHIP)
            chip.isSelected = active
        }
    }

    fun restoreSearch(
        query: String?,
        filter: String?,
    ) {
        if (filter != null) activeFilter = if (filterIds.contains(filter)) filter else "all"
        restyleChips()
        searchInput.setText(query ?: "")
    }

    private fun emitSearchSoon() {
        val key = searchInput.text.toString() + "|" + activeFilter
        if (key == lastEmitted) return
        pendingSearch?.let(mainHandler::removeCallbacks)
        val search: Runnable =
            Runnable {
                pendingSearch = null
                lastEmitted = searchInput.text.toString() + "|" + activeFilter
                listener?.onQueryChanged(searchInput.text.toString(), activeFilter)
            }
        pendingSearch = search
        mainHandler.postDelayed(search, SEARCH_DEBOUNCE_MS)
    }

    // Result cards ---------------------------------------------------------------

    fun setMatches(songs: List<Song>) {
        pendingResultScrollY = resultScroll.scrollY
        resultCards.removeAllViews()
        if (songs.isEmpty()) {
            showEmptyResults()
            return
        }
        for (song in songs) resultCards.addView(resultCard(song))
        resultScroll.post { resultScroll.scrollTo(0, pendingResultScrollY) }
    }

    private fun showEmptyResults() {
        val empty = TextView(context)
        empty.setText(R.string.stage_search_preview_empty)
        empty.setTextSize(12.5f)
        empty.setTextColor(TEXT_MUTED)
        empty.setGravity(Gravity.CENTER)
        empty.setTag("kanta.queue.results.empty")
        empty.setPadding(0, dp(24f), 0, dp(24f))
        resultCards.addView(empty)
    }

    private fun resultCard(song: Song): LinearLayout {
        val card = LinearLayout(context)
        card.setOrientation(HORIZONTAL)
        card.setGravity(Gravity.CENTER_VERTICAL)
        card.setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        card.setBackground(KantaLiquidGlass.heroCard(density))
        card.setTag("kanta.queue.result")
        val cardParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        cardParams.setMargins(0, dp(4f), 0, dp(4f))
        card.setLayoutParams(cardParams)

        val codeColumn = LinearLayout(context)
        codeColumn.setOrientation(VERTICAL)
        codeColumn.setGravity(Gravity.CENTER_HORIZONTAL)
        val code = TextView(context)
        code.setText(if (song.code.isEmpty()) "· · ·" else song.code)
        code.setTextSize(11f)
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        code.setTextColor(ACCENT_CYAN)
        code.setGravity(Gravity.CENTER)
        code.setBackgroundResource(R.drawable.bg_song_code_badge)
        codeColumn.addView(code, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(22f)))
        val thumbRow = LinearLayout(context)
        thumbRow.setOrientation(HORIZONTAL)
        thumbRow.setGravity(Gravity.CENTER)
        val thumb = ImageView(context)
        val art = artworkFor?.applyAsInt(song) ?: 0
        if (art != 0) thumb.setImageResource(art)
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP)
        thumb.setBackgroundResource(R.drawable.bg_tag_pill)
        thumb.setClipToOutline(true)
        thumb.setContentDescription("")
        thumbRow.addView(thumb, LinearLayout.LayoutParams(dp(24f), dp(24f)))
        val mic = ImageView(context)
        mic.setImageResource(R.drawable.ic_mic_badge)
        mic.setContentDescription("")
        val micParams = LinearLayout.LayoutParams(dp(14f), dp(14f))
        micParams.setMargins(dp(4f), 0, 0, 0)
        thumbRow.addView(mic, micParams)
        val thumbParams =
            LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                dp(26f),
            )
        thumbParams.setMargins(0, dp(4f), 0, 0)
        codeColumn.addView(thumbRow, thumbParams)
        card.addView(codeColumn, LayoutParams(dp(56f), LayoutParams.WRAP_CONTENT))

        val info = LinearLayout(context)
        info.setOrientation(VERTICAL)
        val title = TextView(context)
        title.setText(song.title)
        title.setTextSize(13.5f)
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(KantaTheme.TEXT_PRIMARY)
        title.setSingleLine(true)
        title.setEllipsize(TextUtils.TruncateAt.END)
        info.addView(title)
        val artist = TextView(context)
        artist.setText(if (song.artist.isEmpty()) "—" else song.artist)
        artist.setTextSize(11.5f)
        artist.setTextColor(TEXT_SECONDARY)
        artist.setSingleLine(true)
        artist.setEllipsize(TextUtils.TruncateAt.END)
        info.addView(artist)
        val pills = LinearLayout(context)
        pills.setOrientation(HORIZONTAL)
        pills.setGravity(Gravity.CENTER_VERTICAL)
        addPill(pills, formatPill(song), 0, dp(5f))
        val genre = genrePill(song)
        if (genre != null) addPill(pills, genre, dp(5f), dp(5f))
        if (playedIds.contains(song.id)) addPill(pills, SANG_PILL, dp(5f), dp(5f))
        val pillParams =
            LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
            )
        pillParams.setMargins(0, dp(5f), 0, 0)
        info.addView(pills, pillParams)
        card.addView(info, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val reserve = Button(context)
        reserve.setText(R.string.queue_reserve_button)
        reserve.setAllCaps(false)
        reserve.setTextSize(10.5f)
        reserve.setTypeface(null, Typeface.BOLD)
        reserve.setTextColor(RESERVE_TEXT)
        reserve.setGravity(Gravity.CENTER)
        reserve.setPadding(dp(12f), 0, dp(12f), 0)
        reserve.setMinWidth(dp(92f))
        reserve.setMinimumWidth(dp(92f))
        reserve.setBackground(KantaTheme.backgroundDrawable(ACCENT_CYAN_BRIGHT, 17, 0, 0, density))
        reserve.setTag("kanta.queue.reserve")
        reserve.setContentDescription(context.getString(R.string.stage_reserve_result, song.title, song.code))
        reserve.setOnClickListener { reserveFeedback(reserve, song) }
        card.addView(reserve, LayoutParams(dp(92f), dp(34f)))

        val play = ImageView(context)
        play.setImageResource(R.drawable.kanta_play_color)
        play.setColorFilter(ACCENT_CYAN)
        play.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
        play.setPadding(dp(7f), dp(7f), dp(7f), dp(7f))
        play.setBackgroundResource(R.drawable.bg_stage_secondary_pill)
        play.setContentDescription("Play ${song.title}")
        play.setTag("kanta.queue.play-result")
        play.setOnClickListener { listener?.onPlay(song) }
        val playParams = LayoutParams(dp(40f), dp(34f))
        playParams.setMargins(dp(6f), 0, 0, 0)
        card.addView(play, playParams)

        val playlist = ImageView(context)
        playlist.setImageResource(R.drawable.ic_bookmark_playlist)
        playlist.setColorFilter(ACCENT_CYAN)
        playlist.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
        playlist.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        playlist.setBackgroundResource(R.drawable.bg_stage_secondary_pill)
        playlist.setContentDescription("Add ${song.title} to a playlist")
        playlist.setTag("kanta.queue.playlist")
        playlist.setOnClickListener { listener?.onAddToPlaylist(song) }
        val playlistParams = LayoutParams(dp(40f), dp(34f))
        playlistParams.setMargins(dp(6f), 0, 0, 0)
        card.addView(playlist, playlistParams)
        return card
    }

    /** Tactile confirmation: the button shows ADDED, then the reservation commits. */
    private fun reserveFeedback(
        reserve: Button,
        song: Song,
    ) {
        if (!reserve.isEnabled) return
        reserve.setEnabled(false)
        reserve.setText(R.string.queue_added)
        reserve.setBackground(KantaTheme.backgroundDrawable(ADDED_GREEN, 17, 0, 0, density))
        mainHandler.postDelayed({
            listener?.onReserve(song)
        }, RESERVE_FEEDBACK_MS)
    }

    private fun addPill(
        row: LinearLayout,
        label: String,
        leftMargin: Int,
        topMargin: Int,
    ) {
        val pill = TextView(context)
        pill.setText(label)
        pill.setTextSize(9.5f)
        pill.setTypeface(null, Typeface.BOLD)
        pill.setTextColor(TEXT_CHIP)
        pill.setGravity(Gravity.CENTER)
        pill.setPadding(dp(6f), dp(1f), dp(6f), dp(1f))
        pill.setBackgroundResource(R.drawable.bg_tag_pill)
        val params =
            LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
            )
        params.setMargins(leftMargin, topMargin, 0, 0)
        row.addView(pill, params)
    }

    // Reserved queue rows ---------------------------------------------------------

    fun setQueue(entries: List<ReservationQueue.Entry>) {
        reservedHeader.setText(context.getString(R.string.queue_reserved_header, entries.size))
        queueSummary.setText(
            context.resources.getQuantityString(R.plurals.queue_song_count, entries.size, entries.size),
        )
        nextUpRows.removeAllViews()
        queueRows.removeAllViews()
        if (entries.isEmpty()) {
            val empty = TextView(context)
            empty.setText(R.string.queue_empty_queue)
            empty.setTextSize(12.5f)
            empty.setTextColor(TEXT_MUTED)
            empty.setGravity(Gravity.CENTER)
            empty.setTag("kanta.queue.items.empty")
            empty.setPadding(0, dp(12f), 0, dp(12f))
            nextUpRows.addView(empty)
            return
        }
        nextUpRows.addView(queueRow(entries[0], 0))
        for (i in 1 until entries.size) queueRows.addView(queueRow(entries[i], i))
    }

    @SuppressLint("ClickableViewAccessibility") // Long-press pickup is a drag, not a click.
    private fun queueRow(entry: ReservationQueue.Entry, index: Int): LinearLayout {
        val nextUp = index == 0
        val row = LinearLayout(context)
        row.setOrientation(HORIZONTAL)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        row.setBackground(KantaLiquidGlass.heroCard(density))
        row.setTag("kanta.queue.item")
        row.setTag(R.id.kanta_queue_entry_id, entry.id)
        row.setClickable(true)
        row.setOnClickListener { listener?.onItemClicked(index) }
        val rowParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        rowParams.setMargins(0, dp(4f), 0, dp(4f))
        row.setLayoutParams(rowParams)

        val drag = ImageView(context)
        drag.setImageResource(R.drawable.ic_drag_dots)
        drag.setContentDescription(context.getString(R.string.queue_drag_handle))
        drag.setTag("kanta.queue.drag")
        drag.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragArmed = true
                    val pickup: Runnable =
                        Runnable {
                            pendingDrag = null
                            if (dragArmed) startDrag(row)
                        }
                    pendingDrag = pickup
                    mainHandler.postDelayed(pickup, DRAG_PICKUP_MS)
                    false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragArmed = false
                    pendingDrag?.let(mainHandler::removeCallbacks)
                    false
                }
                else -> false
            }
        }
        row.addView(drag, LayoutParams(dp(20f), dp(24f)))

        val positionBadge = TextView(context)
        positionBadge.setText(
            if (nextUp) {
                "01 " + context.getString(R.string.queue_next_up)
            } else {
                String.format(Locale.ROOT, "%02d", index + 1)
            },
        )
        positionBadge.setTextSize(10.5f)
        positionBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        positionBadge.setTextColor(ACCENT_CYAN)
        positionBadge.setGravity(Gravity.CENTER)
        positionBadge.setMinWidth(dp(32f))
        positionBadge.setMinimumWidth(dp(32f))
        positionBadge.setPadding(dp(8f), 0, dp(8f), 0)
        positionBadge.setBackgroundResource(R.drawable.bg_song_code_badge)
        positionBadge.setTag("kanta.queue.position")
        val badgeParams =
            LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                dp(24f),
            )
        badgeParams.setMargins(dp(6f), 0, 0, 0)
        row.addView(positionBadge, badgeParams)

        val info = LinearLayout(context)
        info.setOrientation(VERTICAL)
        val title = TextView(context)
        title.setText(entry.song.title)
        title.setTextSize(13f)
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(KantaTheme.TEXT_PRIMARY)
        title.setSingleLine(true)
        title.setEllipsize(TextUtils.TruncateAt.END)
        info.addView(title)
        val subtitle = TextView(context)
        val by = if (entry.singer.isEmpty()) "Me" else entry.singer
        subtitle.setText(context.getString(R.string.queue_reserved_subtitle, entry.song.artist, by))
        subtitle.setTextSize(11f)
        subtitle.setTextColor(TEXT_SECONDARY)
        subtitle.setSingleLine(true)
        subtitle.setEllipsize(TextUtils.TruncateAt.END)
        info.addView(subtitle)
        row.addView(info, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        if (nextUp) {
            val play = ImageView(context)
            play.setImageResource(R.drawable.kanta_play_color)
            play.setContentDescription(context.getString(R.string.queue_sing_now))
            play.setTag("kanta.queue.play")
            play.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
            play.setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
            play.setOnClickListener { listener?.onItemClicked(0) }
            row.addView(play, LayoutParams(dp(40f), dp(34f)))
        }

        val remove = ImageView(context)
        remove.setImageResource(R.drawable.ic_close_small)
        remove.setColorFilter(TEXT_SECONDARY)
        remove.setContentDescription(context.getString(R.string.queue_remove_song, entry.song.title))
        remove.setTag("kanta.queue.remove")
        remove.setScaleType(ImageView.ScaleType.CENTER_INSIDE)
        remove.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        remove.setOnClickListener { listener?.onRemove(index) }
        row.addView(remove, LayoutParams(dp(40f), dp(34f)))
        return row
    }

    // Drag reorder: long-press the 6-dot handle, then drag the row to a new slot. --

    private fun orderedQueueRows(): List<View> {
        val ordered = ArrayList<View>()
        for (i in 0 until nextUpRows.childCount) ordered.add(nextUpRows.getChildAt(i))
        for (i in 0 until queueRows.childCount) ordered.add(queueRows.getChildAt(i))
        return ordered
    }

    /** Move the row to the slot the drag is over; a no-op when that is its current slot. */
    private fun relocateRow(
        row: View,
        target: Int,
    ) {
        val current = orderedQueueRows().indexOf(row)
        if (target != current) {
            (row.parent as ViewGroup).removeView(row)
            if (target == 0) {
                nextUpRows.addView(row, 0)
            } else {
                queueRows.addView(row, minOf(target - 1, queueRows.childCount))
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility") // A drop commits order; it must not fire the row click.
    private fun startDrag(row: View) {
        dragArmed = false
        val scroll = queueRows.parent as ViewGroup
        row.elevation = dp(12f).toFloat()
        row.alpha = 0.92f
        row.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    scroll.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    var target = 0
                    val orderedRows = orderedQueueRows()
                    for (child in orderedRows) {
                        if (child == row) continue
                        val childLocation = intArrayOf(0, 0)
                        child.getLocationOnScreen(childLocation)
                        if (event.rawY >= childLocation[1] + child.height / 2f) target++
                    }
                    relocateRow(row, target)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    row.setOnTouchListener(null)
                    row.elevation = 0f
                    row.alpha = 1f
                    scroll.requestDisallowInterceptTouchEvent(false)
                    val order = ArrayList<UUID>()
                    for (item in orderedQueueRows()) {
                        val id = item.getTag(R.id.kanta_queue_entry_id)
                        if (id is UUID) order.add(id)
                    }
                    if (listener != null && order.size == orderedQueueRows().size) {
                        listener.onReordered(order)
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onDetachedFromWindow() {
        pendingSearch?.let(mainHandler::removeCallbacks)
        pendingSearch = null
        pendingDrag?.let(mainHandler::removeCallbacks)
        pendingDrag = null
        super.onDetachedFromWindow()
    }
}

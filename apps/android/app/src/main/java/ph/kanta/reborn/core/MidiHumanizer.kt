package ph.kanta.reborn.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Deterministic, rule-based MIDI humanizer for the SoundFont playback path.
 *
 * One pure transformation over the parsed [MidiLyrics.Document] message list: the caller
 * ([ph.kanta.reborn.SoundFontPlayback]) runs it once per track on its synthesis worker
 * before the first message reaches the native engine, so seeking and tempo changes never
 * re-humanize.
 *
 * Rules: metric accenting (velocity), chord voicing, gaussian jitter, chord roll, ballad
 * pocket, percussion life, smart sustain (CC64) and expression swells (CC11). Timing is
 * expressed in source milliseconds, derived from the tempo meta events through [Grid].
 *
 * Invariants held by construction: velocities stay in 1..127, no event ever moves earlier
 * than its source time (all offsets are non-negative), source event order is preserved
 * (the output timeline is clamped to be non-decreasing), note-on/note-off pairing is kept
 * by shifting a release with its strike, and injected controllers are rate limited.
 *
 * Every random offset is derived from a hash of (file fingerprint, channel, tick, key), so
 * the same input file always produces byte-identical output events.
 */
object MidiHumanizer {
    private const val DRUM_CHANNEL = 9
    private const val SUSTAIN_CONTROLLER = 64
    private const val EXPRESSION_CONTROLLER = 11
    private const val UNCHANGED = -1
    private const val MIN_VELOCITY = 1
    private const val MAX_VELOCITY = 127
    private const val DYNAMICS_SPREAD_LIMIT = 20.0
    private const val DOWNBEAT_OFFSET = 12
    private const val BACKBEAT_OFFSET = -2
    private const val OFF_BEAT_OFFSET = -15
    private const val ON_GRID_TOLERANCE = 0.1
    private const val CHORD_SIZE = 3
    private const val TOP_NOTE_OFFSET = 10
    private const val INNER_NOTE_OFFSET = -4
    private const val JITTER_SIGMA = 5.0
    private const val JITTER_LIMIT = 7
    private const val ROLL_MIN_MS = 8
    private const val ROLL_MAX_MS = 20
    private const val POCKET_MIN_MS = 10
    private const val POCKET_MAX_MS = 25
    private const val PERCUSSION_MIN_MS = 3
    private const val PERCUSSION_MAX_MS = 8
    private const val SLOW_TEMPO_MICROSECONDS = 500000
    private const val SUSTAIN_AFTER_STRIKE_MS = 3L
    private const val SUSTAIN_BEFORE_STRIKE_MS = 15L
    private const val SUSTAIN_AFTER_RELEASE_MS = 50L
    private const val SUSTAIN_ROLL_CLEARANCE_MS = 5L
    private const val SUSTAIN_PAIR_WINDOW_MS = 50L

    // The CC11 swell is a parabolic arc from SWELL_FLOOR to FLOOR + RANGE (115).
    private const val SWELL_FLOOR = 85
    private const val SWELL_RANGE = 30
    private const val SWELL_TAPER = 20
    private const val SWELL_TAPER_START = 0.85
    private const val SWELL_SUBSTEPS = 4
    private const val SWELL_NEUTRAL_EXPRESSION = 100
    private const val MAX_SWELL_EVENTS = 64
    private const val INJECTED_CC_SPACING_MS = 125L
    private const val RELEASE_MARGIN_MS = 15L
    private const val TWO_PI = 6.283185307179586

    /** Piano (0-7) and guitar (24-31) families: the roll and sustain rule channels. */
    private val ROLL_PROGRAMS = (0..7).toSet() + (24..31).toSet()

    /** Strings (48-55), organ (16-19) and brass (56-63) swell on long notes. */
    private val SWELL_PROGRAMS = (48..55).toSet() + (16..19).toSet() + (56..63).toSet()

    private val HAT_KEYS = (42..46).toSet()
    private val SECONDARY_PERCUSSION_KEYS = (47..59).toSet()
    private const val SNARE_KEY_SOFT = 39
    private const val SNARE_KEY = 38

    @JvmStatic
    fun humanize(document: MidiLyrics.Document): MidiLyrics.Document {
        if (document.messages.isEmpty()) return document
        val grid = Grid.of(document)
        val seed = fingerprint(document.messages)
        val scan = Scan.of(document.messages)
        val changes = Array(document.messages.size) { Change() }
        val groups = groupNotes(scan.notes)
        shapeVelocities(scan, groups, grid, seed, changes)
        shapeTiming(groups, grid, seed, changes)
        val injected = injectControllers(scan, groups, grid, changes)
        return rebuild(document, changes, injected)
    }

    // ---- velocity shaping -------------------------------------------------------------

    private fun shapeVelocities(
        scan: Scan,
        groups: Map<Long, List<Note>>,
        grid: Grid,
        seed: Long,
        changes: Array<Change>,
    ) {
        val spread = velocitySpread(scan.notes)
        for (group in groups.values) {
            val ordered = group.sortedBy { it.key }
            val scale = dynamicsScale(spread[group[0].channel])
            for (note in group) {
                if (note.channel == DRUM_CHANNEL) continue
                val accent = (accentOffset(note.ms, grid) * scale).roundToInt()
                val voicing = voicingOffset(ordered, note)
                val jitter = jitter(seed, note, grid)
                changes[note.index].velocity =
                    (note.velocity + accent + voicing + jitter).coerceIn(MIN_VELOCITY, MAX_VELOCITY)
            }
        }
    }

    /** Wide source dynamics keep their shape: offsets shrink below the 20-step spread. */
    private fun dynamicsScale(spread: Int): Double {
        val limit = DYNAMICS_SPREAD_LIMIT
        return if (spread > limit) limit / spread else 1.0
    }

    private fun velocitySpread(notes: List<Note>): IntArray {
        val low = IntArray(16) { MAX_VELOCITY }
        val high = IntArray(16) { MIN_VELOCITY }
        for (note in notes) {
            if (note.velocity < low[note.channel]) low[note.channel] = note.velocity
            if (note.velocity > high[note.channel]) high[note.channel] = note.velocity
        }
        return IntArray(16) { high[it] - low[it] }
    }

    private fun accentOffset(
        ms: Long,
        grid: Grid,
    ): Int {
        val position = grid.beatPosition(ms)
        if (position.offsetInBeat > ON_GRID_TOLERANCE) return OFF_BEAT_OFFSET
        val beatInBar = ((position.beat % grid.numerator) + grid.numerator) % grid.numerator
        return if (beatInBar % 2L == 0L) DOWNBEAT_OFFSET else BACKBEAT_OFFSET
    }

    private fun voicingOffset(
        ordered: List<Note>,
        note: Note,
    ): Int =
        when {
            ordered.size < CHORD_SIZE -> 0
            note.key == ordered[ordered.size - 1].key -> TOP_NOTE_OFFSET
            note.key == ordered[0].key -> 0
            else -> INNER_NOTE_OFFSET
        }

    private fun jitter(
        seed: Long,
        note: Note,
        grid: Grid,
    ): Int {
        val roll = Hash.of(seed, note.channel.toLong(), grid.tickAt(note.ms), note.key.toLong())
        val raw = JITTER_SIGMA * Hash.gaussian(roll)
        return raw.roundToInt().coerceIn(-JITTER_LIMIT, JITTER_LIMIT)
    }

    // ---- micro timing -----------------------------------------------------------------

    private fun shapeTiming(
        groups: Map<Long, List<Note>>,
        grid: Grid,
        seed: Long,
        changes: Array<Change>,
    ) {
        for (group in groups.values) {
            val ordered = group.sortedBy { it.key }
            if (ordered.size >= CHORD_SIZE && isRollChannel(ordered[0])) {
                applyRoll(ordered, grid, seed, changes)
            }
            for (note in ordered) {
                if (note.channel == DRUM_CHANNEL) {
                    changes[note.index].delay += drumOffset(note, grid, seed)
                }
                if (note.releaseIndex >= 0) {
                    changes[note.releaseIndex].delay = changes[note.index].delay
                }
            }
        }
    }

    private fun isRollChannel(note: Note): Boolean = note.channel != DRUM_CHANNEL && note.program in ROLL_PROGRAMS

    private fun applyRoll(
        ordered: List<Note>,
        grid: Grid,
        seed: Long,
        changes: Array<Change>,
    ) {
        var cumulative = 0L
        for (index in 1 until ordered.size) {
            val note = ordered[index]
            cumulative +=
                Hash.between(
                    Hash.of(seed, note.channel.toLong(), grid.tickAt(note.ms), note.key.toLong()),
                    ROLL_MIN_MS,
                    ROLL_MAX_MS,
                )
            changes[note.index].delay += cumulative
        }
    }

    /**
     * On a ballad grid the snare sits behind the beat; kick and bass stay on it, and the
     * hats only breathe. Offsets are positive so no event can move earlier than source.
     */
    private fun drumOffset(
        note: Note,
        grid: Grid,
        seed: Long,
    ): Long {
        val roll = Hash.of(seed, note.channel.toLong(), grid.tickAt(note.ms), note.key.toLong())
        val pocket = grid.microsecondsAt(note.ms) > SLOW_TEMPO_MICROSECONDS
        return when {
            note.key == SNARE_KEY || note.key == SNARE_KEY_SOFT ->
                if (pocket) Hash.between(roll, POCKET_MIN_MS, POCKET_MAX_MS).toLong() else 0L
            note.key in HAT_KEYS || note.key in SECONDARY_PERCUSSION_KEYS ->
                Hash.between(roll, PERCUSSION_MIN_MS, PERCUSSION_MAX_MS).toLong()
            else -> 0L
        }
    }

    // ---- controller injection ---------------------------------------------------------

    private fun injectControllers(
        scan: Scan,
        groups: Map<Long, List<Note>>,
        grid: Grid,
        changes: Array<Change>,
    ): List<Injection> {
        val injections = ArrayList<Injection>()
        injections += sustainInjections(scan, groups, changes)
        injections += expressionInjections(scan, grid)
        return rateLimit(injections)
    }

    private fun sustainInjections(
        scan: Scan,
        groups: Map<Long, List<Note>>,
        changes: Array<Change>,
    ): List<Injection> {
        val out = ArrayList<Injection>()
        for (channel in 0 until 16) {
            if (channel != DRUM_CHANNEL && !scan.sourceSustain[channel]) {
                out += channelSustain(groups, channel, changes)
            }
        }
        return out
    }

    /** Pedal down after and up before each chord strike on roll-program segments of a channel. */
    private fun channelSustain(
        groups: Map<Long, List<Note>>,
        channel: Int,
        changes: Array<Change>,
    ): List<Injection> {
        val out = ArrayList<Injection>()
        val strikes = chordStrikes(groups, channel, changes)
        if (strikes.isEmpty()) return out

        out +=
            Injection(
                strikes[0].ms + SUSTAIN_AFTER_STRIKE_MS,
                channel,
                SUSTAIN_CONTROLLER,
                MAX_VELOCITY,
                strikes[0].track,
            )

        for (index in 1 until strikes.size) {
            val prev = strikes[index - 1]
            val strike = strikes[index]
            var off = strike.ms - SUSTAIN_BEFORE_STRIKE_MS
            if (prev.latestReleaseMs > 0L) {
                off = minOf(off, prev.latestReleaseMs + SUSTAIN_AFTER_RELEASE_MS)
            }
            val minOff = maxOf(prev.ms + SUSTAIN_AFTER_STRIKE_MS + 1L, prev.lastOnMs + SUSTAIN_ROLL_CLEARANCE_MS)
            if (off >= minOff && off < strike.ms) {
                out += Injection(off, channel, SUSTAIN_CONTROLLER, 0, strike.track)
            }
            out +=
                Injection(
                    strike.ms + SUSTAIN_AFTER_STRIKE_MS,
                    channel,
                    SUSTAIN_CONTROLLER,
                    MAX_VELOCITY,
                    strike.track,
                )
        }

        val last = strikes[strikes.lastIndex]
        val finalOff =
            if (last.latestReleaseMs > 0L) {
                maxOf(last.latestReleaseMs + SUSTAIN_AFTER_RELEASE_MS, last.lastOnMs + SUSTAIN_ROLL_CLEARANCE_MS)
            } else {
                last.lastOnMs + SUSTAIN_AFTER_RELEASE_MS
            }
        out += Injection(finalOff, channel, SUSTAIN_CONTROLLER, 0, last.track)
        return out
    }

    /**
     * One chord strike on a channel: strike time, rolled tail (last note-on after roll
     * delays) and the chord's latest release, all including humanizer delays.
     */
    private class StrikeSpan(
        val ms: Long,
        val lastOnMs: Long,
        val latestReleaseMs: Long,
        val track: Int,
    ) {
        constructor(
            head: Note,
            group: List<Note>,
            changes: Array<Change>,
        ) :
            this(
                head.ms,
                group.maxOf { it.ms + changes[it.index].delay },
                latestReleaseMs(group, changes),
                head.track,
            )

        companion object {
            private fun latestReleaseMs(
                group: List<Note>,
                changes: Array<Change>,
            ): Long {
                var latest = -1L
                for (note in group) {
                    if (note.releaseMs < 0L) continue
                    val relDelay = if (note.releaseIndex >= 0) changes[note.releaseIndex].delay else 0L
                    val relMs = note.releaseMs + relDelay
                    if (relMs > latest) latest = relMs
                }
                return latest
            }
        }
    }

    /**
     * Group heads where the sounding pitch-class set changes while a roll program is active,
     * in time order, carrying the rolled tail and latest release of the chord.
     */
    private fun chordStrikes(
        groups: Map<Long, List<Note>>,
        channel: Int,
        changes: Array<Change>,
    ): List<StrikeSpan> {
        val strikes = ArrayList<StrikeSpan>()
        var previous: List<Int>? = null
        for (group in groups.values) {
            val head = group[0]
            if (head.channel != channel) continue
            if (head.program in ROLL_PROGRAMS) {
                val pitches = group.map { it.key % 12 }.distinct().sorted()
                if (pitches != previous) {
                    strikes += StrikeSpan(head, group, changes)
                    previous = pitches
                }
            } else {
                // A non-roll segment breaks chord continuity for this channel.
                previous = null
            }
        }
        return strikes
    }

    private fun expressionInjections(
        scan: Scan,
        grid: Grid,
    ): List<Injection> {
        val out = ArrayList<Injection>()
        val notesByChannel = scan.notes.groupBy { it.channel }
        for ((channel, channelNotes) in notesByChannel) {
            if (channel == DRUM_CHANNEL || scan.sourceExpression[channel]) continue
            // Notes are scanned in event order, which is not chronological when two
            // tracks share a channel; the "next note" reset decision needs time order.
            out += swellForChannel(scan, grid, channelNotes.sortedBy { it.ms })
        }
        return out
    }

    /** Swell arcs (plus neutral resets) for the time-ordered notes of one channel. */
    private fun swellForChannel(
        scan: Scan,
        grid: Grid,
        ordered: List<Note>,
    ): List<Injection> {
        val out = ArrayList<Injection>()
        for (i in ordered.indices) {
            val note = ordered[i]
            val beat = grid.beatMillis(note.ms)
            if (swellEligible(scan, note, beat)) {
                out += swell(note, beat / SWELL_SUBSTEPS)
                if (needsNeutralReset(scan, grid, ordered, i)) {
                    out +=
                        Injection(
                            note.releaseMs,
                            note.channel,
                            EXPRESSION_CONTROLLER,
                            SWELL_NEUTRAL_EXPRESSION,
                            note.track,
                        )
                }
            }
        }
        return out
    }

    /**
     * A swell note is followed by a neutral CC11 reset unless the channel's next note
     * starts immediately (overlapping) and is itself swell-eligible.
     */
    private fun needsNeutralReset(
        scan: Scan,
        grid: Grid,
        ordered: List<Note>,
        index: Int,
    ): Boolean {
        val note = ordered[index]
        if (note.releaseMs <= 0L) return false
        val next = ordered.getOrNull(index + 1) ?: return true
        val continuous =
            next.ms <= note.releaseMs && swellEligible(scan, next, grid.beatMillis(next.ms))
        return !continuous
    }

    /** A swell needs a swell-family program and one full beat inside the note. */
    private fun swellEligible(
        scan: Scan,
        note: Note,
        beat: Double,
    ): Boolean {
        if (note.channel == DRUM_CHANNEL || scan.sourceExpression[note.channel]) return false
        return note.program in SWELL_PROGRAMS && note.releaseMs - note.ms > beat
    }

    private fun swell(
        note: Note,
        step: Double,
    ): List<Injection> {
        val out = ArrayList<Injection>()
        val span = note.releaseMs - RELEASE_MARGIN_MS - note.ms
        if (span <= 0) return out
        // The event count is span/step, and step comes from the file's tempo: a corrupt
        // absurdly-fast tempo (FF 51 03 00 00 01 = 1 us per quarter) would otherwise
        // inject tens of millions of CC events for one sustained note and stall the
        // playback worker (field report KANTA-59965183). Cap the arc at
        // MAX_SWELL_EVENTS points; the full span is still covered.
        val safeStep = maxOf(step, span / MAX_SWELL_EVENTS.toDouble())
        var offset = safeStep
        while (offset < span) {
            val fraction = offset / span
            var value = SWELL_FLOOR + SWELL_RANGE * 4.0 * fraction * (1.0 - fraction)
            if (fraction > SWELL_TAPER_START) {
                value -= (fraction - SWELL_TAPER_START) / (1.0 - SWELL_TAPER_START) * SWELL_TAPER
            }
            out +=
                Injection(
                    note.ms + offset.toLong(),
                    note.channel,
                    EXPRESSION_CONTROLLER,
                    value.roundToInt().coerceIn(0, MAX_VELOCITY),
                    note.track,
                )
            offset += safeStep
        }
        return out
    }

    /**
     * At most eight injected controller events per second on any channel. A sustain
     * pedal-up followed within [SUSTAIN_PAIR_WINDOW_MS] by its pedal-down is one
     * physical pedal action: the pair is accepted or dropped together so the spacing
     * cap can never split it and leave the pedal stranded.
     */
    private fun rateLimit(injections: List<Injection>): List<Injection> {
        val accepted = ArrayList<Injection>(injections.size)
        val lastAccepted = LongArray(16) { Long.MIN_VALUE }
        val ordered = injections.sortedWith(compareBy({ it.controller != SUSTAIN_CONTROLLER }, { it.ms }))
        var index = 0
        while (index < ordered.size) {
            val current = ordered[index]
            val end = if (isPedalPair(ordered, index)) index + 2 else index + 1
            val gesture = ordered.subList(index, end)
            val last = lastAccepted[current.channel]
            val isFinalPedalRelease =
                current.controller == SUSTAIN_CONTROLLER &&
                    current.value == 0 &&
                    end == index + 1
            if (isFinalPedalRelease || last == Long.MIN_VALUE || current.ms - last >= INJECTED_CC_SPACING_MS) {
                accepted += gesture
                lastAccepted[current.channel] = gesture[gesture.lastIndex].ms
            }
            index = end
        }
        return accepted.sortedBy { it.ms }
    }

    /** A pedal-up followed within the gesture window by its pedal-down. */
    private fun isPedalPair(
        ordered: List<Injection>,
        index: Int,
    ): Boolean {
        val current = ordered[index]
        val nextIndex = index + 1
        if (current.controller != SUSTAIN_CONTROLLER || nextIndex >= ordered.size) return false
        val next = ordered[nextIndex]
        return next.controller == SUSTAIN_CONTROLLER && next.ms - current.ms <= SUSTAIN_PAIR_WINDOW_MS
    }

    // ---- assembly -----------------------------------------------------------------------

    private fun rebuild(
        document: MidiLyrics.Document,
        changes: Array<Change>,
        injected: List<Injection>,
    ): MidiLyrics.Document {
        val messages = document.messages
        val out = ArrayList<MidiLyrics.Message>(messages.size + injected.size)
        var next = 0
        var floorMs = 0L

        fun emit(message: MidiLyrics.Message) {
            val ms = maxOf(message.milliseconds, floorMs)
            floorMs = ms
            out +=
                if (ms == message.milliseconds) {
                    message
                } else {
                    MidiLyrics.Message(ms, message.status, message.a, message.b, message.track, message.payload)
                }
        }
        for (index in messages.indices) {
            val source = messages[index]
            val until = maxOf(source.milliseconds + changes[index].delay, floorMs)
            while (next < injected.size && injected[next].ms <= until) {
                emit(injected[next].message())
                next++
            }
            emit(humanized(source, changes[index]))
        }
        while (next < injected.size) {
            emit(injected[next].message())
            next++
        }
        val duration = maxOf(document.durationMilliseconds, floorMs)
        return MidiLyrics.Document(
            document.cues,
            out,
            document.tracks,
            duration,
            document.keyPresent,
            document.keySharpsFlats,
            document.keyMinor,
            document.title,
            document.artist,
            document.copyright,
            document.ppq,
            document.tempos,
            document.timeSignatureNumerator,
            document.timeSignatureDenominator,
        )
    }

    private fun humanized(
        source: MidiLyrics.Message,
        change: Change,
    ): MidiLyrics.Message {
        val velocity = if (change.velocity == UNCHANGED) source.b else change.velocity
        return MidiLyrics.Message(
            source.milliseconds + change.delay,
            source.status,
            source.a,
            velocity,
            source.track,
            source.payload,
        )
    }

    private class Change(
        var velocity: Int = UNCHANGED,
        var delay: Long = 0L,
    )

    private class Injection(
        val ms: Long,
        val channel: Int,
        val controller: Int,
        val value: Int,
        val track: Int,
    ) {
        fun message(): MidiLyrics.Message = MidiLyrics.Message(ms, 0xb0 or channel, controller, value, track, null)
    }

    /** One sounding note-on plus its paired release, with the program in force at strike.
     *  Flat data holder; the seven fields are the rule inputs, so the wide
     *  constructor is deliberate (detekt threshold is 6, kept 1:1 with usage). */
    @Suppress("LongParameterList")
    private class Note(
        val index: Int,
        val channel: Int,
        val key: Int,
        val velocity: Int,
        val ms: Long,
        val track: Int,
        val program: Int,
    ) {
        var releaseIndex = -1
        var releaseMs = -1L
    }

    /** Source stream facts the rules need: notes, programs and existing controller usage. */
    private class Scan {
        val notes = ArrayList<Note>()
        val sourceSustain = BooleanArray(16)
        val sourceExpression = BooleanArray(16)
        val programOf = IntArray(16)

        companion object {
            fun of(messages: List<MidiLyrics.Message>): Scan {
                val scan = Scan()
                val pending = HashMap<Long, ArrayDeque<Note>>()
                for (index in messages.indices) track(scan, pending, index, messages[index])
                return scan
            }

            private fun track(
                scan: Scan,
                pending: HashMap<Long, ArrayDeque<Note>>,
                index: Int,
                message: MidiLyrics.Message,
            ) {
                val base = message.status and 0xf0
                val channel = message.status and 0xf
                if (base == 0xc0) {
                    scan.programOf[channel] = message.a
                } else if (base == 0xb0) {
                    if (message.a == SUSTAIN_CONTROLLER) scan.sourceSustain[channel] = true
                    if (message.a == EXPRESSION_CONTROLLER) scan.sourceExpression[channel] = true
                } else if (base == 0x90 && message.b > 0) {
                    val note =
                        Note(
                            index,
                            channel,
                            message.a,
                            message.b,
                            message.milliseconds,
                            message.track,
                            scan.programOf[channel],
                        )
                    scan.notes += note
                    pending.getOrPut(keyOf(channel, message.a)) { ArrayDeque() }.addLast(note)
                } else if (base == 0x80 || (base == 0x90 && message.b == 0)) {
                    val queue = pending[keyOf(channel, message.a)] ?: return
                    val note = queue.removeFirstOrNull() ?: return
                    note.releaseIndex = index
                    note.releaseMs = message.milliseconds
                }
            }

            private fun keyOf(
                channel: Int,
                key: Int,
            ): Long = channel.toLong() * 256 + key
        }
    }

    /** Note-ons that share one tick on one channel form a chord. */
    private fun groupNotes(notes: List<Note>): Map<Long, List<Note>> {
        val groups = LinkedHashMap<Long, MutableList<Note>>()
        for (note in notes) {
            groups.getOrPut(note.channel.toLong() * (1L shl 40) + note.ms) { ArrayList() } += note
        }
        return groups
    }

    /** Rebuilds the metrical grid from the file's tempo-map segments. */
    private class Grid(
        private val ppq: Int,
        tempos: List<MidiLyrics.TempoMark>,
        val numerator: Int,
        private val denominator: Int,
    ) {
        private val marks = if (tempos.isEmpty()) listOf(MidiLyrics.TempoMark(0, 0, DEFAULT_TEMPO)) else tempos
        private val quartersPerBeat = 4.0 / denominator

        fun microsecondsAt(ms: Long): Int = markAt(ms).microsecondsPerQuarter

        fun beatMillis(ms: Long): Double = microsecondsAt(ms) / 1000.0 * quartersPerBeat

        fun tickAt(ms: Long): Long = (quartersAt(ms) * ppq).roundToLong()

        fun beatPosition(ms: Long): BeatPosition {
            val quarters = quartersAt(ms) / quartersPerBeat
            val snapped = floor(quarters + 0.5)
            val offset = abs(quarters - snapped)
            return BeatPosition(
                beat = if (offset > ON_GRID_TOLERANCE) floor(quarters).toLong() else snapped.toLong(),
                offsetInBeat = if (offset > ON_GRID_TOLERANCE) quarters - floor(quarters) else 0.0,
            )
        }

        private fun quartersAt(ms: Long): Double {
            val mark = markAt(ms)
            return mark.tick.toDouble() / ppq + (ms - mark.milliseconds) * 1000.0 / mark.microsecondsPerQuarter
        }

        private fun markAt(ms: Long): MidiLyrics.TempoMark {
            // marks is time-sorted (parser contract); a linear scan here would make a
            // large quantized ballad O(notes x tempo marks) and stall the load worker.
            var low = 0
            var high = marks.size - 1
            while (low < high) {
                val mid = (low + high) ushr 1
                if (marks[mid].milliseconds <= ms) low = mid + 1 else high = mid
            }
            return marks[low]
        }

        companion object {
            private const val DEFAULT_TEMPO = 500000
            private const val DEFAULT_PPQ = 480

            fun of(document: MidiLyrics.Document) =
                Grid(
                    if (document.ppq > 0) document.ppq else DEFAULT_PPQ,
                    document.tempos,
                    if (document.timeSignatureNumerator > 0) document.timeSignatureNumerator else 4,
                    if (document.timeSignatureDenominator > 0) document.timeSignatureDenominator else 4,
                )
        }
    }

    private class BeatPosition(
        val beat: Long,
        val offsetInBeat: Double,
    )

    /**
     * Seeded offset source. The seed is a hash of the whole source event stream (a stable
     * digest of the track bytes) mixed with the channel, the source tick and the key, so
     * every note gets its own repeatable draw.
     */
    private object Hash {
        private const val GOLDEN = -0x61c8864680b583ebL
        private const val MIX_A = -0x40a7b892e31b1a47L
        private const val MIX_B = -0x6b2fb644ecceee15L
        private const val MANTISSA = 9007199254740992.0

        fun of(vararg parts: Long): Long {
            var hash = MIX_A
            for (part in parts) hash = mix(hash xor part)
            return hash
        }

        fun mix(value: Long): Long {
            var z = value + GOLDEN
            z = (z xor (z ushr 30)) * MIX_A
            z = (z xor (z ushr 27)) * MIX_B
            return z xor (z ushr 31)
        }

        fun between(
            seed: Long,
            low: Int,
            high: Int,
        ): Int = low + ((mix(seed) ushr 1) % (high - low + 1)).toInt()

        fun gaussian(seed: Long): Double {
            val first = ((mix(seed) ushr 11).toDouble() + 1.0) / MANTISSA
            val second = (mix(seed + GOLDEN) ushr 11).toDouble() / MANTISSA
            return sqrt(-2.0 * ln(first)) * cos(TWO_PI * second)
        }
    }

    private fun fingerprint(messages: List<MidiLyrics.Message>): Long {
        var hash = Hash.of(0L)
        for (message in messages) {
            val packed = (message.status.toLong() shl 32) xor (message.a.toLong() shl 16) xor message.b.toLong()
            hash = Hash.mix(hash xor message.milliseconds)
            hash = Hash.mix(hash xor packed xor (message.track.toLong() shl 48))
        }
        return hash
    }
}

package ph.kanta.reborn.core

/** JVM regressions for the Phase 4 MIDI humanizer: one per rule, all deterministic. */
object MidiHumanizerRegressionTests {
    fun run() {
        metricAccentAndJitterDeterministic()
        dynamicsSpreadIsRespected()
        chordVoicing()
        chordRollTiming()
        balladPocketAndKickGrid()
        percussionLife()
        smartSustain()
        smartSustainReleasesAtEndAndRespectsMidSongProgramChange()
        expressionSwellAndNeutralReset()
        notePairingAndVelocityBounds()
        nonDecreasingTimelineUnderInterleavedRoll()
        nonMelodicChannelsPassThrough()
        rateLimitCapsCC()
        absurdTempoSwellIsBounded()
        denseTempoMapStaysLinear()
        determinismAcrossRuns()
        timeSignatureFromMeta()
    }

    private fun melodicDocument(): MidiLyrics.Document {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2) // 4/4
        // One 4-beat bar, one note per beat on the piano channel.
        events += MidiFixture.programChange(0, 0, 0) // program 0 (acoustic grand)
        events += MidiFixture.voice(0, 0x90, 60, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 62, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 64, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 65, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 60, 0)
        events += MidiFixture.voice(0, 0x80, 62, 0)
        events += MidiFixture.voice(0, 0x80, 64, 0)
        events += MidiFixture.voice(0, 0x80, 65, 0)
        events += MidiFixture.endOfTrack()
        return MidiFixture.decode(events)
    }

    private fun metricAccentAndJitterDeterministic() {
        val document = melodicDocument()
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        val notes = humanized.messages.filter { it.status and 0xf0 == 0x90 && it.b > 0 }
        // Downbeat (beat 1, tick 0) is louder than the mid-bar (beat 2) and beat 3.
        val beat1 = notes[0].b
        val beat2 = notes[1].b
        val beat3 = notes[2].b
        assert(beat1 > 100) { "downbeat not accented: $beat1" }
        assert(beat3 > 100) { "beat-3 downbeat not accented: $beat3" }
        assert(beat2 < beat1) { "backbeat not softer than downbeat: $beat2 vs $beat1" }
        // The jitter is hash-seeded, so a second pass over the same document is
        // byte-identical (determinism is the invariant; the offsets are never random).
        val again = humanizeAgain(document)
        assert(again.size == notes.size) { "note count changed across runs" }
        for (i in notes.indices) {
            assert(again[i].b == notes[i].b && again[i].milliseconds == notes[i].milliseconds) {
                "humanize not deterministic at note $i"
            }
        }
    }

    private fun humanizeAgain(document: MidiLyrics.Document): List<MidiLyrics.Message> {
        val out = MidiHumanizer.humanize(document)
        return out.messages.filter { it.status and 0xf0 == 0x90 && it.b > 0 }
    }

    private fun dynamicsSpreadIsRespected() {
        // Wide source dynamics (spread 40) must not be flattened to the accent offsets.
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2)
        events += MidiFixture.programChange(0, 0, 0)
        events += MidiFixture.voice(0, 0x90, 60, 40)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 60, 80)
        events += MidiFixture.voice(0, 0x80, 60, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 60, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val velocities = humanized.messages.filter { it.status and 0xf0 == 0x90 }.map { it.b }
        val spread = velocities.max() - velocities.min()
        assert(spread >= 30) { "wide source dynamics were flattened: spread=$spread" }
    }

    private fun chordVoicing() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2)
        events += MidiFixture.programChange(0, 0, 0)
        // A 4-note chord on one tick.
        events += MidiFixture.voice(0, 0x90, 48, 90)
        events += MidiFixture.voice(0, 0x90, 52, 90)
        events += MidiFixture.voice(0, 0x90, 55, 90)
        events += MidiFixture.voice(0, 0x90, 60, 90)
        for (key in listOf(48, 52, 55, 60)) {
            events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, key, 0)
        }
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val notes = humanized.messages.filter { it.status and 0xf0 == 0x90 }
        val byKey = notes.associateBy { it.a }
        // Top note louder than all; lowest (bass) unchanged or softer than top.
        val bass = byKey[48]!!.b
        val top = byKey[60]!!.b
        val inner = byKey[52]!!.b
        assert(top > bass) { "top note not accented: top=$top bass=$bass" }
        assert(bass >= inner) { "bass should not be louder than inner: bass=$bass inner=$inner" }
        assert(inner < bass + 2) { "inner note should be soft: inner=$inner bass=$bass" }
    }

    private fun chordRollTiming() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 0, 0) // piano
        events += MidiFixture.voice(0, 0x90, 48, 90)
        events += MidiFixture.voice(0, 0x90, 52, 90)
        events += MidiFixture.voice(0, 0x90, 55, 90)
        for (key in listOf(48, 52, 55)) {
            events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, key, 0)
        }
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val ons = humanized.messages.filter { it.status and 0xf0 == 0x90 }
        val times = ons.map { it.milliseconds }.sorted()
        assert(times[2] - times[0] in 16..40) { "roll spread outside 8-20ms per step: ${times[2] - times[0]}" }
        assert(times[1] > times[0]) { "roll must be ascending in time" }
    }

    private fun balladPocketAndKickGrid() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 600000) // 100 BPM, slow ballad
        events += MidiFixture.programChange(0, 0, 0)
        // Kick (35) on beat, snare (38) behind, on drum channel 9.
        events += MidiFixture.voice(0, 0x90 or 9, 35, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x90 or 9, 38, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80 or 9, 35, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80 or 9, 38, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val kick = humanized.messages.first { it.a == 35 && it.status and 0xf0 == 0x90 }
        val snare = humanized.messages.first { it.a == 38 && it.status and 0xf0 == 0x90 }
        // Kick stays on grid (tick 0 -> ms 0), snare sits behind the kick.
        assert(kick.milliseconds == 0L) { "kick moved off grid: ${kick.milliseconds}" }
        assert(snare.milliseconds >= 600L / 2 + 10) { "snare not pocketed behind beat: ${snare.milliseconds}" }
        assert(snare.milliseconds <= 600L / 2 + 25) { "snare pocket too deep: ${snare.milliseconds}" }
    }

    private fun percussionLife() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 9, 0) // drum channel 9
        // Four identical hat hits on consecutive 8ths.
        for (i in 0 until 4) {
            events += MidiFixture.voice(if (i == 0) 0 else MidiFixture.PPQ.toLong() / 2, 0x90 or 9, 42, 90)
            events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80 or 9, 42, 0)
        }
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val hats = humanized.messages.filter { it.a == 42 && it.status and 0xf0 == 0x90 }
        val times = hats.map { it.milliseconds }
        // Identical source times become non-identical (life), and none moved earlier.
        assert(times.distinct().size > 1) { "identical hat hits stayed identical" }
        assert(times.all { it >= 0L }) { "hat moved earlier than source" }
    }

    private fun smartSustain() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 0, 0) // piano
        // Two chords a bar apart, so sustain is injected between them.
        events += MidiFixture.voice(0, 0x90, 60, 90)
        events += MidiFixture.voice(0, 0x90, 64, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 60, 0)
        events += MidiFixture.voice(0, 0x80, 64, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 62, 90)
        events += MidiFixture.voice(0, 0x90, 65, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 62, 0)
        events += MidiFixture.voice(0, 0x80, 65, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val cc64 = humanized.messages.filter { it.a == 64 && it.status and 0xf0 == 0xb0 }
        assert(cc64.size >= 3) { "sustain not injected with final release: ${cc64.size}" }
        // A release (value 0) appears after the first chord's note-offs and before the second chord strike.
        val releaseBeforeChord2 =
            cc64.any {
                it.b == 0 && it.milliseconds in 501L until 1000L
            }
        assert(releaseBeforeChord2) { "no sustain release before chord change: ${cc64.map { it.milliseconds }}" }
        assert(cc64.last().b == 0) { "final sustain pedal was left held: ${cc64.last().b}" }
    }

    private fun smartSustainReleasesAtEndAndRespectsMidSongProgramChange() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        // Channel 0 starts as Acoustic Bass (32) — must NOT get smart sustain.
        events += MidiFixture.programChange(0, 0, 32)
        events += MidiFixture.voice(0, 0x90, 40, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 40, 0)
        // Switch Channel 0 to Acoustic Grand Piano (0) — MUST get smart sustain + final release.
        events += MidiFixture.programChange(0, 0, 0)
        events += MidiFixture.voice(0, 0x90, 60, 90)
        events += MidiFixture.voice(0, 0x90, 64, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 60, 0)
        events += MidiFixture.voice(0, 0x80, 64, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        val cc64 = humanized.messages.filter { it.a == 64 && it.status and 0xf0 == 0xb0 }
        assert(cc64.size == 2) { "expected pedal down + pedal up on piano segment only, got ${cc64.size}" }
        assert(cc64[0].b == 127 && cc64[0].milliseconds >= 500L) {
            "pedal pressed on bass segment instead of piano: ${cc64[0].milliseconds}"
        }
        assert(cc64[1].b == 0 && cc64[1].milliseconds >= 1000L) {
            "pedal not released after final piano chord: ${cc64[1].milliseconds}"
        }
    }

    private fun expressionSwellAndNeutralReset() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 0, 48) // strings
        // One long note across two bars (2000 ms), followed by a short staccato note (250 ms).
        events += MidiFixture.voice(0, 0x90, 60, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() * 4, 0x80, 60, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x90, 67, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 67, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        val cc11 = humanized.messages.filter { it.a == 11 && it.status and 0xf0 == 0xb0 }
        assert(cc11.size >= 4) { "expression swell too sparse: ${cc11.size}" }
        val values = cc11.map { it.b }
        assert(values.all { it in 1..127 }) { "expression out of range: $values" }
        assert(values.max() >= 100) { "swell never rose: ${values.max()}" }
        // After the sustained note releases at 2000 ms, CC11 resets to neutral (100) before the staccato note.
        assert(cc11.last().b == 100 && cc11.last().milliseconds >= 2000L) {
            "expression did not reset to neutral after swell: ${cc11.last().b} at ${cc11.last().milliseconds}"
        }
    }

    /**
     * A corrupt absurdly-fast tempo (FF 51 03 00 00 01 = 1 us per quarter) must not turn
     * the swell rule into an allocation storm: without the per-note event cap the same
     * note injects tens of millions of CC11 events and stalls the playback worker
     * (field freeze KANTA-59965183, "O Holy Night").
     */
    private fun absurdTempoSwellIsBounded() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 1) // 1 microsecond per quarter
        events += MidiFixture.programChange(0, 0, 48) // strings
        // ~13 s of sustain at 1 us/quarter. The VLQ writer is capped at 4 bytes, so the
        // delta stays within one event while still covering the whole 13 s note.
        events += MidiFixture.voice(0, 0x90, 60, 90)
        events += MidiFixture.voice(260_000_000L, 0x80, 60, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        val cc11 = humanized.messages.filter { it.a == 11 && it.status and 0xf0 == 0xb0 }
        assert(cc11.size in 1..200) {
            "absurd tempo made swell unbounded: ${cc11.size} events"
        }
    }

    private fun notePairingAndVelocityBounds() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2)
        events += MidiFixture.programChange(0, 0, 0)
        // Dense: overlapping and repeated-note cases.
        events += MidiFixture.voice(0, 0x90, 60, 60)
        events += MidiFixture.voice(0, 0x90, 60, 60)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x90, 62, 60)
        events += MidiFixture.voice(0, 0x80, 60, 0)
        events += MidiFixture.voice(0, 0x80, 62, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 60, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
    }

    private fun nonDecreasingTimelineUnderInterleavedRoll() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 0, 0) // piano on ch 0
        events += MidiFixture.programChange(0, 1, 33) // bass on ch 1
        // 4-note piano chord at tick 0 -> top notes roll by +24..+60 ms.
        events += MidiFixture.voice(0, 0x90, 48, 90)
        events += MidiFixture.voice(0, 0x90, 52, 90)
        events += MidiFixture.voice(0, 0x90, 55, 90)
        events += MidiFixture.voice(0, 0x90, 60, 90)
        // Un-delayed bass note 10 ms later (tick = PPQ / 50 = 9 at 480 PPQ -> ~9 ms).
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 50, 0x91, 36, 95)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x81, 36, 0)
        for (key in listOf(48, 52, 55, 60)) {
            events += MidiFixture.voice(0, 0x80, key, 0)
        }
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        for (i in 1 until humanized.messages.size) {
            assert(humanized.messages[i].milliseconds >= humanized.messages[i - 1].milliseconds) {
                "timeline decreased at index $i: " +
                    "${humanized.messages[i - 1].milliseconds} -> ${humanized.messages[i].milliseconds}"
            }
        }
    }

    private fun nonMelodicChannelsPassThrough() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2)
        // Channel 9 (GM drums): velocities must pass through untouched.
        events += MidiFixture.voice(0, 0x99, 36, 87) // kick
        events += MidiFixture.voice(0, 0x99, 42, 64) // closed hat
        // Channel 0 (strings) with source CC11: no swell re-injection, source CC11 untouched.
        events += MidiFixture.programChange(0, 0, 48)
        events += MidiFixture.voice(0, 0xb0, 11, 60)
        events += MidiFixture.voice(0, 0x90, 60, 70)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 60, 0)
        events += MidiFixture.voice(0, 0x89, 36, 0)
        events += MidiFixture.voice(0, 0x89, 42, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        HumanizerAssertions.assertInvariants(document, humanized)
        val drumOns = humanized.messages.filter { it.status == 0x99 && it.b > 0 }
        assert(drumOns.first { it.a == 36 }.b == 87) { "drum channel kick velocity modified" }
        assert(drumOns.first { it.a == 42 }.b == 64) { "drum channel hat velocity modified" }
        val note = humanized.messages.first { it.status == 0x90 }
        assert(note.b in 75..89) { "accent window violated on swell channel: ${note.b}" }
        // The string note is never delayed by a melodic rule; it may only be clamped
        // forward (never backward) by the monotonic output when an earlier drum event
        // on the same track receives a percussion-life offset (max +8 ms).
        assert(note.milliseconds in 0..8L) { "uncovered channel timing changed: ${note.milliseconds}" }
        val cc11 = humanized.messages.filter { it.a == 11 && it.status and 0xf0 == 0xb0 }
        assert(cc11.size == 1) { "expression re-injected on a source that owns CC11: ${cc11.size}" }
        assert(cc11[0].b == 60) { "source CC11 value altered: ${cc11[0].b}" }
    }

    private fun rateLimitCapsCC() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 200000) // very fast tempo compresses beats
        events += MidiFixture.programChange(0, 0, 0)
        // Many rapid chord changes -> many sustain presses, all rate-limited.
        for (i in 0 until 20) {
            events += MidiFixture.voice(0, 0x90, 48 + i, 90)
            events += MidiFixture.voice(0, 0x90, 52 + i, 90)
            events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 48 + i, 0)
            events += MidiFixture.voice(0, 0x80, 52 + i, 0)
            events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x90, 50 + i, 90)
            events += MidiFixture.voice(0, 0x90, 54 + i, 90)
            events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 50 + i, 0)
            events += MidiFixture.voice(0, 0x80, 54 + i, 0)
        }
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val injected = humanized.messages.filter { it.a == 64 && it.status and 0xf0 == 0xb0 }
        val durationMs = (humanized.durationMilliseconds).toDouble()
        // The spacing cap is per pedal GESTURE (up/down pair), and a gesture is
        // two CC events: the cap allows at most 2 per 125 ms window plus slack.
        assert(injected.size.toDouble() <= (durationMs / 125.0 + 1) * 2.0 + 1.0) {
            "CC injection exceeded rate cap: ${injected.size} in ${durationMs}ms"
        }
    }

    private fun determinismAcrossRuns() {
        val document = melodicDocument()
        val first = MidiHumanizer.humanize(document)
        val second = MidiHumanizer.humanize(document)
        val messagesEqual =
            first.messages.size == second.messages.size &&
                first.messages.indices.all {
                    first.messages[it].milliseconds == second.messages[it].milliseconds &&
                        first.messages[it].status == second.messages[it].status &&
                        first.messages[it].a == second.messages[it].a &&
                        first.messages[it].b == second.messages[it].b
                }
        assert(messagesEqual) { "humanization not deterministic across runs" }
    }

    private fun timeSignatureFromMeta() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 3, 2) // 3/4
        events += MidiFixture.programChange(0, 0, 0)
        events += MidiFixture.voice(0, 0x90, 60, 100)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, 62, 100)
        events += MidiFixture.voice(0, 0x80, 60, 0)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x80, 62, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        assert(document.timeSignatureNumerator == 3) { "time signature not parsed: ${document.timeSignatureNumerator}" }
        val humanized = MidiHumanizer.humanize(document)
        val notes = humanized.messages.filter { it.status and 0xf0 == 0x90 }
        // 3/4: beat 1 is a downbeat, beat 2 is a backbeat (softer).
        assert(notes[0].b > notes[1].b) { "3/4 backbeat handling wrong: ${notes[0].b} vs ${notes[1].b}" }
    }

    /**
     * Field freeze KANTA-9d2f38c6 (v1.0.0.1102): a quantized ballad with a dense tempo
     * map stalled the load worker because Grid.markAt scanned the whole map per note
     * (O(notes x tempo marks)). The same song with a tempo mark on every beat must
     * humanize in the same ballpark as with a single mark; a linear scan is 5x+ slower
     * at this size, so the ratio catches a regression on any machine.
     */
    private fun denseTempoMapStaysLinear() {
        val beats = 32000
        val sparse = tempoStressDocument(beats, markEveryBeats = 0)
        val dense = tempoStressDocument(beats, markEveryBeats = 1)
        val sparseStart = System.nanoTime()
        val sparseHumanized = MidiHumanizer.humanize(sparse)
        val sparseMs = (System.nanoTime() - sparseStart) / 1_000_000
        val denseStart = System.nanoTime()
        val denseHumanized = MidiHumanizer.humanize(dense)
        val denseMs = (System.nanoTime() - denseStart) / 1_000_000
        HumanizerAssertions.assertInvariants(sparse, sparseHumanized)
        HumanizerAssertions.assertInvariants(dense, denseHumanized)
        assert(denseMs <= sparseMs * 2 + 2000) {
            "dense tempo map blew up: ${denseMs}ms vs ${sparseMs}ms sparse " +
                "(Grid.markAt must not scan the whole map per note)"
        }
    }

    private fun tempoStressDocument(
        beats: Int,
        markEveryBeats: Int,
    ): MidiLyrics.Document {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 600000)
        events += MidiFixture.timeSignature(0, 4, 2)
        events += MidiFixture.programChange(0, 0, 0)
        val scale = intArrayOf(48, 52, 55, 57, 60, 62, 64, 67, 69, 72)
        for (beat in 0 until beats) {
            if (markEveryBeats > 0 && beat % markEveryBeats == 0 && beat > 0) {
                events += MidiFixture.tempo(0, 600000 + (beat % 7) * 25000)
            }
            val key1 = scale[beat % scale.size]
            val key2 = scale[(beat + 3) % scale.size]
            events += MidiFixture.voice(MidiFixture.PPQ.toLong(), 0x90, key1, 100)
            events += MidiFixture.voice(0, 0x90, key2, 100)
            events += MidiFixture.voice(400L, 0x80, key1, 0)
            events += MidiFixture.voice(0, 0x80, key2, 0)
        }
        events += MidiFixture.endOfTrack()
        return MidiFixture.decode(events)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        run()
        println("MidiHumanizer regression checks: PASS")
    }
}

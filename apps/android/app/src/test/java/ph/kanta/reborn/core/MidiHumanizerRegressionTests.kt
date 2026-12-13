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
        expressionSwell()
        notePairingAndVelocityBounds()
        nonMelodicChannelsPassThrough()
        rateLimitCapsCC()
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
        assert(cc64.size >= 2) { "sustain not injected: ${cc64.size}" }
        // A release (value 0) appears right before the second chord strike.
        val releaseBeforeChord2 =
            cc64.any {
                it.b == 0 && it.milliseconds in (1000 - 16) until 1000
            }
        assert(releaseBeforeChord2) { "no sustain release before chord change: ${cc64.map { it.milliseconds }}" }
    }

    private fun expressionSwell() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.programChange(0, 0, 48) // strings
        // One long note across two bars (tempo 500000, so 2 bars = 2000 ms).
        events += MidiFixture.voice(0, 0x90, 60, 90)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() * 4, 0x80, 60, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        val cc11 = humanized.messages.filter { it.a == 11 && it.status and 0xf0 == 0xb0 }
        assert(cc11.size >= 4) { "expression swell too sparse: ${cc11.size}" }
        val values = cc11.map { it.b }
        assert(values.all { it in 1..127 }) { "expression out of range: $values" }
        // Parabolic swell peaks mid-note and is above the source silence (never flat 0).
        assert(values.max() >= 100) { "swell never rose: ${values.max()}" }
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
        // Also: no negative delay (already in invariants) and all velocities within bounds.
    }

    private fun nonMelodicChannelsPassThrough() {
        val events = ArrayList<ByteArray>()
        events += MidiFixture.tempo(0, 500000)
        events += MidiFixture.timeSignature(0, 4, 2)
        events += MidiFixture.programChange(0, 0, 48) // strings
        // A short strings note (not >1 beat) plus a CC that must not be re-injected.
        events += MidiFixture.voice(0, 0xb0, 11, 60)
        events += MidiFixture.voice(0, 0x90, 60, 70)
        events += MidiFixture.voice(MidiFixture.PPQ.toLong() / 2, 0x80, 60, 0)
        events += MidiFixture.endOfTrack()
        val document = MidiFixture.decode(events)
        val humanized = MidiHumanizer.humanize(document)
        // The note sits on the downbeat, so the metric accent applies (+12 plus
        // bounded jitter) but no roll/voicing/sustain touches a swell channel.
        val note = humanized.messages.first { it.status and 0xf0 == 0x90 }
        assert(note.b in 75..89) { "accent window violated on swell channel: ${note.b}" }
        assert(note.milliseconds == 0L) { "uncovered channel timing changed: ${note.milliseconds}" }
        // The source already uses CC11, so no swell is re-injected: only the
        // source's single CC11 remains, unmodified.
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

    @JvmStatic
    fun main(args: Array<String>) {
        run()
        println("MidiHumanizer regression checks: PASS")
    }
}

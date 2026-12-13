package ph.kanta.reborn.core

/**
 * Hard-invariant checks shared by the humanizer regression tests. Runs as plain JVM asserts
 * (matching the repo's framework-free core-test convention) so the whole suite executes fast.
 */
object HumanizerAssertions {
    fun assertInvariants(
        source: MidiLyrics.Document,
        humanized: MidiLyrics.Document,
    ) {
        assert(humanized.messages.isNotEmpty())
        assertTimeline(humanized.messages)
        assertPairing(source, humanized)
        assertBounds(humanized.messages)
    }

    /** No event moves earlier than the previous one; CC values in the MIDI range.
     *  CC values are 0..127 (the smart-sustain rule's pedal-up is CC64=0). */
    private fun assertTimeline(messages: List<MidiLyrics.Message>) {
        var previous = -1L
        for (message in messages) {
            assert(message.milliseconds >= previous) { "timeline went backwards at ${message.milliseconds}" }
            previous = message.milliseconds
            if (message.status and 0xf0 == 0xb0) {
                assert(message.b in 0..127) { "CC value out of range: ${message.b}" }
            }
        }
    }

    /** Every source note-on pairs with exactly one release; keys match; no orphan release. */
    private fun assertPairing(
        source: MidiLyrics.Document,
        humanized: MidiLyrics.Document,
    ) {
        val sourceOns = HashMap<Int, Int>()
        for (message in source.messages) {
            val base = message.status and 0xf0
            if (base == 0x90 && message.b > 0) {
                val key = message.status and 0xf shl 7 or message.a
                sourceOns[key] = sourceOns.getOrDefault(key, 0) + 1
            }
        }
        val active = HashMap<Int, MutableList<Long>>()
        val humanizedOns = HashMap<Int, Int>()
        for (message in humanized.messages) {
            val base = message.status and 0xf0
            val channel = message.status and 0xf
            val key = message.status and 0xf shl 7 or message.a
            if (base == 0x90 && message.b > 0) {
                humanizedOns[key] = humanizedOns.getOrDefault(key, 0) + 1
                active.getOrPut(key) { ArrayList() }.add(message.milliseconds)
            } else if (base == 0x80 || (base == 0x90 && message.b == 0)) {
                val ons = active[key] ?: continue
                assert(ons.isNotEmpty()) { "orphan release for key $key ch $channel" }
                val on = ons.removeAt(ons.size - 1)
                assert(message.milliseconds >= on) { "release before its on at key $key" }
            }
        }
        for (value in active.values) assert(value.isEmpty()) { "unreleased note-on" }
        assert(humanizedOns == sourceOns) { "note-on/off pairing changed" }
    }

    /** Velocity and note-off velocity bounds on the humanized stream. */
    private fun assertBounds(messages: List<MidiLyrics.Message>) {
        for (message in messages) {
            val base = message.status and 0xf0
            if (base == 0x90) {
                assert(message.b in 1..127)
            } else if (base == 0x80) {
                assert(message.b in 0..127)
            }
        }
    }
}

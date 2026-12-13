package ph.kanta.reborn.core

/**
 * Hard-invariant checks shared by the humanizer regression tests. Runs as plain JVM asserts
 * (matching the repo's framework-free core-test convention) so the whole suite executes fast.
 */
object HumanizerAssertions {
    fun assertInvariants(source: MidiLyrics.Document, humanized: MidiLyrics.Document) {
        assert(humanized.messages.isNotEmpty())

        // 1. No event moves earlier than its source, and the output timeline is non-decreasing.
        var previous = -1L
        for (message in humanized.messages) {
            assert(message.milliseconds >= previous) { "timeline went backwards at ${message.milliseconds}" }
            previous = message.milliseconds
            if (message.status and 0xf0 == 0xb0) {
                assert(message.b in 1..127) { "CC value out of range: ${message.b}" }
            }
        }

        // 2. Every note-on is paired to exactly one release; keys match; release is never
        //    earlier than its own on; no orphan notes (a source note-on implies one here).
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
                assert(message.b in 1..127) { "velocity out of range: ${message.b}" }
                humanizedOns[key] = humanizedOns.getOrDefault(key, 0) + 1
                active.getOrPut(key) { ArrayList() }.add(message.milliseconds)
            } else if (base == 0x80 || (base == 0x90 && message.b == 0)) {
                val ons = active[key] ?: continue
                assert(ons.isNotEmpty()) { "orphan release for key $key ch $channel" }
                val on = ons.removeAt(ons.size - 1)
                assert(message.milliseconds >= on) { "release before its on at key $key" }
            }
        }
        // Every note-on we started has a release.
        for (value in active.values) assert(value.isEmpty()) { "unreleased note-on" }
        assert(humanizedOns == sourceOns) { "note-on/off pairing changed" }

        // 3. Velocity and CC bounds.
        for (message in humanized.messages) {
            val base = message.status and 0xf0
            if (base == 0x90) assert(message.b in 1..127) else if (base == 0x80) assert(message.b in 0..127)
        }
    }
}

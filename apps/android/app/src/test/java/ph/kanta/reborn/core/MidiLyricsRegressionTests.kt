package ph.kanta.reborn.core

import java.io.IOException

/**
 * Framework-free JVM regression checks for the SMF parser ([MidiLyrics]).
 *
 * The 2026-12-14 field freeze (KANTA-74b5b505): "O Holy Night" and "Later" stalled
 * the load worker because a TSF-parity commit (7e6be01) made the parser read TWO data
 * bytes for 0xDx channel pressure. Standard SMF gives 0xDx exactly ONE data byte, so
 * every channel-pressure event desynced the stream and the next misread byte threw
 * "Invalid MIDI data" — on the prepare thread, where the exception was swallowed
 * without a diagnostic event (stuck "Loading next song…", no error, no crash).
 *
 * These checks decode a fixture with explicit AND running-status 0xD0 events and
 * assert the stream stays aligned. With the two-byte misread they fail with
 * IOException; with the one-byte parse they pass on any machine.
 *
 * Run: java -ea ph.kanta.reborn.core.MidiLyricsRegressionTests
 */
object MidiLyricsRegressionTests {
    private var checks = 0

    private fun passed(name: String) {
        checks++
        println("  pass: $name")
    }

    /** Explicit 0xD0 + running-status 0xD0 + a following note-on at a known tick. */
    private fun channelPressureStreamStaysAligned() {
        val events =
            listOf(
                MidiFixture.tempo(0, 500000),
                MidiFixture.programChange(0, 0, 0),
                MidiFixture.voice(0, 0x90, 60, 100),
                // 0xD0 ch0, pressure 0x40 — ONE data byte (delta 120 = 125 ms).
                MidiFixture.vlq(120) + byteArrayOf(0xD0.toByte(), 0x40),
                // running-status 0xD0, pressure 0x50 (delta 120 = 250 ms): data only.
                MidiFixture.vlq(120) + byteArrayOf(0x50),
                // note-on ch0 key 62 at delta 120 (tick 360 = 375 ms) — probe.
                MidiFixture.voice(120, 0x90, 62, 90),
                MidiFixture.voice(120, 0x80, 62, 0),
                MidiFixture.voice(0, 0x80, 60, 0),
                MidiFixture.endOfTrack(),
            )
        val document: MidiLyrics.Document
        try {
            document = MidiFixture.decode(events)
        } catch (e: IOException) {
            error("channel-pressure stream desynced: ${e.message}")
        }
        val pressures = document.messages.filter { it.status == 0xD0 }
        require(pressures.size == 2) { "expected 2 pressure messages, got ${pressures.size}" }
        require(pressures[0].milliseconds == 125L) { "first pressure at ${pressures[0].milliseconds}ms" }
        require(pressures[0].a == 0x40 && pressures[0].b == 0) {
            "first pressure misread: a=${pressures[0].a} b=${pressures[0].b}"
        }
        require(pressures[1].milliseconds == 250L) { "second pressure at ${pressures[1].milliseconds}ms" }
        require(pressures[1].a == 0x50 && pressures[1].b == 0) {
            "second pressure misread: a=${pressures[1].a} b=${pressures[1].b}"
        }
        val probe = document.messages.first { it.status == 0x90 && it.a == 62 }
        require(probe.milliseconds == 375L) {
            "note-on after pressures landed at ${probe.milliseconds}ms (expected 375): stream desynced"
        }
        passed("channelPressureStreamStaysAligned")
    }

    /** 0xCx program change keeps its single data byte (the 0xe0 mask covers both). */
    private fun programChangeAndPressureShareOneByte() {
        val events =
            listOf(
                MidiFixture.tempo(0, 500000),
                MidiFixture.programChange(0, 0, 0),
                MidiFixture.vlq(120) + byteArrayOf(0xC0.toByte(), 4), // program at 125 ms
                MidiFixture.vlq(120) + byteArrayOf(0xD0.toByte(), 0x7F), // pressure at 250 ms
                MidiFixture.voice(120, 0x90, 60, 100), // note-on at 375 ms
                MidiFixture.voice(120, 0x80, 60, 0),
                MidiFixture.endOfTrack(),
            )
        val document =
            try {
                MidiFixture.decode(events)
            } catch (e: IOException) {
                error("program change + pressure stream desynced: ${e.message}")
            }
        val program = document.messages.first { it.status == 0xC0 && it.a == 4 }
        require(program.milliseconds == 125L) {
            "program change misread: ${program.milliseconds}ms"
        }
        val pressure = document.messages.first { it.status == 0xD0 }
        require(pressure.milliseconds == 250L && pressure.a == 0x7F) {
            "pressure misread: ${pressure.milliseconds}ms a=${pressure.a}"
        }
        val note = document.messages.first { it.status == 0x90 }
        require(note.milliseconds == 375L) { "note-on desynced: ${note.milliseconds}ms" }
        passed("programChangeAndPressureShareOneByte")
    }

    fun run() {
        println("MidiLyrics regression checks:")
        channelPressureStreamStaysAligned()
        programChangeAndPressureShareOneByte()
        println("MidiLyrics regression checks: PASS ($checks)")
    }

    @JvmStatic
    fun main(args: Array<String>) {
        run()
    }
}

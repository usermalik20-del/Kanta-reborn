package ph.kanta.reborn.core

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** Builds minimal SMF-0 MIDI byte arrays for the humanizer tests. */
object MidiFixture {
    const val PPQ = 480

    fun track(vararg events: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        val out = DataOutputStream(body)
        for (event in events) out.write(event)
        val data = body.toByteArray()
        val bytes = ByteArrayOutputStream()
        val header = DataOutputStream(bytes)
        header.writeInt(0x4d546864) // MThd
        header.writeInt(6)
        header.writeShort(0)
        header.writeShort(1)
        header.writeShort(PPQ)
        header.writeInt(0x4d54726b) // MTrk
        header.writeInt(data.size)
        header.write(data)
        return bytes.toByteArray()
    }

    fun vlq(value: Long): ByteArray {
        val groups = ArrayList<Int>()
        var v = value
        do {
            groups.add(0, (v and 127).toInt())
            v = v ushr 7
        } while (v != 0L)
        return ByteArray(groups.size) { (groups[it] or (if (it < groups.size - 1) 0x80 else 0)).toByte() }
    }

    /** Delta time, then a channel-voice status with up to two data bytes. */
    fun voice(
        delta: Long,
        status: Int,
        a: Int,
        b: Int,
    ): ByteArray = vlq(delta) + byteArrayOf(status.toByte(), a.toByte(), b.toByte())

    /**
     * Program change (0xCx): unlike the other channel-voice statuses it carries
     * only ONE data byte, so the two-byte [voice] helper would emit a spurious
     * trailing byte. Emit exactly delta + Cx + program.
     */
    fun programChange(
        delta: Long,
        channel: Int,
        program: Int,
    ): ByteArray = vlq(delta) + byteArrayOf((0xc0 or (channel and 15)).toByte(), program.toByte())

    /** Meta event: delta, type, length, then the data bytes. */
    fun meta(
        delta: Long,
        type: Int,
        vararg data: Int,
    ): ByteArray =
        vlq(delta) + byteArrayOf(0xff.toByte(), type.toByte()) +
            vlq(data.size.toLong()) + ByteArray(data.size) { data[it].toByte() }

    /** Tempo meta event: delta, FF 51 03 + 24-bit microseconds per quarter. */
    fun tempo(
        delta: Long,
        microsecondsPerQuarter: Int,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val stream = DataOutputStream(out)
        stream.write(vlq(delta))
        stream.writeByte(0xff)
        stream.writeByte(0x51)
        stream.writeByte(3)
        stream.writeByte((microsecondsPerQuarter ushr 16) and 0xff)
        stream.writeByte((microsecondsPerQuarter ushr 8) and 0xff)
        stream.writeByte(microsecondsPerQuarter and 0xff)
        return out.toByteArray()
    }

    fun timeSignature(
        delta: Long,
        numerator: Int,
        denominatorPower: Int,
    ): ByteArray = meta(delta, 0x58, numerator, denominatorPower, 24, 8)

    /** FF 2F 00 end-of-track marker. */
    fun endOfTrack(): ByteArray = vlq(0) + byteArrayOf(0xff.toByte(), 0x2f.toByte(), 0x00)

    fun decode(vararg events: ByteArray): MidiLyrics.Document = MidiLyrics.decode(track(*events))

    fun decode(events: List<ByteArray>): MidiLyrics.Document = MidiLyrics.decode(track(*events.toTypedArray()))
}

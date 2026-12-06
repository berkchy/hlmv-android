package dev.hlmv.core.parser

class MdlFormatException(message: String) : Exception(message)

class BinaryReader(val data: ByteArray) {
    val size: Int get() = data.size

    fun check(offset: Int, length: Int) {
        if (offset < 0 || length < 0 || offset > data.size - length) {
            throw MdlFormatException("Read out of bounds: offset=$offset length=$length size=${data.size}")
        }
    }

    fun u8(offset: Int): Int {
        check(offset, 1)
        return data[offset].toInt() and 0xFF
    }

    fun i8(offset: Int): Int {
        check(offset, 1)
        return data[offset].toInt()
    }

    fun u16(offset: Int): Int {
        check(offset, 2)
        return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    fun i16(offset: Int): Int {
        check(offset, 2)
        return (u16(offset).toShort()).toInt()
    }

    fun i32(offset: Int): Int {
        check(offset, 4)
        return (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)
    }

    fun f32(offset: Int): Float = Float.fromBits(i32(offset))

    fun bytes(offset: Int, length: Int): ByteArray {
        check(offset, length)
        return data.copyOfRange(offset, offset + length)
    }

    fun cString(offset: Int, maxLength: Int): String {
        check(offset, maxLength)
        var end = offset
        val limit = offset + maxLength
        while (end < limit && data[end].toInt() != 0) end++
        return String(data, offset, end - offset, Charsets.ISO_8859_1)
    }
}

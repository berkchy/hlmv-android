package dev.hlmv.core

import dev.hlmv.core.parser.MdlFormatException
import dev.hlmv.core.parser.MdlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MdlParserTest {

    private fun putI32(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        data[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        data[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun minimalModelBytes(): ByteArray {
        val data = ByteArray(4096)
        putI32(data, 0, 0x54534449) // IDST
        putI32(data, 4, 10) // version
        val name = "test.mdl".toByteArray(Charsets.ISO_8859_1)
        name.copyInto(data, 8)
        putI32(data, 72, data.size) // length
        return data
    }

    @Test
    fun minimalHeaderModelParses() {
        val model = MdlParser.parse(minimalModelBytes())
        assertEquals(10, model.header.version)
        assertEquals("test.mdl", model.header.name)
        assertEquals(4096, model.header.length)
        assertTrue(model.bones.isEmpty())
        assertTrue(model.bodyParts.isEmpty())
        assertTrue(model.textures.isEmpty())
        assertTrue(model.sequences.isEmpty())
        assertEquals(0, model.triangleCount)
    }

    @Test(expected = MdlFormatException::class)
    fun rejectsTooSmallFile() {
        MdlParser.parse(ByteArray(10))
    }

    @Test(expected = MdlFormatException::class)
    fun rejectsBadMagic() {
        MdlParser.parse(ByteArray(4096))
    }

    @Test(expected = MdlFormatException::class)
    fun rejectsUnsupportedVersion() {
        val data = minimalModelBytes()
        putI32(data, 4, 99)
        MdlParser.parse(data)
    }
}

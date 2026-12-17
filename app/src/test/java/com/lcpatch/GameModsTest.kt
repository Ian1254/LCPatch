package com.lcpatch

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GameModsTest {
    @get:Rule val temp = TemporaryFolder()
    private val group = "a".repeat(32)
    private fun zip(vararg items: Pair<String, ByteArray>): ByteArray {
        val result = ByteArrayOutputStream()
        ZipOutputStream(result).use { archive ->
            for ((name, value) in items) {
                archive.putNextEntry(ZipEntry(name))
                archive.write(value)
                archive.closeEntry()
            }
        }
        return result.toByteArray()
    }

    private fun bank(n: Int) = "RIFF....FEV ".toByteArray() + n.toByte()

    @Test fun rootTabAndFloatingSelectorUseAllFourPositions() {
        assertEquals(listOf(OVERVIEW, GAME_MODS, LOGS, SETTINGS), ROOT_TOP_LEVEL_PAGES)
        assertFalse(GAME_MODS in TOP_LEVEL_PAGES)
        assertEquals(OVERVIEW, NavigationState(GAME_MODS).navigateBack().page)
        val physics = BottomBarPhysics(0f, 4)
        physics.select(3)
        repeat(150) { physics.advance(.016f) }
        assertEquals(3f, physics.position, .01f)
        physics.beginDrag()
        physics.dragBy(2f, .016f)
        assertEquals(3f, physics.dragPosition, .01f)
    }

    @Test fun bankOrderDisableAndRemove() {
        val store = GameModStore(temp.newFolder())
        val audio = "Voice_Default_S4_3.assets.bank"
        val first = store.importPc(audio, bank(1).inputStream()).single()
        val second = store.importPc("other.zip", zip("folder/$audio" to bank(2),
            "Installer.bat" to byteArrayOf()).inputStream()).last()
        assertFalse(first.enabled)
        store.change(first.id, ModAction.Toggle)
        store.change(second.id, ModAction.Toggle)
        fun apply(expected: Int?, conflicts: Int) {
            val output = temp.newFolder()
            val result = prepareModOverlay(store, "", listOf(MOD_AUDIO + audio), output, temp.newFile()) { error(it) }
            assertEquals(conflicts, result.conflicts)
            val file = File(output, MOD_AUDIO + audio)
            if (expected == null) assertFalse(file.exists()) else assertArrayEquals(bank(expected), file.readBytes())
        }
        apply(2, 1)
        store.change(first.id, ModAction.Down)
        apply(1, 1)
        store.change(first.id, ModAction.Toggle)
        apply(2, 0)
        store.change(second.id, ModAction.Delete)
        apply(null, 0)
        assertEquals(listOf(first), GameModStore(store.root).list())
    }

    @Test fun nestedCarraAndBlockCompression() {
        val bytes = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(4).put("Test".toByteArray())
        bytes.putInt(16,4).putInt(20,4).putInt(24,16).putInt(32,12).putInt(92,16)
        bytes.put(96,255.toByte()).putShort(104,0xf800.toShort())
        val tex = requireNotNull(ModTexture.parse(bytes.array()))
        val rgba = tex.rgba(bytes.array())
        assertEquals(64, rgba.size)
        assertArrayEquals(byteArrayOf(-1,0,0,-1), rgba.copyOf(4))
        val xz = ByteArrayOutputStream()
        XZOutputStream(xz, LZMA2Options(1)).use { it.write(bytes.array()) }
        val mod = zip("$group/$group/-123.28" to xz.toByteArray())
        val store = GameModStore(temp.newFolder())
        val imported = store.importPc("pc.zip", zip("folder/demo.carra2" to mod).inputStream()).single()
        assertEquals("Carra2", imported.kind)
        assertEquals(1, imported.files)
        assertFalse(imported.enabled)
    }

    @Test fun invalidArchivesDoNotChangeLibrary() {
        val store = GameModStore(temp.newFolder())
        for (data in listOf(zip("../../bad.exe" to bank(0)), zip("$group/$group/7" to byteArrayOf(0)))) {
            assertTrue(runCatching { store.importPc("bad.zip", data.inputStream()) }.isFailure)
            assertTrue(store.list().isEmpty())
            assertTrue(store.root.listFiles()!!.isEmpty())
        }
    }
}

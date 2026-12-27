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

    private fun bank(n: Int) = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(20).put("FEV FMT ".toByteArray()).putInt(8).putLong(n.toLong()).array()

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


    private fun mobileBundle(name: String, pcData: ByteArray? = null, offset: Long = 0, pathLength: Int? = null): File {
        val m = ByteBuffer.allocate(640).order(ByteOrder.BIG_ENDIAN)
        m.putInt(8, 22).putLong(32, 128)
        m.position(48)
        m.order(ByteOrder.LITTLE_ENDIAN)
        m.put(0).putInt(13).put(0).putInt(1).putInt(28)
        m.position(m.position() + 19)
        m.putInt(1)
        m.position((m.position() + 3) and -4)
        m.putLong(23).putLong(0).putInt(pcData?.size ?: 240).putInt(0)
        m.position(128)
        m.putInt(name.length).put(name.toByteArray())
        val p = (m.position() + 3) and -4
        m.putInt(p + 4, 4).putInt(p + 8, 4).putInt(p + 20, 50).putInt(p + 100, 16)
        val stream = "archive:/CAB/CAB.resS"
        m.position(p + 104)
        m.putInt(pathLength ?: stream.length).put(stream.toByteArray())
        m.putLong(p + 92, offset)
        if (pcData != null) {
            m.position(128)
            m.put(pcData)
        }
        val info = ByteArrayOutputStream()
        DataOutputStream(info).use { f ->
            f.write(ByteArray(16))
            f.writeInt(1)
            f.writeInt(640)
            f.writeInt(640)
            f.writeShort(0)
            f.writeInt(2)
            f.writeLong(0); f.writeLong(512); f.writeInt(4); f.writeBytes("CAB\u0000")
            f.writeLong(512); f.writeLong(128); f.writeInt(0); f.writeBytes("CAB.resS\u0000")
        }
        val compressor = net.jpountz.lz4.LZ4Factory.safeInstance().fastCompressor()
        val compressedInfo = compressor.compress(info.toByteArray())
        val result = temp.newFile()
        DataOutputStream(result.outputStream()).use { f ->
            f.writeBytes("UnityFS\u0000"); f.writeInt(8); f.writeBytes("5.x.x\u00000.0.0\u0000")
            f.writeLong(48L + compressedInfo.size + 640)
            f.writeInt(compressedInfo.size); f.writeInt(info.size()); f.writeInt(67); f.writeInt(0)
            f.write(compressedInfo)
            f.write(m.array())
        }
        return result
    }

    @Test fun mobileAtlasIsMatchedByCharacterNameAndDimensionsAndReopened() {
        val store = GameModStore(temp.newFolder())
        val name = "sactx-0-4x4-DXT5|BC3-10810_Demo_SDAtlas-aabbccdd"
        val p = (name.length + 7) and -4
        val pc = ByteBuffer.allocate(p + 120).order(ByteOrder.LITTLE_ENDIAN)
        pc.putInt(name.length).put(name.toByteArray())
        pc.putInt(p+8,4).putInt(p+12,4).putInt(p+16,16).putInt(p+24,12).putInt(p+84,16)
        pc.put(p+88,255.toByte()).putShort(p+96,0xf800.toShort())
        val vanilla = pc.array().clone()
        vanilla[p+88] = 0
        val lunartique = zip(
            "Demo/Installation/$group/$group/__data" to mobileBundle(name, pc.array()).readBytes(),
            "Demo/Uninstallation/$group/$group/__data" to mobileBundle(name, vanilla).readBytes(),
            "Demo/Installer.bat" to byteArrayOf(0)
        )
        val added = GameModStore(temp.newFolder()).importPc("Demo.zip", lunartique.inputStream()).single()
        assertEquals("Lunartique", added.kind)
        assertEquals(1, added.files)
        val compressed = ByteArrayOutputStream()
        XZOutputStream(compressed, LZMA2Options(1)).use { it.write(pc.array()) }
        val archive = zip("$group/$group/123" to compressed.toByteArray())
        val mod = store.importPc("demo.carra", archive.inputStream()).single()
        store.change(mod.id, ModAction.Toggle)
        val mobileName = name.replace("DXT5|BC3", "ASTC 6x6").replace("aabbccdd", "00112233")
        val bundle = mobileBundle(mobileName)
        val original = bundle.readBytes()
        val hash = "b".repeat(32)
        val path = MOD_CACHE + "c".repeat(32) + "/$hash/__data"
        val out = temp.newFolder()
        var reads = 0
        val result = prepareModOverlay(store, "p10810_sd_assets_all_$hash.bundle", listOf(path, path), out, temp.newFile()) {
            reads++
            bundle
        }
        assertEquals(1, reads)
        assertEquals(1, result.placed)
        assertArrayEquals(original, bundle.readBytes())
        val raw = temp.newFile()
        val patched = UnityModBundle.open(File(out,path),raw)
        val entry = patched.textures().single()
        val tex = requireNotNull(ModTexture.parse(patched.read(entry), mobile=true))
        assertEquals(4, tex.format)
        assertEquals(64, tex.pixelSize)
        assertArrayEquals(byteArrayOf(-1,0,0,-1), raw.readBytes().copyOfRange(640,644))
        val direct = MOD_CACHE + group + "/$hash/__data"
        val stale = MOD_CACHE + group + "/" + "d".repeat(32) + "/__data"
        val active = prepareModOverlay(store, "p10810_sd_assets_all_$hash.bundle", listOf(stale, direct),
            temp.newFolder(), temp.newFile()) {
            assertEquals(direct, it)
            bundle
        }
        assertEquals(1, active.placed)
        assertEquals(0, active.conflicts)
    }

    @Test fun skipsBrokenResourceReferencesBeforeSelectingATexture() {
        for (file in listOf(mobileBundle("Demo", offset = -1), mobileBundle("Demo", offset = 120),
            mobileBundle("Demo", pathLength = 245), mobileBundle("Demo", pathLength = 3))) {
            val bundle = UnityModBundle.open(file, temp.newFile())
            assertNull(bundle.mobileTexture(bundle.textures().single()))
        }
    }

    @Test fun truncatedBankAndDamagedZipLeaveExistingModsIntact() {
        val store = GameModStore(temp.newFolder())
        val existing = store.importPc("good.bank", bank(1).inputStream())
        val badCrc = zip("bad.bank" to bank(2))
        val directory = ByteBuffer.wrap(badCrc).order(ByteOrder.LITTLE_ENDIAN).getInt(badCrc.size - 6)
        badCrc[directory + 16] = (badCrc[directory + 16].toInt() xor 1).toByte()
        for ((name, bytes) in listOf("bad.bank" to bank(1).copyOf(23), "bad.zip" to badCrc)) {
            assertTrue(runCatching { store.importPc(name, bytes.inputStream()) }.isFailure)
            assertEquals(existing, store.list())
            assertEquals(2, store.root.listFiles()!!.size)
        }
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

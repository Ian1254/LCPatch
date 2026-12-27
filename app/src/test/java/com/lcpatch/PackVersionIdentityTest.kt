package com.lcpatch

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipFile

class PackVersionIdentityTest {
    @Test fun legacyContentIdentityIsCheckedBeforePuaConversionWithoutChangingTheDownload() {
        val root = Files.createTempDirectory("legacy-root-source").toFile()
        try {
            val source = File(root, "download")
            val json = File(source, "Localize/cn/JP_Test.JSON").apply {
                parentFile!!.mkdirs()
                writeText("""{"text":"一"}""")
            }
            val original = json.readBytes()
            val expected = directoryPackIdentity(source)
            val snapshot = File(root, "staging")
            source.copyRecursively(snapshot)
            val verified = readRootPackSourceVersion(snapshot)
            requireSourcePackVersion(expected, verified)

            val converter = PuaConverter.parse(listOf("U+4E00 一 -> U+E000 "))
            val stagedJson = File(snapshot, "Localize/cn/JP_Test.JSON")
            stagedJson.writeText(converter.convert(stagedJson.readText(), toPua = true))
            assertNotEquals(verified, directoryPackIdentity(snapshot))
            assertEquals(expected, verified)
            assertEquals(expected, readRootPackSourceVersion(source))
            assertArrayEquals(original, json.readBytes())
            assertFalse(File(source, ".lcpatch-upstream.json").exists())
            assertFalse(File(source, ".lcpatch-pua").exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun legacyCoverageVersionUsesTheSameEvidenceAsTheDownloadedList() {
        val root = Files.createTempDirectory("legacy-root-coverage").toFile()
        try {
            File(root, "Localize/cn/JP_Test.json").apply { parentFile!!.mkdirs(); writeText("[]") }
            File(root, "Localize/cn/.lcpatch-coverage.txt").writeText(
                "零協會完整資源與劇情角色名稱已自動整理\n來源：https://github.com/LocalizeLimbusCompany/LocalizeLimbusCompany/releases/download/2026111901/pack.zip")
            assertEquals("2026111901", readRootPackSourceVersion(root))
            requireSourcePackVersion("2026111901", readRootPackSourceVersion(root))
            assertFalse(File(root, ".lcpatch-upstream.json").exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun appliedContentIdentityTakesPrecedenceOverTheReferenceRelease() {
        val identity = "sha256:${"a".repeat(64)}"
        val metadata = """{"schema":1,"content_id":"$identity"}"""
        val coverage = "零協會完整資源\n來源：https://github.com/LocalizeLimbusCompany/LocalizeLimbusCompany/releases/download/2026111901/pack.zip"
        assertEquals(identity, installedPackVersion(metadata, coverage))
    }
    @Test fun androidReleaseUrlProvidesItsActualSourceVersion() {
        assertEquals("v1.119.0",installedPackVersion("""{"schema":1,"url":"https://github.com/pzwboy/LocalizeLimbusCompanyForAndroid/releases/download/v1.119.0/jp.zip"}""",null))
        assertNull(releaseAssetVersion("https://github.com.evil.invalid/a/b/releases/download/v1/a.zip"))
        assertNull(releaseAssetVersion("https://github.com/a/b/releases/download/latest/a.zip"))
        assertNull(releaseAssetVersion("http://github.com/a/b/releases/download/v1/a.zip"))
    }

    @Test fun legacyPackGetsAContentIdentityAndNewContentGetsADifferentIdentity() {
        val root=Files.createTempDirectory("pack-identity").toFile()
        try {
            val file=File(root,"Localize/jp/JP_Test.json").apply {parentFile.mkdirs();writeText("[]")}
            val first=ensurePackIdentity(root)
            assertTrue(first.matches(Regex("sha256:[a-f0-9]{64}")))
            assertEquals(first,ensurePackIdentity(root))
            file.writeText("[1]")
            assertNotEquals(first,ensurePackIdentity(root))
            assertFalse(packVersionLabel(first).contains("未知"))
        } finally {root.deleteRecursively()}
    }

    @Test fun versionManifestAndSourceTagOverrideContentFallback() {
        val root=Files.createTempDirectory("pack-manifest").toFile()
        try {
            File(root,"Localize/jp/JP_Test.json").apply {parentFile.mkdirs();writeText("[]")}
            File(root,"version.json").writeText("""{"translationVersion":"20261116"}""")
            assertEquals("20261116",ensurePackIdentity(root))
            assertEquals("v1.119.0",ensurePackIdentity(root,"https://github.com/pzwboy/LocalizeLimbusCompanyForAndroid/releases/download/v1.119.0/jp.zip","v1.119.0"))
            assertEquals("v1.119.0",readLocalPackVersion(root))
        } finally {root.deleteRecursively()}
    }

    @Test fun archiveManifestCanBeReadWithoutGuessingFromDownloadTime() {
        val temp=Files.createTempFile("pack-version",".zip").toFile()
        try {
            ZipOutputStream(temp.outputStream()).use {zip ->zip.putNextEntry(ZipEntry("manifest.json"));zip.write("""{"version":"1.2.3"}""".toByteArray());zip.closeEntry()}
            assertEquals("1.2.3",archivePackVersion(temp))
        } finally {temp.delete()}
    }

    @Test fun actualAndroidReleaseCanIdentifyLegacyContentWithoutAManifest() {
        val input=System.getenv("LCPATCH_NATIVE_REFERENCE_ZIP")?.let(::File)
        org.junit.Assume.assumeTrue("Optional actual Android release fixture",input?.isFile==true)
        val root=Files.createTempDirectory("actual-native-version").toFile()
        try {
            val records=mutableListOf<Pair<String,String>>()
            ZipFile(input!!).use {zip ->
                zip.entries().asSequence().filter {!it.isDirectory}.forEach {entry ->
                    val relative=localizeRelativePath(entry.name) ?: return@forEach
                    val file=File(root,relative);file.parentFile.mkdirs()
                    zip.getInputStream(entry).use {source ->file.outputStream().use {source.copyTo(it)}}
                    if(file.extension.equals("json",true) && !file.name.startsWith(".")) {
                        val hash=java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") {"%02x".format(it)}
                        records+=relative to hash
                    }
                }
            }
            assertTrue(records.size>2000)
            assertNull(archivePackVersion(input))
            val reference=contentPackIdentity(records)
            val candidate=ensurePackIdentity(root)
            assertEquals("v1.119.0",matchedSourceVersion(candidate,reference,"v1.119.0"))
            File(root,records.first().first).appendText(" ")
            assertNull(matchedSourceVersion(directoryPackIdentity(root),reference,"v1.119.0"))
        } finally {root.deleteRecursively()}
    }
}

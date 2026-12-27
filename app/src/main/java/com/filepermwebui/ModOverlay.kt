package com.lcpatch

import java.io.File

internal const val MOD_AUDIO = "Assets/Sound/FMODBuilds/Mobile/"
internal const val MOD_CACHE = "UnityCache/Shared/"
private const val GAME = "com.ProjectMoon.LimbusCompany"
private const val BASE = "/sdcard/Android/data/$GAME"
private const val LIVE = "$BASE/cache/LCPatchMods"
private val cacheEntry = Regex("""UnityCache/Shared/([a-f0-9]{32})/([a-f0-9]{32})/__data""")
private val characterBundle = Regex("""p(1\d{4,5})(?:_sd)?_assets_all_([a-f0-9]{32})\.bundle""")

internal data class ModResult(val placed: Int, val skipped: Int, val conflicts: Int) {
    fun summary() = "已套用 $placed 項，略過 $skipped 項，覆蓋重複項目 $conflicts 筆"
}

private data class PcTile(val file: File, val group: String, val texture: ModTexture, val mod: String)

internal fun prepareModOverlay(store: GameModStore, catalog: String, inventory: List<String>,
                               output: File, scratch: File, fetch: (String) -> File): ModResult {
    val mods = store.list().filter { it.enabled }
    val tiles = mutableListOf<PcTile>()
    val banks = linkedMapOf<String, File>()
    val inventoryPaths = inventory.toHashSet()
    var skipped = mods.sumOf { it.skipped }
    var conflicts = 0
    for (mod in mods) {
        val sources = File(store.root, mod.id).listFiles() ?: error("模組檔案遺失：${mod.name}")
        require(sources.size == mod.files) { "模組檔案不完整：${mod.name}" }
        for (source in sources.sortedBy { it.name }) {
            if (bankName.matches(source.name)) {
                val path = MOD_AUDIO + source.name
                if (path !in inventoryPaths) skipped++
                else if (banks.put(path, source) != null) conflicts++
            } else {
                val head = source.inputStream().use { input ->
                    val bytes = ByteArray(minOf(512L, source.length()).toInt())
                    java.io.DataInputStream(input).readFully(bytes)
                    bytes
                }
                val texture = requireNotNull(ModTexture.parse(head, length = source.length().toInt()))
                tiles.add(PcTile(source, source.name.substringBefore('.'), texture, mod.id))
            }
        }
    }
    for ((path, source) in banks) source.copyTo(File(output, path))
    if (tiles.isEmpty()) {
        require(mods.isEmpty() || banks.isNotEmpty()) { "找不到可配對的手機版資源，已保留上次套用結果" }
        return ModResult(banks.size, skipped, conflicts)
    }
    val heroes = characterBundle.findAll(catalog).associate { it.groupValues[2] to it.groupValues[1] }
    val uniqueHeroes = tiles.groupBy { it.mod }.mapValues { (_, files) ->
        files.mapNotNull { it.texture.identity }.distinct().singleOrNull()
    }
    val groups = tiles.groupBy { it.mod to it.group }.mapValues { (key, files) ->
        files.mapNotNull { it.texture.identity }.toSet().ifEmpty { setOfNotNull(uniqueHeroes[key.first]) }
    }
    val byGroup = tiles.groupBy { it.group }
    val byHero = mutableMapOf<String, MutableList<PcTile>>()
    for (tile in tiles) for (hero in groups.getValue(tile.mod to tile.group)) {
        byHero.getOrPut(hero) { mutableListOf() }.add(tile)
    }
    val bundles = inventoryPaths.mapNotNull { cacheEntry.matchEntire(it) }
        .groupBy { it.groupValues[1] }
    val matches = mutableMapOf<PcTile, MutableList<Pair<String, TextureEntry>>>()
    var lastPath: String? = null
    var lastBundle: UnityModBundle? = null
    // Scan only a matching cache group or the two catalog bundles of the same character.
    for ((group, versions) in bundles) {
        val active = versions.filter { it.groupValues[2] in heroes }
        for (match in active.ifEmpty { versions }) {
            val hero = heroes[match.groupValues[2]]
            val direct = byGroup[group].orEmpty()
            val related = hero?.let { byHero[it] }.orEmpty()
            if (direct.isEmpty() && related.isEmpty()) continue
            val byKey = (direct + related).distinct().groupBy { it.texture.key }
            val bundle = UnityModBundle.open(fetch(match.value), scratch)
            lastPath = match.value
            lastBundle = bundle
            for (entry in bundle.textures()) {
                val mobile = bundle.mobileTexture(entry) ?: continue
                for (pc in byKey[mobile.key].orEmpty()) {
                    if (pc.texture.width == mobile.width && pc.texture.height == mobile.height)
                        matches.getOrPut(pc) { mutableListOf() }.add(match.value to entry)
                }
            }
        }
    }
    val selected = linkedMapOf<Pair<String, TextureEntry>, PcTile>()
    for (pc in tiles) {
        val options = matches[pc].orEmpty()
        val pathId = pc.file.name.substringAfter('.').substringBefore('.').toLong()
        val target = options.singleOrNull { it.second.id == pathId } ?: options.singleOrNull()
        if (target == null) skipped++
        else if (selected.put(target, pc) != null) conflicts++
    }
    val byPath = selected.entries.groupBy { it.key.first }
    // Reuse the expanded scratch file before opening any other selected bundle.
    for (path in byPath.keys.sortedByDescending { it == lastPath }) {
        val changes = byPath.getValue(path)
        val bundle = if (path == lastPath) requireNotNull(lastBundle) else UnityModBundle.open(fetch(path), scratch)
        for ((key, pc) in changes) {
            val entry = key.second
            bundle.replace(entry, pc.texture, pc.texture.rgba(pc.file.readBytes()))
        }
        bundle.save(File(output, path))
    }
    val placed = selected.size + banks.size
    require(mods.isEmpty() || placed > 0) { "找不到可配對的手機版資源，已保留上次套用結果" }
    return ModResult(placed, skipped, conflicts)
}

internal fun applyPcMods(store: GameModStore, work: File, disableAll: Boolean = false): ModResult {
    fun root(cmd: String): String {
        val r = RootShell.run(cmd, timeoutMs = 120_000, maxOutputChars = 2 * 1024 * 1024)
        check(r.success && !r.truncated) { r.output.takeLast(180).ifBlank { "無法存取遊戲目錄，請檢查 Root 授權與空間" } }
        return r.output
    }
    fun quote(path: String) = "'" + path.replace("'", "'\\''") + "'"
    work.deleteRecursively()
    check(work.mkdirs())
    val out = File(work, "overlay").apply { mkdirs() }
    try {
        val enabled = if (disableAll) emptyList() else store.list().filter { it.enabled }
        val inventory = if (enabled.isEmpty()) emptyList() else root(
            "cd $BASE/files && { find UnityCache/Shared -name __data 2>/dev/null; " +
                "find Assets/Sound/FMODBuilds/Mobile -name '*.bank' 2>/dev/null; true; }"
        ).lines()
        fun fetch(path: String): File {
            require(cacheEntry.matches(path) || path == "com.unity.addressables/catalog_S1.bin")
            val sourceKey = cacheEntry.matchEntire(path)?.groupValues?.get(2) ?: "catalog"
            val local = File(work, sourceKey)
            if (local.isFile) return local
            local.writeBytes(byteArrayOf())
            root("cat ${quote("$BASE/files/$path")} > ${quote(local.absolutePath)}")
            return local
        }
        val needsCatalog = enabled.any { it.kind != "FMOD" }
        val catalog = if (needsCatalog) fetch("com.unity.addressables/catalog_S1.bin").also {
            require(it.length() <= 32L shl 20)
        }.readText(Charsets.ISO_8859_1) else ""
        val result = if (disableAll) ModResult(0, 0, 0) else prepareModOverlay(store, catalog, inventory, out, File(work, "scratch"), ::fetch)
        // Install a complete replacement in the game cache. Never edit downloaded game files.
        val next = "$LIVE.next"
        val old = "$LIVE.old"
        root("set -e; mkdir -p $BASE/cache; " +
            "if [ ! -e $LIVE ] && [ -d $old ]; then mv $old $LIVE; fi; " +
            "rm -rf $next; mkdir $next; cp -R ${quote(out.absolutePath + "/.")} $next/; " +
            "chmod -R 755 $next; rm -rf $old; am force-stop $GAME; " +
            "if [ -d $LIVE ]; then mv $LIVE $old; fi; " +
            "if mv $next $LIVE; then rm -rf $old; else if [ -d $old ]; then mv $old $LIVE; fi; exit 1; fi")
        return result
    } finally {
        work.deleteRecursively()
    }
}

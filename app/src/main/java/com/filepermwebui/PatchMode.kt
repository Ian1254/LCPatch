package com.lcpatch

enum class PatchMode {
    STELLAR_NATIVE, CONTAINER, ROOT_LSPOSED;

    val fullTranslation: Boolean get() = this != STELLAR_NATIVE
    val label: String get() = when (this) {
        STELLAR_NATIVE -> "無 Root（Stellar）"
        CONTAINER -> "容器（免 Root）"
        ROOT_LSPOSED -> "Root ＋ LSPosed"
    }

    companion object {
        internal fun resolve(saved: String?, legacyRoot: Boolean?, legacyActive: Boolean): PatchMode =
            entries.firstOrNull { it.name == saved }
                ?: if (legacyRoot ?: legacyActive) ROOT_LSPOSED else STELLAR_NATIVE
    }
}

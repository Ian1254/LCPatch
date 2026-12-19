package com.lcpatch

internal const val OVERVIEW = 0
internal const val SETTINGS = 1
internal const val LOGS = 2
internal const val ABOUT = 3
internal const val DOWNLOAD = 4
internal const val ONBOARDING = 5
internal const val DOWNLOADED = 6
internal const val DISPLAY = 7
internal const val CONVERSION = 8
internal const val UPDATE = 9
internal const val GAME_MODS = 10
internal const val TOP_LEVEL_CONTAINER = -1

internal val TOP_LEVEL_PAGES = listOf(OVERVIEW, LOGS, SETTINGS)

internal val ROOT_TOP_LEVEL_PAGES = listOf(OVERVIEW, GAME_MODS, LOGS, SETTINGS)

internal data class NavigationState(
    val page: Int,
    val stack: IntArray = intArrayOf(),
    val direction: Int = 1
) {
    fun navigateTo(target: Int): NavigationState {
        if (target == page) return this
        return if (target in ROOT_TOP_LEVEL_PAGES) {
            val currentIndex = ROOT_TOP_LEVEL_PAGES.indexOf(page)
            val targetIndex = ROOT_TOP_LEVEL_PAGES.indexOf(target)
            NavigationState(
                page = target,
                stack = intArrayOf(),
                direction = if (currentIndex >= 0 && targetIndex > currentIndex) 1 else -1
            )
        } else {
            NavigationState(page = target, stack = stack + page, direction = 1)
        }
    }

    fun navigateBack(): NavigationState {
        if (stack.isNotEmpty()) {
            return NavigationState(
                page = stack.last(),
                stack = stack.copyOf(stack.size - 1),
                direction = -1
            )
        }
        return NavigationState(
            page = parentPage(page),
            stack = intArrayOf(),
            direction = -1
        )
    }
}

internal fun parentPage(page: Int): Int = when (page) {
    ABOUT, UPDATE, DISPLAY, ONBOARDING, CONVERSION -> SETTINGS
    DOWNLOAD, DOWNLOADED, SETTINGS, LOGS -> OVERVIEW
    else -> OVERVIEW
}

internal fun pageTitle(page: Int): String = when (page) {
    OVERVIEW -> "概觀"
    LOGS -> "日誌"
    SETTINGS -> "設定"
    ABOUT -> "關於"
    UPDATE -> "應用程式更新"
    DOWNLOAD -> "下載漢化"
    DOWNLOADED -> "已下載漢化"
    DISPLAY -> "介面與顯示"
    CONVERSION -> "繁簡轉換"
    GAME_MODS -> "遊戲模組"
    ONBOARDING -> "環境與權限"
    else -> ""
}

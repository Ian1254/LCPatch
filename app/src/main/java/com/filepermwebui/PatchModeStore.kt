package com.lcpatch

import android.content.Context

internal class PatchModeStore(context: Context) {
    private val prefs = context.getSharedPreferences("translations", Context.MODE_PRIVATE)

    fun read(): PatchMode {
        val saved = prefs.getString("patch_mode", null)
        val mode = PatchMode.resolve(saved,
            if (prefs.contains("root_mode")) prefs.getBoolean("root_mode", false) else null,
            prefs.contains("active_name"))
        if (saved != mode.name) check(prefs.edit().putString("patch_mode", mode.name).commit())
        return mode
    }

    fun write(mode: PatchMode) {
        val edit = prefs.edit().putString("patch_mode", mode.name)
        // Keep legacy callers compatible without overwriting their last choice in container mode.
        if (mode != PatchMode.CONTAINER) edit.putBoolean("root_mode", mode == PatchMode.ROOT_LSPOSED)
        check(edit.commit()) { "無法儲存執行模式" }
    }
}

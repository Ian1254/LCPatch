package com.lcpatch

/** Prevent mode changes while a download/apply/conversion is suspended on another worker. */
internal object PatchOperationGate {
    private val monitor = Any()
    private var operations = 0

    fun begin(validate: () -> Unit) = synchronized(monitor) { validate(); operations++ }
    fun end() = synchronized(monitor) { check(operations > 0); operations-- }
    fun change(action: () -> Unit) = synchronized(monitor) {
        check(operations == 0) { "漢化作業進行中，請稍後再切換模式" }
        action()
    }
}

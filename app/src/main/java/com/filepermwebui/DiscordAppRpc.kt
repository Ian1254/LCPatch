package com.lcpatch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Process
import com.discord.socialsdk.rpc.IDiscordRpcCallback
import com.discord.socialsdk.rpc.IDiscordRpcConnection
import com.discord.socialsdk.rpc.IDiscordRpcService
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val DISCORD = "com.discord"
private const val RPC_ACTION = "com.discord.socialsdk.rpc.IDiscordRpcService"

internal enum class DiscordAvailability { MISSING, UNSUPPORTED, AVAILABLE }

internal data class DiscordEndpoint(val component: ComponentName, val uid: Int) {
    companion object {
        fun resolve(context: Context): DiscordEndpoint? {
            val info = context.packageManager.resolveService(Intent(RPC_ACTION).setPackage(DISCORD), 0)
                ?.serviceInfo ?: return null
            if (info.packageName != DISCORD || !info.enabled || !info.exported || !info.applicationInfo.enabled) return null
            return DiscordEndpoint(ComponentName(DISCORD, info.name), info.applicationInfo.uid)
        }

        fun availability(context: Context): DiscordAvailability = runCatching {
            when {
                !context.packageManager.getApplicationInfo(DISCORD, 0).enabled -> DiscordAvailability.MISSING
                resolve(context) == null -> DiscordAvailability.UNSUPPORTED
                else -> DiscordAvailability.AVAILABLE
            }
        }.getOrDefault(DiscordAvailability.MISSING)
    }
}

// One callback per game session. READY acknowledges the transport, not SET_ACTIVITY.
internal class DiscordActivityRequest(private val pid: Int, private val startMs: Long) {
    enum class Phase { OPENING, READY, SENT, ACCEPTED, FAILED }
    private val phase = AtomicReference(Phase.OPENING)
    private val nonce = UUID.randomUUID().toString()
    val state get() = phase.get()

    fun fail() { phase.set(Phase.FAILED) }

    fun receive(text: String?) {
        if (text == null || text.length > 65536) return fail()
        val frame = runCatching { JSONObject(text) }.getOrNull() ?: return fail()
        when (frame.optString("evt")) {
            "ERROR" -> fail()
            "READY" -> phase.compareAndSet(Phase.OPENING, Phase.READY)
            else -> if (frame.isNull("evt") && frame.optString("cmd") == "SET_ACTIVITY" &&
                frame.optString("nonce") == nonce && !frame.isNull("data")) {
                phase.compareAndSet(Phase.SENT, Phase.ACCEPTED)
            }
        }
    }

    private fun frame(id: String, activity: Any) = JSONObject().put("cmd", "SET_ACTIVITY")
        .put("args", JSONObject().put("pid", pid).put("activity", activity)).put("nonce", id).toString()

    fun publishOnce(): String? {
        if (!phase.compareAndSet(Phase.READY, Phase.SENT)) return null
        return frame(nonce, JSONObject().put("type", 0).put("name", "Limbus Company")
            .put("timestamps", JSONObject().put("start", startMs)))
    }

    fun clearFrame() = frame(UUID.randomUUID().toString(), JSONObject.NULL)
}

// The exported Android RPC v1 interface is not a stable SDK API. Resolve it on each
// launch and never fall back to credentials, a browser login or another package.
internal class DiscordAppRpc(
    private val context: Context,
    private val endpoint: DiscordEndpoint? = DiscordEndpoint.resolve(context)
) : PresenceRpc, ServiceConnection {
    private val service = AtomicReference<IBinder?>()
    private lateinit var request: DiscordActivityRequest
    private var applicationId = 0L
    private var bound = false
    private var sent = false
    private var connection: IDiscordRpcConnection? = null
    private lateinit var callback: IDiscordRpcCallback

    private class Replies(val uid: Int, val request: DiscordActivityRequest) : IDiscordRpcCallback.Stub() {
        override fun onMessage(frame: String?) {
            if (Binder.getCallingUid() == uid) request.receive(frame)
        }

        override fun onClosed(code: Int, reason: String?) {
            if (Binder.getCallingUid() == uid) request.fail()
        }
    }

    override fun publish(id: Long): Boolean {
        if (endpoint == null) return false
        applicationId = id
        request = DiscordActivityRequest(Process.myPid(), System.currentTimeMillis())
        callback = Replies(endpoint.uid, request)
        // Even a rejected bind may have registered a dispatcher. clear() releases it in finally.
        bound = true
        return context.bindService(Intent(RPC_ACTION).setComponent(endpoint.component), this, Context.BIND_AUTO_CREATE)
    }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) { service.compareAndSet(null, binder) }
    override fun onServiceDisconnected(name: ComponentName) = request.fail()
    override fun onBindingDied(name: ComponentName) = request.fail()
    override fun onNullBinding(name: ComponentName) = request.fail()

    override suspend fun poll(): Int {
        if (request.state == DiscordActivityRequest.Phase.FAILED) return -1
        val binder = service.get() ?: return 0
        if (!binder.isBinderAlive) return -1
        if (connection == null) withContext(Dispatchers.IO) {
            connection = checkNotNull(IDiscordRpcService.Stub.asInterface(binder).openConnection(applicationId, "1", callback))
        }
        if (request.state == DiscordActivityRequest.Phase.READY) withContext(Dispatchers.IO) {
            request.publishOnce()?.let { frame ->
                sent = true
                checkNotNull(connection).send(frame)
            }
        }
        return when (request.state) {
            DiscordActivityRequest.Phase.ACCEPTED -> 1
            DiscordActivityRequest.Phase.FAILED -> -1
            else -> 0
        }
    }

    override suspend fun clear() {
        if (!bound) return
        bound = false
        request.fail()
        withContext(NonCancellable + Dispatchers.IO) {
            val remote = connection
            connection = null
            if (sent) runCatching { remote?.send(request.clearFrame()) }
            runCatching { remote?.close() }
            runCatching { context.unbindService(this@DiscordAppRpc) }
        }
    }
}

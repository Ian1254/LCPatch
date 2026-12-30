package com.lcpatch

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DiscordBindingTest {
    // Use independent Parcel readers so these tests check the generated AIDL wire format,
    // not just two sides of the same generated interface. No Discord account is contacted.
    private class Peer : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        val component = ComponentName("com.discord", "test.RpcService")
        lateinit var callback: IBinder
        val frames = mutableListOf<JSONObject>()
        var closed = false
        var unbound = false

        private val channel = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                data.enforceInterface("com.discord.socialsdk.rpc.IDiscordRpcConnection")
                when (code) {
                    1 -> frames.add(JSONObject(checkNotNull(data.readString())))
                    2 -> closed = true
                    else -> return false
                }
                reply!!.writeNoException()
                return true
            }
        }

        private val endpoint = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                assertEquals(1, code)
                data.enforceInterface("com.discord.socialsdk.rpc.IDiscordRpcService")
                assertEquals(BuildConfig.DISCORD_APPLICATION_ID, data.readLong())
                assertEquals("1", data.readString())
                callback = checkNotNull(data.readStrongBinder())
                reply!!.writeNoException()
                reply.writeStrongBinder(channel)
                return true
            }
        }

        override fun bindService(intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
            assertEquals(component, intent.component)
            assertEquals("com.discord.socialsdk.rpc.IDiscordRpcService", intent.action)
            conn.onServiceConnected(component, endpoint)
            return true
        }

        override fun unbindService(conn: ServiceConnection) { unbound = true }

        fun message(text: String) {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("com.discord.socialsdk.rpc.IDiscordRpcCallback")
                data.writeString(text)
                assertTrue(callback.transact(1, data, reply, 0))
                reply.readException()
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }

    @Test fun openAcknowledgeAndClearThroughAndroidBinder() = runBlocking {
        val peer = Peer()
        val rpc = DiscordAppRpc(peer, DiscordEndpoint(peer.component, Process.myUid()))
        assertTrue(rpc.publish(BuildConfig.DISCORD_APPLICATION_ID))
        try {
            assertEquals(0, rpc.poll())
            assertTrue(peer.frames.isEmpty())
            peer.message("""{"evt":"READY"}""")
            assertEquals(0, rpc.poll())
            val frame = peer.frames.single()
            assertEquals("Limbus Company", frame.getJSONObject("args").getJSONObject("activity").getString("name"))
            peer.message(JSONObject().put("cmd", "SET_ACTIVITY").put("nonce", frame.getString("nonce"))
                .put("data", JSONObject()).toString())
            assertEquals(1, rpc.poll())
        } finally { rpc.clear() }
        assertEquals(2, peer.frames.size)
        assertTrue(peer.frames.last().getJSONObject("args").isNull("activity"))
        assertTrue(peer.closed && peer.unbound)
    }

    @Test fun foreignCallbacksCannotStartSharing() = runBlocking {
        val peer = Peer()
        val rpc = DiscordAppRpc(peer, DiscordEndpoint(peer.component, Process.myUid() + 1))
        assertTrue(rpc.publish(BuildConfig.DISCORD_APPLICATION_ID))
        try {
            assertEquals(0, rpc.poll())
            peer.message("""{"evt":"READY"}""")
            assertEquals(0, rpc.poll())
            rpc.onServiceDisconnected(peer.component)
            assertEquals(-1, rpc.poll())
        } finally { rpc.clear() }
        assertTrue(peer.frames.isEmpty())
        assertTrue(peer.closed && peer.unbound)
    }
}

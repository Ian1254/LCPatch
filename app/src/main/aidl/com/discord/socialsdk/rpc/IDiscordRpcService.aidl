package com.discord.socialsdk.rpc;

import com.discord.socialsdk.rpc.IDiscordRpcCallback;
import com.discord.socialsdk.rpc.IDiscordRpcConnection;

// Android Discord RPC v1 wire contract. Method IDs are relative to FIRST_CALL_TRANSACTION.
interface IDiscordRpcService {
    IDiscordRpcConnection openConnection(long applicationId, String version, IDiscordRpcCallback callback) = 0;
}

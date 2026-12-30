package com.discord.socialsdk.rpc;

interface IDiscordRpcConnection {
    void send(String frame) = 0;
    void close() = 1;
}

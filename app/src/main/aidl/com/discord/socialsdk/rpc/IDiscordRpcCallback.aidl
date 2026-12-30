package com.discord.socialsdk.rpc;

interface IDiscordRpcCallback {
    void onMessage(String frame) = 0;
    void onClosed(int code, String reason) = 1;
}

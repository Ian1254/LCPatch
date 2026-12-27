#include <jni.h>
#include <atomic>
#include <memory>
#include <ctime>
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

namespace {
std::shared_ptr<discordpp::Client> client;
std::atomic<int> result{0};
std::atomic<unsigned> generation{0};
}

// Calls are serialized on the Android main thread. Only the local Discord app authenticates.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_lcpatch_DiscordBridge_publish(JNIEnv *, jobject, jlong id) {
    try {
        const unsigned session = ++generation;
        result = 0;
        client = std::make_shared<discordpp::Client>();
        client->SetApplicationId(static_cast<uint64_t>(id));
        discordpp::Activity activity;
        activity.SetType(discordpp::ActivityTypes::Playing);
        activity.SetName("Limbus Company");
        activity.SetDetails("Android");
        discordpp::ActivityTimestamps time;
        time.SetStart(static_cast<uint64_t>(std::time(nullptr)));
        activity.SetTimestamps(time);
        client->UpdateRichPresence(activity, [session](discordpp::ClientResult status) {
            if (generation == session) result = status.Successful() ? 1 : -1;
        });
        return JNI_TRUE;
    } catch (...) {
        client.reset();
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lcpatch_DiscordBridge_poll(JNIEnv *, jobject) {
    try {
        discordpp::RunCallbacks();
        return result.load();
    } catch (...) { return -1; }
}

extern "C" JNIEXPORT void JNICALL
Java_com_lcpatch_DiscordBridge_clear(JNIEnv *, jobject) {
    ++generation;
    if (!client) return;
    try {
        client->ClearRichPresence();
        discordpp::RunCallbacks();
    } catch (...) {}
    client.reset();
}

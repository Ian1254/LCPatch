package com.lcpatch;

interface INativeProgressCallback {
    void onProgress(int completed, int total);
    boolean onGameLaunchReady();
    boolean canSwitchTasks();
    void onGameReturned();
}

package com.lcpatch;
import android.os.ParcelFileDescriptor;
import com.lcpatch.INativeProgressCallback;

interface INativeStorageService {
    String apply(in ParcelFileDescriptor archive, String language, boolean launchGame, INativeProgressCallback callback) = 2;
    int limbusPid() = 3;
    void destroy() = 16777114;
}

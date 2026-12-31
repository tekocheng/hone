package com.dev.togi.shizuku;

import com.dev.togi.shizuku.IShellLineCallback;

interface ITogiShellService {
    String runCommand(String script, long timeoutMs) = 2;
    int runStreamingWithId(int streamId, String script, long timeoutMs, IShellLineCallback callback) = 5;
    void cancelStream(int streamId) = 6;
    void destroy() = 16777114;
}

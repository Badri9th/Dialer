package com.example.shizuku;

import android.os.ParcelFileDescriptor;

/**
 * Binder interface executed inside Shizuku's privileged shell (UID 2000) UserService process
 * to attempt internal VOICE_CALL recording and stream encoded AAC straight into SwiftDial's
 * private ParcelFileDescriptor.
 */
interface IShizukuRecorderService {
    /**
     * Starts capturing call audio into the supplied ParcelFileDescriptor (.m4a).
     * Returns "OK:<SOURCE_NAME>" on success, "BLOCKED:<REASON>" when OEM/OS firmware forbids
     * UID 2000 capture, or "ERROR:<REASON>" for other initialization failures.
     */
    String startRecording(in ParcelFileDescriptor pfd, int audioSource, int sampleRate, int bitRate) = 1;

    /** Returns and resets the peak PCM/amplitude observed since the previous poll. */
    int getPeakAmplitude() = 2;

    /** Returns the most recent error or block reason from the privileged process. */
    String getLastError() = 3;

    /** Flushes remaining audio frames, closes the output fd, and returns true if finalized cleanly. */
    boolean stopRecording() = 4;

    /** Mandatory Shizuku UserService teardown transaction code. */
    void destroy() = 16777114;
}

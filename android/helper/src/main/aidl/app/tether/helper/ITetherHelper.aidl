package app.tether.helper;

import android.os.ParcelFileDescriptor;

/** The only interface between the Tether app and its Shizuku user service (uid 2000). */
interface ITetherHelper {
    /** Destroy method required by Shizuku (transaction code 16777114). */
    void destroy() = 16777114;

    /** One end of a Unix socketpair that carries the call-audio / hotspot frames (start, stop, config, hotspot toggle). */
    ParcelFileDescriptor openChannel() = 1;

    /** One-time grants for [pkg] (runtime permissions, WRITE_SMS app-op, idle whitelist) and the OS network deny list. */
    String setup(String pkg) = 2;

    /** Network-lock status of the service as JSON: seccomp mode, AF_INET probe, deny-list read-back. */
    String netLock(String pkg) = 3;

    /** Empty when the network lock is installed; otherwise why it failed (the service then refuses everything else). */
    String lockError() = 4;
}

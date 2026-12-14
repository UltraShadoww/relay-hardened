// Seccomp-BPF network lock for the Tether helper (Shizuku user service, uid 2000).
// socket()/socketpair() fail with EACCES for AF_INET, AF_INET6 and AF_PACKET; io_uring_setup fails with EPERM.
// AF_UNIX and AF_NETLINK stay allowed. Imports only prctl/syscall: no socket or connect.
#include <jni.h>
#include <errno.h>
#include <stddef.h>
#include <stdint.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <linux/filter.h>
#include <linux/seccomp.h>

#ifndef AUDIT_ARCH_AARCH64
#define AUDIT_ARCH_AARCH64 0xC00000B7u
#endif
#ifndef AUDIT_ARCH_ARM
#define AUDIT_ARCH_ARM 0x40000028u
#endif
#ifndef PR_SET_NO_NEW_PRIVS
#define PR_SET_NO_NEW_PRIVS 38
#endif
#ifndef SECCOMP_SET_MODE_FILTER
#define SECCOMP_SET_MODE_FILTER 1
#endif
#ifndef SECCOMP_FILTER_FLAG_TSYNC
#define SECCOMP_FILTER_FLAG_TSYNC 1
#endif
#ifndef __NR_seccomp
#if defined(__aarch64__)
#define __NR_seccomp 277
#elif defined(__arm__)
#define __NR_seccomp 383
#endif
#endif

#define ARCH_OFF 4
#define NR_OFF 0
#define ARG0_OFF 16

#define LD(off)            BPF_STMT(BPF_LD | BPF_W | BPF_ABS, (off))
#define JEQ(v, jt, jf)     BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, (v), (jt), (jf))
#define JA(k)              BPF_STMT(BPF_JMP | BPF_JA, (k))
#define RET(v)             BPF_STMT(BPF_RET | BPF_K, (v))

static struct sock_filter filter[] = {
    /*  0 */ LD(ARCH_OFF),
    /*  1 */ JEQ(AUDIT_ARCH_AARCH64, 0, 5),          // else -> 7
    /*  2 */ LD(NR_OFF),
    /*  3 */ JEQ(198, 10, 0),                         // socket      -> 14
    /*  4 */ JEQ(199, 9, 0),                          // socketpair  -> 14
    /*  5 */ JEQ(425, 14, 0),                         // io_uring_setup -> 20
    /*  6 */ JA(11),                                  // -> 18 allow
    /*  7 */ JEQ(AUDIT_ARCH_ARM, 0, 12),              // unknown arch -> 20 (EPERM)
    /*  8 */ LD(NR_OFF),
    /*  9 */ JEQ(281, 4, 0),                          // socket      -> 14
    /* 10 */ JEQ(288, 3, 0),                          // socketpair  -> 14
    /* 11 */ JEQ(102, 7, 0),                          // socketcall  -> 19 (EACCES)
    /* 12 */ JEQ(425, 7, 0),                          // io_uring_setup -> 20
    /* 13 */ JA(4),                                   // -> 18 allow
    /* 14 */ LD(ARG0_OFF),
    /* 15 */ JEQ(2, 3, 0),                            // AF_INET   -> 19
    /* 16 */ JEQ(10, 2, 0),                           // AF_INET6  -> 19
    /* 17 */ JEQ(17, 1, 0),                           // AF_PACKET -> 19, else 18
    /* 18 */ RET(SECCOMP_RET_ALLOW),
    /* 19 */ RET(SECCOMP_RET_ERRNO | (EACCES & SECCOMP_RET_DATA)),
    /* 20 */ RET(SECCOMP_RET_ERRNO | (EPERM & SECCOMP_RET_DATA)),
};

JNIEXPORT jint JNICALL Java_app_tether_helper_NetLock_nativeInstall(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    struct sock_fprog prog = { .len = (unsigned short)(sizeof(filter) / sizeof(filter[0])), .filter = filter };
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) != 0) return errno ? errno : 1;
    long r = syscall(__NR_seccomp, SECCOMP_SET_MODE_FILTER, SECCOMP_FILTER_FLAG_TSYNC, &prog);
    if (r != 0) return errno ? errno : 2;   // r > 0: the id of a thread that could not be synchronised
    return 0;
}

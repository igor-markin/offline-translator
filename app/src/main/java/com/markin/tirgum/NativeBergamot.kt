package com.markin.tirgum

/** JNI bridge to Firefox's translator engine (cpp/bergamot_jni.cpp, built with the app). A handle is one model. */
object NativeBergamot {
    init {
        System.loadLibrary("bergamot_jni")
    }

    /** A model from a marian YAML config whose paths are absolute. Throws when it cannot be loaded. */
    external fun load(config: String): Long

    /** Each text through `first`, then through `second` when it is not 0 (he→en→ru), in one batch. */
    external fun translateMany(first: Long, second: Long, texts: Array<String>): Array<String?>

    external fun free(model: Long)

    /** Threads of each matrix multiply (ruy on the phone); 1 is the engine's own. Takes effect on the next call. */
    external fun setThreads(threads: Int)
}

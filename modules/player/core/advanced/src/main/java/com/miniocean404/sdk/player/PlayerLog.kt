package com.miniocean404.sdk.player

import android.util.Log

public object PlayerLog {
    public interface Sink {
        public fun e(msg: String?)

        public fun i(msg: String?)

        public fun debugI(msg: String?)

        public fun d(
            tag: String?,
            msg: String?,
        )

        public fun e(
            tag: String?,
            msg: String?,
            tr: Throwable?,
        )

        public fun e(
            tag: String?,
            tr: Throwable?,
        )

        public fun longI(
            prefix: String?,
            msg: String?,
        )

        public fun longE(
            prefix: String?,
            msg: String?,
        )
    }

    @Volatile
    internal var sink: Sink? = null

    private const val TAG = "AVBox-player"
    private const val MAX_LOG_LENGTH = 3000

    public fun e(msg: String?) {
        val target = sink
        if (target != null) {
            target.e(msg)
        } else {
            Log.e(TAG, "" + msg)
        }
    }

    public fun i(msg: String?) {
        val target = sink
        if (target != null) {
            target.i(msg)
        } else {
            Log.i(TAG, "" + msg)
        }
    }

    internal fun debugI(msg: String?) {
        val target = sink
        if (target != null) {
            target.debugI(msg)
        } else {
            Log.i(TAG, "" + msg)
        }
    }

    public fun d(
        tag: String?,
        msg: String?,
    ) {
        val target = sink
        if (target != null) {
            target.d(tag, msg)
        } else {
            Log.d(TAG, "$tag: $msg")
        }
    }

    public fun e(
        tag: String?,
        msg: String?,
        tr: Throwable?,
    ) {
        val target = sink
        if (target != null) {
            target.e(tag, msg, tr)
        } else {
            Log.e(TAG, "$tag: $msg", tr)
        }
    }

    public fun e(
        tag: String?,
        tr: Throwable?,
    ) {
        e(tag, tr?.toString() ?: "null", tr)
    }

    internal fun longI(
        prefix: String?,
        msg: String?,
    ) {
        val target = sink
        if (target != null) {
            target.longI(prefix, msg)
        } else {
            longLog(Log.INFO, prefix, msg)
        }
    }

    internal fun longE(
        prefix: String?,
        msg: String?,
    ) {
        val target = sink
        if (target != null) {
            target.longE(prefix, msg)
        } else {
            longLog(Log.ERROR, prefix, msg)
        }
    }

    private fun longLog(
        priority: Int,
        prefix: String?,
        msg: String?,
    ) {
        val text = msg ?: "null"
        val title = prefix ?: ""
        val length = text.length
        if (length <= MAX_LOG_LENGTH) {
            Log.println(priority, TAG, title + text)
            return
        }
        val count = (length + MAX_LOG_LENGTH - 1) / MAX_LOG_LENGTH
        for (i in 0 until count) {
            val start = i * MAX_LOG_LENGTH
            val end = minOf(start + MAX_LOG_LENGTH, length)
            Log.println(priority, TAG, title + "[" + (i + 1) + "/" + count + "] " + text.substring(start, end))
        }
    }
}

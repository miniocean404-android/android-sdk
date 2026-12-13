package com.miniocean404.sdk.player

public object PlayerKv {
    public interface Backend {
        public fun <T> put(
            key: String,
            value: T?,
        ): Boolean

        public fun <T> get(
            key: String,
            defaultValue: T,
        ): T

        public fun <T> get(key: String): T?

        public fun contains(key: String): Boolean

        public fun delete(key: String)

        public fun keys(prefix: String): List<String>
    }

    @Volatile
    private var backend: Backend = MemoryBackend()

    public fun bind(target: Backend) {
        backend = target
    }

    public fun <T> put(
        key: String,
        value: T?,
    ): Boolean = backend.put(key, value)

    public fun <T> get(
        key: String,
        defaultValue: T,
    ): T = backend.get(key, defaultValue)

    public fun <T> get(key: String): T? = backend.get(key)

    public fun contains(key: String): Boolean = backend.contains(key)

    public fun delete(key: String): Unit = backend.delete(key)

    public fun keys(prefix: String): List<String> = backend.keys(prefix)

    private class MemoryBackend : Backend {
        private val store = java.util.concurrent.ConcurrentHashMap<String, Any>()

        override fun <T> put(
            key: String,
            value: T?,
        ): Boolean {
            if (value == null) {
                store.remove(key)
            } else {
                store[key] = value
            }
            return true
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T> get(
            key: String,
            defaultValue: T,
        ): T {
            val value = store[key] ?: return defaultValue
            return try {
                value as T
            } catch (e: ClassCastException) {
                defaultValue
            }
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T> get(key: String): T? = store[key] as T?

        override fun contains(key: String): Boolean = store.containsKey(key)

        override fun delete(key: String) {
            store.remove(key)
        }

        override fun keys(prefix: String): List<String> = store.keys.filter { it.startsWith(prefix) }
    }
}

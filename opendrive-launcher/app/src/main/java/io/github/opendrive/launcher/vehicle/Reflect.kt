package io.github.opendrive.launcher.vehicle

import android.content.Context
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Small reflection helpers. BYD's vehicle API (package android.hardware.bydauto.*) only exists in
 * the car's firmware and is not published, so everything is looked up at runtime and every call is
 * allowed to fail quietly.
 */
object Reflect {

    fun findClass(name: String): Class<*>? = try {
        Class.forName(name)
    } catch (t: Throwable) {
        null
    }

    /** BYD devices are singletons obtained through a static getInstance(Context). */
    fun instance(cls: Class<*>, context: Context): Any? {
        val attempts = listOf<() -> Any?>(
            { cls.getMethod("getInstance", Context::class.java).invoke(null, context) },
            { cls.getMethod("getInstance").invoke(null) },
        )
        for (a in attempts) {
            try {
                val r = a()
                if (r != null) return r
            } catch (_: Throwable) {
            }
        }
        return null
    }

    /** Reads a public static int constant, e.g. AC_TEMPERATURE_MAIN. */
    fun intConst(cls: Class<*>, vararg names: String): Int? {
        for (n in names) {
            try {
                val f = cls.getField(n)
                if (Modifier.isStatic(f.modifiers)) return (f.get(null) as Number).toInt()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    /** All public static int constants whose name starts with [prefix], mapped value -> name. */
    fun constantsWithPrefix(cls: Class<*>, prefix: String): Map<Int, String> {
        val out = HashMap<Int, String>()
        try {
            for (f in cls.fields) {
                if (!Modifier.isStatic(f.modifiers) || !f.name.startsWith(prefix)) continue
                val v = f.get(null)
                if (v is Int) out.putIfAbsent(v, f.name)
            }
        } catch (_: Throwable) {
        }
        return out
    }

    /**
     * Calls the first method in [names] that accepts exactly [args] (all ints) and returns a number.
     * Returns null if nothing worked.
     */
    fun number(target: Any, names: List<String>, vararg args: Int): Double? {
        for (n in names) {
            val m = intMethod(target.javaClass, n, args.size) ?: continue
            try {
                val r = m.invoke(target, *args.toTypedArray())
                when (r) {
                    is Number -> return r.toDouble()
                    is Boolean -> return if (r) 1.0 else 0.0
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    /** Invokes a setter-like method; tries each argument list in turn. Returns true on success. */
    fun call(target: Any, name: String, vararg argLists: IntArray): Boolean {
        for (args in argLists) {
            val m = intMethod(target.javaClass, name, args.size) ?: continue
            try {
                m.invoke(target, *args.toTypedArray())
                return true
            } catch (_: Throwable) {
            }
        }
        return false
    }

    private val cache = HashMap<String, Method?>()

    private fun intMethod(cls: Class<*>, name: String, argc: Int): Method? {
        val key = "${cls.name}#$name/$argc"
        synchronized(cache) {
            if (cache.containsKey(key)) return cache[key]
            val m = cls.methods.firstOrNull { m ->
                m.name == name && m.parameterTypes.size == argc &&
                    m.parameterTypes.all { it == Int::class.javaPrimitiveType }
            }
            cache[key] = m
            return m
        }
    }

    /** Lists and invokes every public no-argument getter that returns a primitive or String. */
    fun dumpGetters(target: Any): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val methods = target.javaClass.methods
            .filter {
                it.parameterTypes.isEmpty() && !Modifier.isStatic(it.modifiers) &&
                    (it.name.startsWith("get") || it.name.startsWith("is")) &&
                    it.declaringClass != Any::class.java &&
                    (it.returnType.isPrimitive || it.returnType == String::class.java) &&
                    it.returnType != Void.TYPE
            }
            .sortedBy { it.name }
        for (m in methods) {
            val value = try {
                when (val r = m.invoke(target)) {
                    is IntArray -> r.joinToString()
                    else -> r?.toString() ?: "null"
                }
            } catch (t: Throwable) {
                "⚠ " + (t.cause?.javaClass?.simpleName ?: t.javaClass.simpleName)
            }
            out += m.name to value
        }
        return out
    }

    /** Public methods that look like commands (set..., open..., start...), with their parameter types. */
    fun listCommands(target: Any): List<java.lang.reflect.Method> =
        target.javaClass.methods
            .filter { m ->
                !Modifier.isStatic(m.modifiers) && m.declaringClass != Any::class.java &&
                    m.parameterTypes.isNotEmpty() && m.parameterTypes.all { it == Int::class.javaPrimitiveType } &&
                    COMMAND_PREFIXES.any { m.name.startsWith(it) }
            }
            .sortedBy { it.name }

    private val COMMAND_PREFIXES = listOf("set", "open", "close", "start", "stop", "send", "lock", "unlock", "fold", "unfold")

    /**
     * Lists every class in the firmware whose name starts with [prefix] by reading the system jars.
     * Used by diagnostics to discover BYD interfaces this app does not know about yet.
     */
    @Suppress("DEPRECATION")
    fun scanFirmware(prefix: String): List<String> {
        val out = sortedSetOf<String>()
        val dirs = listOf("/system/framework", "/system_ext/framework", "/vendor/framework", "/product/framework")
        for (d in dirs) {
            val files = java.io.File(d).listFiles { f -> f.name.endsWith(".jar") } ?: continue
            for (f in files) {
                try {
                    val dex = dalvik.system.DexFile(f.path)
                    val e = dex.entries()
                    while (e.hasMoreElements()) {
                        val n = e.nextElement()
                        if (n.startsWith(prefix) && !n.contains('$')) out += n
                    }
                    dex.close()
                } catch (_: Throwable) {
                }
            }
        }
        return out.toList()
    }
}

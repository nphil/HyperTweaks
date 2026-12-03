package com.sevtinge.hyperceiler.libhook.look

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.sevtinge.hyperceiler.common.log.XposedLog
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.io.File
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/**
 * HYPERTWEAKS (B7 mechanism test, LOOK section 6, choice L): proves that a resource table built from our style table can be attached to the
 * Resources of a target APK with `Resources.addLoaders`, and that Android then serves our values.
 *
 * Debug switch: the probe does nothing at all unless the app's own files folder holds `ht-look-probe--<apk file name>.arsc` (a resources
 * table) with its `.txt` list of ids. Delete the files and restart the process for stock values. Touching `ht-look-probe-ping` in the
 * same folder makes it write `ht-look-probe-status.txt`: the values read back through every attached Resources object (S7).
 * Nothing here is persistent outside the app's files folder, and nothing throws into the host app.
 */
object LookProbe {
    private const val TAG = "HyperTweaks.LookProbe"
    private const val PREFIX = "ht-look-probe--"

    private class Target(val apk: String, val loader: ResourcesLoader, val ids: List<Pair<Int, String>>)

    private val targets = ArrayList<Target>()
    private val seen: MutableMap<Resources, Target> = Collections.synchronizedMap(WeakHashMap())
    private val before = ArrayList<WeakReference<Resources>>()
    private var dir: File? = null
    private val log = StringBuilder()

    @JvmStatic
    fun install(process: String?, pkg: String, dir: File?, classLoader: ClassLoader) {
        if (dir != null && File(dir, "ht-look-probe-ping").exists()) {
            runCatching { File(dir, "ht-look-probe-boot.txt").writeText("process=$process pkg=$pkg files=${dir.list()?.filter { it.startsWith(PREFIX) }}\n") }
        }
        if (dir == null || process != pkg || (pkg != "com.android.settings" && pkg != "com.android.systemui")) return
        val files = dir.listFiles { _, n -> n.startsWith(PREFIX) && n.endsWith(".arsc") }
        if (files.isNullOrEmpty()) return
        try {
            this.dir = dir
            for (f in files) {
                val apk = f.name.removePrefix(PREFIX).removeSuffix(".arsc")
                val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                val loader = ResourcesLoader()
                loader.addProvider(ResourcesProvider.loadFromTable(pfd, null))
                val ids = File(dir, PREFIX + apk + ".txt").takeIf { it.exists() }?.readLines().orEmpty().mapNotNull {
                    val p = it.trim().split(" ")
                    if (p.size >= 2) p[0].removePrefix("0x").toLong(16).toInt() to p[1] else null
                }
                targets += Target(apk, loader, ids)
                note("table $apk loaded, ${ids.size} ids")
            }
            hookCreation(classLoader)
            attachExisting()
            watchPing(dir)
            flush()
        } catch (t: Throwable) {
            XposedLog.e(TAG, "probe install failed", t)
            note("install failed: $t")
            flush()
        }
    }

    private fun hookCreation(cl: ClassLoader) {
        val cls = Class.forName("android.app.ResourcesManager", false, cl)
        var n = 0
        for (m in cls.declaredMethods) {
            if (m.returnType != Resources::class.java) continue
            m.createHook {
                after { param -> (param.result as? Resources)?.let { attach(it) } }
            }
            n++
        }
        note("hooked $n ResourcesManager methods returning Resources")
    }

    /** Resources objects that exist already (created before the hook): attach to them too. */
    private fun attachExisting() {
        val cls = Class.forName("android.app.ResourcesManager")
        val rm = cls.getMethod("getInstance").invoke(null)
        val refs = ArrayList<Resources>()
        runCatching {
            val f = cls.getDeclaredField("mResourceReferences").apply { isAccessible = true }
            synchronized(rm) { (f.get(rm) as List<*>).forEach { (it as? WeakReference<*>)?.get()?.let { r -> refs += r as Resources } } }
        }
        runCatching {
            val f = cls.getDeclaredField("mActivityResourceReferences").apply { isAccessible = true }
            val map = f.get(rm) as Map<*, *>
            synchronized(rm) {
                for (ar in map.values) {
                    val list = ar!!.javaClass.getDeclaredField("activityResources").apply { isAccessible = true }.get(ar) as List<*>
                    list.forEach { (it as? WeakReference<*>)?.get()?.let { r -> refs += r as Resources } }
                }
            }
        }
        for (r in refs) {
            before += WeakReference(r)
            attach(r)
        }
        note("attached to ${refs.size} existing Resources objects")
    }

    private val apkAssetsMethod by lazy { android.content.res.AssetManager::class.java.getMethod("getApkAssets") }

    private fun apkPaths(r: Resources): List<String> {
        val assets = apkAssetsMethod.invoke(r.assets) as Array<*>
        return assets.map { it!!.javaClass.getMethod("getAssetPath").invoke(it) as String }
    }

    private fun attach(r: Resources) {
        if (seen.containsKey(r)) return
        try {
            val paths = apkPaths(r)
            for (t in targets) {
                if (paths.any { it.endsWith("/" + t.apk) }) {
                    r.addLoaders(t.loader)
                    seen[r] = t
                    return
                }
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "attach failed", t)
        }
    }

    /** Polls the ping file's modification time (a FileObserver is not delivered inside SystemUI). */
    private fun watchPing(dir: File) {
        val ping = File(dir, "ht-look-probe-ping")
        var last = ping.lastModified()
        val h = Handler(Looper.getMainLooper())
        h.post(object : Runnable {
            override fun run() {
                val m = ping.lastModified()
                if (m != last) {
                    last = m
                    readback()
                }
                h.postDelayed(this, 1000)
            }
        })
    }

    private fun note(s: String) {
        log.append(s).append('\n')
        XposedLog.i(TAG, s)
    }

    private fun value(r: Resources, id: Int, kind: String): String = try {
        when (kind) {
            "dimen" -> "%.2fdp".format(r.getDimension(id) / r.displayMetrics.density)
            "color" -> "#%08x".format(r.getColor(id, null))
            else -> "?"
        }
    } catch (t: Throwable) {
        "ERR " + t.javaClass.simpleName
    }

    private fun line(label: String, r: Resources, t: Target): String =
        "$label apk=${t.apk} res=${System.identityHashCode(r)} " + t.ids.joinToString(" ") { "0x%08x=%s".format(it.first, value(r, it.first, it.second)) }

    /** Read every table id back through every attached Resources object and through fresh contexts (S7). */
    private fun readback() {
        try {
            val sb = StringBuilder(log)
            sb.append("-- readback pid ${android.os.Process.myPid()}\n")
            synchronized(seen) {
                for ((r, t) in seen) sb.append(line(if (before.any { it.get() === r }) "attached-before" else "attached-after", r, t)).append('\n')
            }
            val app = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Application
            if (app != null) {
                for (t in targets) {
                    val own = apkPaths(app.resources).any { it.endsWith("/" + t.apk) }
                    if (!own) continue
                    sb.append(line("app-context", app.resources, t)).append('\n')
                    runCatching {
                        val cc = app.createConfigurationContext(Configuration(app.resources.configuration))
                        sb.append(line("configuration-context", cc.resources, t)).append('\n')
                    }.onFailure { sb.append("configuration-context ERR $it\n") }
                    runCatching {
                        val dc = app.createDisplayContext(app.display)
                        sb.append(line("display-context", dc.resources, t)).append('\n')
                    }.onFailure { sb.append("display-context ERR $it\n") }
                }
                val pal = app.resources
                sb.append("palette system_accent1_600=#%08x system_accent1_200=#%08x\n".format(
                    pal.getColor(android.R.color.system_accent1_600, null), pal.getColor(android.R.color.system_accent1_200, null)))
            }
            File(dir, "ht-look-probe-status.txt").writeText(sb.toString())
        } catch (t: Throwable) {
            XposedLog.e(TAG, "readback failed", t)
            log.append("readback failed: $t\n")
            flush()
        }
    }

    private fun flush() {
        runCatching { File(dir, "ht-look-probe-status.txt").writeText(log.toString()) }
    }
}

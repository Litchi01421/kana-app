package com.kana.app

import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver

/**
 * MIUI 12 / Android 10+ 「系统强制深色（Force Dark）」防护。
 *
 * 背景（真机 + framework 反汇编实测，Redmi Note 8 Pro / MIUI 12.5 / Android 11）：
 * - MIUI 的 ForceDarkHelper 在浅色 App 被系统深色模式命中时，会把 Canvas 标记为 forceDarkAllowed，
 *   随后在绘制文字时对 Paint 做 makeLight（LAB 亮度取 min(110-L,100)），把 #3B2A22 洗成 #F8E0D5。
 * - 仅靠主题属性 `android:forceDarkAllowed` 不可靠；必须对真正执行绘制的 View 实例（Compose 的
 *   AndroidComposeView）调用 View.setForceDarkAllowed(false)，生效范围是该 View 本次 draw 使用的 Canvas。
 * - AndroidComposeView 是 Compose 在首次测量时才惰性创建的，onCreate/onResume 里遍历视图树可能还没有它；
 *   因此这里挂 OnPreDrawListener，在每次绘制前把整棵视图树（含后创建的 View）统一置为 false。
 *   对已经是 false 的 View 再次调用是空操作（MIUI View.setForceDarkAllowed 内部先比较再写，不会触发 invalidate）。
 */
object ForceDarkGuard {
    private const val TAG = "KDARK"

    /** 递归把视图树每个 View 的 forceDarkAllowed 置为 false（API 29+ 才存在该 API）。 */
    fun disableTree(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching { view.setForceDarkAllowed(false) }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) disableTree(view.getChildAt(i))
        }
    }

    /** 给 decorView 挂上每次绘制前的守护；返回的 listener 可保留（无需移除，随窗口销毁）。 */
    fun install(decor: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        disableTree(decor)
        val vto = decor.viewTreeObserver
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                disableTree(decor)
                debugLog(decor, "onPreDraw")
                return true
            }
        }
        vto.addOnPreDrawListener(listener)
    }

    // ---------------- 诊断日志（Log.d，Release 不输出；用于真机回归取证） ----------------
    private var lastState: String? = null

    private fun debugLog(decor: View, note: String) {
        if (!Log.isLoggable(TAG, Log.DEBUG)) return
        val compose = findComposeView(decor)
        val state = buildString {
            append(note)
            append(" compose=").append(compose?.javaClass?.simpleName)
            append(" mForceDark=").append(compose?.let { readFieldForceDark(it) })
            append(" ").append(compose?.let { readUseForceDark(it) } ?: "vr=?")
        }
        if (state != lastState) {
            lastState = state
            Log.d(TAG, state)
        }
    }

    private fun findComposeView(v: View): View? {
        if (v.javaClass.name.contains("AndroidComposeView")) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findComposeView(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun readFieldForceDark(v: View): String = try {
        val f = View::class.java.getDeclaredField("mForceDark")
        f.isAccessible = true
        f.getBoolean(v).toString()
    } catch (t: Throwable) {
        "err(${t.javaClass.simpleName})"
    }

    private fun readUseForceDark(v: View): String = try {
        val vr = View::class.java.getMethod("getViewRootImpl").invoke(v)
        if (vr == null) "useForceDark=null" else {
            val m = vr.javaClass.getMethod("getUseForceDark")
            "useForceDark=${m.invoke(vr)}"
        }
    } catch (t: Throwable) {
        "useForceDark=err(${t.javaClass.simpleName})"
    }
}

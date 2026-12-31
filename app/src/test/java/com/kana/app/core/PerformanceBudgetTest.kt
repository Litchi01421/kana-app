package com.kana.app.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v4.8.0 性能预算护栏（纯 JVM，不依赖 Android 运行时）：
 * 1. 手写基线画像仍覆盖冷启动链路关键类；
 * 2. 资源包体积在预算内：单文件 ≤ 2 MiB，assets 总计 ≤ 14 MiB（实测 10,719,547 字节，留 headroom）；
 * 3. main 源码不含调试打印 `println(`；
 * 4. baseline-prof.txt 规则形态合法（L<class>; 或 HSPL<class>-><method>...）。
 *
 * 阈值只收紧不放宽；若后续刻意扩资源/调画像，请同步更新此处预算并在节点结果中说明。
 */
class PerformanceBudgetTest {

    private companion object {
        const val MAX_ASSET_FILE_BYTES = 2L * 1024L * 1024L
        const val MAX_ASSETS_TOTAL_BYTES = 14L * 1024L * 1024L
    }

    private fun repoFile(vararg parts: String): File =
        listOf(File(parts.first()), File("app/${parts.first()}"))
            .first { it.exists() }

    private fun mainDir(): File = repoFile("src/main")

    @Test
    fun baselineProfileCoversStartupChain() {
        val profile = File(mainDir(), "baseline-prof.txt")
        assertTrue("baseline-prof.txt 应存在", profile.exists())
        val text = profile.readText()
        assertTrue("baseline-prof.txt 不应为空", text.isNotBlank())
        listOf(
            "Lcom/kana/app/KanaApp;",
            "Lcom/kana/app/MainActivity;",
            "Lcom/kana/app/ui/AppRoot;",
            "Lcom/kana/app/ui/HomeScreen;",
            "Lcom/kana/app/ui/SessionScreen;",
            "Lcom/kana/app/data/ContentRepository;",
        ).forEach {
            assertTrue("baseline profile 应覆盖 $it", text.contains(it))
        }
    }

    @Test
    fun assetsAreWithinSizeBudget() {
        val assets = File(mainDir(), "assets")
        assertTrue("assets 目录应存在", assets.exists())
        val files = assets.walkTopDown().filter { it.isFile }.toList()
        assertTrue("assets 不应为空", files.isNotEmpty())

        var total = 0L
        files.forEach { f ->
            assertTrue(
                "资源单文件 ${f.name} 超过 ${MAX_ASSET_FILE_BYTES} 字节",
                f.length() <= MAX_ASSET_FILE_BYTES,
            )
            total += f.length()
        }
        assertTrue(
            "assets 总计 $total 字节超过预算 ${MAX_ASSETS_TOTAL_BYTES} 字节",
            total <= MAX_ASSETS_TOTAL_BYTES,
        )
    }

    @Test
    fun mainSourcesHaveNoDebugPrint() {
        val main = mainDir()
        val sources = main.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        assertTrue("应扫描到 main Kotlin 源码", sources.isNotEmpty())
        sources.forEach { f ->
            f.readLines().forEachIndexed { index, line ->
                assertTrue(
                    "main 源码 ${f.name}:${index + 1} 不应含 println(",
                    !line.contains("println("),
                )
            }
        }
    }

    @Test
    fun baselineProfileRulesAreWellFormed() {
        val profile = File(mainDir(), "baseline-prof.txt")
        assertTrue("baseline-prof.txt 应存在", profile.exists())
        profile.readLines().forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            val ok = line.startsWith("L") || line.startsWith("HSPL")
            assertTrue(
                "baseline-prof.txt 第 ${index + 1} 行规则形态非法: $line",
                ok,
            )
        }
    }
}

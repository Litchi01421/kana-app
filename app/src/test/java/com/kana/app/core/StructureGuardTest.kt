package com.kana.app.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v4.9.0 结构护栏（纯 JVM，不依赖 Android 运行时）：
 * 1. 单文件行数上限阈值表写死（按现状留 headroom；超限即 fail）；
 * 2. main 源码不含调试打印 `println(`；
 * 3. main 源码不含 `TODO(`（白名单为空；若后续登记白名单须在注释里写明理由）。
 *
 * 本节点刻意不做大文件拆分重构：detekt 基线 244 条按文件行号固定，拆文件会破坏基线；
 * 阈值只收紧不放宽，既有文件接近上限时应在节点评审里写明拆分理由。
 */
class StructureGuardTest {

    private companion object {
        /** 文件名 → 行数上限；未列入的文件走 [DEFAULT_LIMIT]。 */
        val FILE_LIMITS = mapOf(
            "TheaterScreen.kt" to 1400,
            "SessionScreen.kt" to 1100,
            "SettingsScreen.kt" to 950,
            "Anime.kt" to 950,
            "GamesScreen.kt" to 850, // 现状 824（测量值），列入显式阈值，不走 generic 上限 800
        )
        const val DEFAULT_LIMIT = 800

        /** 允许保留 TODO( 的文件白名单（当前为空）。 */
        val TODO_WHITELIST = emptySet<String>()
    }

    private fun repoFile(vararg parts: String): File =
        listOf(File(parts.first()), File("app/${parts.first()}"))
            .first { it.exists() }

    private fun mainDir(): File = repoFile("src/main")

    private fun mainKotlinSources(): List<File> {
        val javaDir = File(mainDir(), "java")
        assertTrue("应存在 main/java 目录", javaDir.isDirectory)
        return javaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
    }

    private fun lineCount(f: File): Int =
        f.readText(Charsets.UTF_8).split("\n").let {
            if (it.last().isEmpty()) it.dropLast(1) else it
        }.size

    @Test
    fun largeSourceFilesStayWithinLineBudget() {
        val sources = mainKotlinSources()
        assertTrue("应扫描到 main Kotlin 源码（防读空假绿）", sources.isNotEmpty())

        val offenders = sources.map { f ->
            val limit = FILE_LIMITS[f.name] ?: DEFAULT_LIMIT
            f to (lineCount(f) to limit)
        }.filter { (_, pair) -> pair.first > pair.second }

        assertTrue(
            "超限文件：\n" + offenders.joinToString("\n") { (f, pair) ->
                "${f.name}: ${pair.first} 行 > 上限 ${pair.second}"
            },
            offenders.isEmpty(),
        )
    }

    @Test
    fun mainSourcesHaveNoDebugPrint() {
        mainKotlinSources().forEach { f ->
            f.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                assertTrue(
                    "main 源码 ${f.name}:${index + 1} 不应含 println(",
                    !line.contains("println("),
                )
            }
        }
    }

    @Test
    fun mainSourcesHaveNoTodo() {
        mainKotlinSources().forEach { f ->
            f.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                val whitelisted = TODO_WHITELIST.contains(f.name)
                assertTrue(
                    "main 源码 ${f.name}:${index + 1} 不应含 TODO(",
                    whitelisted || !line.contains("TODO("),
                )
            }
        }
    }
}

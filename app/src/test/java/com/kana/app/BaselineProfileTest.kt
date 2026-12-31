package com.kana.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.6.0 baseline profile 契约：
 * 文件存在且非空，覆盖冷启动关键类（Application / Activity / 根组合 / 内容仓库）；
 * 完整自适应 profile 由后续设备端 macrobenchmark 生成，这里只守护手写子集不丢失。
 */
class BaselineProfileTest {

    private fun profileFile(): File =
        listOf(File("src/main/baseline-prof.txt"), File("app/src/main/baseline-prof.txt"))
            .first { it.exists() }

    @Test
    fun profile_exists_nonempty_and_covers_startup_classes() {
        val text = profileFile().readText()
        assertTrue("baseline-prof.txt 不应为空", text.isNotBlank())
        listOf(
            "Lcom/kana/app/MainActivity;",
            "Lcom/kana/app/KanaApp;",
            "Lcom/kana/app/ui/AppRoot;",
            "Lcom/kana/app/ui/HomeScreen;",
            "Lcom/kana/app/data/ContentRepository;",
        ).forEach {
            assertTrue("baseline profile 应覆盖 $it", text.contains(it))
        }
    }
}

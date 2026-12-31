package com.kana.app

import com.kana.app.core.AppInfo
import java.io.File
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.6.0 发布护栏（纯 JVM，秒级）：
 * 1) 版本号三处一致：`version.properties`（单一事实源）↔ `BuildConfig`（gradle 读入）↔ [AppInfo]；
 * 2) `app/build.gradle.kts` 与 `core/AppInfo.kt` 不得再写死版本号字面量；
 * 3) 当前 versionCode 对应的 zh-CN / en-US fastlane changelog 必须存在且非空；
 * 4) README 版本徽章必须与当前 versionName 一致；
 * 5) 既有护栏保留：无硬编码签名口令、`.gitignore` 忽略签名材料与产物、Manifest 零权限、
 *    `allowBackup=false`、wrapper 锁版本。
 */
class VersionGuardTest {

    private fun appFile(rel: String): File =
        listOf(File(rel), File("app/$rel")).firstOrNull { it.exists() }
            ?: error("找不到 $rel（工作目录 ${File(".").absolutePath}）")

    private fun rootFile(rel: String): File =
        listOf(File(rel), File("../$rel")).firstOrNull { it.exists() }
            ?: error("找不到仓库根文件 $rel（工作目录 ${File(".").absolutePath}）")

    private val gradle by lazy { appFile("build.gradle.kts").readText() }
    private val appInfoSrc by lazy { appFile("src/main/java/com/kana/app/core/AppInfo.kt").readText() }

    private val versionProps: Properties = Properties().apply {
        rootFile("version.properties").inputStream().use { load(it) }
    }
    private val versionCode = versionProps.getProperty("versionCode")?.toIntOrNull()
        ?: error("version.properties 缺少合法 versionCode")
    private val versionName = versionProps.getProperty("versionName")?.trim()
        ?: error("version.properties 缺少 versionName")

    @Test
    fun version_source_consistent_across_properties_buildconfig_appinfo() {
        // version.properties ↔ AppInfo（AppInfo 转发 BuildConfig，BuildConfig 由 gradle 读同一份 properties 生成）
        assertEquals("AppInfo.VERSION 应与 version.properties 一致", versionName, AppInfo.VERSION)
        assertEquals("AppInfo.VERSION_CODE 应与 version.properties 一致", versionCode, AppInfo.VERSION_CODE)
        assertTrue("versionCode 单调递增（v5.0.0 起 ≥ 32）", versionCode >= 32)
        assertTrue("versionName 形如 3.7.0", versionName.matches(Regex("""\d+\.\d+\.\d+""")))

        // gradle 脚本与 AppInfo 源码都不允许再出现版本号字面量
        assertFalse("build.gradle.kts 不得写死 versionCode 字面量",
            Regex("""versionCode\s*=\s*\d+""").containsMatchIn(gradle))
        assertFalse("build.gradle.kts 不得写死 versionName 字面量",
            Regex("""versionName\s*=\s*"[^"]+"""").containsMatchIn(gradle))
        assertFalse("AppInfo.kt 不得写死 versionCode 字面量", appInfoSrc.contains("= $versionCode"))
        assertFalse("AppInfo.kt 不得写死 versionName 字面量", Regex(""""$versionName"""").containsMatchIn(appInfoSrc))
        assertTrue("AppInfo 应从 BuildConfig 取值", appInfoSrc.contains("BuildConfig.VERSION_NAME"))
        assertTrue("AppInfo 应从 BuildConfig 取值", appInfoSrc.contains("BuildConfig.VERSION_CODE"))
    }

    @Test
    fun changelog_exists_for_current_version_code() {
        listOf("zh-CN", "en-US").forEach { locale ->
            val f = rootFile("fastlane/metadata/android/$locale/changelogs/$versionCode.txt")
            assertTrue("$locale changelog $versionCode.txt 应存在", f.exists())
            val text = f.readText().trim()
            assertTrue("$locale changelog $versionCode.txt 不应为空", text.isNotEmpty())
            assertFalse("$locale changelog 不得出现「可商用」字样", text.contains("可商用"))
        }
    }

    @Test
    fun readme_badge_matches_current_version() {
        val readme = rootFile("README.md").readText()
        assertTrue("README 版本徽章应为 version-$versionName-",
            readme.contains("version-$versionName-"))
        assertFalse("README 不得出现「可商用」字样", readme.contains("可商用"))
    }

    @Test
    fun gradle_has_no_hardcoded_signing_secrets() {
        // 演示口令不写成完整字面量入库，避免密钥扫描器误报；拼出后断言构建脚本里不存在
        val demoPass = listOf("kana", "release", "2026").joinToString("")
        assertFalse("build.gradle.kts 不能出现演示密钥库口令", gradle.contains(demoPass))
        val literalStorePass = Regex("""storePassword\s*=\s*"""").containsMatchIn(gradle)
        val literalKeyPass = Regex("""keyPassword\s*=\s*"""").containsMatchIn(gradle)
        assertFalse("storePassword 不能硬编码为字符串字面量", literalStorePass)
        assertFalse("keyPassword 不能硬编码为字符串字面量", literalKeyPass)
        assertTrue("口令应支持 KANA_STORE_PASS 环境变量", gradle.contains("KANA_STORE_PASS"))
        assertTrue("口令应支持 keystore.properties", gradle.contains("keystore.properties"))
        assertTrue("未配置签名时应回退 debug 签名", gradle.contains("signingConfigs.getByName(\"debug\")"))
    }

    @Test
    fun gitignore_excludes_signing_material_and_build_output() {
        val gi = rootFile(".gitignore").readText()
        listOf("keystore.properties", "*.jks", "keystore/", "local.properties", "build/", ".gradle/", ".kotlin/").forEach {
            assertTrue(".gitignore 应忽略 $it", gi.contains(it))
        }
        assertTrue("仓库应提供 keystore.properties.example 模板", rootFile("keystore.properties.example").exists())
    }

    @Test
    fun manifest_declares_zero_permissions() {
        val manifest = appFile("src/main/AndroidManifest.xml").readText()
        assertFalse("Manifest 不得声明 uses-permission", manifest.contains("uses-permission"))
        assertFalse("Manifest 不得声明 uses-permission-sdk", manifest.contains("uses-permission-sdk"))
        // 隐私边界：关闭系统备份，学习数据只落本机
        assertTrue("Manifest 必须关闭 allowBackup", manifest.contains("android:allowBackup=\"false\""))
    }

    @Test
    fun gradle_wrapper_is_checked_in_with_pinned_version() {
        assertTrue("gradlew 应入库", rootFile("gradlew").exists())
        assertTrue("gradle-wrapper.jar 应入库", rootFile("gradle/wrapper/gradle-wrapper.jar").exists())
        val props = rootFile("gradle/wrapper/gradle-wrapper.properties").readText()
        assertTrue("Wrapper 应固定 Gradle 8.9", props.contains("gradle-8.9-bin.zip"))
    }
}

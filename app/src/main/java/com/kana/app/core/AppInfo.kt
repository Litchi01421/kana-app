package com.kana.app.core

import com.kana.app.BuildConfig

/**
 * 版本号单一来源（v3.6.0 起）。
 *
 * 唯一事实源是仓库根 `version.properties`，由 `app/build.gradle.kts` 读入并生成
 * `BuildConfig.VERSION_NAME / VERSION_CODE`；这里只做转发，不再保留字面量。
 * `VersionGuardTest` 守护 `version.properties ↔ BuildConfig ↔ AppInfo` 三处一致、
 * versionCode 单调递增、对应 fastlane changelog 齐备与 README 徽章一致。
 */
object AppInfo {
    val VERSION: String = BuildConfig.VERSION_NAME
    val VERSION_CODE: Int = BuildConfig.VERSION_CODE
    const val PACK_ID = "kana-demo-2026.12.21"
}

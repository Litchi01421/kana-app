# 小新假名大冒险 · 蜡笔小新 假名小剧场（kana-app）

![version](https://img.shields.io/badge/version-5.0.0-EF5350)
![platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84)
![language](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF)
![ui](https://img.shields.io/badge/Jetpack%20Compose-Material3-4285F4)
![license](https://img.shields.io/badge/license-GPL--3.0%20%2B%20NonCommercial-orange)
![offline](https://img.shields.io/badge/offline-100%25%20·%20no%20network%20permission-orange)
![CI](../../actions/workflows/ci.yml/badge.svg)

> 面向 **4–10 岁儿童** 的日语五十音学习 App：**46 集番剧式小剧场** × FSRS-4.5 记忆调度 × 端上笔顺评分书写道场 × 家长端。100% 离线 · 零网络权限 · 无账号 · 无广告 · 无内购。

<img src="docs/assets/social-preview.png" alt="小新假名大冒险 · 蜡笔小新 假名小剧场" width="100%">

## 相关项目
- **Android（本仓库）**：[最新 Release（app-release.apk）](https://github.com/Litchi01421/kana-app/releases/latest)，Android 8.0（API 26）及以上。
- **Web / PWA**：独立仓库 [Litchi01421/kana-web](https://github.com/Litchi01421/kana-web) · 在线体验 https://litchi01421.github.io/kana-web/ ，与 Android 端共享内容、翻译、音频、美术与 Backup JSON（Web 内容由本仓库 `tools/` 生成后同步）。

## 功能摘要
- **142 个假名**（清音 / 浊音 / 半浊音 / 拗音）：五十音图、易混假名对比卡、听音选假名、FSRS-4.5 间隔重复调度。
- **N5 内容**：儿童向 N5 单词、短句、汉字笔顺（KanjiVG 真实笔画路径）配套小测。
- **46 集小剧场**：8 拍番剧演出，可上一句 / 下一句、跳转、调速度；内嵌逐帧动画与配音。
- **书写道场**：几何笔顺评分（DTW + 方向 + 长度 + 起笔区），逐笔指错，笔迹不上传；另设听音写假名听写。
- **小游戏乐园**：打地鼠 / 记忆翻牌 / 假名消消乐（干扰项复用形近字）。
- **家长报告**：三通道掌握度、每行最弱通道、最弱 5 假名、错题小复习与弱项专项练习；进度可导出 Anki TSV / CSV / JSON。
- **离线合规**：700+ 条发音打包进 APK，不调设备 TTS；首启监护人同意闸门、家长门禁、每日上限、44dp 触控与对比度守护。

## 截图
| 首页 | 五十音图 · 对比卡 | 易混假名对比卡 | 小剧场 |
|---|---|---|---|
| <img src="docs/assets/screenshots/01-home.png" width="200"> | <img src="docs/assets/screenshots/02-chart-confusable.png" width="200"> | <img src="docs/assets/screenshots/03-confusable-dialog.png" width="200"> | <img src="docs/assets/screenshots/04-theater.png" width="200"> |
| **书写道场** | **今日课程** | **小游戏乐园** | **家长设置 · 备份** |
| <img src="docs/assets/screenshots/05-writing.png" width="200"> | <img src="docs/assets/screenshots/06-session.png" width="200"> | <img src="docs/assets/screenshots/07-games.png" width="200"> | <img src="docs/assets/screenshots/08-settings-backup.png" width="200"> |

真机实拍（Redmi Note 8 Pro / Android 11）：<img src="docs/assets/device/device-home.png" width="160"> <img src="docs/assets/device/device-writing.png" width="160">

## 快速开始
环境：JDK 17、Android SDK（compileSdk 34）、仓库自带 Gradle Wrapper 8.9。

```bash
git clone https://github.com/Litchi01421/kana-app.git && cd kana-app
./gradlew :app:assembleDebug      # 构建 debug 包（含全部离线音频 / 美术资源）
./gradlew :app:testDebugUnitTest  # 全量单元测试 + Robolectric 截图走查
./gradlew :app:lintDebug           # 静态检查（0 error）
./gradlew :app:assembleRelease    # release 包（签名见下）
```

发布签名从 `keystore.properties`（参考 [`keystore.properties.example`](./keystore.properties.example)，已被 `.gitignore` 忽略）或环境变量 `KANA_STORE_FILE / KANA_STORE_PASS / KANA_KEY_ALIAS / KANA_KEY_PASS` 读取；请使用你自己的签名，勿复用演示密钥。

## 下载与安装
- **下载**：[最新 Release](https://github.com/Litchi01421/kana-app/releases/latest)（`app-release.apk`），正式签名、混淆与资源压缩；Android 8.0（API 26）及以上，安装前需允许「安装未知来源应用」。`app-debug.apk`（包名后缀 `.debug`）仅用于开发自测，未混淆。

## 质量基线（v5.0.0）
- 单元测试 **69 类 / 411 条** 全绿；lint **0 errors / 0 warnings**；detekt **0 新增**（基线抑制 244 条）。
- JaCoCo LINE 覆盖率 **23.0%**（门禁阈值 20%）；真机 `DeviceE2eTest` **37 / 37**（Redmi Note 8 Pro / Android 11）。
- CI：[`ci.yml`](./.github/workflows/ci.yml) 单测 / 构建 / lint；[`codeql.yml`](./.github/workflows/codeql.yml) 静态扫描；[`release.yml`](./.github/workflows/release.yml) 发布流水线。

## 目录结构
```
kana-app/
├── app/src/main/java/com/kana/app/   # core 纯 Kotlin（FSRS / 学习科学 / 剧场导演 / 笔顺 / 备份）· data 仓库与音频 · ui Compose 界面
├── app/src/test/                     # Robolectric 单测与截图走查（i18n 一致性、备份互通、多形态可及性）
├── app/src/androidTest/              # DeviceE2eTest（真机 37 条）
├── app/src/main/assets/              # 离线音频、插画、动画帧、content.json
├── tools/                            # 内容 / TTS / 美术生成脚本
└── .github/workflows/                # CI / CodeQL / Release 工作流
```

## 许可
本项目采用 **GNU GPL v3.0 + 禁止商用声明**（完整条款见 [`LICENSE`](./LICENSE)）：可自由学习、教学、研究与修改；**Fork / 分发修改版必须以相同许可开源**；**禁止任何形式商业使用**（销售、付费分发、广告 / 内购 / 赞助变现、付费培训或集成进商业产品），商业授权须取得版权方书面许可；本软件按「现状」提供，不附担保。

第三方署名：假名与 N5 汉字笔顺数据来自 [KanjiVG](https://github.com/KanjiVG/kanjivg)，© 2009–2011 Ulrich Apel，[CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)；字形参照 Noto Sans CJK（OFL 1.1）。

## 已知边界
- 数据仅存本机 SQLite，无云同步；换机用「家长设置 → 导出 / 导入学习进度」。
- 小剧场台词与隐私政策 / 用户协议正文仅简体中文（字源记忆法、例词释义、形近对比卡与备份错误提示已提供英文）。
- 错题小复习与弱项专项练习不计入 FSRS 调度与今日正确率；N5 词表为第一批，后续扩充留待后续节点。

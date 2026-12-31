import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("jacoco")
    id("io.gitlab.arturbosch.detekt")
}

// ---- v3.6.0 版本号单一来源：仓库根 version.properties（缺失即构建失败，不允许在脚本里写死版本号） ----
val versionProps = Properties().apply {
    val versionFile = rootProject.file("version.properties")
    if (!versionFile.exists()) error("缺少 version.properties（版本号单一来源）")
    versionFile.inputStream().use { load(it) }
}
val appVersionCode = versionProps.getProperty("versionCode")?.toIntOrNull()
    ?: error("version.properties 缺少合法的 versionCode")
val appVersionName = versionProps.getProperty("versionName")?.takeIf { it.isNotBlank() }
    ?: error("version.properties 缺少 versionName")

// ---- v3.2.0 release 签名解析 ----
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(envName: String, propName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(propName)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("KANA_STORE_FILE", "storeFile")?.let { rootProject.file(it) }?.takeIf { it.exists() }
val releaseStorePass = signingValue("KANA_STORE_PASS", "storePassword")
val releaseKeyAlias = signingValue("KANA_KEY_ALIAS", "keyAlias")
val releaseKeyPass = signingValue("KANA_KEY_PASS", "keyPassword")
val hasReleaseSigning = releaseStoreFile != null && releaseStorePass != null && releaseKeyAlias != null && releaseKeyPass != null

android {
    lint {
        // 演示环境为离线工具链（Maven 缓存固定），依赖升级建议不可执行，故关闭该检查避免噪声
        disable += "GradleDependency"
        // monochrome 层与前景层同源（都是纯白字形），系统只取其轮廓着色，重复属预期
        disable += "IconDuplicates"
        warningsAsErrors = false
        abortOnError = true
    }

    namespace = "com.kana.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kana.app"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        // v3.2.0 签名治理：仓库里**不再**出现任何口令或 .jks。
        // 读取顺序：环境变量（KANA_STORE_FILE / KANA_STORE_PASS / KANA_KEY_ALIAS / KANA_KEY_PASS）
        //          → 仓库根 keystore.properties（已 .gitignore，模板见 keystore.properties.example）
        // 两者都没有时：release 回退 debug 签名，仅用于验证「release 能构建/能启动」。
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                logger.warn(
                    "[kana] 未找到 release 签名配置（keystore.properties 或 KANA_* 环境变量），" +
                        "release 构建回退 debug 签名 —— 仅用于本地/CI 验证，正式发布请提供自己的签名。",
                )
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true; buildConfig = true }

    // ADR-006：内置发音 ogg 必须保持未压缩，SoundPool 才能用 AssetFileDescriptor 直接映射解码
    androidResources {
        noCompress += listOf("ogg", "webp")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "2g" }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/AL2.0", "META-INF/LGPL2.1")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
}

// ---- v3.6.0 JaCoCo 覆盖率：单测产出 exec → XML/HTML 报告 → 覆盖率门禁 ----
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    extensions.configure(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java) {
        isEnabled = true
        destinationFile = layout.buildDirectory.file("jacoco/testDebugUnitTest.exec").get().asFile
    }
}

tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    group = "verification"
    description = "生成 JaCoCo XML / HTML 覆盖率报告"
    reports {
        xml.required = true
        html.required = true
        xml.outputLocation = layout.buildDirectory.file("reports/jacoco/testDebugUnitTest/jacoco.xml")
        html.outputLocation = layout.buildDirectory.dir("reports/jacoco/html")
    }
    classDirectories.setFrom(
        listOf(
            fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { include("**/*.class") },
            fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) { include("**/*.class") },
        ),
    )
    sourceDirectories.setFrom(files("src/main/java"))
    executionData(layout.buildDirectory.file("jacoco/testDebugUnitTest.exec").get().asFile)
}

/** 行覆盖率门禁阈值（v4.9.0 由 18% 收紧到 20%；实测报告级 LINE 23.0%，留 headroom；下调需在执行记录里写明原因）。 */
val LINE_COVERAGE_THRESHOLD = 0.20

tasks.register("coverageCheck") {
    group = "verification"
    description = "解析 JaCoCo XML 的 LINE 计数器，低于阈值则构建失败"
    dependsOn("jacocoTestReport")
    doLast {
        val xml = layout.buildDirectory.file("reports/jacoco/testDebugUnitTest/jacoco.xml").get().asFile
        if (!xml.exists()) throw GradleException("找不到 JaCoCo XML：${xml.path}")
        val text = xml.readText()
        val lineCounters = Regex("""<counter type="LINE" missed="(\d+)" covered="(\d+)"""").findAll(text).toList()
        if (lineCounters.isEmpty()) throw GradleException("JaCoCo XML 缺少 LINE 计数器：${xml.path}")
        // 报告级聚合计数器在 </package> 之后、文档末尾；取最后一条（方法/类级计数器会被报告级覆盖）。
        val lineCounter = lineCounters.last()
        val missed = lineCounter.groupValues[1].toLong()
        val covered = lineCounter.groupValues[2].toLong()
        val total = missed + covered
        if (total == 0L) throw GradleException("LINE 计数器为空，无法判定覆盖率")
        val ratio = covered.toDouble() / total
        val pct = "%.1f".format(ratio * 100)
        println("[coverage] line coverage = $covered/$total ($pct%), threshold = ${(LINE_COVERAGE_THRESHOLD * 100).toInt()}%")
        if (ratio < LINE_COVERAGE_THRESHOLD) {
            throw GradleException("行覆盖率 $pct% 低于门禁 ${(LINE_COVERAGE_THRESHOLD * 100).toInt()}%")
        }
    }
}

// ---- v3.6.0 detekt：默认规则 + 仓库基线（存量问题入 detekt-baseline.xml，新增代码 0 新问题） ----
detekt {
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline = rootProject.file("detekt-baseline.xml")
    buildUponDefaultConfig = true
    ignoreFailures = false
}

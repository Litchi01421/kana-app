package com.kana.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.ui.Act
import com.kana.app.ui.Actor
import com.kana.app.ui.KanaActor
import com.kana.app.ui.KanaTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.0 角色走查图：十位角色的矢量骨架立绘 + 小新 7 种动作，一张图解全部。
 * 产物：app/build/screenshots/cast-sheet.png
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class CastSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cast_sheet() {
        compose.setContent {
            KanaTheme {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFFFFF6E5)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val all = Actor.values().toList()
                    all.chunked(5).forEach { row ->
                        Row(Modifier, horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { a ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    KanaActor(a, Act.IDLE, Modifier.size(72.dp, 94.dp))
                                    Text(a.name, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B2320))
                                }
                            }
                        }
                    }
                    Text("小新 · 7 种动作", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD8432F))
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Act.values().forEach { act ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                KanaActor(Actor.SHIN, act, Modifier.size(52.dp, 68.dp))
                                Text(act.name, fontSize = 7.sp, color = Color(0xFF2B2320))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        Thread.sleep(300)
        compose.waitForIdle()
        val v = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "cast-sheet.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
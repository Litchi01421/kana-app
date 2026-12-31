package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 家长验证（v0.8.0 商业版合规：未成年人保护 / 防止儿童误操作付费与查看报告）。
 *
 * 题库是固定的 5 道表内乘法（不依赖随机数，测试与真机行为一致）：
 * 学龄前儿童很难心算通过，家长一眼可答。
 */
object ParentGate {
    private val BANK = listOf(
        "6 × 7" to 42,
        "8 × 9" to 72,
        "12 × 5" to 60,
        "7 × 8" to 56,
        "9 × 6" to 54,
    )

    fun question(index: Int): Pair<String, Int> = BANK[((index % BANK.size) + BANK.size) % BANK.size]
}

/**
 * 家长验证面板：显示算式 → 输入答案 → 确认。答错清空输入并给提示。
 * `qa` 为 (算式, 答案)。
 */
@Composable
fun ParentGatePanel(
    qa: Pair<String, Int>,
    onVerified: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
) {
    val c = Wa.c
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.gate_title), style = WaType.title, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.gate_hint), style = WaType.small, color = c.textSecondary)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.gate_question, qa.first),
            style = WaType.title.copy(fontWeight = FontWeight.Black),
            color = c.brandText,
            modifier = Modifier.testTag("parentQuestion"),
        )
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = input,
            onValueChange = { v ->
                input = v.filter { it.isDigit() }.take(3)
                wrong = false
            },
            singleLine = true,
            textStyle = WaType.title.copy(color = c.textPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("parentAnswer")
                .background(c.containerAlt, shape)
                .border(2.dp, c.ink, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
        if (wrong) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.gate_wrong), style = WaType.small.copy(fontWeight = FontWeight.Bold), color = c.errorText)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCancel != null) {
                KawaiiButton(
                    stringResource(R.string.common_cancel),
                    onCancel,
                    modifier = Modifier.weight(1f),
                    variant = WaButtonVariant.Secondary,
                    height = 48.dp,
                )
            }
            KawaiiButton(
                stringResource(R.string.common_confirm),
                {
                    if (input.trim().toIntOrNull() == qa.second) {
                        onVerified()
                    } else {
                        wrong = true
                        input = ""
                    }
                },
                modifier = Modifier.weight(1f).testTag("parentConfirm"),
                height = 48.dp,
            )
        }
    }
}
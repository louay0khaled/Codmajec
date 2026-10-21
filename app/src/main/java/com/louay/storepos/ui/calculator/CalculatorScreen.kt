package com.louay.storepos.ui.calculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.louay.storepos.ui.components.PremiumCard
import java.text.NumberFormat
import java.util.Locale

/** Professional calculator: basic ops, %, memory (M+/M-/MR/MC), history, +/-, decimals — English numerals only. */
class CalculatorState {
    var display by mutableStateOf("0")
    var expression by mutableStateOf("")
    var memory by mutableStateOf(0.0)
    var history by mutableStateOf<List<String>>(emptyList())

    private var accumulator: Double? = null
    private var pendingOp: String? = null
    private var waitingForNext = false

    fun fmt(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "خطأ"
        return NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 8
        }.format(value)
    }

    private fun currentValue(): Double = display.toDoubleOrNull() ?: 0.0

    fun inputDigit(d: Char) {
        if (display == "خطأ" || waitingForNext) {
            display = d.toString()
            waitingForNext = false
        } else {
            display = if (display == "0") d.toString() else display + d
        }
    }

    fun inputDot() {
        if (waitingForNext) {
            display = "0."
            waitingForNext = false
        } else if (!display.contains(".")) {
            display += "."
        }
    }

    fun toggleSign() {
        if (display.startsWith("-")) display = display.drop(1)
        else if (display != "0") display = "-$display"
    }

    fun backspace() {
        if (waitingForNext) return
        display = if (display.length <= 1 || (display.length == 2 && display.startsWith("-"))) "0"
        else display.dropLast(1)
    }

    fun clearAll() {
        display = "0"
        expression = ""
        accumulator = null
        pendingOp = null
        waitingForNext = false
    }

    fun percent() {
        display = fmt(currentValue() / 100.0)
    }

    private fun compute(a: Double, b: Double, op: String): Double = when (op) {
        "+" -> a + b
        "−" -> a - b
        "×" -> a * b
        "÷" -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    fun applyOp(op: String) {
        val value = currentValue()
        val acc = accumulator
        if (acc != null && pendingOp != null && !waitingForNext) {
            val result = compute(acc, value, pendingOp!!)
            accumulator = result
            display = fmt(result)
            history = (listOf("${fmt(acc)} ${pendingOp} ${fmt(value)} = ${fmt(result)}") + history).take(20)
        } else {
            accumulator = value
        }
        pendingOp = op
        expression = "${fmt(accumulator ?: value)} $op"
        waitingForNext = true
    }

    fun equals() {
        val acc = accumulator ?: return
        val op = pendingOp ?: return
        val value = currentValue()
        val result = compute(acc, value, op)
        history = (listOf("${fmt(acc)} $op ${fmt(value)} = ${fmt(result)}") + history).take(20)
        display = fmt(result)
        expression = ""
        accumulator = null
        pendingOp = null
        waitingForNext = true
    }

    fun memoryPlus() { memory += currentValue() }
    fun memoryMinus() { memory -= currentValue() }
    fun memoryRecall() {
        display = fmt(memory)
        waitingForNext = true
    }
    fun memoryClear() { memory = 0.0 }
}

@Composable
fun CalculatorScreen(onBack: () -> Unit) {
    val calc = remember { CalculatorState() }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text("الآلة الحاسبة", style = MaterialTheme.typography.titleLarge)
        }

        PremiumCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                if (calc.history.isNotEmpty()) {
                    LazyColumn(Modifier.heightIn(max = 74.dp)) {
                        items(calc.history.take(3)) { entry ->
                            Text(
                                entry,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (calc.expression.isNotEmpty()) {
                    Text(
                        calc.expression,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    calc.display,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1
                )
                if (calc.memory != 0.0) {
                    Text(
                        "الذاكرة: ${calc.fmt(calc.memory)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Memory row
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MemoryButton("MC", Modifier.weight(1f)) { calc.memoryClear() }
            MemoryButton("MR", Modifier.weight(1f)) { calc.memoryRecall() }
            MemoryButton("M-", Modifier.weight(1f)) { calc.memoryMinus() }
            MemoryButton("M+", Modifier.weight(1f)) { calc.memoryPlus() }
        }

        val keys: List<List<KeyDef>> = listOf(
            listOf(
                KeyDef.Text("C", KeyKind.DANGER) { calc.clearAll() },
                KeyDef.Icon(Icons.AutoMirrored.Filled.Backspace, KeyKind.OPERATOR) { calc.backspace() },
                KeyDef.Text("%", KeyKind.OPERATOR) { calc.percent() },
                KeyDef.Text("÷", KeyKind.OPERATOR) { calc.applyOp("÷") }
            ),
            listOf(
                KeyDef.Text("7", KeyKind.DIGIT) { calc.inputDigit('7') },
                KeyDef.Text("8", KeyKind.DIGIT) { calc.inputDigit('8') },
                KeyDef.Text("9", KeyKind.DIGIT) { calc.inputDigit('9') },
                KeyDef.Text("×", KeyKind.OPERATOR) { calc.applyOp("×") }
            ),
            listOf(
                KeyDef.Text("4", KeyKind.DIGIT) { calc.inputDigit('4') },
                KeyDef.Text("5", KeyKind.DIGIT) { calc.inputDigit('5') },
                KeyDef.Text("6", KeyKind.DIGIT) { calc.inputDigit('6') },
                KeyDef.Text("−", KeyKind.OPERATOR) { calc.applyOp("−") }
            ),
            listOf(
                KeyDef.Text("1", KeyKind.DIGIT) { calc.inputDigit('1') },
                KeyDef.Text("2", KeyKind.DIGIT) { calc.inputDigit('2') },
                KeyDef.Text("3", KeyKind.DIGIT) { calc.inputDigit('3') },
                KeyDef.Text("+", KeyKind.OPERATOR) { calc.applyOp("+") }
            ),
            listOf(
                KeyDef.Text("+/-", KeyKind.OPERATOR) { calc.toggleSign() },
                KeyDef.Text("0", KeyKind.DIGIT) { calc.inputDigit('0') },
                KeyDef.Text(".", KeyKind.DIGIT) { calc.inputDot() },
                KeyDef.Text("=", KeyKind.EQUALS) { calc.equals() }
            )
        )
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    CalcButton(key, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private enum class KeyKind { DIGIT, OPERATOR, EQUALS, DANGER }

private sealed interface KeyDef {
    val kind: KeyKind
    val action: () -> Unit

    data class Text(val label: String, override val kind: KeyKind, override val action: () -> Unit) : KeyDef
    data class Icon(val icon: ImageVector, override val kind: KeyKind, override val action: () -> Unit) : KeyDef
}

@Composable
private fun CalcButton(def: KeyDef, modifier: Modifier = Modifier) {
    val colors = when (def.kind) {
        KeyKind.DIGIT -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
        KeyKind.OPERATOR -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        KeyKind.EQUALS -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
        KeyKind.DANGER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            contentColor = MaterialTheme.colorScheme.error
        )
    }
    Button(
        onClick = def.action,
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(18.dp),
        colors = colors,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp)
    ) {
        when (def) {
            is KeyDef.Text -> Text(
                def.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            is KeyDef.Icon -> Icon(def.icon, contentDescription = null)
        }
    }
}

@Composable
private fun MemoryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

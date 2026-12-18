package com.example.jamnomarat

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

private val PageBrown = Color(0xFF8D6E63)
private val ListPink = Color(0xFFF8BBD0)
private val SumGray = Color(0xFFE0E0E0)
private val KeyBlue = Color(0xFF90CAF9)
private val KeyPurple = Color(0xFFCE93D8)
private val ClearSalmon = Color(0xFFFFAB91)
private val UndoYellow = Color(0xFFFFF59D)
private val TrayTeal = Color(0xFF26A69A)
private val OverRed = Color(0xFFC62828)
private val Ink = Color.Black

private val AppFont = FontFamily(Font(R.font.vazir_bold, FontWeight.Bold))

// Scores are kept as quarter-points (Int) so 0.25 + 0.25 never drifts.
private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
private const val DEFAULT_MAX_Q = 80 // 20.00
private const val SEP = "\u2009+\u2009"

private fun String.toFa(): String = map {
    when {
        it in '0'..'9' -> FA_DIGITS[it - '0']
        it == '.' -> '٫'
        else -> it
    }
}.joinToString("")

private fun fmtScore(q: Int): String =
    String.format(Locale.US, "%.2f", q / 4.0).toFa()

// Latin digits: used for copying, so the number can be pasted anywhere.
private fun plainTotal(q: Int): String = when {
    q % 4 == 0 -> "${q / 4}"
    q % 2 == 0 -> String.format(Locale.US, "%.1f", q / 4.0)
    else -> String.format(Locale.US, "%.2f", q / 4.0)
}

private fun fmtTotal(q: Int): String = plainTotal(q).toFa()

// Accepts Persian/Arabic digits and decimal separators. Blank = no cap (0).
private fun parseMax(raw: String): Int? {
    val t = raw.trim().map { c ->
        when (c) {
            in '۰'..'۹' -> '0' + (c - '۰')
            in '٠'..'٩' -> '0' + (c - '٠')
            '٫', '،', ',' -> '.'
            else -> c
        }
    }.joinToString("")
    if (t.isEmpty()) return 0
    val v = t.toDoubleOrNull() ?: return null
    if (v <= 0.0 || v > 1000.0) return null
    return Math.round(v * 4).toInt()
}

// Same order as the web version: whole number on the right, then .75, .50, .25.
private val KeyRows = listOf(
    listOf(4, 3, 2, 1),
    listOf(8, 7, 6, 5),
    listOf(12, 11, 10, 9),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Surface(modifier = Modifier.fillMaxSize(), color = PageBrown) {
                    GradeSumScreen()
                }
            }
        }
    }
}

@Composable
private fun GradeSumScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val prefs = remember { context.getSharedPreferences("jam_nomarat", Context.MODE_PRIVATE) }

    // Saved state: restored on start, saved on every change.
    val entries = remember {
        mutableStateListOf<Int>().also { list ->
            list.addAll(
                prefs.getString("entries", "").orEmpty()
                    .split(",")
                    .mapNotNull { it.toIntOrNull() }
            )
        }
    }
    var maxQ by remember { mutableIntStateOf(prefs.getInt("max", DEFAULT_MAX_Q)) }
    var showCapDialog by remember { mutableStateOf(false) }
    val listScroll = rememberScrollState()

    LaunchedEffect(Unit) {
        snapshotFlow { entries.toList() }.collect { list ->
            prefs.edit().putString("entries", list.joinToString(",")).apply()
        }
    }
    LaunchedEffect(entries.size) {
        listScroll.animateScrollTo(listScroll.maxValue)
    }

    val total = entries.sum()
    val over = maxQ > 0 && total > maxQ

    Column(modifier = Modifier.fillMaxSize()) {
        // Score list: exactly 5 scores per row, long-press a score to delete it
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ListPink)
                .verticalScroll(listScroll)
                .padding(horizontal = 8.dp, vertical = 14.dp)
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = "نمره‌ها رو از دکمه‌های پایین بزن\nنگه داشتن روی هر نمره، همون رو پاک می‌کنه",
                    color = Ink.copy(alpha = 0.7f),
                    style = TextStyle(fontFamily = AppFont, fontSize = 18.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                )
            } else {
                // Worst-case row (5 scores) is about 17.8 em wide in Vazir Bold.
                // maxWidth already excludes the padding, so the row always fits.
                val fontSize = (maxWidth.value / 17.8f).coerceIn(12f, 30f)
                val rows = entries.chunked(5)
                Column {
                    rows.forEachIndexed { i, row ->
                        ScoreRow(
                            row = row,
                            startIndex = i * 5,
                            trailing = if (i < rows.lastIndex) "\u2009+" else "",
                            fontSize = fontSize,
                            onLongPressScore = { idx ->
                                if (idx in entries.indices) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    entries.removeAt(idx)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Live total + cap. Long-press the total to copy it.
        Row(
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 8.dp)
                .fillMaxWidth()
                .background(SumGray)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(total) {
                        detectTapGestures(onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setText(AnnotatedString(plainTotal(total)))
                            Toast.makeText(context, "کپی شد", Toast.LENGTH_SHORT).show()
                        })
                    }
            ) {
                val main = "جمع بارم = ${fmtTotal(total)}" +
                    if (maxQ > 0) " از ${fmtTotal(maxQ)}" else ""
                Text(
                    text = main,
                    color = if (over) OverRed else Color(0xFF222222),
                    style = TextStyle(fontFamily = AppFont, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                )
                if (over) {
                    Text(
                        text = "بیشتر از سقفه!",
                        color = OverRed,
                        style = TextStyle(fontFamily = AppFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
            val chipShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .clip(chipShape)
                    .background(Color.White)
                    .border2dp(chipShape)
                    .clickableNoRipple { showCapDialog = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (maxQ > 0) "سقف: ${fmtTotal(maxQ)}" else "بدون سقف",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        // Keys
        Column(
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, bottom = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            KeyRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    row.forEachIndexed { index, q ->
                        val shape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f / 0.8f)
                                .clip(shape)
                                .background(if (index == 0) KeyPurple else KeyBlue)
                                .border2dp(shape)
                                .clickableNoRipple {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    entries.add(q)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fmtScore(q),
                                color = Ink,
                                style = TextStyle(fontFamily = AppFont, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Clear (right) + Undo (left)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TrayTeal)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val shape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(ClearSalmon)
                    .border2dp(shape)
                    .clickableNoRipple {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        entries.clear()
                    }
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "پاک کردن",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(UndoYellow)
                    .border2dp(shape)
                    .clickableNoRipple {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (entries.isNotEmpty()) entries.removeAt(entries.lastIndex)
                    }
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "برگشت",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }

    if (showCapDialog) {
        MaxDialog(
            currentQ = maxQ,
            onDismiss = { showCapDialog = false },
            onConfirm = { q ->
                maxQ = q
                prefs.edit().putInt("max", q).apply()
                showCapDialog = false
            }
        )
    }
}

@Composable
private fun ScoreRow(
    row: List<Int>,
    startIndex: Int,
    trailing: String,
    fontSize: Float,
    onLongPressScore: (Int) -> Unit
) {
    // Build the row text and remember where each score sits inside it.
    val (text, ranges) = remember(row, trailing) {
        val sb = StringBuilder()
        val rs = ArrayList<IntRange>()
        row.forEachIndexed { i, q ->
            if (i > 0) sb.append(SEP)
            val start = sb.length
            sb.append(fmtScore(q))
            rs.add(start until sb.length)
        }
        sb.append(trailing)
        sb.toString() to rs
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = text,
        color = Ink,
        softWrap = false,
        maxLines = 1,
        onTextLayout = { layout = it },
        modifier = Modifier.pointerInput(ranges, startIndex) {
            detectTapGestures(onLongPress = { pos ->
                val l = layout ?: return@detectTapGestures
                val off = l.getOffsetForPosition(pos)
                // The score under the finger, or the nearest one if the finger is on a "+".
                val idx = ranges.indices.minByOrNull { i ->
                    val r = ranges[i]
                    if (off in r) 0 else minOf(abs(off - r.first), abs(off - r.last))
                } ?: return@detectTapGestures
                onLongPressScore(startIndex + idx)
            })
        },
        style = TextStyle(
            fontFamily = AppFont,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.7f).sp,
            fontWeight = FontWeight.Bold
        )
    )
}

@Composable
private fun MaxDialog(currentQ: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(if (currentQ > 0) plainTotal(currentQ) else "") }
    var error by remember { mutableStateOf(false) }
    val body = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("سقف نمره", style = body.copy(fontSize = 22.sp)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    singleLine = true,
                    isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = body.copy(fontSize = 22.sp),
                    placeholder = { Text("مثلاً 20", style = body) }
                )
                Text(
                    text = if (error) "یه عدد درست وارد کن" else "خالی بذاری، سقف برداشته می‌شه.",
                    color = if (error) OverRed else Ink.copy(alpha = 0.7f),
                    style = body.copy(fontSize = 15.sp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val q = parseMax(text)
                if (q == null) error = true else onConfirm(q)
            }) { Text("تأیید", style = body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("لغو", style = body) }
        }
    )
}

package com.example.jamnomarat

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

// ---------- colors ----------
private val PageBrown = Color(0xFF8D6E63)
private val PageBrownDark = Color(0xFF5D4037)
private val BarPink = Color(0xFFF48FB1)
private val ListPink = Color(0xFFF8BBD0)
private val SumGray = Color(0xFFE0E0E0)
private val SumGrayDark = Color(0xFF2B2B2B)
private val SumText = Color(0xFF222222)
private val SumTextDark = Color(0xFFF2F2F2)
private val KeyBlue = Color(0xFF90CAF9)
private val KeyPurple = Color(0xFFCE93D8)
private val ClearSalmon = Color(0xFFFFAB91)
private val UndoYellow = Color(0xFFFFF59D)
private val TrayTeal = Color(0xFF26A69A)
private val TrayTealDark = Color(0xFF00796B)
private val OverRed = Color(0xFFC62828)
private val OverRedDark = Color(0xFFEF5350)
private val Ink = Color.Black

private val AppFont = FontFamily(Font(R.font.vazir_bold, FontWeight.Bold))

// ---------- numbers ----------
// Scores are stored in hundredths (Int): 1.25 -> 125. No floating-point drift.
private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
private const val DEFAULT_MAX = 2000 // 20.00
private const val SEP = "\u2009+\u2009"

private fun String.toFa(): String = map {
    when {
        it in '0'..'9' -> FA_DIGITS[it - '0']
        it == '.' -> '٫'
        else -> it
    }
}.joinToString("")

private fun fmtScore(c: Int): String =
    String.format(Locale.US, "%.2f", c / 100.0).toFa()

// Latin digits, no trailing zeros: used for copying.
private fun plainTotal(c: Int): String =
    String.format(Locale.US, "%.2f", c / 100.0).trimEnd('0').trimEnd('.')

private fun fmtTotal(c: Int): String = plainTotal(c).toFa()

private fun fmtAverage(total: Int, count: Int): String =
    String.format(Locale.US, "%.2f", total / 100.0 / count).trimEnd('0').trimEnd('.').toFa()

// Accepts Persian/Arabic digits and decimal separators.
private fun normalizeNumber(raw: String): String = raw.trim().map { c ->
    when (c) {
        in '۰'..'۹' -> '0' + (c - '۰')
        in '٠'..'٩' -> '0' + (c - '٠')
        '٫', '،', ',' -> '.'
        else -> c
    }
}.joinToString("")

private fun parseCenti(raw: String, maxValue: Double): Int? {
    val v = normalizeNumber(raw).toDoubleOrNull() ?: return null
    if (v <= 0.0 || v > maxValue) return null
    return Math.round(v * 100).toInt().takeIf { it > 0 }
}

// Blank = no cap (0).
private fun parseMax(raw: String): Int? =
    if (raw.isBlank()) 0 else parseCenti(raw, 1000.0)

// Keys are limited to 9.99 so a row of five scores always fits on one line.
private fun parseKey(raw: String): Int? = parseCenti(raw, 9.99)

// ---------- data ----------
private data class Sheet(val name: String, val entries: List<Int>, val maxQ: Int)

private fun keysForStep(step: Int): List<Int> = List(12) { step * (it + 1) }

private fun defaultSheetName(n: Int) = "برگه ${n.toString().toFa()}"

private fun loadSheets(prefs: SharedPreferences): List<Sheet> {
    val json = prefs.getString("sheets", null)
    if (json != null) {
        try {
            val arr = JSONArray(json)
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val e = o.getJSONArray("entries")
                Sheet(
                    name = o.getString("name"),
                    entries = (0 until e.length()).map { e.getInt(it) },
                    maxQ = o.getInt("max")
                )
            }
            if (list.isNotEmpty()) return list
        } catch (_: Exception) {
        }
    }
    // First launch after the update: carry over the old single list (it used quarter-points).
    val old = prefs.getString("entries", "").orEmpty()
        .split(",").mapNotNull { it.toIntOrNull() }.map { it * 25 }
    val oldMax = if (prefs.contains("max")) prefs.getInt("max", 80) * 25 else DEFAULT_MAX
    return listOf(Sheet(defaultSheetName(1), old, oldMax))
}

private fun loadKeys(prefs: SharedPreferences): List<Int> {
    val k = prefs.getString("keys", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
    return if (k != null && k.size == 12) k else keysForStep(25)
}

private fun saveAll(prefs: SharedPreferences, sheets: List<Sheet>, cur: Int, keys: List<Int>) {
    val arr = JSONArray()
    sheets.forEach { s ->
        arr.put(
            JSONObject()
                .put("name", s.name)
                .put("max", s.maxQ)
                .put("entries", JSONArray(s.entries))
        )
    }
    prefs.edit()
        .putString("sheets", arr.toString())
        .putInt("cur", cur)
        .putString("keys", keys.joinToString(","))
        .apply()
}

// ---------- vibration ----------
// Talks to the phone's vibration motor directly, so it works on every key
// (the built-in "text handle" haptic is silent on many phones).
@Suppress("DEPRECATION")
private class Buzzer(context: Context) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun buzz(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            v.vibrate(ms)
        }
    }

    fun tap() = buzz(25)
    fun strong() = buzz(50)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = if (dark) PageBrownDark else PageBrown
                    ) {
                        GradeSumScreen(dark)
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeSumScreen(dark: Boolean) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val buzzer = remember { Buzzer(context) }
    val prefs = remember { context.getSharedPreferences("jam_nomarat", Context.MODE_PRIVATE) }

    // Everything below is restored on start and saved on every change.
    val sheets = remember { mutableStateListOf<Sheet>().also { it.addAll(loadSheets(prefs)) } }
    var cur by remember { mutableIntStateOf(prefs.getInt("cur", 0).coerceIn(0, sheets.lastIndex)) }
    val keys = remember { mutableStateListOf<Int>().also { it.addAll(loadKeys(prefs)) } }

    var cleared by remember { mutableStateOf<List<Int>?>(null) }
    var showSheets by remember { mutableStateOf(false) }
    var renameIdx by remember { mutableStateOf<Int?>(null) }
    var deleteIdx by remember { mutableStateOf<Int?>(null) }
    var showCap by remember { mutableStateOf(false) }
    var editKey by remember { mutableStateOf<Int?>(null) }
    val listScroll = rememberScrollState()

    LaunchedEffect(Unit) {
        snapshotFlow { Triple(sheets.toList(), cur, keys.toList()) }
            .collect { (s, c, k) -> saveAll(prefs, s, c, k) }
    }

    val sheet = sheets[cur]
    val total = sheet.entries.sum()
    val count = sheet.entries.size
    val maxQ = sheet.maxQ
    val over = maxQ > 0 && total > maxQ

    LaunchedEffect(count, cur) { listScroll.animateScrollTo(listScroll.maxValue) }
    // The "restore" bar disappears after a few seconds.
    LaunchedEffect(cleared) {
        if (cleared != null) {
            delay(6000)
            cleared = null
        }
    }

    fun update(f: (Sheet) -> Sheet) {
        sheets[cur] = f(sheets[cur])
    }

    fun shareList() {
        if (sheet.entries.isEmpty()) {
            Toast.makeText(context, "لیست خالیه", Toast.LENGTH_SHORT).show()
            return
        }
        val rows = sheet.entries.chunked(5)
        val body = rows.mapIndexed { i, r ->
            r.joinToString(" + ") { fmtScore(it) } + if (i < rows.lastIndex) " +" else ""
        }.joinToString("\n")
        val text = "${sheet.name}\n$body\nجمع: ${fmtTotal(total)}" +
            if (maxQ > 0) " از ${fmtTotal(maxQ)}" else ""
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "اشتراک‌گذاری"))
    }

    val sumBg = if (dark) SumGrayDark else SumGray
    val sumText = if (dark) SumTextDark else SumText
    val overColor = if (dark) OverRedDark else OverRed
    val trayColor = if (dark) TrayTealDark else TrayTeal

    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar: sheet picker, stats, share
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BarPink)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(text = "${sheet.name} ▾", modifier = Modifier.widthIn(max = 170.dp)) {
                showSheets = true
            }
            Text(
                text = if (count > 0) "${count.toString().toFa()} مورد، میانگین ${fmtAverage(total, count)}" else "",
                color = Ink.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                style = TextStyle(fontFamily = AppFont, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            PillButton(text = "اشتراک") { shareList() }
        }

        // Score list (+ restore bar after "clear")
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ListPink)
                    .verticalScroll(listScroll)
                    .padding(horizontal = 8.dp, vertical = 14.dp)
            ) {
                if (sheet.entries.isEmpty()) {
                    Text(
                        text = "نمره‌ها رو از دکمه‌های پایین بزن\nنگه داشتن روی هر نمره، همون رو پاک می‌کنه",
                        color = Ink.copy(alpha = 0.7f),
                        style = TextStyle(fontFamily = AppFont, fontSize = 18.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                    )
                } else {
                    // Worst-case row (5 scores) is about 17.8 em wide in Vazir Bold.
                    // maxWidth already excludes the padding, so the row always fits.
                    val fontSize = (maxWidth.value / 17.8f).coerceIn(12f, 30f)
                    val rows = sheet.entries.chunked(5)
                    Column {
                        rows.forEachIndexed { i, row ->
                            ScoreRow(
                                row = row,
                                startIndex = i * 5,
                                trailing = if (i < rows.lastIndex) "\u2009+" else "",
                                fontSize = fontSize,
                                onLongPressScore = { idx ->
                                    buzzer.strong()
                                    update { s ->
                                        if (idx in s.entries.indices) {
                                            s.copy(entries = s.entries.toMutableList().also { it.removeAt(idx) })
                                        } else s
                                    }
                                }
                            )
                        }
                    }
                }
            }

            val restore = cleared
            if (restore != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF323232))
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "همه\u0654 نمره‌ها پاک شد",
                        color = Color.White,
                        style = TextStyle(fontFamily = AppFont, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    TextButton(onClick = {
                        buzzer.tap()
                        update { it.copy(entries = restore + it.entries) }
                        cleared = null
                    }) {
                        Text(
                            text = "بازگردانی",
                            color = KeyBlue,
                            style = TextStyle(fontFamily = AppFont, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // Live total, remaining-to-cap, cap button. Long-press the total to copy it.
        Row(
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 8.dp)
                .fillMaxWidth()
                .background(sumBg)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(total) {
                        detectTapGestures(onLongPress = {
                            buzzer.strong()
                            clipboard.setText(AnnotatedString(plainTotal(total)))
                            Toast.makeText(context, "کپی شد", Toast.LENGTH_SHORT).show()
                        })
                    }
            ) {
                Text(
                    text = "جمع بارم = ${fmtTotal(total)}",
                    color = if (over) overColor else sumText,
                    style = TextStyle(fontFamily = AppFont, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                )
                val note: String? = when {
                    maxQ <= 0 -> null
                    over -> "بیشتر از سقفه!"
                    total == maxQ -> "دقیقاً به سقف رسیدی ✓"
                    else -> "${fmtTotal(maxQ - total)} مونده"
                }
                if (note != null) {
                    Text(
                        text = note,
                        color = if (over) overColor else sumText.copy(alpha = 0.75f),
                        style = TextStyle(fontFamily = AppFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
            PillButton(text = if (maxQ > 0) "سقف: ${fmtTotal(maxQ)}" else "بدون سقف") {
                showCap = true
            }
        }

        // Keys: tap = add, long-press = edit
        Column(
            modifier = Modifier.padding(start = 5.dp, end = 5.dp, bottom = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            for (r in 0 until 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (c in 0 until 4) {
                        val n = r * 4 + (3 - c)
                        val v = keys[n]
                        val shape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f / 0.8f)
                                .clip(shape)
                                .background(if (c == 0) KeyPurple else KeyBlue)
                                .border2dp(shape)
                                .tapOrLong(
                                    onClick = {
                                        buzzer.tap()
                                        update { it.copy(entries = it.entries + v) }
                                    },
                                    onLongClick = {
                                        buzzer.strong()
                                        editKey = n
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fmtScore(v),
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
                .background(trayColor)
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
                        buzzer.strong()
                        if (sheet.entries.isNotEmpty()) {
                            cleared = sheet.entries
                            update { it.copy(entries = emptyList()) }
                        }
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
                        buzzer.tap()
                        update { it.copy(entries = it.entries.dropLast(1)) }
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

    // ---------- dialogs ----------
    if (showCap) {
        MaxDialog(
            currentQ = maxQ,
            onDismiss = { showCap = false },
            onConfirm = { q ->
                update { it.copy(maxQ = q) }
                showCap = false
            }
        )
    }

    if (showSheets) {
        SheetsDialog(
            sheets = sheets,
            cur = cur,
            onSelect = { i ->
                cur = i
                cleared = null
                showSheets = false
            },
            onAdd = {
                sheets.add(Sheet(defaultSheetName(sheets.size + 1), emptyList(), DEFAULT_MAX))
                cur = sheets.lastIndex
                cleared = null
                showSheets = false
            },
            onRename = { i -> showSheets = false; renameIdx = i },
            onDelete = { i -> showSheets = false; deleteIdx = i },
            onDismiss = { showSheets = false }
        )
    }

    renameIdx?.let { i ->
        if (i in sheets.indices) {
            NameDialog(
                initial = sheets[i].name,
                onDismiss = { renameIdx = null; showSheets = true },
                onConfirm = { name ->
                    sheets[i] = sheets[i].copy(name = name)
                    renameIdx = null
                    showSheets = true
                }
            )
        }
    }

    deleteIdx?.let { i ->
        if (i in sheets.indices) {
            val body = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            AlertDialog(
                onDismissRequest = { deleteIdx = null; showSheets = true },
                title = { Text("حذف برگه", style = body.copy(fontSize = 22.sp)) },
                text = { Text("«${sheets[i].name}» با همه‌ی نمره‌هاش حذف بشه؟", style = body) },
                confirmButton = {
                    TextButton(onClick = {
                        sheets.removeAt(i)
                        cur = when {
                            cur > i -> cur - 1
                            else -> cur.coerceAtMost(sheets.lastIndex)
                        }
                        cleared = null
                        deleteIdx = null
                        showSheets = true
                    }) { Text("حذف", color = if (dark) OverRedDark else OverRed, style = body) }
                },
                dismissButton = {
                    TextButton(onClick = { deleteIdx = null; showSheets = true }) { Text("لغو", style = body) }
                }
            )
        }
    }

    editKey?.let { n ->
        KeyDialog(
            current = keys[n],
            onDismiss = { editKey = null },
            onSave = { v ->
                keys[n] = v
                editKey = null
            },
            onStep = { step ->
                keysForStep(step).forEachIndexed { idx, v -> keys[idx] = v }
                editKey = null
            }
        )
    }
}

@Composable
private fun PillButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.White)
            .border2dp(shape)
            .clickableNoRipple(onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = AppFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
        row.forEachIndexed { i, c ->
            if (i > 0) sb.append(SEP)
            val start = sb.length
            sb.append(fmtScore(c))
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
                    color = if (error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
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

@Composable
private fun NameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val body = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اسم برگه", style = body.copy(fontSize = 22.sp)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(20) },
                singleLine = true,
                textStyle = body.copy(fontSize = 20.sp)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val name = text.trim()
                if (name.isNotEmpty()) onConfirm(name)
            }) { Text("تأیید", style = body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("لغو", style = body) }
        }
    )
}

@Composable
private fun SheetsDialog(
    sheets: List<Sheet>,
    cur: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onRename: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val body = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val small = body.copy(fontSize = 15.sp)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("برگه‌ها", style = body.copy(fontSize = 22.sp)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                sheets.forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = (if (i == cur) "✓ " else "") + s.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = body,
                            modifier = Modifier
                                .weight(1f)
                                .clickableNoRipple { onSelect(i) }
                                .padding(vertical = 12.dp)
                        )
                        TextButton(onClick = { onRename(i) }) { Text("ویرایش", style = small) }
                        if (sheets.size > 1) {
                            TextButton(onClick = { onDelete(i) }) { Text("حذف", style = small) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAdd) { Text("برگه‌ی جدید", style = body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("بستن", style = body) }
        }
    )
}

@Composable
private fun KeyDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
    onStep: (Int) -> Unit
) {
    var text by remember { mutableStateOf(plainTotal(current)) }
    var error by remember { mutableStateOf(false) }
    val body = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مقدار دکمه", style = body.copy(fontSize = 22.sp)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    singleLine = true,
                    isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = body.copy(fontSize = 22.sp)
                )
                Text(
                    text = if (error) "عددی بین ۰٫۰۱ و ۹٫۹۹ وارد کن" else "فقط همین دکمه عوض می‌شه (تا ۹٫۹۹).",
                    color = if (error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    style = body.copy(fontSize = 15.sp)
                )
                Text("یا گام همه‌ی دکمه‌ها:", style = body.copy(fontSize = 15.sp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 50, 10).forEach { step ->
                        PillButton(text = fmtTotal(step)) { onStep(step) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = parseKey(text)
                if (v == null) error = true else onSave(v)
            }) { Text("تأیید", style = body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("لغو", style = body) }
        }
    )
}

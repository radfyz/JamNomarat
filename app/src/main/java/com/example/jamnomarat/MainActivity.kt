package com.example.jamnomarat

import android.content.Context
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.platform.LocalConfiguration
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
private val PageBlack = Color(0xFF000000)
private val BarPink = Color(0xFFF48FB1)
private val ListPink = Color(0xFFF8BBD0)
private val SumGray = Color(0xFFE0E0E0)
private val SumDark = Color(0xFF2B2B2B)
private val SumText = Color(0xFF222222)
private val SumTextDark = Color(0xFFF2F2F2)
private val KeyBlue = Color(0xFF90CAF9)
private val KeyPurple = Color(0xFFCE93D8)
private val ClearSalmon = Color(0xFFFFAB91)
private val UndoYellow = Color(0xFFFFF59D)
private val TrayBlack = Color(0xFF000000)
private val OverRed = Color(0xFFC62828)
private val OverRedDark = Color(0xFFEF5350)
private val Ink = Color.Black

private val AppFont = FontFamily(Font(R.font.vazir_bold, FontWeight.Bold))

// Every piece of text uses this one size. It is the largest size at which a row of
// five scores still fits the screen width (a row is about 17.8 em wide in Vazir Bold).
private val LocalTextSize = compositionLocalOf { 19f }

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

// Keys are limited to 9.99 so a row of five scores always fits on one line.
private fun parseKey(raw: String): Int? = parseCenti(raw, 9.99)

// ---------- data ----------
private data class Sheet(val name: String, val entries: List<Int>, val maxQ: Int)

// One saved paper: its total, tagged with the class and exam that were set at the time.
private data class Mem(val cls: String, val exam: String, val score: Int)

private fun groupLabel(g: Pair<String, String>): String =
    listOf(g.first, g.second).filter { it.isNotBlank() }.joinToString(" – ").ifEmpty { "بدون نام" }

// A saved score may be edited to anything from 0 to 1000.
private fun parseScore(raw: String): Int? {
    val v = normalizeNumber(raw).toDoubleOrNull() ?: return null
    if (v < 0.0 || v > 1000.0) return null
    return Math.round(v * 100).toInt()
}

private fun fmtAvg(sum: Int, n: Int): String =
    String.format(Locale.US, "%.2f", sum / 100.0 / n).trimEnd('0').trimEnd('.').toFa()

private fun keysForStep(step: Int): List<Int> = List(12) { step * (it + 1) }

private fun defaultSheetName(n: Int) = "برگه\u0654 ${n.toString().toFa()}"

private fun loadSheets(prefs: SharedPreferences): List<Sheet> {
    val json = prefs.getString("sheets", null)
    if (json != null) {
        try {
            val arr = JSONArray(json)
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val e = o.getJSONArray("entries")
                Sheet(
                    name = o.getString("name").replace(Regex("^برگه (?=\\S)"), "برگه\u0654 "),
                    entries = (0 until e.length()).map { e.getInt(it) },
                    maxQ = o.getInt("max")
                )
            }
            if (list.isNotEmpty()) return list
        } catch (e: Exception) {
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

private data class Snap(
    val sheets: List<Sheet>,
    val cur: Int,
    val keys: List<Int>,
    val school: String,
    val cls: String,
    val exam: String,
    val memory: List<Mem>,
    val schools: List<String>,
    val classes: List<String>,
    val exams: List<String>
)

private fun saveAll(prefs: SharedPreferences, snap: Snap) {
    val arr = JSONArray()
    snap.sheets.forEach { sh ->
        arr.put(
            JSONObject()
                .put("name", sh.name)
                .put("max", sh.maxQ)
                .put("entries", JSONArray(sh.entries))
        )
    }
    val mem = JSONArray()
    snap.memory.forEach { m ->
        mem.put(JSONObject().put("c", m.cls).put("e", m.exam).put("s", m.score))
    }
    val ed = prefs.edit()
        .putString("sheets", arr.toString())
        .putInt("cur", snap.cur)
        .putString("keys", snap.keys.joinToString(","))
        .putString("school", snap.school)
        .putString("class", snap.cls)
        .putString("exam", snap.exam)
        .putString("memory", mem.toString())
        .putString("saved_schools", JSONArray(snap.schools).toString())
        .putString("saved_classes", JSONArray(snap.classes).toString())
        .putString("saved_exams", JSONArray(snap.exams).toString())
    ed.remove("cleared") // the restore bar is temporary now, nothing to keep
    ed.apply()
}

private fun loadNames(prefs: SharedPreferences, key: String): List<String> {
    val json = prefs.getString(key, null) ?: return emptyList()
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }
    } catch (e: Exception) {
        emptyList()
    }
}

private fun loadMemory(prefs: SharedPreferences): List<Mem> {
    val json = prefs.getString("memory", null) ?: return emptyList()
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Mem(o.optString("c"), o.optString("e"), o.getInt("s"))
        }
    } catch (e: Exception) {
        emptyList()
    }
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
            val textSize = ((LocalConfiguration.current.screenWidthDp - 16f) / 17.8f).coerceIn(12f, 30f)
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalTextSize provides textSize
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = PageBlack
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

    var cleared by remember { mutableStateOf<Pair<Int, List<Int>>?>(null) }
    var showSheets by remember { mutableStateOf(false) }
    var school by remember { mutableStateOf(prefs.getString("school", "").orEmpty()) }
    var cls by remember { mutableStateOf(prefs.getString("class", "").orEmpty()) }
    var exam by remember { mutableStateOf(prefs.getString("exam", "").orEmpty()) }
    val memory = remember { mutableStateListOf<Mem>().also { it.addAll(loadMemory(prefs)) } }
    // which paper was last added to memory (so the button can say "show memory")
    var memMark by remember { mutableStateOf<Pair<Int, List<Int>>?>(null) }
    var editField by remember { mutableStateOf<Int?>(null) } // 0 school, 1 class, 2 exam
    var showMemory by remember { mutableStateOf(false) }
    // true when opened from "show memory": only the score list, no average and no chart
    var memListOnly by remember { mutableStateOf(false) }
    // names added from the edit dialogs, so they can be picked again later
    val schools = remember { mutableStateListOf<String>().also { it.addAll(loadNames(prefs, "saved_schools")) } }
    val classes = remember { mutableStateListOf<String>().also { it.addAll(loadNames(prefs, "saved_classes")) } }
    val exams = remember { mutableStateListOf<String>().also { it.addAll(loadNames(prefs, "saved_exams")) } }
    var renameIdx by remember { mutableStateOf<Int?>(null) }
    var deleteIdx by remember { mutableStateOf<Int?>(null) }
    var editKey by remember { mutableStateOf<Int?>(null) }
    val listScroll = rememberScrollState()

    LaunchedEffect(Unit) {
        snapshotFlow { Snap(sheets.toList(), cur, keys.toList(), school, cls, exam, memory.toList(), schools.toList(), classes.toList(), exams.toList()) }
            .collect { saveAll(prefs, it) }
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

    fun clearAll() {
        buzzer.strong()
        if (sheet.entries.isNotEmpty()) {
            cleared = cur to sheet.entries
            update { it.copy(entries = emptyList()) }
        }
    }

    val sumBg = if (dark) SumDark else SumGray
    val sumText = if (dark) SumTextDark else SumText
    val overColor = if (dark) OverRedDark else OverRed
    val trayColor = TrayBlack

    Column(modifier = Modifier.fillMaxSize()) {
        // School + class (tap to add or edit)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BarPink)
                .padding(start = 8.dp, end = 8.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(text = school.ifBlank { "نام مدرسه" }, modifier = Modifier.weight(1f)) { editField = 0 }
            PillButton(text = cls.ifBlank { "نام کلاس" }, modifier = Modifier.weight(1f)) { editField = 1 }
        }

        // Exam, sheet picker, count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BarPink)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(text = exam.ifBlank { "نام آزمون" }, modifier = Modifier.weight(1f)) { editField = 2 }
            PillButton(text = "${sheet.name} ▾", modifier = Modifier.widthIn(max = 140.dp)) {
                showSheets = true
            }
            Text(
                text = if (count > 0) "${count.toString().toFa()} مورد" else "",
                color = Ink.copy(alpha = 0.75f),
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
            )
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
                        style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, lineHeight = (LocalTextSize.current * 1.7f).sp, fontWeight = FontWeight.Medium)
                    )
                } else {
                    // Worst-case row (5 scores) is about 17.8 em wide in Vazir Bold.
                    // maxWidth already excludes the padding, so the row always fits.
                    val fontSize = LocalTextSize.current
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

        }

        // Restore bar: fades after a few seconds (or when you tap a new score)
        val restore = cleared?.takeIf { it.first == cur }?.second
        if (restore != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF323232))
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "همه\u0654 نمره‌ها پاک شد",
                    color = Color.White,
                    style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
                )
                TextButton(onClick = {
                    buzzer.tap()
                    update { it.copy(entries = restore + it.entries) }
                    cleared = null
                }) {
                    Text(
                        text = "بازگردانی",
                        color = KeyBlue,
                        style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
                    )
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
                    style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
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
                        style = TextStyle(fontFamily = AppFont, fontSize = (LocalTextSize.current * 0.5f).sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // Memory: add this total, then the same button shows the memory. Average opens it too.
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 5.dp, end = 5.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val added = sheet.entries.isNotEmpty() && memMark == (cur to sheet.entries)
            PillButton(
                text = if (added) "نمایش حافظه" else "افزودن به حافظه",
                modifier = Modifier.weight(1.8f),
                background = Color(0xFFA5D6A7)
            ) {
                if (added) {
                    memListOnly = true
                    showMemory = true
                } else if (sheet.entries.isEmpty()) {
                    Toast.makeText(context, "اول نمره وارد کن", Toast.LENGTH_SHORT).show()
                } else {
                    buzzer.tap()
                    memory.add(Mem(cls, exam, total))
                    memMark = cur to sheet.entries
                }
            }
            PillButton(text = "میانگین", modifier = Modifier.weight(1f), background = KeyBlue) {
                memListOnly = false
                showMemory = true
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
                                .aspectRatio(1f / 0.62f)
                                .clip(shape)
                                .background(if (c == 0) KeyPurple else KeyBlue)
                                .border2dp(shape)
                                .tapOrLong(
                                    onClick = {
                                        buzzer.tap()
                                        cleared = null // a new score dismisses the restore bar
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
                                style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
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
                    .clickableNoRipple { clearAll() }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "پاک کردن",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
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
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "برگشت",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }

    // ---------- dialogs ----------
    editField?.let { f ->
        NameDialog(
            title = when (f) { 0 -> "نام مدرسه"; 1 -> "نام کلاس"; else -> "نام آزمون" },
            initial = when (f) { 0 -> school; 1 -> cls; else -> exam },
            limit = if (f == 0) 40 else 20,
            allowBlank = true,
            addLabel = when (f) { 0 -> "افزودن مدرسه"; 1 -> "افزودن کلاس"; else -> "افزودن آزمون" },
            saved = when (f) { 0 -> schools; 1 -> classes; else -> exams },
            onAdd = { v ->
                val list = when (f) { 0 -> schools; 1 -> classes; else -> exams }
                if (v !in list) list.add(v)
            },
            onRemoveSaved = { v ->
                when (f) { 0 -> schools; 1 -> classes; else -> exams }.remove(v)
            },
            onDismiss = { editField = null },
            onConfirm = { v ->
                // a name that was typed and confirmed (or picked) is always kept in the saved list
                val list = when (f) { 0 -> schools; 1 -> classes; else -> exams }
                if (v.isNotBlank() && v !in list) list.add(v)
                when (f) { 0 -> school = v; 1 -> cls = v; else -> exam = v }
                editField = null
            }
        )
    }

    if (showMemory) {
        MemoryDialog(
            memory = memory,
            curKey = cls to exam,
            listOnly = memListOnly,
            onEdit = { idx, v -> if (idx in memory.indices) memory[idx] = memory[idx].copy(score = v) },
            onDelete = { idx -> if (idx in memory.indices) memory.removeAt(idx) },
            onDeleteGroup = { k -> memory.removeAll { it.cls == k.first && it.exam == k.second } },
            onDismiss = { showMemory = false }
        )
    }

    if (showSheets) {
        SheetsDialog(
            sheets = sheets,
            cur = cur,
            onSelect = { i ->
                cur = i
                showSheets = false
            },
            onAdd = {
                sheets.add(Sheet(defaultSheetName(sheets.size + 1), emptyList(), DEFAULT_MAX))
                cur = sheets.lastIndex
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
                title = "اسم برگه\u0654",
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
            val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
            AlertDialog(
                onDismissRequest = { deleteIdx = null; showSheets = true },
                title = { Text("حذف برگه\u0654", style = body) },
                text = { Text("«${sheets[i].name}» با همه‌ی نمره‌هاش حذف بشه؟", style = body) },
                confirmButton = {
                    TextButton(onClick = {
                        sheets.removeAt(i)
                        cur = when {
                            cur > i -> cur - 1
                            else -> cur.coerceAtMost(sheets.lastIndex)
                        }
                        cleared = cleared?.let { c ->
                            when {
                                c.first == i -> null
                                c.first > i -> (c.first - 1) to c.second
                                else -> c
                            }
                        }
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
private fun PillButton(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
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
            style = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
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
private fun NameDialog(
    title: String,
    initial: String,
    limit: Int = 20,
    allowBlank: Boolean = false,
    addLabel: String? = null,
    saved: List<String> = emptyList(),
    onAdd: ((String) -> Unit)? = null,
    onRemoveSaved: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = body) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(limit) },
                    singleLine = true,
                    textStyle = body
                )
                if (addLabel != null && onAdd != null) {
                    // saves the typed name to the list below
                    TextButton(onClick = {
                        val name = text.trim()
                        if (name.isNotEmpty()) onAdd(name)
                    }) { Text(addLabel, style = body) }
                    if (saved.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            saved.forEach { s ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = s,
                                        style = body,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickableNoRipple { onConfirm(s) }
                                            .padding(vertical = 8.dp)
                                    )
                                    Text(
                                        text = "✕",
                                        style = body,
                                        modifier = Modifier
                                            .clickableNoRipple { onRemoveSaved?.invoke(s) }
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val name = text.trim()
                if (name.isNotEmpty() || allowBlank) onConfirm(name)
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
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
    val small = body

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("برگه‌ها", style = body) },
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
            TextButton(onClick = onAdd) { Text("برگه\u0654 جدید", style = body) }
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
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مقدار دکمه", style = body) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    singleLine = true,
                    isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = body
                )
                Text(
                    text = if (error) "عددی بین ۰٫۰۱ و ۹٫۹۹ وارد کن" else "فقط همین دکمه عوض می‌شه (تا ۹٫۹۹).",
                    color = if (error) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    style = body
                )
                Text("یا گام همه‌ی دکمه‌ها:", style = body)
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

@Composable
private fun MemoryDialog(
    memory: List<Mem>,
    curKey: Pair<String, String>,
    listOnly: Boolean,
    onEdit: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
    onDeleteGroup: (Pair<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
    val accent = MaterialTheme.colorScheme.error
    val groups = memory.map { it.cls to it.exam }.distinct()
    var picked by remember { mutableStateOf<Pair<String, String>?>(if (curKey in groups) curKey else groups.lastOrNull()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editIdx by remember { mutableStateOf<Int?>(null) }

    // the exam being shown (falls back if its last paper was deleted)
    val sel = picked?.takeIf { it in groups } ?: groups.lastOrNull()
    val items = if (sel == null) emptyList<IndexedValue<Mem>>()
    else memory.withIndex().filter { it.value.cls == sel.first && it.value.exam == sel.second }
    val scores = items.map { it.value.score }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حافظه", style = body) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sel == null) {
                    Text("حافظه خالیه. جمع هر برگه رو با «افزودن به حافظه» ذخیره کن.", style = body)
                } else {
                    // pick the exam
                    groups.forEach { g ->
                        val n = memory.count { it.cls == g.first && it.exam == g.second }
                        Text(
                            text = (if (g == sel) "✓ " else "") + groupLabel(g) + " (" + n.toString().toFa() + ")",
                            style = body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickableNoRipple { picked = g; confirmDelete = false }
                                .padding(vertical = 6.dp)
                        )
                    }

                    if (!listOnly) {
                        Text(
                            text = "میانگین: ${fmtAvg(scores.sum(), scores.size)}",
                            color = accent,
                            style = body
                        )
                        BarChart(scores = scores, avg = scores.sum().toDouble() / scores.size, lineColor = accent)
                    }

                    if (listOnly) items.forEachIndexed { k, iv ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${(k + 1).toString().toFa()}) ${fmtTotal(iv.value.score)}",
                                style = body,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { editIdx = iv.index }) { Text("ویرایش", style = body) }
                            TextButton(onClick = { onDelete(iv.index) }) { Text("حذف", style = body) }
                        }
                    }
                    if (listOnly) TextButton(onClick = {
                        if (confirmDelete) {
                            onDeleteGroup(sel)
                            confirmDelete = false
                        } else {
                            confirmDelete = true
                        }
                    }) {
                        Text(
                            text = if (confirmDelete) "مطمئنی؟ دوباره بزن" else "حذف کل این آزمون",
                            color = accent,
                            style = body
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن", style = body) }
        }
    )

    editIdx?.let { idx ->
        val current = memory.getOrNull(idx)
        if (current != null) {
            ScoreDialog(
                initial = current.score,
                onDismiss = { editIdx = null },
                onConfirm = { v ->
                    onEdit(idx, v)
                    editIdx = null
                }
            )
        }
    }
}

@Composable
private fun ScoreDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(plainTotal(initial)) }
    var error by remember { mutableStateOf(false) }
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش نمره", style = body) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    singleLine = true,
                    isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = body
                )
                if (error) {
                    Text("عددی بین ۰ و ۱۰۰۰ وارد کن", color = MaterialTheme.colorScheme.error, style = body)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = parseScore(text)
                if (v == null) error = true else onConfirm(v)
            }) { Text("تأیید", style = body) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("لغو", style = body) }
        }
    )
}

// One bar per saved paper, numbered 1, 2, 3 ... The red line is the average.
@Composable
private fun BarChart(scores: List<Int>, avg: Double, lineColor: Color) {
    val sz = LocalTextSize.current
    val labelH = (sz * 1.5f).dp
    val barMax = 140.dp
    val barW = 60.dp
    val gap = 6.dp
    val maxV = (scores.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
    val label = TextStyle(
        fontFamily = AppFont,
        fontSize = sz.sp,
        lineHeight = (sz * 1.5f).sp,
        fontWeight = FontWeight.Bold
    )
    val totalW = barW * scores.size + gap * (scores.size - 1).coerceAtLeast(0)

    Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
            scores.forEachIndexed { i, c ->
                Column(
                    modifier = Modifier.width(barW),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = fmtTotal(c),
                        style = label,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.height(labelH)
                    )
                    Box(
                        modifier = Modifier
                            .width(barW - 16.dp)
                            .height(barMax * (c / maxV))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(KeyBlue)
                    )
                    Text(
                        text = (i + 1).toString().toFa(),
                        style = label,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.height(labelH)
                    )
                }
            }
        }
        // average line
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = labelH + barMax * (avg.toFloat() / maxV))
                .width(totalW)
                .height(2.dp)
                .background(lineColor)
        )
    }
}

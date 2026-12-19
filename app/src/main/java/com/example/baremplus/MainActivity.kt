package com.example.baremplus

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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
private val OverBright = Color(0xFFFF5252) // light red for "over the cap" on the black total box
private val KeysBg = Color(0xFF242424)     // a bit lighter than black: the area behind the score buttons
private val Ink = Color.Black
private val AvgYellow = Color(0xFFF9A825)
private val AvgYellowDark = Color(0xFFFFD54F)

private val AppFont = FontFamily(
    Font(R.font.vazir_regular, FontWeight.Normal),
    Font(R.font.vazir_bold, FontWeight.Bold)
)

// Letters use Vazir Regular, numbers (digits, decimal point, "+" and the thin space) use Vazir Bold.
private fun isNumberChar(c: Char) =
    c in '0'..'9' || c in '۰'..'۹' || c in '٠'..'٩' || c == '٫' || c == '+' || c == '\u2009'

private fun withBoldNumbers(s: String): AnnotatedString = buildAnnotatedString {
    append(s)
    var i = 0
    while (i < s.length) {
        if (isNumberChar(s[i])) {
            var j = i
            while (j < s.length && isNumberChar(s[j])) j++
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), i, j)
            i = j
        } else i++
    }
}

// Every Text in this file goes through here, so the rule above applies everywhere.
@Composable
private fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    androidx.compose.material3.Text(
        text = withBoldNumbers(text),
        modifier = modifier,
        color = color,
        textAlign = textAlign,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        onTextLayout = onTextLayout,
        style = style.copy(fontWeight = FontWeight.Normal)
    )
}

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
private data class Mem(val school: String, val cls: String, val exam: String, val score: Int)

private fun groupLabel(g: Pair<String, String>): String =
    listOf(g.first, g.second).filter { it.isNotBlank() }.joinToString(" – ").ifEmpty { "بدون نام" }

// ---- Persian (Jalali) calendar: dates are kept as "1405/09/28" ----
private val JALALI_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
)

private fun isJalaliLeap(y: Int): Boolean = (y % 33) in intArrayOf(1, 5, 9, 13, 17, 22, 26, 30)

private fun jalaliDaysIn(y: Int, m: Int): Int = when {
    m <= 6 -> 31
    m <= 11 -> 30
    isJalaliLeap(y) -> 30
    else -> 29
}

private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    val gDM = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gDM[gm - 1]
    var jy = -1595 + 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
    val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
    return Triple(jy, jm, jd)
}

private fun todayJalali(): Triple<Int, Int, Int> {
    val c = java.util.Calendar.getInstance()
    return gregorianToJalali(
        c.get(java.util.Calendar.YEAR),
        c.get(java.util.Calendar.MONTH) + 1,
        c.get(java.util.Calendar.DAY_OF_MONTH)
    )
}

private fun parseJalali(s: String): Triple<Int, Int, Int>? {
    val p = s.split("/").mapNotNull { it.toIntOrNull() }
    if (p.size != 3 || p[1] !in 1..12 || p[2] < 1) return null
    return Triple(p[0], p[1], p[2].coerceAtMost(jalaliDaysIn(p[0], p[1])))
}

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
    val classes: List<Pair<String, String>>,       // (school, name)
    val exams: List<Triple<String, String, String>>, // (school, class, name)
    val examDates: Map<Triple<String, String, String>, String> // (school, class, name) -> "1405/09/28"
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
        mem.put(JSONObject().put("sc", m.school).put("c", m.cls).put("e", m.exam).put("s", m.score))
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
        .putString("saved_classes", scopedToJson(snap.classes))
        .putString("saved_exams", examsToJson(snap.exams))
        .putString("exam_dates", datesToJson(snap.examDates))
    ed.remove("cleared") // the restore bar is temporary now, nothing to keep
    ed.apply()
}

private fun datesToJson(m: Map<Triple<String, String, String>, String>): String {
    val arr = JSONArray()
    m.forEach { (k, d) -> arr.put(JSONObject().put("s", k.first).put("c", k.second).put("n", k.third).put("d", d)) }
    return arr.toString()
}

private fun loadExamDates(prefs: SharedPreferences): Map<Triple<String, String, String>, String> {
    val json = prefs.getString("exam_dates", null) ?: return emptyMap()
    return try {
        val arr = JSONArray(json)
        val out = LinkedHashMap<Triple<String, String, String>, String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val d = o.optString("d")
            if (d.isNotBlank()) out[Triple(o.optString("s"), o.optString("c"), o.optString("n"))] = d
        }
        out
    } catch (e: Exception) {
        emptyMap()
    }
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

private fun scopedToJson(list: List<Pair<String, String>>): String {
    val arr = JSONArray()
    list.forEach { arr.put(JSONObject().put("s", it.first).put("n", it.second)) }
    return arr.toString()
}

// Saved classes and exams belong to one school. Old data (plain names) goes to the school set now.
private fun loadScopedNames(prefs: SharedPreferences, key: String): List<Pair<String, String>> {
    val json = prefs.getString(key, null) ?: return emptyList()
    val legacy = prefs.getString("school", "").orEmpty()
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            when (val o = arr.opt(i)) {
                is JSONObject -> o.optString("s") to o.optString("n")
                is String -> legacy to o
                else -> null
            }
        }.filter { it.second.isNotBlank() }.distinct()
    } catch (e: Exception) {
        emptyList()
    }
}

private fun examsToJson(list: List<Triple<String, String, String>>): String {
    val arr = JSONArray()
    list.forEach { arr.put(JSONObject().put("s", it.first).put("c", it.second).put("n", it.third)) }
    return arr.toString()
}

// Saved exams belong to one class of one school. Older data without a class goes to the class set
// now, and every exam that already has saved papers stays with the class it was used for.
private fun loadExams(prefs: SharedPreferences): List<Triple<String, String, String>> {
    val legacySchool = prefs.getString("school", "").orEmpty()
    val legacyClass = prefs.getString("class", "").orEmpty()
    val out = ArrayList<Triple<String, String, String>>()
    val json = prefs.getString("saved_exams", null)
    if (json != null) {
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                when (val o = arr.opt(i)) {
                    is JSONObject -> out.add(
                        Triple(o.optString("s"), if (o.has("c")) o.getString("c") else legacyClass, o.optString("n"))
                    )
                    is String -> out.add(Triple(legacySchool, legacyClass, o))
                    else -> {}
                }
            }
        } catch (e: Exception) {
        }
    }
    loadMemory(prefs).forEach { if (it.exam.isNotBlank()) out.add(Triple(it.school, it.cls, it.exam)) }
    return out.filter { it.third.isNotBlank() }.distinct()
}

// Replace oldV with newV; if newV is already there, just drop oldV.
private fun <T> MutableList<T>.swap(oldV: T, newV: T) {
    val i = indexOf(oldV)
    if (i < 0) return
    if (newV in this) removeAt(i) else this[i] = newV
}

private fun loadMemory(prefs: SharedPreferences): List<Mem> {
    val json = prefs.getString("memory", null) ?: return emptyList()
    val legacySchool = prefs.getString("school", "").orEmpty()
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            // papers saved before schools existed belong to the school that is set now
            val sc = if (o.has("sc")) o.getString("sc") else legacySchool
            Mem(sc, o.optString("c"), o.optString("e"), o.getInt("s"))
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
    val prefs = remember { context.getSharedPreferences("barem_plus", Context.MODE_PRIVATE) }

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
    val classes = remember { mutableStateListOf<Pair<String, String>>().also { it.addAll(loadScopedNames(prefs, "saved_classes")) } }
    val exams = remember { mutableStateListOf<Triple<String, String, String>>().also { it.addAll(loadExams(prefs)) } }
    // optional date of each saved exam, picked from the Persian calendar
    val examDates = remember { mutableStateMapOf<Triple<String, String, String>, String>().also { it.putAll(loadExamDates(prefs)) } }
    // (field, old name) while a saved name is being edited
    var renamingSaved by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var renameIdx by remember { mutableStateOf<Int?>(null) }
    var deleteIdx by remember { mutableStateOf<Int?>(null) }
    var editKey by remember { mutableStateOf<Int?>(null) }
    val listScroll = rememberScrollState()

    LaunchedEffect(Unit) {
        snapshotFlow { Snap(sheets.toList(), cur, keys.toList(), school, cls, exam, memory.toList(), schools.toList(), classes.toList(), exams.toList(), examDates.toMap()) }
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
            cleared = null // no restore bar for "new sheet"
            update { it.copy(entries = emptyList()) }
        }
    }

    // Saved names: schools are shared, classes belong to a school, exams belong to a class of a school.
    fun savedFor(f: Int): List<String> = when (f) {
        0 -> schools.toList()
        1 -> classes.filter { it.first == school }.map { it.second }
        else -> exams.filter { it.first == school && it.second == cls }.map { it.third }
    }

    fun addSaved(f: Int, v: String) {
        if (v.isBlank()) return
        when (f) {
            0 -> if (v !in schools) schools.add(v)
            1 -> (school to v).let { if (it !in classes) classes.add(it) }
            else -> Triple(school, cls, v).let { if (it !in exams) exams.add(it) }
        }
    }

    fun examDateOf(c: String, e: String): String = examDates[Triple(school, c, e)].orEmpty()

    fun setExamDate(name: String, d: String) {
        val k = Triple(school, cls, name)
        if (d.isBlank()) examDates.remove(k) else examDates[k] = d
    }

    // Keep dates attached to an exam when its school / class / name is renamed.
    fun remapDates(f: (Triple<String, String, String>) -> Triple<String, String, String>) {
        val out = LinkedHashMap<Triple<String, String, String>, String>()
        examDates.forEach { (k, v) -> if (f(k) == k) out[k] = v }
        examDates.forEach { (k, v) ->
            val nk = f(k)
            if (nk != k && nk !in out) out[nk] = v
        }
        examDates.clear()
        examDates.putAll(out)
    }

    fun removeSaved(f: Int, v: String) {
        when (f) {
            0 -> schools.remove(v)
            1 -> classes.remove(school to v)
            else -> {
                exams.remove(Triple(school, cls, v))
                examDates.remove(Triple(school, cls, v))
            }
        }
    }

    // Renaming a saved name also updates everything that uses it.
    fun renameSavedName(f: Int, old: String, new: String) {
        if (new.isBlank() || new == old) return
        when (f) {
            0 -> {
                schools.swap(old, new)
                val c2 = classes.map { if (it.first == old) new to it.second else it }.distinct()
                classes.clear(); classes.addAll(c2)
                val e2 = exams.map { if (it.first == old) Triple(new, it.second, it.third) else it }.distinct()
                exams.clear(); exams.addAll(e2)
                for (i in memory.indices) {
                    if (memory[i].school == old) memory[i] = memory[i].copy(school = new)
                }
                remapDates { if (it.first == old) Triple(new, it.second, it.third) else it }
                if (school == old) school = new
            }
            1 -> {
                classes.swap(school to old, school to new)
                val e2 = exams.map {
                    if (it.first == school && it.second == old) Triple(school, new, it.third) else it
                }.distinct()
                exams.clear(); exams.addAll(e2)
                for (i in memory.indices) {
                    if (memory[i].school == school && memory[i].cls == old) memory[i] = memory[i].copy(cls = new)
                }
                remapDates { if (it.first == school && it.second == old) Triple(school, new, it.third) else it }
                if (cls == old) cls = new
            }
            else -> {
                exams.swap(Triple(school, cls, old), Triple(school, cls, new))
                for (i in memory.indices) {
                    if (memory[i].school == school && memory[i].cls == cls && memory[i].exam == old) {
                        memory[i] = memory[i].copy(exam = new)
                    }
                }
                remapDates { if (it == Triple(school, cls, old)) Triple(school, cls, new) else it }
                if (exam == old) exam = new
            }
        }
    }

    // The total box is gray now (dark gray in dark mode), and the area behind the bottom buttons is black.
    val bottomBg = PageBlack
    val sumBg = Color.Black // the total box is black
    val sumText = SumTextDark // light text on the black box
    val overColor = OverBright

    Column(modifier = Modifier.fillMaxSize()) {
        // School (tap to add or edit)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BarPink)
                .padding(start = 8.dp, end = 8.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(text = school.ifBlank { "نام مدرسه" }, modifier = Modifier.weight(1f)) { editField = 0 }
        }

        // Class (right) + exam (left)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BarPink)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(text = cls.ifBlank { "نام کلاس؟" }, modifier = Modifier.weight(1f)) { editField = 1 }
            PillButton(text = exam.ifBlank { "نام آزمون" }, modifier = Modifier.weight(1f)) { editField = 2 }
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
                .fillMaxWidth()
                .background(bottomBg)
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
            modifier = Modifier.fillMaxWidth().background(bottomBg).padding(start = 5.dp, end = 5.dp, bottom = 8.dp),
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
                    memory.add(Mem(school, cls, exam, total))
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
            modifier = Modifier.fillMaxWidth().background(KeysBg).padding(start = 5.dp, end = 5.dp, bottom = 5.dp),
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
                .background(bottomBg)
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
                    text = "برگه\u0654 جدید",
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
            saved = savedFor(f),
            onAdd = { v -> addSaved(f, v) },
            onRemoveSaved = { v -> removeSaved(f, v) },
            onEditSaved = { v -> renamingSaved = f to v; editField = null },
            swapButtons = true,
            dateEnabled = f == 2,
            initialDate = if (f == 2) examDateOf(cls, exam) else "",
            onDate = { n, d -> setExamDate(n, d) },
            savedExtra = { n -> if (f == 2) examDateOf(cls, n).toFa() else "" },
            addHint = when (f) {
                0 -> "نام مدرسه را وارد کنید..."
                1 -> "نام کلاس را وارد کنید..."
                else -> "نام آزمون را وارد کنید..."
            },
            onDismiss = { editField = null },
            onConfirm = { v ->
                // a name that was typed and confirmed (or picked) is always kept in the saved list
                addSaved(f, v)
                if (f == 0 && v != school) {
                    memMark = null
                    cls = "" // the class belongs to the old school
                    exam = "" // and so does its exam
                }
                if (f == 1 && v != cls) {
                    memMark = null
                    exam = "" // the exam belongs to the old class
                }
                when (f) { 0 -> school = v; 1 -> cls = v; else -> exam = v }
                editField = null
            }
        )
    }

    renamingSaved?.let { (f, old) ->
        NameDialog(
            title = when (f) { 0 -> "ویرایش نام مدرسه"; 1 -> "ویرایش نام کلاس"; else -> "ویرایش نام آزمون" },
            initial = old,
            limit = if (f == 0) 40 else 20,
            swapButtons = true,
            dateEnabled = f == 2,
            initialDate = if (f == 2) examDates[Triple(school, cls, old)].orEmpty() else "",
            onDate = { n, d ->
                // the picked date (or none) replaces the old one, even if the name changes too
                examDates.remove(Triple(school, cls, old))
                setExamDate(n, d)
            },
            onDismiss = { renamingSaved = null; editField = f },
            onConfirm = { v ->
                renameSavedName(f, old, v)
                renamingSaved = null
                editField = f
            }
        )
    }

    if (showMemory) {
        MemoryDialog(
            memory = memory,
            school = school,
            curKey = cls to exam,
            listOnly = memListOnly,
            dateOf = { c, e -> examDates[Triple(school, c, e)].orEmpty() },
            onEdit = { idx, v -> if (idx in memory.indices) memory[idx] = memory[idx].copy(score = v) },
            onDelete = { idx -> if (idx in memory.indices) memory.removeAt(idx) },
            onDeleteGroup = { k -> memory.removeAll { it.school == school && it.cls == k.first && it.exam == k.second } },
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
    onEditSaved: ((String) -> Unit)? = null,
    swapButtons: Boolean = false,
    addHint: String? = null,
    dateEnabled: Boolean = false,
    initialDate: String = "",
    onDate: ((String, String) -> Unit)? = null,
    savedExtra: (String) -> String = { "" },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    // optional exam date; only saved if the person actually picked or cleared it
    var date by remember { mutableStateOf(initialDate) }
    var dateTouched by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
    val focusManager = LocalFocusManager.current
    // the empty box shows the prompt until the person taps it
    var focused by remember { mutableStateOf(false) }
    val hintContent: (@Composable () -> Unit)? =
        if (!focused && text.isEmpty() && addHint != null) {
            @Composable { Text(addHint, style = body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else null
    val dismissContent: (@Composable () -> Unit)? =
        if (swapButtons) null else @Composable { TextButton(onClick = onDismiss) { Text("لغو", style = body) } }
    val confirm = {
        val name = text.trim()
        if (name.isNotEmpty() || allowBlank) {
            if (dateTouched && name.isNotEmpty()) onDate?.invoke(name, date)
            onConfirm(name)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = body) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(limit) },
                    singleLine = true,
                    textStyle = body.copy(fontWeight = FontWeight.Normal),
                    modifier = Modifier.onFocusChanged { focused = it.isFocused },
                    placeholder = hintContent
                )
                if (dateEnabled) {
                    // optional exam date (Persian calendar)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PillButton(
                            text = if (date.isBlank()) "تاریخ آزمون (اختیاری)" else "تاریخ: ${date.toFa()}",
                            modifier = Modifier.weight(1f)
                        ) { showPicker = true }
                        if (date.isNotBlank()) {
                            Text(
                                text = "✕",
                                style = body,
                                modifier = Modifier
                                    .clickableNoRipple { date = ""; dateTouched = true }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
                if (addLabel != null && onAdd != null) {
                    // saves the typed name to the list below
                    TextButton(onClick = {
                        val name = text.trim()
                        if (name.isNotEmpty()) {
                            if (dateTouched) onDate?.invoke(name, date)
                            onAdd(name)
                        }
                        text = ""
                        date = ""
                        dateTouched = false
                        focusManager.clearFocus()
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
                                        text = s + savedExtra(s).let { if (it.isEmpty()) "" else " – $it" },
                                        style = body,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickableNoRipple { onConfirm(s) }
                                            .padding(vertical = 8.dp)
                                    )
                                    if (onEditSaved != null) {
                                        Text(
                                            text = "ویرایش",
                                            style = body,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clickableNoRipple { onEditSaved(s) }
                                                .padding(8.dp)
                                        )
                                    }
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
                if (swapButtons) {
                    // own button row (first = right side): cancel on the right, confirm next to it
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(39.dp)
                    ) {
                        TextButton(onClick = onDismiss) { Text("لغو", style = body) }
                        TextButton(onClick = confirm) { Text("تأیید", style = body) }
                    }
                }
            }
        },
        confirmButton = {
            if (!swapButtons) TextButton(onClick = confirm) { Text("تأیید", style = body) }
        },
        dismissButton = dismissContent
    )

    if (showPicker) {
        JalaliDateDialog(
            initial = date,
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                date = picked
                dateTouched = true
                showPicker = false
            }
        )
    }
}

// Year / month / day steppers on the Persian calendar. Starts at the saved date, or today.
@Composable
private fun JalaliDateDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val today = remember { todayJalali() }
    val start = remember(initial) { parseJalali(initial) ?: today }
    var y by remember { mutableStateOf(start.first) }
    var m by remember { mutableStateOf(start.second) }
    var d by remember { mutableStateOf(start.third) }
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
    val maxDay = jalaliDaysIn(y, m)
    val day = d.coerceAtMost(maxDay) // e.g. 31 Mehr becomes 30 when the month changes

    @Composable
    fun Stepper(label: String, onUp: () -> Unit, onDown: () -> Unit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TextButton(onClick = onUp) { Text("▲", style = body) }
            Text(label, style = body)
            TextButton(onClick = onDown) { Text("▼", style = body) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تاریخ آزمون", style = body) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stepper(
                        label = y.toString().toFa(),
                        onUp = { y = (y + 1).coerceAtMost(1500) },
                        onDown = { y = (y - 1).coerceAtLeast(1300) }
                    )
                    Stepper(
                        label = JALALI_MONTHS[m - 1],
                        onUp = { m = if (m == 12) 1 else m + 1 },
                        onDown = { m = if (m == 1) 12 else m - 1 }
                    )
                    Stepper(
                        label = day.toString().toFa(),
                        onUp = { d = if (day >= maxDay) 1 else day + 1 },
                        onDown = { d = if (day <= 1) maxDay else day - 1 }
                    )
                }
                TextButton(onClick = {
                    y = today.first
                    m = today.second
                    d = today.third
                }) { Text("امروز", style = body) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(String.format(Locale.US, "%04d/%02d/%02d", y, m, day))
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
    school: String,
    curKey: Pair<String, String>,
    listOnly: Boolean,
    dateOf: (String, String) -> String,
    onEdit: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
    onDeleteGroup: (Pair<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val body = TextStyle(fontFamily = AppFont, fontSize = LocalTextSize.current.sp, fontWeight = FontWeight.Bold)
    val accent = MaterialTheme.colorScheme.error
    val avgColor = if (isSystemInDarkTheme()) AvgYellowDark else AvgYellow
    // only the papers of the school that is selected now
    val shown = memory.withIndex().filter { it.value.school == school }
    val groups = shown.map { it.value.cls to it.value.exam }.distinct()
    var picked by remember { mutableStateOf<Pair<String, String>?>(if (curKey in groups) curKey else groups.lastOrNull()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editIdx by remember { mutableStateOf<Int?>(null) }

    // the exam being shown (falls back if its last paper was deleted)
    val sel = picked?.takeIf { it in groups } ?: groups.lastOrNull()
    val items = if (sel == null) emptyList<IndexedValue<Mem>>()
    else shown.filter { it.value.cls == sel.first && it.value.exam == sel.second }
    val scores = items.map { it.value.score }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (school.isBlank()) "حافظه" else "حافظه – $school", style = body) },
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
                        val n = shown.count { it.value.cls == g.first && it.value.exam == g.second }
                        val dt = dateOf(g.first, g.second)
                        Text(
                            text = (if (g == sel) "✓ " else "") + groupLabel(g) +
                                (if (dt.isNotEmpty()) " – " + dt.toFa() else "") + " (" + n.toString().toFa() + ")",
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
                            color = avgColor,
                            style = body
                        )
                        BarChart(scores = scores, avg = scores.sum().toDouble() / scores.size, lineColor = avgColor)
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

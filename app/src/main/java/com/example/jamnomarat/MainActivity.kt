package com.example.jamnomarat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val PageBrown = Color(0xFF8D6E63)
private val ListPink = Color(0xFFF8BBD0)
private val SumGray = Color(0xFFE0E0E0)
private val KeyBlue = Color(0xFF90CAF9)
private val KeyPurple = Color(0xFFCE93D8)
private val ClearSalmon = Color(0xFFFFAB91)
private val TrayTeal = Color(0xFF26A69A)
private val Ink = Color.Black

private val AppFont = FontFamily(Font(R.font.vazir_bold, FontWeight.Bold))

// Scores are kept as quarter-points (Int) so 0.25 + 0.25 never drifts.
private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

private fun String.toFa(): String = map {
    when {
        it in '0'..'9' -> FA_DIGITS[it - '0']
        it == '.' -> '٫'
        else -> it
    }
}.joinToString("")

private fun fmtScore(q: Int): String =
    String.format(Locale.US, "%.2f", q / 4.0).toFa()

private fun fmtTotal(q: Int): String = when {
    q % 4 == 0 -> "${q / 4}"
    q % 2 == 0 -> String.format(Locale.US, "%.1f", q / 4.0)
    else -> String.format(Locale.US, "%.2f", q / 4.0)
}.toFa()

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
    val entries = remember { mutableStateListOf<Int>() }
    val listScroll = rememberScrollState()

    LaunchedEffect(entries.size) {
        listScroll.animateScrollTo(listScroll.maxValue)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Score list
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ListPink)
                .verticalScroll(listScroll)
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = "نمره‌ها رو از دکمه‌های پایین بزن",
                    color = Ink.copy(alpha = 0.7f),
                    style = TextStyle(fontFamily = AppFont, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                )
            } else {
                Text(
                    text = entries.joinToString(" + ") { fmtScore(it) },
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, 
                        fontSize = 30.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // Live total: updates on every tap, no "sum" button needed
        Box(
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 8.dp)
                .fillMaxWidth()
                .background(SumGray)
                .padding(horizontal = 12.dp, vertical = 18.dp)
        ) {
            Text(
                text = "جمع بارم = ${fmtTotal(entries.sum())}",
                color = Color(0xFF222222),
                style = TextStyle(fontFamily = AppFont, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            )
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
                                .clickableNoRipple { entries.add(q) },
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

        // Clear
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TrayTeal)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val shape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(ClearSalmon)
                    .border2dp(shape)
                    .clickableNoRipple { entries.clear() }
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "پاک کردن",
                    color = Ink,
                    style = TextStyle(fontFamily = AppFont, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

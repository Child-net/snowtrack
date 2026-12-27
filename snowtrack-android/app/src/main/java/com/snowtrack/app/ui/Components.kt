package com.snowtrack.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snowtrack.app.ui.theme.SnowColors

fun typeColor(type: String): Color = when (type) {
    "RUN" -> SnowColors.Run
    "LIFT" -> SnowColors.Lift
    else -> SnowColors.Idle
}

/** Kesztyűbarát, nagy gomb (min. 64 dp magas). */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = Color.Black,
    enabled: Boolean = true,
    height: Dp = 64.dp,
    fontSize: Int = 18
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = Color(0xFF222222),
            disabledContentColor = Color(0xFF777777)
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SnowColors.Surface),
        border = BorderStroke(1.dp, SnowColors.Border)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    accent: Color = Color.White
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SnowColors.SurfaceHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, fontSize = 12.sp, color = SnowColors.TextDim)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = accent)
            if (unit != null) {
                Spacer(Modifier.width(4.dp))
                Text(unit, fontSize = 13.sp, color = SnowColors.TextDim, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = SnowColors.TextDim)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.scale(1.25f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
fun InnerTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, redIndex: Int = -1) {
    TabRow(
        selectedTabIndex = selected,
        containerColor = Color.Black,
        contentColor = MaterialTheme.colorScheme.primary,
        divider = {}
    ) {
        titles.forEachIndexed { i, title ->
            val isRed = i == redIndex
            Tab(
                selected = selected == i,
                onClick = { onSelect(i) },
                modifier = Modifier.heightIn(min = 56.dp),
                selectedContentColor = if (isRed) SnowColors.Sos else MaterialTheme.colorScheme.primary,
                unselectedContentColor = if (isRed) SnowColors.Sos.copy(alpha = 0.7f) else SnowColors.TextDim,
                text = { Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1) }
            )
        }
    }
}

class ChartPoint(val t: Long, val v: Float, val type: String)

fun <T> List<T>.downsample(maxPoints: Int): List<T> {
    if (size <= maxPoints || maxPoints < 2) return this
    val step = (size + maxPoints - 1) / maxPoints
    val out = ArrayList<T>(maxPoints + 1)
    var i = 0
    while (i < size) {
        out.add(this[i])
        i += step
    }
    if (out.last() !== last()) out.add(last())
    return out
}

/** Idő-alapú vonaldiagram; a vonal színe szegmenstípus szerint változik (csúszás / felvonó / pihenő). */
@Composable
fun ProfileChart(points: List<ChartPoint>, modifier: Modifier = Modifier, chartHeight: Dp = 140.dp) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(chartHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF080808))
    ) {
        if (points.size < 2) return@Canvas
        val minV = points.minOf { it.v }
        val maxV = points.maxOf { it.v }
        val range = (maxV - minV).coerceAtLeast(1f)
        val t0 = points.first().t
        val tRange = (points.last().t - t0).coerceAtLeast(1L).toFloat()
        val pad = 8.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad

        for (i in 0..3) {
            val y = pad + h * i / 3f
            drawLine(Color(0xFF1E1E1E), Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 1.dp.toPx())
        }
        fun x(p: ChartPoint) = pad + w * ((p.t - t0) / tRange)
        fun y(p: ChartPoint) = pad + h * (1f - (p.v - minV) / range)
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            drawLine(
                color = typeColor(b.type),
                start = Offset(x(a), y(a)),
                end = Offset(x(b), y(b)),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

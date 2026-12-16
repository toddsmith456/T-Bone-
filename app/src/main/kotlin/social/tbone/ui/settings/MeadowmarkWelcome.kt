package social.tbone.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import social.tbone.settings.UiTheme
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.ThemeViewModel

/** One-time introduction after the January 1, 2027 local-date unlock. */
@Composable
fun MeadowmarkWelcome(viewModel: ThemeViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("seasonal_theme_welcome_v1", android.content.Context.MODE_PRIVATE)
    }
    var visible by remember {
        mutableStateOf(!prefs.getBoolean("meadowmark_new_year_2027_shown", false))
    }
    LaunchedEffect(Unit) {
        if (visible) prefs.edit().putBoolean("meadowmark_new_year_2027_shown", true).apply()
    }
    if (!visible) return

    AlertDialog(
        onDismissRequest = { visible = false },
        containerColor = BonyColors.Surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("A new year. A new horizon.", style = BonyType.body.copy(color = BonyColors.Text))
                Text("HAPPY NEW YEAR · MEADOWMARK IS HERE", style = BonyType.meta.copy(color = Color(0xFF718477)))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MeadowmarkWelcomeArtwork()
                Text("Meet a fresh visual theme for T-Bone.", style = BonyType.body.copy(color = Color(0xFF607067)))
                Text(
                    "Meadowmark brings open-sky color, birch-inspired textures, and thoughtful detail to your everyday feed. Your accounts, feeds, and saved settings stay exactly as they are—and you can switch back whenever you like.",
                    style = BonyType.meta.copy(color = BonyColors.TextDim),
                )
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color(0xFFF1F3EC), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("✳", color = Color(0xFF68816D))
                    Text(
                        "Optional and reversible · Settings → Theme Engine",
                        style = BonyType.meta.copy(color = Color(0xFF607067)),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                visible = false
                viewModel.setUiTheme(UiTheme.MEADOWMARK)
            }) { Text("EXPLORE MEADOWMARK", color = BonyColors.Accent) }
        },
        dismissButton = {
            TextButton(onClick = { visible = false }) { Text("MAYBE LATER", color = BonyColors.TextDim) }
        },
    )
}

@Composable
private fun MeadowmarkWelcomeArtwork() {
    val sky = Color(0xFFE1EADF)
    val hill = Color(0xFFB9C8AD)
    val meadow = Color(0xFF718B70)
    val deepMeadow = Color(0xFF536F5A)
    Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(16.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(sky, Color(0xFFF5F1DF))))
            drawCircle(Color(0xFFFFF5D8).copy(alpha = .88f), radius = size.minDimension * .12f,
                center = Offset(size.width * .78f, size.height * .30f))
            val back = Path().apply {
                moveTo(0f, size.height * .63f)
                quadraticTo(size.width * .20f, size.height * .39f, size.width * .39f, size.height * .59f)
                quadraticTo(size.width * .66f, size.height * .34f, size.width, size.height * .53f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(back, hill)
            val field = Path().apply {
                moveTo(0f, size.height * .75f)
                quadraticTo(size.width * .20f, size.height * .58f, size.width * .46f, size.height * .73f)
                quadraticTo(size.width * .72f, size.height * .57f, size.width, size.height * .68f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(field, meadow)
            val foreground = Path().apply {
                moveTo(0f, size.height * .90f)
                quadraticTo(size.width * .42f, size.height * .74f, size.width, size.height * .84f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(foreground, deepMeadow.copy(alpha = .8f))
            val birch = Color(0xFFF9F7ED)
            listOf(.19f to .29f, .28f to .43f, .87f to .40f).forEach { (x, top) ->
                val px = size.width * x
                val y = size.height * top
                val bottom = size.height * .84f
                drawLine(birch, Offset(px, y), Offset(px, bottom), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(birch, Offset(px, y + 13.dp.toPx()), Offset(px - 9.dp.toPx(), y + 27.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(birch, Offset(px, y + 23.dp.toPx()), Offset(px + 8.dp.toPx(), y + 37.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            drawLine(Color(0xFFEAE3C9).copy(alpha = .65f), Offset(0f, size.height * .95f),
                Offset(size.width, size.height * .91f), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        }
        Row(
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                .background(Color.White.copy(alpha = .82f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Spacer(Modifier.size(7.dp).background(Color(0xFF789476), RoundedCornerShape(50)))
            Text("A QUIETER KIND OF BRIGHT", style = BonyType.meta.copy(color = Color(0xFF415548)))
        }
    }
}

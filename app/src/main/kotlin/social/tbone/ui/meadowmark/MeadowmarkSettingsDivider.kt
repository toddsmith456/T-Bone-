package social.tbone.ui.meadowmark

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.Meadowmark

/**
 * Settings group boundary: a quiet palette rule with one short bronze inlay
 * when Meadowmark is active. Dense row separators continue using their
 * existing neutral rules.
 */
@Composable
fun MeadowmarkSettingsDivider(
    fallbackColor: Color,
    modifier: Modifier = Modifier,
) {
    val active = Meadowmark.active
    val colors = Meadowmark.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(if (active) colors.rule else fallbackColor),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .fillMaxHeight()
                    .background(colors.brassInlay, RoundedCornerShape(1.dp)),
            )
        }
    }
}

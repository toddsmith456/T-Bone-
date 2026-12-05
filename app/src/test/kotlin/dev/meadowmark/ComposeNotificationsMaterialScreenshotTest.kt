package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import dev.meadowmark.material.birchIvyToolroom
import dev.meadowmark.material.ivyFrame
import dev.meadowmark.material.birchCalendarCell
import dev.meadowmark.material.brassZapShimmer
import dev.meadowmark.material.geohashStone
import dev.meadowmark.material.geohashTerrain
import dev.meadowmark.material.meadowmarkGrassTrace
import dev.meadowmark.material.meadowmarkMediaGlass
import dev.meadowmark.material.birchLetter
import dev.meadowmark.material.morningDewCard
import dev.meadowmark.material.morningDewChip
import dev.meadowmark.theme.MeadowmarkColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Day/night × three pixel densities for authored Compose, notification, Settings and Toolbox materials. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class ComposeNotificationsMaterialScreenshotTest {
    private data class Screen(val density: Float, val widthDp: Int, val heightDp: Int, val label: String)

    private val screens = listOf(
        Screen(1f, 360, 600, "mdpi"),
        Screen(2f, 393, 640, "xhdpi"),
        Screen(2.75f, 411, 660, "xxhdpi"),
    )

    @Test
    fun renderComposeNotificationSettingsAndToolboxMaterials() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            for (night in listOf(false, true)) {
                val colors = if (night) MeadowmarkColors.Night else MeadowmarkColors.Day
                for (screen in screens) {
                    save(render(activity, screen, colors, notifications = false), File(out, "compose-letter-${mode(night)}-${screen.label}.png"))
                    save(render(activity, screen, colors, notifications = true), File(out, "notifications-dew-${mode(night)}-${screen.label}.png"))
                    save(render(activity, screen, colors, notifications = false, settings = true), File(out, "settings-birch-ivy-${mode(night)}-${screen.label}.png"))
                    save(render(activity, screen, colors, notifications = false, toolbox = true), File(out, "toolbox-birch-ivy-${mode(night)}-${screen.label}.png"))
                    save(render(activity, screen, colors, notifications = false, phaseNine = true), File(out, "phase9-toolbox-ii-${mode(night)}-${screen.label}.png"))
                }
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun renderMeadowmarkShareCardFramesForDayAndNight() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val context = controller.get()
        try {
            val event = social.tbone.nostr.Event(
                id = "ab".repeat(32),
                pubkey = "cd".repeat(32),
                createdAt = 1_735_000_000L,
                kind = 1,
                tags = emptyList(),
                content = "Share card Birch and Ivy frame preview.",
                sig = "",
            )
            for (night in listOf(false, true)) {
                val card = social.tbone.ui.feed.NoteShareCardGenerator.renderCard(
                    context = context,
                    event = event,
                    authorName = "Meadowmark preview",
                    meadowmarkBrand = true,
                    night = night,
                )
                card.file.copyTo(File(out, "share-card-frame-${mode(night)}.png"), overwrite = true)
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun render(
        activity: ComponentActivity,
        screen: Screen,
        colors: MeadowmarkColors,
        notifications: Boolean,
        settings: Boolean = false,
        toolbox: Boolean = false,
        phaseNine: Boolean = false,
    ): Bitmap {
        val widthPx = (screen.widthDp * screen.density).toInt()
        val heightPx = (screen.heightDp * screen.density).toInt()
        // A fresh view per fixture guarantees the requested density, palette,
        // and material branch are composed before its bitmap is captured.
        val compose = ComposeView(activity)
        activity.setContentView(compose)
        try {
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(screen.density)) {
                    if (phaseNine) {
                        Column(
                            modifier = Modifier.fillMaxSize().birchIvyToolroom(colors).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().meadowmarkMediaGlass(colors).padding(12.dp)) {
                                Box(Modifier.fillMaxWidth().height(38.dp).meadowmarkGrassTrace(colors))
                                Box(Modifier.fillMaxWidth().height(12.dp).birchIvyPlaque(colors))
                            }
                            Box(Modifier.fillMaxWidth().height(68.dp).geohashTerrain(colors).padding(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.weight(1f).height(42.dp).geohashStone(colors, own = false))
                                    Box(Modifier.weight(1f).height(42.dp).geohashStone(colors, own = true))
                                }
                            }
                            Column(Modifier.fillMaxWidth().birchIvyPlaque(colors).padding(8.dp)) {
                                repeat(3) { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                        repeat(7) { col ->
                                            Box(Modifier.weight(1f).height(30.dp).birchCalendarCell(colors, hasEvents = row == 1 && col == 3, selected = row == 0 && col == 4))
                                        }
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(44.dp).brassZapShimmer(colors))
                        }
                    } else if (toolbox) {
                        Column(
                            modifier = Modifier.fillMaxSize().birchIvyToolroom(colors).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(42.dp).ivyFrame(colors))
                            repeat(5) { index ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(48.dp).ivyFrame(colors).padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(colors.brass.copy(alpha = 0.72f)))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.fillMaxWidth(0.34f + index * 0.05f).height(5.dp).background(colors.text.copy(alpha = 0.62f)))
                                        Box(Modifier.fillMaxWidth(0.72f).height(3.dp).background(colors.textMute.copy(alpha = 0.36f)))
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().ivyFrame(colors).padding(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    repeat(3) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            repeat(3) { Box(Modifier.weight(1f).height(27.dp).ivyFrame(colors)) }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (settings) {
                        Column(
                            modifier = Modifier.fillMaxSize().birchIvyRoom(colors).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(46.dp).background(colors.birch.copy(alpha = 0.70f)))
                            repeat(5) { index ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().birchIvyPlaque(colors).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.fillMaxWidth(0.34f + (index % 2) * 0.12f).height(6.dp).background(colors.text.copy(alpha = 0.68f)))
                                    Box(Modifier.fillMaxWidth(0.78f).height(4.dp).background(colors.textMute.copy(alpha = 0.36f)))
                                }
                            }
                        }
                    } else if (!notifications) {
                        Column(
                            modifier = Modifier.fillMaxSize().birchLetter(colors),
                        ) {
                            Box(Modifier.fillMaxWidth().height(58.dp).background(colors.birch.copy(alpha = 0.70f)))
                            Column(Modifier.fillMaxSize().padding(20.dp)) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.bark.copy(alpha = 0.18f)))
                                Spacer(Modifier.height(18.dp))
                                repeat(5) { index ->
                                    Box(
                                        Modifier.fillMaxWidth(if (index == 4) 0.46f else 0.82f)
                                            .height(1.dp)
                                            .background(colors.ink.copy(alpha = 0.10f)),
                                    )
                                    Spacer(Modifier.height(18.dp))
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().background(colors.page).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(4) { index ->
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50))
                                            .morningDewChip(colors, selected = index == 0)
                                            .size(width = 54.dp, height = 30.dp),
                                    )
                                }
                            }
                            repeat(4) { index ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().morningDewCard(colors).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.size(32.dp).clip(CircleShape).background(colors.moss.copy(alpha = 0.45f)))
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Box(Modifier.fillMaxWidth(0.42f + index * 0.06f).height(6.dp).background(colors.text.copy(alpha = 0.7f)))
                                            Box(Modifier.fillMaxWidth(0.68f).height(4.dp).background(colors.textMute.copy(alpha = 0.48f)))
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth(0.86f).height(4.dp).background(colors.textDim.copy(alpha = 0.35f)))
                                }
                            }
                        }
                    }
                }
            }
            compose.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            compose.layout(0, 0, widthPx, heightPx)
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            compose.draw(Canvas(bitmap))
            return bitmap
        } finally {
            compose.disposeComposition()
        }
    }

    private fun save(bitmap: Bitmap, destination: File) {
        FileOutputStream(destination).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun mode(night: Boolean): String = if (night) "night" else "day"
}

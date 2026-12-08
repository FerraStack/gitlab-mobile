package com.cboyxd.gitlab

import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cboyxd.gitlab.widget.GitLabWidgetProvider
import com.cboyxd.gitlab.widget.WidgetPipelineSummary
import com.cboyxd.gitlab.widget.WidgetSnapshot
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val LEGACY_SIZES = listOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)

/** The app's logo wherever Android draws it from resources: launcher, status bar and widget header. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class LogoScreenshotTest {

  @get:Rule val rule = createComposeRule()

  private fun capture(name: String, dark: Boolean, content: @Composable () -> Unit) {
    rule.setContent {
      Column(
        modifier = Modifier.fillMaxSize().background(if (dark) Color(0xFF101014) else Color(0xFFF2F2F5)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) { content() }
    }
    rule.waitForIdle()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png")
  }

  /** What a launcher shows: the middle 72 of the 108 units of each layer, behind its own mask. */
  @Composable
  private fun Masked(size: Dp, cornerFraction: Float, layers: List<Drawable>, fill: Color = Color.Transparent) {
    Canvas(Modifier.size(size)) {
      val side = this.size.width
      val mask = android.graphics.Path().apply {
        addRoundRect(0f, 0f, side, side, side * cornerFraction, side * cornerFraction, android.graphics.Path.Direction.CW)
      }
      drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        native.save()
        native.clipPath(mask)
        native.drawColor(fill.toArgb())
        val bleed = (side / 4).toInt()
        layers.forEach {
          it.setBounds(-bleed, -bleed, side.toInt() + bleed, side.toInt() + bleed)
          it.draw(native)
        }
        native.restore()
      }
    }
  }

  private fun DrawScope.drawWhole(drawable: Drawable) {
    drawIntoCanvas {
      drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
      drawable.draw(it.nativeCanvas)
    }
  }

  private fun launcher(dark: Boolean) = capture("logo_launcher", dark) {
    val context = LocalContext.current
    listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round).forEach { id ->
      val icon = context.getDrawable(id) as AdaptiveIconDrawable
      val layers = listOf(icon.background, icon.foreground)
      Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Masked(96.dp, 0.5f, layers)
        Masked(96.dp, 0.22f, layers)
        Masked(48.dp, 0.5f, layers)
      }
    }
    // Themed icons: the system paints the monochrome layer's alpha in one colour on another.
    val mono = (context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable).monochrome
    assertNotNull(mono)
    val ink = if (dark) Color(0xFFD3E3FD) else Color(0xFF041E49)
    val tile = if (dark) Color(0xFF1F3760) else Color(0xFFD3E3FD)
    val tinted = mono!!.mutate().apply { setTint(ink.toArgb()) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Masked(96.dp, 0.5f, listOf(tinted), tile)
      Masked(48.dp, 0.5f, listOf(tinted), tile)
    }
  }

  /** Android 7 has no adaptive icons and shows these files as they are, so each must decode. */
  private fun legacy(dark: Boolean) = capture("logo_launcher_legacy", dark) {
    val density = LocalDensity.current
    listOf("ic_launcher", "ic_launcher_round").forEach { name ->
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LEGACY_SIZES.forEach { (bucket, px) ->
          val path = "src/main/res/mipmap-$bucket/$name.webp"
          val bitmap = BitmapFactory.decodeFile(File(path).absolutePath)
          assertNotNull("$path does not decode", bitmap)
          assertEquals(path, px to px, bitmap.width to bitmap.height)
          // The two largest are halved to fit a phone's width.
          val shown = if (px > 96) px / 2 else px
          val image = bitmap.asImageBitmap()
          Canvas(Modifier.size(with(density) { shown.toDp() })) {
            drawImage(image, dstSize = androidx.compose.ui.unit.IntSize(shown, shown))
          }
        }
      }
    }
  }

  /** The status bar tints the small icon; only its alpha counts. */
  private fun notification(dark: Boolean) = capture("logo_notification", dark) {
    val icon = LocalContext.current.getDrawable(R.drawable.ic_notification)!!.mutate()
    icon.setTint((if (dark) Color.White else Color(0xFF1F1E24)).toArgb())
    Row(
      modifier = Modifier.background(if (dark) Color.Black else Color.White).padding(8.dp).width(200.dp).height(24.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Canvas(Modifier.size(24.dp)) { drawWhole(icon) }
    }
    Canvas(Modifier.size(144.dp).background(if (dark) Color.Black else Color.White)) { drawWhole(icon) }
  }

  private fun widget(dark: Boolean) = capture("logo_widget", dark) {
    val snapshot = WidgetSnapshot(
      hasAccounts = true,
      todoCount = 7,
      pipelines = listOf(
        WidgetPipelineSummary(101, 1, "example/mobile", "main", "success"),
        WidgetPipelineSummary(102, 1, "example/mobile", "feature/login", "failed"),
        WidgetPipelineSummary(103, 2, "example/server", "release", "running"),
      ),
    )
    AndroidView(
      modifier = Modifier.width(320.dp),
      factory = { context ->
        FrameLayout(context).apply {
          addView(GitLabWidgetProvider.buildRemoteViews(context, snapshot).apply(context, this))
        }
      },
    )
  }

  @Test fun launcher_light() = launcher(dark = false)
  @Test fun launcher_dark() = launcher(dark = true)
  @Test fun legacy_light() = legacy(dark = false)
  @Test fun legacy_dark() = legacy(dark = true)
  @Test fun notification_light() = notification(dark = false)
  @Test fun notification_dark() = notification(dark = true)

  @Test fun widget_light() = widget(dark = false)
  @Config(qualifiers = "+night")
  @Test fun widget_dark() = widget(dark = true)
}

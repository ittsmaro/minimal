package maro.minimal

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import org.junit.Rule
import org.junit.Test

/**
 * The launcher icon, rendered at the sizes it actually appears at.
 *
 * The failure mode this exists to catch is an icon that looks right at 512px and like a
 * smudge at 48dp. The adaptive foreground is drawn the way a launcher draws it: the 108dp
 * drawable is scaled so that 72dp is visible, then masked.
 */
class IconTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1600, screenHeight = 700, density = Density.XHIGH, softButtons = false),
        theme = "android:Theme.Material.NoActionBar",
    )

    @Composable
    private fun Icon(size: Dp, round: Boolean) {
        val shape = if (round) CircleShape else RoundedCornerShape(size * 0.22f)
        Box(
            modifier = Modifier.size(size).clip(shape).background(Color(0xFFFBF9F6)),
            contentAlignment = Alignment.Center,
        ) {
            // 108dp drawable scaled so 72dp is visible, exactly as a launcher masks it.
            Box(Modifier.size(size * (108f / 72f))) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    @Test
    fun iconAtLauncherSizes() {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize().background(Color(0xFFEDEAE5))) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(48.dp, round = true)
                    Icon(48.dp, round = false)
                    Icon(72.dp, round = true)
                    Icon(96.dp, round = false)
                    Icon(144.dp, round = true)
                    Icon(192.dp, round = false)
                }
            }
        }
    }
}

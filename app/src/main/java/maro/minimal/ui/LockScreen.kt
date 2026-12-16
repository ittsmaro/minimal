package maro.minimal.ui

import android.app.KeyguardManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import maro.minimal.R
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/**
 * The app lock. It uses the device's own credential (PIN, pattern, password, or the
 * biometric behind it), so there is no second secret to keep and nothing to get wrong.
 */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val colors = LocalMinimalColors.current
    val context = LocalContext.current

    val keyguard = context.getSystemService(KeyguardManager::class.java)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) onUnlocked()
    }

    fun ask() {
        val intent = keyguard?.createConfirmDeviceCredentialIntent(null, null)
        if (intent == null) {
            // No device credential set: there is nothing to lock with, so do not trap him.
            onUnlocked()
            return
        }
        runCatching { launcher.launch(intent) }
    }

    LaunchedEffect(Unit) { ask() }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.locked_title), style = T.header, color = colors.text)
        Text(
            text = stringResource(R.string.locked_hint),
            style = T.meta,
            color = colors.textMuted,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Text(
            text = stringResource(R.string.unlock),
            style = T.action,
            color = colors.text,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(colors.claySoft)
                .clickable { ask() }
                .padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
}

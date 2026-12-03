package com.ramachess.platform

import android.widget.ToastHost
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Wrap the whole app in this: it supplies the screen size and draws toast messages. */
@Composable
fun PlatformRoot(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val config = Configuration(
            screenWidthDp = maxWidth.value.toInt(),
            screenHeightDp = maxHeight.value.toInt(),
            fontScale = LocalDensity.current.fontScale,
        )
        CompositionLocalProvider(LocalConfiguration provides config) {
            content()
        }

        val toast = ToastHost.text
        if (toast != null) {
            LaunchedEffect(ToastHost.serial) {
                delay(ToastHost.durationMs)
                ToastHost.text = null
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 24.dp, end = 24.dp, bottom = 72.dp)
                    .background(Color(0xE6323232), RoundedCornerShape(24.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(toast, color = Color.White, fontSize = 14.sp)
            }
        }
    }
}

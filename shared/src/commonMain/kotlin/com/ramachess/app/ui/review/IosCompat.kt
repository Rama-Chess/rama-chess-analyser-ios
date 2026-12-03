package com.ramachess.app.ui.review

import androidx.compose.ui.Modifier

// iOS port: Android's (deprecated) LazyItemScope.animateItemPlacement is gone from Compose Multiplatform.
// The row simply stays put without the slide; same call, so the Android file needs no change.
internal fun Modifier.animateItemPlacement(): Modifier = this

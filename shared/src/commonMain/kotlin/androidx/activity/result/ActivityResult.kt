// Look-alikes of androidx.activity.result: launchers and the contracts the app uses.
package androidx.activity.result

import androidx.activity.result.contract.ActivityResultContracts

class ActivityResultLauncher<I> internal constructor(private val onLaunch: (I) -> Unit) {
    fun launch(input: I) = onLaunch(input)
    fun unregister() {}
}

class PickVisualMediaRequest(
    val mediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType =
        ActivityResultContracts.PickVisualMedia.ImageAndVideo
)

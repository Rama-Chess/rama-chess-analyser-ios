// Look-alikes of androidx.activity.compose: BackHandler and rememberLauncherForActivityResult.
package androidx.activity.compose

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import com.ramachess.platform.platformPickDocument
import com.ramachess.platform.platformPickImage
import com.ramachess.platform.platformRequestPermission
import com.ramachess.platform.platformTakePhoto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi

/** Forwards to Compose Multiplatform's own back handler (the iOS back swipe / desktop Esc). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    androidx.compose.ui.backhandler.BackHandler(enabled = enabled, onBack = onBack)
}

/**
 * Android's activity-result launchers on the phone's own pickers: photo library, file picker, camera and
 * permission prompts (com.ramachess.platform.PlatformPickers). A picked file comes back as a file:// Uri of a
 * copy in the app's cache. Anything else answers with the contract's "nothing happened" result.
 */
@Composable
fun <I, O> rememberLauncherForActivityResult(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): ActivityResultLauncher<I> {
    val current = rememberUpdatedState(onResult)
    return remember(contract) {
        ActivityResultLauncher<I> { input ->
            @Suppress("UNCHECKED_CAST")
            val give: (Any?) -> Unit = { v -> current.value(v as O) }
            val asUri: (String?) -> Unit = { p -> give(p?.let { android.net.Uri.parse("file://$it") }) }
            when (contract) {
                is ActivityResultContracts.PickVisualMedia -> platformPickImage(asUri)
                is ActivityResultContracts.GetContent ->
                    if ((input as? String)?.startsWith("image") == true) platformPickImage(asUri) else platformPickDocument(asUri)
                is ActivityResultContracts.OpenDocument -> platformPickDocument(asUri)
                is ActivityResultContracts.TakePicture -> {
                    val path = (input as? android.net.Uri)?.toString()?.removePrefix("file://")
                    if (path == null) give(false) else platformTakePhoto(path) { give(it) }
                }
                is ActivityResultContracts.RequestPermission -> platformRequestPermission(input as String) { give(it) }
                is ActivityResultContracts.RequestMultiplePermissions -> {
                    val all = (input as Array<*>).map { it.toString() }
                    val out = LinkedHashMap<String, Boolean>()
                    fun next(i: Int) {
                        if (i >= all.size) { give(out); return }
                        platformRequestPermission(all[i]) { ok -> out[all[i]] = ok; next(i + 1) }
                    }
                    next(0)
                }
                else -> give(contract.cancelledResult)
            }
        }
    }
}

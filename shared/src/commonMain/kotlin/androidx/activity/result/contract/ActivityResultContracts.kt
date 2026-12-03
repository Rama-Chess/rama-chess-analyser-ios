package androidx.activity.result.contract

import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest

/** [cancelledResult] is what the caller gets when nothing was picked / granted. */
abstract class ActivityResultContract<I, O> {
    abstract val cancelledResult: O
}

class ActivityResultContracts private constructor() {
    class RequestPermission : ActivityResultContract<String, Boolean>() {
        override val cancelledResult: Boolean get() = false
    }

    class RequestMultiplePermissions : ActivityResultContract<Array<String>, Map<String, Boolean>>() {
        override val cancelledResult: Map<String, Boolean> get() = emptyMap()
    }

    class GetContent : ActivityResultContract<String, Uri?>() {
        override val cancelledResult: Uri? get() = null
    }

    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() {
        override val cancelledResult: Uri? get() = null
    }

    class CreateDocument(val mimeType: String = "*/*") : ActivityResultContract<String, Uri?>() {
        override val cancelledResult: Uri? get() = null
    }

    class TakePicture : ActivityResultContract<Uri, Boolean>() {
        override val cancelledResult: Boolean get() = false
    }

    class PickVisualMedia : ActivityResultContract<PickVisualMediaRequest, Uri?>() {
        override val cancelledResult: Uri? get() = null

        interface VisualMediaType
        object ImageOnly : VisualMediaType
        object VideoOnly : VisualMediaType
        object ImageAndVideo : VisualMediaType
    }
}

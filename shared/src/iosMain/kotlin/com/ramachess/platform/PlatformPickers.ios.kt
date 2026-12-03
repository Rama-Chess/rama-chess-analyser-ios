@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ramachess.platform

import platform.AVFAudio.AVAudioSession
import platform.Foundation.*
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.requestAccessForMediaType
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** UIKit holds picker delegates weakly: the one in use is kept here until it answers. */
private var keepAlive: Any? = null

private fun topController(): UIViewController? {
    var c = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (c?.presentedViewController != null) c = c.presentedViewController
    return c
}

private fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue()) { block() }

private fun newCachePath(ext: String): String {
    val dir = platformAppDirPath("cache") + "/picked"
    NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    return dir + "/pick_" + NSUUID().UUIDString + "." + ext
}

private fun jpegOf(data: NSData): NSData = UIImage.imageWithData(data)?.let { UIImageJPEGRepresentation(it, 0.92) } ?: data

actual fun platformPickImage(done: (path: String?) -> Unit) {
    val top = topController() ?: return done(null)
    val cfg = PHPickerConfiguration()
    cfg.filter = PHPickerFilter.imagesFilter
    cfg.selectionLimit = 1L
    val picker = PHPickerViewController(configuration = cfg)
    val delegate = object : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
            picker.dismissViewControllerAnimated(true, completion = null)
            keepAlive = null
            val result = didFinishPicking.firstOrNull() as? PHPickerResult
            if (result == null) { done(null); return }
            // HEIC and other formats go through UIImage to JPEG (orientation kept as EXIF, which the decoder applies)
            result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                var path: String? = null
                if (data != null) {
                    val p = newCachePath("jpg")
                    if (jpegOf(data).writeToFile(p, atomically = true)) path = p
                }
                onMain { done(path) }
            }
        }
    }
    keepAlive = delegate
    picker.delegate = delegate
    top.presentViewController(picker, animated = true, completion = null)
}

actual fun platformPickDocument(done: (path: String?) -> Unit) {
    val top = topController() ?: return done(null)
    val picker = UIDocumentPickerViewController(documentTypes = listOf("public.item"), inMode = UIDocumentPickerMode.UIDocumentPickerModeImport)
    val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
            keepAlive = null
            val src = (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.path
            if (src == null) { done(null); return }
            val dst = newCachePath(src.substringAfterLast('.', "pgn"))
            done(if (NSFileManager.defaultManager.copyItemAtPath(src, toPath = dst, error = null)) dst else null)
        }

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
            keepAlive = null
            done(null)
        }
    }
    keepAlive = delegate
    picker.delegate = delegate
    top.presentViewController(picker, animated = true, completion = null)
}

actual fun platformTakePhoto(outPath: String, done: (ok: Boolean) -> Unit) {
    val top = topController() ?: return done(false)
    val camera = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
    if (!UIImagePickerController.isSourceTypeAvailable(camera)) return done(false)
    val picker = UIImagePickerController()
    picker.sourceType = camera
    val delegate = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
        override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
            picker.dismissViewControllerAnimated(true, completion = null)
            keepAlive = null
            val img = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
            val dir = outPath.substringBeforeLast('/')
            NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
            done(img?.let { UIImageJPEGRepresentation(it, 0.92) }?.writeToFile(outPath, atomically = true) == true)
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
            picker.dismissViewControllerAnimated(true, completion = null)
            keepAlive = null
            done(false)
        }
    }
    keepAlive = delegate
    picker.delegate = delegate
    top.presentViewController(picker, animated = true, completion = null)
}

actual fun platformRequestPermission(permission: String, done: (granted: Boolean) -> Unit) {
    when {
        permission.endsWith("CAMERA") ->
            AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo ?: "vide") { ok -> onMain { done(ok) } }
        permission.endsWith("RECORD_AUDIO") ->
            AVAudioSession.sharedInstance().requestRecordPermission { ok -> onMain { done(ok) } }
        permission.endsWith("POST_NOTIFICATIONS") ->
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
            ) { ok, _ -> onMain { done(ok) } }
        else -> done(true)
    }
}

// Android's Bitmap.asImageBitmap(), on the Skia bitmap behind android.graphics.Bitmap.
package androidx.compose.ui.graphics

fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = skiaBitmapForCompose().asComposeImageBitmap()

package local.mp3player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val MAX_SIZE = 1200

/** Plus grand que la pochette finale, pour rester net après un zoom au recadrage. */
private const val MAX_PICKED_SIZE = 2000

/** covers/nom.jpg, sinon l'image intégrée au mp3, sinon null (la note de musique). */
suspend fun loadCover(context: Context, mp3: Uri, cover: Uri?): Bitmap? = withContext(Dispatchers.IO) {
    cover?.let { readFile(context, it) }?.let(::decode) ?: readEmbedded(context, mp3)?.let(::decode)
}

private fun readFile(context: Context, uri: Uri): ByteArray? = try {
    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
} catch (e: IOException) {
    Log.w("Cover", "Pochette illisible : $uri", e)
    null
} catch (e: SecurityException) {
    Log.w("Cover", "Pochette inaccessible : $uri", e)
    null
}

private fun readEmbedded(context: Context, mp3: Uri): ByteArray? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, mp3)
        retriever.embeddedPicture
    } catch (e: RuntimeException) {
        Log.w("Cover", "mp3 illisible : $mp3", e)
        null
    } finally {
        retriever.release()
    }
}

/** Prépare l'image choisie (remise à l'endroit et réduite) pour l'enregistrer en jpg. */
suspend fun readPickedImage(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = MAX_PICKED_SIZE.toFloat() / minOf(info.size.width, info.size.height)
            if (scale < 1) {
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
    } else {
        readFile(context, uri)?.let(::decode) ?: throw IOException("Image illisible")
    }
}

/** Garde le carré [square] de l'image, réduit à la taille d'une pochette. */
suspend fun Bitmap.cropped(square: CropSquare): Bitmap = withContext(Dispatchers.Default) {
    val scale = (MAX_SIZE.toFloat() / square.side).coerceAtMost(1f)
    Bitmap.createBitmap(
        this@cropped, square.left, square.top, square.side, square.side, Matrix().apply { setScale(scale, scale) }, true,
    )
}

fun Bitmap.toJpeg(): ByteArray =
    ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

/** Réduit les très grandes images dès le décodage pour ne pas saturer la mémoire. */
private fun decode(bytes: ByteArray): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    var sample = 1
    while (minOf(options.outWidth, options.outHeight) / (sample * 2) >= MAX_SIZE) sample *= 2
    return BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
    )
}

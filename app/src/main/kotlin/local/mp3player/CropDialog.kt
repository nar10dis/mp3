package local.mp3player

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

data class CropSquare(val left: Int, val top: Int, val side: Int)

/** Limite un décalage (en parts du cadre) pour que l'image, de longueur [length], couvre toujours le cadre. */
fun limitOffset(offset: Float, length: Int, shortest: Int, zoom: Float): Float {
    val max = (length.toFloat() / shortest * zoom - 1) / 2
    return offset.coerceIn(-max, max)
}

/** Le carré de l'image visible dans le cadre. Sans zoom ni décalage : le plus grand carré, centré. */
fun cropSquare(width: Int, height: Int, zoom: Float, offsetX: Float, offsetY: Float): CropSquare {
    val side = minOf(width, height) / zoom
    val size = side.roundToInt().coerceIn(1, minOf(width, height))
    return CropSquare(
        ((width - side) / 2 - offsetX * side).roundToInt().coerceIn(0, width - size),
        ((height - side) / 2 - offsetY * side).roundToInt().coerceIn(0, height - size),
        size,
    )
}

@Composable
fun CropDialog(bitmap: Bitmap, onCancel: () -> Unit, onDone: (CropSquare) -> Unit) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val shortest = minOf(bitmap.width, bitmap.height)
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) } // en parts du cadre

    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Palette.Ink).safeDrawingPadding()) {
            Text(
                stringResource(R.string.crop), Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp),
                color = Color.White, style = MaterialTheme.typography.titleLarge,
            )
            Canvas(
                Modifier.fillMaxWidth().weight(1f).clipToBounds().pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val frame = minOf(size.width, size.height) * FRAME
                        val before = zoom
                        zoom = (zoom * zoomChange).coerceIn(1f, 5f)
                        val moved = offset * (zoom / before) + pan / frame
                        offset = Offset(
                            limitOffset(moved.x, bitmap.width, shortest, zoom),
                            limitOffset(moved.y, bitmap.height, shortest, zoom),
                        )
                    }
                },
            ) {
                val side = size.minDimension * FRAME
                val scale = side / shortest * zoom
                val width = bitmap.width * scale
                val height = bitmap.height * scale
                drawImage(
                    image,
                    dstOffset = IntOffset(
                        (center.x - width / 2 + offset.x * side).roundToInt(),
                        (center.y - height / 2 + offset.y * side).roundToInt(),
                    ),
                    dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                )
                val frame = Rect(center - Offset(side / 2, side / 2), Size(side, side))
                clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
                    drawRect(Palette.Ink, alpha = 0.7f)
                }
                drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
            }
            Text(
                stringResource(R.string.crop_help), Modifier.fillMaxWidth().padding(top = 8.dp),
                color = Palette.FieldLine, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onCancel) { Text(stringResource(R.string.cancel), color = Color.White) }
                Button({ onDone(cropSquare(bitmap.width, bitmap.height, zoom, offset.x, offset.y)) }) {
                    Text(stringResource(R.string.done))
                }
            }
        }
    }
}

/** Part de la largeur occupée par le cadre. */
private const val FRAME = 0.9f

package local.mp3player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/** Angle depuis le haut, dans le sens des aiguilles d'une montre : 0 en haut, 0,25 à droite. */
fun wheelFraction(dx: Float, dy: Float): Float {
    val turn = (atan2(dx, -dy) / (2 * PI)).toFloat()
    return if (turn < 0) turn + 1 else turn
}

/** Empêche le doigt de sauter de la fin au début (ou l'inverse) en passant par le haut. */
fun dragFraction(previous: Float, next: Float): Float =
    if (abs(next - previous) > 0.5f) (if (previous > 0.5f) 1f else 0f) else next

/** La molette : l'anneau montre l'avancement, et le faire glisser déplace la lecture. */
@Composable
fun Wheel(
    progress: Float,
    size: Dp,
    onSeek: (Float) -> Unit,
    onDrag: (Float?) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val preview by rememberUpdatedState(onDrag)
    Box(
        Modifier.size(size).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = center.x
                // Seul l'anneau extérieur déplace la lecture ; l'intérieur est pour les boutons.
                if ((down.position - center).getDistance() !in radius * 0.82f..radius * 1.1f) return@awaitEachGesture
                fun at(p: Offset) = wheelFraction(p.x - center.x, p.y - center.y)
                var current = at(down.position)
                dragged = current
                preview(current)
                down.consume()
                val finished = drag(down.id) {
                    current = dragFraction(current, at(it.position))
                    dragged = current
                    preview(current)
                    it.consume()
                }
                if (finished) {
                    // Sur un geste rapide, la dernière position n'arrive qu'au moment où le doigt se lève.
                    currentEvent.changes.find { it.id == down.id }?.let { current = dragFraction(current, at(it.position)) }
                    seek(current)
                }
                dragged = null
                preview(null)
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = this.size.width / 190 // proportions du mockup, large de 190
            val stroke = Stroke(5 * unit)
            drawCircle(Palette.Wheel, 86 * unit)
            drawCircle(Palette.WheelTrack, 91 * unit, style = stroke)
            drawArc(
                Palette.GreenStrong, -90f, 360 * (dragged ?: progress), useCenter = false,
                topLeft = Offset(4 * unit, 4 * unit), size = Size(182 * unit, 182 * unit), style = stroke,
            )
            drawCircle(Color.White, 34 * unit)
        }
        content()
    }
}

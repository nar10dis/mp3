package local.mp3player

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

val TagColor.background: Color
    get() = when (this) {
        TagColor.SILVER -> Color(0xFFC9CACE)
        TagColor.GOLD -> Color(0xFFDBC78E)
        TagColor.PINK -> Color(0xFFE9A9C3)
        TagColor.GREEN -> Color(0xFFBBD07F)
        TagColor.PURPLE -> Color(0xFFC4AEDB)
        TagColor.ORANGE -> Color(0xFFF0AE75)
        TagColor.RED -> Color(0xFFE08486)
    }

val TagColor.ink: Color
    get() = when (this) {
        TagColor.SILVER -> Color(0xFF2A2A2D)
        TagColor.GOLD -> Color(0xFF453608)
        TagColor.PINK -> Color(0xFF54122F)
        TagColor.GREEN -> Color(0xFF26330A)
        TagColor.PURPLE -> Color(0xFF351A50)
        TagColor.ORANGE -> Color(0xFF522604)
        TagColor.RED -> Color(0xFF430709)
    }

@get:StringRes
val TagColor.label: Int
    get() = when (this) {
        TagColor.SILVER -> R.string.silver
        TagColor.GOLD -> R.string.gold
        TagColor.PINK -> R.string.pink
        TagColor.GREEN -> R.string.green
        TagColor.PURPLE -> R.string.purple
        TagColor.ORANGE -> R.string.orange
        TagColor.RED -> R.string.red
    }

@Composable
fun Chip(
    text: String,
    background: Color,
    ink: Color,
    @DrawableRes icon: Int? = null,
    line: Color = Color.Transparent,
    lineWidth: Int = 1,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .then(if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier)
            .clip(CircleShape)
            .background(background)
            .border(lineWidth.dp, line, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(16.dp), tint = ink)
        Text(text, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1)
    }
}

@Composable
fun OutlinedChip(text: String, @DrawableRes icon: Int? = null, onClick: () -> Unit) =
    Chip(text, Color.White, Palette.Ink, icon, Palette.ChipLine, onClick = onClick)

@Composable
fun TagChip(tag: Tag, chosen: Boolean = false, @DrawableRes icon: Int? = null, onClick: (() -> Unit)? = null) =
    Chip(
        tag.name, tag.color.background, tag.color.ink, icon,
        line = if (chosen) Palette.Ink else Color.Transparent, lineWidth = 2, onClick = onClick,
    )

@Composable
fun FieldLabel(text: String) = Text(
    text, Modifier.padding(top = 14.dp, bottom = 5.dp),
    style = MaterialTheme.typography.bodySmall, color = Palette.Gray,
)

private val FieldShape = RoundedCornerShape(9.dp)

fun Modifier.fieldBox() = fillMaxWidth()
    .clip(FieldShape)
    .background(Palette.Field)
    .border(1.dp, Palette.FieldLine, FieldShape)

@Composable
fun InputField(
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hint: String = "",
    action: ImeAction = ImeAction.Done,
) {
    BasicTextField(
        value, onValue, modifier.fieldBox(), enabled,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) Palette.Ink else Palette.Gray),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = action),
        singleLine = true,
        cursorBrush = SolidColor(Palette.Ink),
        decorationBox = { field ->
            Box(Modifier.padding(12.dp)) {
                if (value.isEmpty()) Text(hint, color = Palette.Gray)
                field()
            }
        },
    )
}

@Composable
fun LinkAction(@DrawableRes icon: Int, text: String, onClick: () -> Unit) = Row(
    Modifier.clickable(onClick = onClick).heightIn(min = 48.dp).padding(end = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(painterResource(icon), null, Modifier.size(22.dp))
    Text(text, style = MaterialTheme.typography.labelLarge)
}

package com.neckfors.alert

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Dark = Color(0xFF16171B)
val Red = Color(0xFFC62828)
val DeepRed = Color(0xFF7F1111)
val Green = Color(0xFF2E7D32)
val Blue = Color(0xFF0D47A1)
val Grey = Color(0xFF33353D)
val Panel = Color(0xFF24252C)
val Good = Color(0xFF81C784)
val Bad = Color(0xFFFF8A80)
val Waiting = Color(0xFFFFB74D)
val Muted = Color(0xFFC4C4CC)

@Composable
fun Page(background: Color = Dark, content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFFB4AB))) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier.fillMaxSize().background(background).safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

/** The scrolling middle of a page; what follows it stays at the bottom. */
@Composable
fun ColumnScope.Body(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    content = content,
)

@Composable
fun BigButton(
    text: String, color: Color = Grey, textColor: Color = Color.White,
    modifier: Modifier = Modifier.fillMaxWidth(), height: Int = 56, size: Int = 18, onClick: () -> Unit,
) {
    Button(
        onClick,
        modifier.heightIn(min = height.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
        border = if (color == Color.Transparent) BorderStroke(2.dp, Color.White) else null,
    ) {
        Text(text, fontSize = size.sp, lineHeight = (size * 1.2).sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun Title(text: String, size: Int = 24, color: Color = Color.White) = Text(
    text, color = color, fontSize = size.sp, lineHeight = (size * 1.2).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
)

@Composable
fun Note(text: String, color: Color = Muted) = Text(text, fontSize = 14.sp, color = color, textAlign = TextAlign.Center)

@Composable
fun Section(text: String) = Text(
    text.uppercase(), Modifier.fillMaxWidth().padding(top = 8.dp), color = Color(0xFF8AB4F8), fontSize = 12.sp, fontWeight = FontWeight.Bold,
)

@Composable
fun Line(
    label: String, sub: String = "", value: String = "", valueColor: Color = Muted, subColor: Color = Muted,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    var m = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) Box(Modifier.padding(end = 12.dp)) { leading() }
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, color = subColor)
        }
        if (value.isNotEmpty()) Text(value, Modifier.padding(start = 8.dp), color = valueColor, fontSize = 14.sp, textAlign = TextAlign.End)
    }
}

@Composable
fun Toggle(label: String, on: Boolean, sub: String = "", leading: (@Composable () -> Unit)? = null, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).clickable { change(!on) }
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Box(Modifier.padding(end = 12.dp)) { leading() }
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, color = Muted)
        }
        Switch(on, change)
    }
}

/** A row that opens a list of choices. */
@Composable
fun <T> Choice(label: String, current: T, options: List<Pair<T, String>>, sub: String = "", pick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Line(label, sub, (options.firstOrNull { it.first == current }?.second ?: "$current") + " ›") { open = true }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {},
            title = { Text(label) },
            text = {
                Column {
                    options.forEach { (value, name) ->
                        TextButton({ open = false; pick(value) }, Modifier.fillMaxWidth()) {
                            Text(name, fontSize = 18.sp)
                        }
                    }
                }
            },
        )
    }
}

@Composable
fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
)

/** Asks for one line of text. */
@Composable
fun Ask(title: String, initial: String = "", done: (String?) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { done(null) },
        confirmButton = { TextButton({ done(text.trim().ifEmpty { null }) }) { Text("OK") } },
        dismissButton = { TextButton({ done(null) }) { Text(t("Cancel", "Avbryt")) } },
        title = { Text(title) },
        text = { Field("", text) { text = it } },
    )
}

private fun Context.view(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        android.widget.Toast.makeText(this, t("No app can open this", "Ingen app kan öppna detta"), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Opens the dialer with the number filled in; no call permission needed. */
fun dial(c: Context, number: String) = c.view(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

fun openUrl(c: Context, url: String) = c.view(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

fun directions(c: Context, p: Pos) =
    openUrl(c, "https://www.google.com/maps/dir/?api=1&destination=${p.lat},${p.lon}")

fun ago(time: Long, now: Long): String {
    val s = ((now - time) / 1000).coerceAtLeast(0)
    return if (s < 90) "$s s" else "${s / 60} min"
}

package com.neckfors.storealert

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Dark = Color(0xFF16171B)
val Red = Color(0xFFC62828)
val DeepRed = Color(0xFFB71C1C)
val Orange = Color(0xFFBF5300)
val Green = Color(0xFF2E7D32)
val Grey = Color(0xFF33353D)

@Composable
fun Page(background: Color = Dark, content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFFB4AB))) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier.fillMaxSize().background(background).safeDrawingPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

@Composable
fun BigButton(text: String, color: Color = Grey, textColor: Color = Color.White, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().heightIn(min = 72.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
        border = if (color == Color.Transparent) BorderStroke(2.dp, Color.White) else null,
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun Title(text: String, size: Int = 24) =
    Text(text, fontSize = size.sp, lineHeight = (size * 1.2).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
fun Note(text: String) = Text(text, fontSize = 15.sp, color = Color(0xFFE0E0E6), textAlign = TextAlign.Center)

/** Opens the dialer with the number filled in; no call permission needed. */
fun dial(context: Context) {
    context.startActivity(
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", Store(context).number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

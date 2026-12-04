package com.neckfors.alert

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Raised when contacts access changes, so that photos are looked up again. */
val contactAccess = mutableIntStateOf(0)

fun maySeeContacts(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

/** The photo of the phone contact with this number, or null. */
fun contactPhoto(c: Context, number: String): Bitmap? {
    if (number.isEmpty() || !maySeeContacts(c)) return null
    return try {
        val lookup = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val photo = c.contentResolver.query(lookup, arrayOf(PhoneLookup.PHOTO_URI), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: return null
        c.contentResolver.openInputStream(Uri.parse(photo))?.use(BitmapFactory::decodeStream)
    } catch (e: Exception) {
        null
    }
}

/** The contact's photo in a circle, or their first letter when there is none. */
@Composable
fun Avatar(number: String, name: String, size: Int = 40) {
    val c = LocalContext.current
    val photo = remember(number, contactAccess.intValue) { contactPhoto(c, number)?.asImageBitmap() }
    val shape = Modifier.size(size.dp).clip(CircleShape)
    if (photo != null) {
        Image(photo, null, shape, contentScale = ContentScale.Crop)
    } else {
        Box(shape.background(Color(0xFF5C6070)), contentAlignment = Alignment.Center) {
            Text(
                name.firstOrNull(Char::isLetter)?.uppercase() ?: "#",
                color = Color.White, fontSize = (size * 0.45).sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

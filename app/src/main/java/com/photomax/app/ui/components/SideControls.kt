package com.photomax.app.ui.components

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore.MediaColumns
import android.util.Size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.photomax.app.R
import com.photomax.app.camera.Lens
import com.photomax.app.ui.theme.Chalk
import com.photomax.app.ui.theme.Pewter
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class Thumbnail(val uri: String, val image: ImageBitmap)

/** Miniatura de la última foto; al tocarla se abre. Vacía mientras no haya foto. */
@Composable
internal fun LastPhotoButton(photo: Thumbnail?, onOpen: (uri: String) -> Unit, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = photo,
        modifier = modifier.size(RoundButtonSize),
        transitionSpec = { fadeIn() + scaleIn(initialScale = 0.6f) togetherWith fadeOut() },
        contentKey = { it?.uri },
        label = "miniatura",
    ) { shown ->
        if (shown != null) {
            Image(
                bitmap = shown.image,
                contentDescription = stringResource(R.string.open_last_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onOpen(shown.uri) }
                    // Sin borde, una foto nocturna se pierde en el fondo negro.
                    .border(1.5.dp, Chalk.copy(alpha = 0.7f), CircleShape),
            )
        }
    }
}

/** Carga la miniatura de [uri]: `null` si no hay foto, si aún carga la primera o si ya la borraron. */
@Composable
internal fun rememberThumbnail(uri: String?): Thumbnail? {
    val resolver = LocalContext.current.contentResolver
    val lifecycleOwner = LocalLifecycleOwner.current
    val sizePx = with(LocalDensity.current) { RoundButtonSize.roundToPx() }
    var thumbnail by remember { mutableStateOf<Thumbnail?>(null) }
    LaunchedEffect(uri, sizePx, lifecycleOwner) {
        // Se repite al volver a la app, porque desde la galería se pudo borrar la foto.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            thumbnail = uri?.let { resolver.readThumbnail(it, sizePx) }
        }
    }
    return thumbnail
}

private suspend fun ContentResolver.readThumbnail(uri: String, sizePx: Int): Thumbnail? = withContext(Dispatchers.IO) {
    try {
        val photo = uri.toUri()
        val image = loadThumbnail(photo, Size(sizePx, sizePx), null)
        Thumbnail(uri, image.turned(missingTurn(photo, image)).asImageBitmap())
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        // Así responde MediaStore cuando la foto ya no existe.
        null
    }
}

/** Android endereza la miniatura de un JPEG, pero la de un DNG la entrega como la vio el sensor: casi siempre acostada. */
private fun ContentResolver.missingTurn(photo: Uri, thumbnail: Bitmap): Int {
    if (getType(photo) == "image/jpeg") return 0
    val turn = query(photo, arrayOf(MediaColumns.ORIENTATION), null, null, null)?.use {
        if (it.moveToFirst()) it.getInt(0) else 0
    } ?: 0
    // Por si algún celular sí la endereza: una foto vertical ya sería más alta que ancha.
    val isAlreadyUpright = turn % 180 != 0 && thumbnail.height > thumbnail.width
    return if (isAlreadyUpright) 0 else turn
}

private fun Bitmap.turned(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val turn = Matrix().apply { setRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, turn, true)
}

/** Pasa de la cámara trasera a la frontal y de vuelta. */
@Composable
internal fun LensSwitchButton(lens: Lens, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (lens == Lens.BACK) 0f else 180f, label = "giro")
    val tint by animateColorAsState(if (enabled) Chalk else Pewter, label = "color")
    val description = stringResource(if (lens == Lens.BACK) R.string.switch_to_front else R.string.switch_to_back)
    RoundButton(onClick, description, modifier, enabled) {
        Icon(
            painter = painterResource(R.drawable.ic_switch_camera),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp).rotate(turn),
        )
    }
}

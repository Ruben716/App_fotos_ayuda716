package com.photomax.app.ui.components

import android.content.ContentResolver
import android.util.Size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.photomax.app.ui.theme.Graphite
import com.photomax.app.ui.theme.Paper
import com.photomax.app.ui.theme.Steel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SideControlSize = 56.dp
private val SideControlShape = RoundedCornerShape(12.dp)

internal class Thumbnail(val uri: String, val image: ImageBitmap)

/** Miniatura de la última foto; al tocarla se abre. Vacía mientras no haya foto. */
@Composable
internal fun LastPhotoButton(photo: Thumbnail?, onOpen: (uri: String) -> Unit, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = photo,
        modifier = modifier.size(SideControlSize),
        transitionSpec = { fadeIn() + scaleIn(initialScale = 0.7f) togetherWith fadeOut() },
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
                    .clip(SideControlShape)
                    .clickable(role = Role.Button) { onOpen(shown.uri) }
                    // Sin borde, una foto nocturna se pierde en el fondo negro.
                    .border(1.dp, Steel, SideControlShape),
            )
        }
    }
}

/** Carga la miniatura de [uri]: `null` si no hay foto, si aún carga la primera o si ya la borraron. */
@Composable
internal fun rememberThumbnail(uri: String?): Thumbnail? {
    val resolver = LocalContext.current.contentResolver
    val lifecycleOwner = LocalLifecycleOwner.current
    val sizePx = with(LocalDensity.current) { SideControlSize.roundToPx() }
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
        Thumbnail(uri, loadThumbnail(uri.toUri(), Size(sizePx, sizePx), null).asImageBitmap())
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        // Así responde MediaStore cuando la foto ya no existe.
        null
    }
}

/** Pasa de la cámara trasera a la frontal y de vuelta. */
@Composable
internal fun LensSwitchButton(lens: Lens, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (lens == Lens.BACK) 0f else 180f, label = "giro")
    val tint by animateColorAsState(if (enabled) Paper else Steel, label = "color")
    Box(
        modifier = modifier
            .size(SideControlSize)
            .clip(SideControlShape)
            .background(Graphite)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_switch_camera),
            contentDescription = stringResource(
                if (lens == Lens.BACK) R.string.switch_to_front else R.string.switch_to_back,
            ),
            tint = tint,
            modifier = Modifier.size(32.dp).rotate(turn),
        )
    }
}

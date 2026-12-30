package com.photomax.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.photomax.app.R
import com.photomax.app.camera.PhotoFormat
import com.photomax.app.ui.theme.Chalk

/** Elige con qué formato se guardan las fotos. */
@Composable
internal fun FormatMenu(
    format: PhotoFormat,
    formats: Set<PhotoFormat>,
    onChoose: (PhotoFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        RoundButton(
            onClick = { isOpen = true },
            description = stringResource(R.string.format_button, stringResource(format.label)),
        ) {
            // El círculo no crece, así que esta sigla tampoco.
            val density = LocalDensity.current
            Text(
                text = stringResource(format.badge),
                color = Chalk,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = (if (format == PhotoFormat.RAW_JPEG) 11.sp else 13.5.sp) / density.fontScale,
                    lineHeight = 12.sp / density.fontScale,
                    letterSpacing = 0.sp,
                ),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        FloatingMenu(isOpen, onDismiss = { isOpen = false }, alignment = Alignment.Start) {
            Column(Modifier.selectableGroup()) {
                for (option in PhotoFormat.entries.filter { it in formats }) {
                    MenuRow(
                        title = stringResource(option.label),
                        detail = stringResource(option.detail),
                        modifier = Modifier.selectable(option == format, role = Role.RadioButton) {
                            onChoose(option)
                            isOpen = false
                        },
                        trailing = {
                            if (option == format) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Chalk)
                            }
                        },
                    )
                }
            }
        }
    }
}

@get:StringRes
private val PhotoFormat.badge: Int
    get() = when (this) {
        PhotoFormat.JPEG -> R.string.format_jpeg_badge
        PhotoFormat.RAW -> R.string.format_raw_badge
        PhotoFormat.RAW_JPEG -> R.string.format_raw_jpeg_badge
    }

@get:StringRes
private val PhotoFormat.label: Int
    get() = when (this) {
        PhotoFormat.JPEG -> R.string.format_jpeg
        PhotoFormat.RAW -> R.string.format_raw
        PhotoFormat.RAW_JPEG -> R.string.format_raw_jpeg
    }

@get:StringRes
private val PhotoFormat.detail: Int
    get() = when (this) {
        PhotoFormat.JPEG -> R.string.format_jpeg_detail
        PhotoFormat.RAW -> R.string.format_raw_detail
        PhotoFormat.RAW_JPEG -> R.string.format_raw_jpeg_detail
    }

package com.appletv.clone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.appletv.clone.data.StreamVariant

private val SheetBg = Color(0xFF121214)
private val CardSurface = Color(0xFF1C1C1E)
private val AccentBlue = Color(0xFF0A84FF)
private val AccentLight = Color(0xFF64B5FF)
private val AccentDim = Color(0xFF0A2442)
private val WarningAmber = Color(0xFFFFD60A)
private val FileNameGray = Color(0xFFA1A1A8)

/**
 * Exact integration of StreamingDownloads FormatSelectionScreen.kt:
 * Bottom sheet with drag handle, compact poster header, grouped LazyColumn
 * displaying one row per Telegram file with exact filename + quality/codec/size,
 * and sticky bottom "Download <quality> · <size>" pill CTA.
 */
@Composable
fun DownloadQualitySheet(
    title: String,
    variants: List<StreamVariant>,
    onSelect: (StreamVariant) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String = "",
    posterUrl: String? = null,
    durationBadge: String = "",
) {
    val uniqueVariants = remember(variants) {
        variants.distinctBy { it.fileName.ifBlank { "${it.quality}|${it.fileSize}" }.lowercase() }
    }
    if (uniqueVariants.isEmpty()) return
    var selected by remember(uniqueVariants) { mutableStateOf(uniqueVariants.first()) }
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onDismiss),
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.75f)
                        .blur(30.dp)
                        .alpha(0.38f),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(SheetBg)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), sheetShape)
                    .clickable(enabled = false) {}
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF48484A)),
                )

                // Header row: 46x64 poster + title + duration/file count + Close button
                Row(
                    modifier = Modifier.padding(top = 14.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardSurface),
                    ) {
                        if (!posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = "$title poster",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val countLabel = "${uniqueVariants.size} ${if (uniqueVariants.size == 1) "file" else "files"}"
                        val sub = listOfNotNull(
                            durationBadge.takeIf { it.isNotBlank() },
                            countLabel,
                        ).joinToString(" · ")
                        Text(
                            text = sub,
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 13.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .applePressScale()
                            .clip(CircleShape)
                            .background(Color(0xFF2C2C2E))
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .semantics { contentDescription = "Close" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Grouped file list card
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardSurface)
                        .selectableGroup(),
                ) {
                    itemsIndexed(uniqueVariants) { index, file ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color(0x14FFFFFF)),
                            )
                        }
                        FileRow(
                            file = file,
                            selected = file.streamUrl == selected.streamUrl,
                            onSelect = { selected = file },
                        )
                    }
                }

                // Sticky bottom Download pill CTA
                val sizePart = if (selected.fileSizeLabel.isNotBlank()) " · ${selected.fileSizeLabel}" else ""
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .height(54.dp)
                        .applePressScale()
                        .clip(CircleShape)
                        .background(AccentBlue)
                        .clickable(role = Role.Button) { onSelect(selected) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Download ${selected.quality}$sizePart",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FileRow(
    file: StreamVariant,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) AccentDim else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
                .border(
                    width = if (selected) 7.dp else 2.dp,
                    color = if (selected) AccentLight else Color(0xFF636366),
                    shape = CircleShape,
                ),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = file.quality,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (file.fileSizeLabel.isNotBlank()) {
                    Text(
                        text = file.fileSizeLabel,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (file.codec.isNotBlank()) {
                Text(
                    text = file.codec,
                    color = AccentLight,
                    fontSize = 13.sp,
                )
            }
            if (file.fileName.isNotBlank()) {
                Text(
                    text = file.fileName,
                    color = FileNameGray,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
            if (file.codec.contains("AV1", ignoreCase = true) || file.fileName.contains("AV1", ignoreCase = true)) {
                Text(
                    text = "May not play on older phones",
                    color = WarningAmber,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

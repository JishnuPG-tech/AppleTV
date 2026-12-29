package com.appletv.clone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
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
private val AccentButton = Color(0xFF0071E3)
private val AccentDim = Color(0xFF0D1A2B)
private val Divider = Color(0xFF2C2C2E)
private val FileNameBg = Color(0xFF0B0B0D)
private val WarningAmber = Color(0xFFD96B27)
private val FileNameGray = Color(0xFFC7C7CC)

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
    backdropUrl: String? = null,
) {
    val uniqueVariants = remember(variants) {
        variants.distinctBy { it.fileName.ifBlank { "${it.quality}|${it.fileSize}" }.lowercase() }
    }
    if (uniqueVariants.isEmpty()) return
    var selected by remember(uniqueVariants) { mutableStateOf(uniqueVariants.first()) }
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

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
            val backdrop = backdropUrl?.takeIf { it.isNotBlank() } ?: posterUrl
            if (!backdrop.isNullOrBlank()) {
                AsyncImage(
                    model = backdrop,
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
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF48484A)),
                )

                // Header row: 46x64 poster + title + duration/file count + Close button
                Row(
                    modifier = Modifier.padding(top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 64.dp)
                            .clip(RoundedCornerShape(8.dp))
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
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val countLabel = "${uniqueVariants.size} ${if (uniqueVariants.size == 1) "file" else "files"}"
                        val year = Regex("""\b(19|20)\d{2}\b""").find(subtitle)?.value
                        val sub = listOfNotNull(
                            year?.takeUnless { durationBadge.contains(it) },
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
                            .size(44.dp)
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

                Text(
                    "Choose quality",
                    color = Color(0xFFAEAEB2),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

                // One card per Telegram file; scrolls when there are many
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uniqueVariants) { file ->
                        FileCard(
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
                        .padding(top = 14.dp)
                        .height(52.dp)
                        .applePressScale()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AccentButton)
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileCard(
    file: StreamVariant,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) AccentDim else CardSurface)
            .border(1.5.dp, if (selected) AccentBlue else Divider, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color.Transparent)
                    .border(
                        width = if (selected) 6.dp else 2.dp,
                        color = if (selected) AccentBlue else Color(0xFF8E8E93),
                        shape = CircleShape,
                    ),
            )
            Text(
                text = file.quality,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (file.fileSizeLabel.isNotBlank()) {
                Text(file.fileSizeLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        val tags = file.codec.split(" · ").filter { it.isNotBlank() }
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    Text(
                        tag,
                        color = Color(0xFFE5E5EA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Divider)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // No maxLines: the complete Telegram file name must always be visible.
        if (file.fileName.isNotBlank()) {
            Text(
                text = file.fileName,
                color = FileNameGray,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(FileNameBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        if (file.codec.contains("AV1", ignoreCase = true) || file.fileName.contains("AV1", ignoreCase = true)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(14.dp))
                Text("May not play on older phones", color = WarningAmber, fontSize = 12.sp)
            }
        }
    }
}

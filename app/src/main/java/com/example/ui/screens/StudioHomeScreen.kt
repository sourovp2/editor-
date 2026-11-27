package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.EphemeralStatusBanner
import com.example.ui.components.ModePillBadge
import com.example.ui.icons.StudioIconBadge
import com.example.ui.icons.StudioIconBadgeSize
import com.example.ui.icons.StudioIcons
import com.example.viewmodel.AiOperationType
import com.example.viewmodel.LocalToolId
import com.example.viewmodel.WorkspaceUiState

@Composable
fun StudioHomeScreen(
    uiState: WorkspaceUiState,
    onOpenLocalTool: (LocalToolId) -> Unit,
    onOpenPhotoStudio: () -> Unit,
    onOpenVideoStudio: () -> Unit,
    onOpenAiOperation: (AiOperationType) -> Unit,
    onShredWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            HeroPrivacyBanner()
        }

        item {
            EphemeralStatusBanner(
                fileCount = uiState.workspaceFileCount,
                totalBytes = uiState.workspaceTotalBytes,
                secondsRemaining = uiState.secondsUntilAutoWipe,
                retentionMinutes = uiState.retentionMinutes,
                onShredClick = onShredWorkspace
            )
        }

        // Major Workspace B: PixelForge Photo Studio Navigation Card
        item {
            PixelForgeStudioNavigationCard(onOpenPhotoStudio = onOpenPhotoStudio)
        }

        // Major Workspace C: PixelForge Video Studio Navigation Card
        item {
            PixelForgeVideoStudioNavigationCard(onOpenVideoStudio = onOpenVideoStudio)
        }

        // Major Workspace A: 100% On-Device PDF Studio
        item {
            SectionHeader(
                title = "PDF Studio Tools",
                subtitle = "Runs locally with zero network traffic. Files never leave your phone.",
                isCloudAi = false
            )
        }

        item {
            val tools = LocalToolId.entries
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tools.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { tool ->
                            LocalToolGridCard(
                                tool = tool,
                                icon = iconForLocalTool(tool),
                                onClick = { onOpenLocalTool(tool) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("home_tool_${tool.name.lowercase()}")
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Section 2: Optional Explicit-Consent Smart AI Lab
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Optional Smart AI Lab",
                subtitle = "Explicit consent prompt required before sending any content over HTTPS. Zero history saved.",
                isCloudAi = true
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AiOperationType.entries.forEach { op ->
                    AiOperationLauncherRow(
                        operation = op,
                        icon = iconForAiOperation(op),
                        onClick = { onOpenAiOperation(op) },
                        modifier = Modifier.testTag("home_ai_${op.name.lowercase()}")
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HeroPrivacyBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(MaterialTheme.shapes.large)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_privacy_studio_banner),
            contentDescription = stringResource(id = R.string.cd_privacy_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x88111821),
                            Color(0xDD111821)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = Color(0x334EDBA9),
                contentColor = Color(0xFFAEF6DA),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color(0x664EDBA9))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "PRIVACY-FIRST ARCHITECTURE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Smart Editing Tools",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Three independent offline-first workspaces: PDF Studio, PixelForge Photo Studio, and PixelForge Video Studio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD8E0E8),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroMicroBadge("PDF Studio")
                    HeroMicroBadge("Photo Studio")
                    HeroMicroBadge("Video Studio")
                }
            }
        }
    }
}

@Composable
private fun PixelForgeStudioNavigationCard(onOpenPhotoStudio: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenPhotoStudio)
            .testTag("home_pixelforge_photo_studio_card")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_pixelforge_banner),
                    contentDescription = stringResource(id = R.string.cd_pixelforge_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xDD111824), Color(0x88111824), Color(0x44111824))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioIconBadge(
                        icon = StudioIcons.PhotoStudioBrand,
                        containerColor = Color(0x334EDBA9),
                        iconTint = Color(0xFF4EDBA9),
                        size = StudioIconBadgeSize.Large
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "PIXELFORGE PHOTO STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF4EDBA9),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pro Multi-Layer Photo Editor",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "20 tools, layers & masks, 19 color adjustments, 17 filters, and PDF Studio image bridge — 100% offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFDDE5EE),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Local .pfs projects • PNG, JPG, WEBP, BMP, TIFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onOpenPhotoStudio,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("home_open_photo_editor_btn")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Editor", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun PixelForgeVideoStudioNavigationCard(onOpenVideoStudio: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, Color(0x66C06BFF)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenVideoStudio)
            .testTag("home_pixelforge_video_studio_card")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF1A102B), Color(0xFF2D164A), Color(0xFF161C2E))
                        )
                    )
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioIconBadge(
                        icon = StudioIcons.VideoStudioBrand,
                        containerColor = Color(0x33D977FF),
                        iconTint = Color(0xFFE4A6FF),
                        size = StudioIconBadgeSize.Large
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "PIXELFORGE VIDEO STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE4A6FF),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pro Offline Video Engine",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Smart Proxy Engine (360p/540p/720p), 14-point Pre-Export Quality Inspector, and non-destructive MP4 timeline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFDCD3EE),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Phase 1 Active • Offline Smart Proxy & Quality Check",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onOpenVideoStudio,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC06BFF),
                        contentColor = Color(0xFF150826)
                    ),
                    modifier = Modifier.testTag("home_open_video_studio_btn")
                ) {
                    Text("Open Studio", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun HeroMicroBadge(text: String) {
    Surface(
        color = Color(0x28FFFFFF),
        contentColor = Color.White,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    isCloudAi: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ModePillBadge(isCloudAi = isCloudAi)
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LocalToolGridCard(
    tool: LocalToolId,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioIconBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                size = StudioIconBadgeSize.Medium
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AiOperationLauncherRow(
    operation: AiOperationType,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioIconBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                size = StudioIconBadgeSize.Medium
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = operation.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = operation.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun iconForLocalTool(tool: LocalToolId): ImageVector = when (tool) {
    LocalToolId.EXTRACT_TEXT -> StudioIcons.PdfExtractText
    LocalToolId.PDF_METADATA -> StudioIcons.PdfMetadata
    LocalToolId.SPLIT_PDF -> StudioIcons.PdfSplit
    LocalToolId.MERGE_PDF -> StudioIcons.PdfMerge
    LocalToolId.IMAGES_TO_PDF -> StudioIcons.PdfImagesToPdf
    LocalToolId.PDF_TO_IMAGES -> StudioIcons.PdfToImages
    LocalToolId.COMPRESS_WATERMARK -> StudioIcons.PdfCompress
    LocalToolId.TEXT_TO_PDF -> StudioIcons.PdfTextToPdf
}

private fun iconForAiOperation(op: AiOperationType): ImageVector = when (op) {
    AiOperationType.SUMMARIZE -> StudioIcons.AiSummarize
    AiOperationType.QA -> StudioIcons.AiQa
    AiOperationType.TRANSLATE_REWRITE -> StudioIcons.AiTranslate
    AiOperationType.EXTRACT_CSV -> StudioIcons.AiExtractCsv
}

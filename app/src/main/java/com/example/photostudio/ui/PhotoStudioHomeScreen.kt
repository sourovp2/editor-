package com.example.photostudio.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.photostudio.storage.PhotoProjectEntity
import com.example.ui.icons.StudioIconBadge
import com.example.ui.icons.StudioIconBadgeSize
import com.example.ui.icons.StudioIcons
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhotoStudioHomeScreen(
    photoViewModel: PhotoStudioViewModel,
    onOpenEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by photoViewModel.uiState.collectAsStateWithLifecycle()
    val projects by photoViewModel.savedProjects.collectAsStateWithLifecycle()
    val exifInspection by photoViewModel.exifInspection.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        photoViewModel.refreshCrashRecoveryFlag()
    }

    var showNewCanvasDialog by remember { mutableStateOf(false) }
    var projectToRename by remember { mutableStateOf<PhotoProjectEntity?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoViewModel.openImageUri(uri, onOpened = onOpenEditor)
    }

    val deviceFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) photoViewModel.openImageUri(uri, onOpened = onOpenEditor)
    }

    val pfsImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) photoViewModel.importPfsProjectUri(uri, onOpened = onOpenEditor)
    }

    val exifInspectPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) photoViewModel.inspectPhotoExifUri(uri)
    }

    exifInspection?.let { (sourceUri, report) ->
        PhotoExifScrubberDialog(
            sourceUri = sourceUri,
            report = report,
            onSaveScrubbedCopy = { src, dst -> photoViewModel.scrubExifToUserUri(src, dst) },
            onOpenCleanInEditor = { src -> photoViewModel.openScrubbedPhotoInEditor(src, onOpened = onOpenEditor) },
            onDismiss = { photoViewModel.dismissExifInspector() }
        )
    }

    if (showNewCanvasDialog) {
        NewBlankCanvasDialog(
            onDismiss = { showNewCanvasDialog = false },
            onCreate = { name, w, h, bg ->
                showNewCanvasDialog = false
                photoViewModel.createBlankCanvas(name, w, h, bg, onOpened = onOpenEditor)
            }
        )
    }

    projectToRename?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { projectToRename = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    photoViewModel.renameSavedProject(target.id, draft)
                    projectToRename = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { projectToRename = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            PixelForgeHeroHeader(
                onNewProject = { showNewCanvasDialog = true },
                onOpenImage = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )
        }

        if (uiState.hasCrashRecovery) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_crash_recovery_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unsaved session available",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Restore your previous multi-layer canvas from local autosave.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(onClick = { photoViewModel.discardCrashRecovery() }) {
                            Text("Discard")
                        }
                        Button(onClick = { photoViewModel.restoreCrashRecovery(onOpened = onOpenEditor) }) {
                            Text("Restore")
                        }
                    }
                }
            }
        }

        // Quick Actions Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Quick Start",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioQuickActionTile(
                        title = "Blank Canvas",
                        subtitle = "Custom size & alpha",
                        icon = StudioIcons.PhotoBlankCanvas,
                        onClick = { showNewCanvasDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("photo_action_blank_canvas")
                    )
                    StudioQuickActionTile(
                        title = "Open Photo",
                        subtitle = "Gallery picker",
                        icon = StudioIcons.PhotoGallery,
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("photo_action_open_photo")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioQuickActionTile(
                        title = "Import File",
                        subtitle = "PNG, JPG, WEBP, SVG, TIFF",
                        icon = StudioIcons.PhotoImportFile,
                        onClick = {
                            deviceFilePicker.launch(
                                arrayOf("image/jpeg", "image/png", "image/webp", "image/bmp", "image/tiff", "image/svg+xml", "image/*")
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("photo_action_import_device")
                    )
                    StudioQuickActionTile(
                        title = "Import .pfs",
                        subtitle = "Editable layer project",
                        icon = StudioIcons.PhotoImportPfs,
                        onClick = { pfsImportPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("photo_action_import_pfs")
                    )
                }
                StudioQuickActionTile(
                    title = "EXIF Privacy Inspector & GPS Scrubber",
                    subtitle = "Check hidden camera/GPS tags & save a metadata-free copy",
                    icon = StudioIcons.PhotoExifShield,
                    onClick = { exifInspectPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_action_exif_scrubber")
                )
            }
        }

        // Photo Templates Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Photo Templates",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Multi-layer ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(DefaultPhotoTemplates, key = { it.id }) { tpl ->
                        TemplateCard(
                            template = tpl,
                            onClick = { photoViewModel.createFromTemplate(tpl, onOpened = onOpenEditor) }
                        )
                    }
                }
            }
        }

        // Recent Projects & Saved Designs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Projects & Saved Designs",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${projects.size} local",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (projects.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No saved Photo Studio designs yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Start a blank canvas, open any photo, or pick a template above. All projects stay 100% offline on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(projects.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { entity ->
                        SavedProjectCard(
                            project = entity,
                            onOpen = { photoViewModel.openSavedProject(entity.id, onOpened = onOpenEditor) },
                            onRename = { projectToRename = entity },
                            onDuplicate = { photoViewModel.duplicateSavedProject(entity.id) },
                            onDelete = { photoViewModel.deleteSavedProject(entity.id) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PixelForgeHeroHeader(
    onNewProject: () -> Unit,
    onOpenImage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(198.dp)
            .clip(MaterialTheme.shapes.large)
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
                    Brush.verticalGradient(
                        listOf(Color(0x66101522), Color(0xE0101522))
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = Color(0x334EDBA9),
                contentColor = Color(0xFFAEF6DA),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color(0x664EDBA9))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text(
                        text = "100% OFFLINE • MULTI-LAYER ENGINE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PixelForge Photo Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Layers, masks, 20 pro tools, 19 color adjustments, 17 filters, and editable .pfs archives.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFDDE4EE),
                    maxLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onNewProject,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4EDBA9),
                            contentColor = Color(0xFF0E1A22)
                        ),
                        modifier = Modifier.testTag("photo_hero_new_project_btn")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Project", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onOpenImage,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.testTag("photo_hero_open_image_btn")
                    ) {
                        Icon(StudioIcons.PhotoGallery, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Image", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioQuickActionTile(
    title: String,
    subtitle: String,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioIconBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                size = StudioIconBadgeSize.Medium
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: PhotoTemplate,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(152.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("photo_template_${template.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(template.bgStartColor), Color(template.bgEndColor))
                        )
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = template.headline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (template.id == "a4_poster") Color(0xFF18222F) else Color.White,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = Color(template.accentColor),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = template.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF0E1821),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "4 editable layers",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SavedProjectCard(
    project: PhotoProjectEntity,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val thumbBitmap = remember(project.thumbnailPath, project.updatedAtMillis) {
        val f = File(project.thumbnailPath)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }
    val dateStr = remember(project.updatedAtMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.updatedAtMillis))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpen)
            .testTag("photo_project_card_${project.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Surface(
                    color = Color(0xBB111821),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "${project.width}×${project.height} • ${project.layerCount}L",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Project options", modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                            onClick = { menuOpen = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            onClick = { menuOpen = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NewBlankCanvasDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Int, Int, Int?) -> Unit
) {
    var name by remember { mutableStateOf("Untitled Canvas") }
    var widthStr by remember { mutableStateOf("1080") }
    var heightStr by remember { mutableStateOf("1080") }
    var bgMode by remember { mutableStateOf(0) } // 0 = White, 1 = Dark, 2 = Transparent

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Blank Canvas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Width (px)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Height (px)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1080²" to (1080 to 1080), "HD 16:9" to (1280 to 720), "A4" to (1240 to 1754)).forEach { (lbl, dims) ->
                        FilterChip(
                            selected = widthStr == dims.first.toString() && heightStr == dims.second.toString(),
                            onClick = { widthStr = dims.first.toString(); heightStr = dims.second.toString() },
                            label = { Text(lbl) }
                        )
                    }
                }
                Text("Background Fill", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = bgMode == 0, onClick = { bgMode = 0 }, label = { Text("White") })
                    FilterChip(selected = bgMode == 1, onClick = { bgMode = 1 }, label = { Text("Dark") })
                    FilterChip(selected = bgMode == 2, onClick = { bgMode = 2 }, label = { Text("Transparent") })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = widthStr.toIntOrNull()?.coerceIn(64, 3840) ?: 1080
                    val h = heightStr.toIntOrNull()?.coerceIn(64, 3840) ?: 1080
                    val bgColor = when (bgMode) {
                        0 -> android.graphics.Color.WHITE
                        1 -> 0xFF18222F.toInt()
                        else -> null
                    }
                    onCreate(name, w, h, bgColor)
                },
                modifier = Modifier.testTag("confirm_new_canvas_btn")
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

package com.example.videostudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videostudio.model.CanvasBackgroundStyle
import com.example.videostudio.model.ColorCanvasConfig
import com.example.videostudio.model.ColorCanvasPreset
import com.example.videostudio.model.ColorCanvasPresets
import com.example.videostudio.model.VideoClip
import kotlin.math.roundToLong

private val CustomCanvasSwatchColors: List<Pair<String, Int>> = listOf(
    "Black" to 0xFF000000.toInt(),
    "Midnight" to 0xFF0F172A.toInt(),
    "White" to 0xFFFFFFFF.toInt(),
    "Crimson" to 0xFFE11D48.toInt(),
    "Orange" to 0xFFF97316.toInt(),
    "Gold" to 0xFFF59E0B.toInt(),
    "Chroma" to 0xFF00D64F.toInt(),
    "Emerald" to 0xFF10B981.toInt(),
    "Cyan" to 0xFF06B6D4.toInt(),
    "Cobalt" to 0xFF2563EB.toInt(),
    "Indigo" to 0xFF4F46E5.toInt(),
    "Violet" to 0xFF7C3AED.toInt(),
    "Magenta" to 0xFFD946EF.toInt(),
    "Pink" to 0xFFEC4899.toInt()
)

private val QuickDurationsSec = listOf(3, 5, 10, 15, 30, 60)

/**
 * KineMaster / Filmora-style Blank Screen, Black Screen & Multi-Color Gradient Generator Tray.
 * Lets users build full status, lyrics, intro, or quote videos without uploading any video clip.
 */
@Composable
fun ColorCanvasProTray(
    selectedClip: VideoClip?,
    onAddColorCanvas: (config: ColorCanvasConfig, label: String, durationMs: Long) -> Unit,
    onUpdateSelectedColorCanvas: (clipId: String, config: ColorCanvasConfig, label: String, durationMs: Long) -> Unit
) {
    val editingExistingCanvas = selectedClip?.isColorCanvas == true && selectedClip.colorCanvas != null
    var draftConfig by remember(selectedClip?.id) {
        mutableStateOf(selectedClip?.colorCanvas ?: ColorCanvasPresets.ALL.first().config)
    }
    var draftLabel by remember(selectedClip?.id) {
        mutableStateOf(
            if (editingExistingCanvas) selectedClip?.displayName ?: "Color Screen"
            else "Black Screen"
        )
    }
    var durationSec by remember(selectedClip?.id) {
        mutableFloatStateOf(
            if (editingExistingCanvas) ((selectedClip?.durationMs ?: 10_000L) / 1000f).coerceIn(1f, 120f)
            else 10f
        )
    }

    LaunchedEffect(selectedClip?.id, selectedClip?.colorCanvas) {
        if (selectedClip?.isColorCanvas == true && selectedClip.colorCanvas != null) {
            draftConfig = selectedClip.colorCanvas
            draftLabel = selectedClip.displayName
            durationSec = (selectedClip.durationMs / 1000f).coerceIn(1f, 120f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 1-Tap Quick Black Screen Studio Hero Strip
        Surface(
            color = Color(0xFF151C2B),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFF28354D)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Quick Blank / Black Screen (No Video Needed)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 30).forEach { sec ->
                        Surface(
                            onClick = {
                                val blackCfg = ColorCanvasPresets.ALL.first().config
                                onAddColorCanvas(blackCfg, "Black Screen", sec * 1000L)
                            },
                            color = Color.Black,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFF3D4B66)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_black_screen_${sec}s")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = Color(0xFFFF3B5C),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Black ${sec}s",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Solid & Multi-Color Preset Gallery (14 KineMaster / Filmora Presets)
        Text(
            text = "Solid & Multi-Color Screen Presets",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF9EAAC2)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ColorCanvasPresets.ALL.forEach { preset ->
                val isSelected = draftConfig == preset.config
                ColorCanvasPresetTile(
                    preset = preset,
                    selected = isSelected,
                    onClick = {
                        draftConfig = preset.config
                        draftLabel = preset.label
                        if (editingExistingCanvas && selectedClip != null) {
                            onUpdateSelectedColorCanvas(
                                selectedClip.id,
                                preset.config,
                                preset.label,
                                (durationSec * 1000f).roundToLong()
                            )
                        }
                    }
                )
            }
        }

        // 3. Background Mode Selector (Solid / Linear Multi / Radial Glow / Animated RGB)
        Text(
            text = "Background Style",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF9EAAC2)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CanvasBackgroundStyle.entries.forEach { style ->
                val active = draftConfig.style == style
                DarkPillChip(
                    label = style.label,
                    selected = active,
                    onClick = {
                        val updated = draftConfig.copy(style = style)
                        draftConfig = updated
                        draftLabel = if (style == CanvasBackgroundStyle.SOLID && updated.primaryColorArgb == 0xFF000000.toInt()) {
                            "Black Screen"
                        } else {
                            style.label
                        }
                        if (editingExistingCanvas && selectedClip != null) {
                            onUpdateSelectedColorCanvas(
                                selectedClip.id,
                                updated,
                                draftLabel,
                                (durationSec * 1000f).roundToLong()
                            )
                        }
                    }
                )
            }
        }

        // 4. Custom Color Swatches (Color 1 always; Color 2 & Color 3 for Multi-Color Gradients)
        ColorSwatchPickerRow(
            title = if (draftConfig.style == CanvasBackgroundStyle.SOLID) "Screen Color" else "Color 1 (Start / Center)",
            selectedArgb = draftConfig.primaryColorArgb,
            onSelect = { argb ->
                val updated = draftConfig.copy(primaryColorArgb = argb)
                draftConfig = updated
                if (editingExistingCanvas && selectedClip != null) {
                    onUpdateSelectedColorCanvas(selectedClip.id, updated, draftLabel, (durationSec * 1000f).roundToLong())
                }
            }
        )

        if (draftConfig.style != CanvasBackgroundStyle.SOLID) {
            ColorSwatchPickerRow(
                title = "Color 2 (Mid Tone)",
                selectedArgb = draftConfig.secondaryColorArgb,
                onSelect = { argb ->
                    val updated = draftConfig.copy(secondaryColorArgb = argb)
                    draftConfig = updated
                    if (editingExistingCanvas && selectedClip != null) {
                        onUpdateSelectedColorCanvas(selectedClip.id, updated, draftLabel, (durationSec * 1000f).roundToLong())
                    }
                }
            )
            ColorSwatchPickerRow(
                title = "Color 3 (End / Edge)",
                selectedArgb = draftConfig.tertiaryColorArgb,
                onSelect = { argb ->
                    val updated = draftConfig.copy(tertiaryColorArgb = argb)
                    draftConfig = updated
                    if (editingExistingCanvas && selectedClip != null) {
                        onUpdateSelectedColorCanvas(selectedClip.id, updated, draftLabel, (durationSec * 1000f).roundToLong())
                    }
                }
            )
        }

        // 5. Screen Duration Selector (1s .. 120s)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Screen Duration",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF9EAAC2)
            )
            Text(
                text = "${durationSec.toInt()}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF38BDF8)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickDurationsSec.forEach { sec ->
                DarkPillChip(
                    label = "${sec}s",
                    selected = durationSec.toInt() == sec,
                    onClick = {
                        durationSec = sec.toFloat()
                        if (editingExistingCanvas && selectedClip != null) {
                            onUpdateSelectedColorCanvas(selectedClip.id, draftConfig, draftLabel, sec * 1000L)
                        }
                    }
                )
            }
        }
        Slider(
            value = durationSec,
            onValueChange = { newVal ->
                durationSec = newVal
            },
            onValueChangeFinished = {
                if (editingExistingCanvas && selectedClip != null) {
                    onUpdateSelectedColorCanvas(
                        selectedClip.id,
                        draftConfig,
                        draftLabel,
                        (durationSec * 1000f).roundToLong()
                    )
                }
            },
            valueRange = 1f..120f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF38BDF8),
                activeTrackColor = Color(0xFF38BDF8),
                inactiveTrackColor = Color(0xFF283247)
            )
        )

        // 6. Live Preview Strip + Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    onAddColorCanvas(draftConfig, draftLabel, (durationSec * 1000f).roundToLong())
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF3B5C),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("add_color_canvas_to_timeline_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Add Screen (${durationSec.toInt()}s)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            if (editingExistingCanvas && selectedClip != null) {
                OutlinedButton(
                    onClick = {
                        onUpdateSelectedColorCanvas(
                            selectedClip.id,
                            draftConfig,
                            draftLabel,
                            (durationSec * 1000f).roundToLong()
                        )
                    },
                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF7DD3FC)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("update_selected_color_canvas_btn")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Update Clip", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ColorCanvasPresetTile(
    preset: ColorCanvasPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cfg = preset.config
    val bgMod = when (cfg.style) {
        CanvasBackgroundStyle.SOLID -> Modifier.background(Color(cfg.primaryColorArgb))
        CanvasBackgroundStyle.RADIAL_GLOW -> Modifier.background(
            Brush.radialGradient(
                listOf(
                    Color(cfg.primaryColorArgb),
                    Color(cfg.secondaryColorArgb),
                    Color(cfg.tertiaryColorArgb)
                )
            )
        )
        else -> Modifier.background(
            Brush.linearGradient(
                listOf(
                    Color(cfg.primaryColorArgb),
                    Color(cfg.secondaryColorArgb),
                    Color(cfg.tertiaryColorArgb)
                )
            )
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick)
            .testTag("color_preset_${preset.id}")
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .then(bgMod)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color(0xFFFFC107) else Color(0xFF36425A),
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.TopEnd
        ) {
            if (cfg.style == CanvasBackgroundStyle.ANIMATED_MULTICOLOR) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Animated",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(3.dp)
                        .size(12.dp)
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFFFFC107),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Text(
            text = preset.label,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFFFFC107) else Color(0xFFC4CEDF),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ColorSwatchPickerRow(
    title: String,
    selectedArgb: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF8C98B2)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CustomCanvasSwatchColors.forEach { (name, argb) ->
                val isSelected = selectedArgb == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFFFFC107) else Color(0xFF475569),
                            shape = CircleShape
                        )
                        .clickable { onSelect(argb) }
                        .testTag("swatch_${title.take(6)}_$name"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = name,
                            tint = if (argb == 0xFFFFFFFF.toInt()) Color.Black else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

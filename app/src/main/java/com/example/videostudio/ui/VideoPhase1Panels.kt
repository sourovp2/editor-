package com.example.videostudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.videostudio.inspector.SmartVideoQualityInspector
import com.example.videostudio.model.PreviewQuality
import com.example.videostudio.model.ProxyResolution
import com.example.videostudio.model.QualityIssueReportItem
import com.example.videostudio.model.QualityRepairKind
import com.example.videostudio.model.QualitySeverity
import com.example.videostudio.model.ThermalStateLevel

@Composable
fun SmartProxyPerformancePanel(
    state: VideoStudioUiState,
    onSelectProxyRes: (ProxyResolution) -> Unit,
    onSelectPreviewQuality: (PreviewQuality) -> Unit,
    onToggleAutoProxy: (Boolean) -> Unit,
    onToggleUseProxyPlayback: (Boolean) -> Unit,
    onToggleUseProxyExport: (Boolean) -> Unit,
    onGenerateProxyForClip: (String, ProxyResolution) -> Unit,
    onGenerateAllProxies: (ProxyResolution) -> Unit,
    onCancelProxyJob: () -> Unit,
    onRefreshMetrics: () -> Unit,
    onClearCaches: () -> Unit
) {
    val project = state.activeProject
    val job = state.proxyJobStatus
    val metrics = state.deviceMetrics

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live RAM / Thermal / Cache Telemetry Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Runtime Telemetry & Thermal Guard",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRefreshMetrics) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device telemetry")
                    }
                }
                if (metrics != null) {
                    Text(
                        text = "RAM Tier: ${metrics.tier.label} • Free RAM: ${metrics.availableRamMb} / ${metrics.totalRamMb} MB",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "JVM Heap: ${metrics.usedHeapMb} / ${metrics.maxHeapMb} MB • Thermal: ${metrics.thermalState.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (metrics.thermalState == ThermalStateLevel.SEVERE || metrics.thermalState == ThermalStateLevel.CRITICAL) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = "Proxy Cache: ${VideoStudioViewModel.formatMb(metrics.proxyCacheBytes)} (${metrics.activeProxyCount} files) • Thumbnails: ${VideoStudioViewModel.formatMb(metrics.thumbnailCacheBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onClearCaches,
                        modifier = Modifier.testTag("proxy_clear_cache_btn")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Proxy & Thumbnail Caches")
                    }
                }
            }
        }

        // 2. Proxy Resolution & Preview Quality Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Proxy Resolution Target", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ProxyResolution.P360, ProxyResolution.P540, ProxyResolution.P720).forEach { res ->
                        FilterChip(
                            selected = project.preferredProxyResolution == res,
                            onClick = { onSelectProxyRes(res) },
                            label = { Text(res.label.substringBefore(' ')) },
                            modifier = Modifier.testTag("proxy_res_${res.name.lowercase()}")
                        )
                    }
                }

                Text("Preview Viewport Quality", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewQuality.entries.forEach { q ->
                        FilterChip(
                            selected = project.previewQuality == q,
                            onClick = { onSelectPreviewQuality(q) },
                            label = { Text(q.label.substringBefore(' ')) }
                        )
                    }
                }

                SettingSwitchRow(
                    title = "Auto-Generate Proxy for High-Res Clips",
                    subtitle = "Automatically creates proxies when footage exceeds device RAM tier threshold.",
                    checked = project.autoProxyEnabled,
                    onCheckedChange = onToggleAutoProxy
                )
                SettingSwitchRow(
                    title = "Use Proxies for Timeline Playback",
                    subtitle = "Keeps scrubbing smooth while preserving full-resolution original links.",
                    checked = project.useProxyForPlayback,
                    onCheckedChange = onToggleUseProxyPlayback
                )
                SettingSwitchRow(
                    title = "Override: Export Using Proxies (Draft Only)",
                    subtitle = "Keep OFF so final MP4 exports always render from original source media.",
                    checked = project.useProxyForExport,
                    onCheckedChange = onToggleUseProxyExport
                )
            }
        }

        // 3. Proxy Generation Progress + Batch Trigger
        if (job.isRunning) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Generating Proxy: ${job.activeClipName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onCancelProxyJob, modifier = Modifier.testTag("proxy_cancel_btn")) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel proxy generation")
                        }
                    }
                    LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
                    Text(job.stageLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        } else if (!job.lastResultMessage.isNullOrBlank()) {
            Text(
                text = job.lastResultMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (job.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }

        Button(
            onClick = { onGenerateAllProxies(project.preferredProxyResolution) },
            enabled = !job.isRunning && project.clips.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("proxy_generate_all_btn")
        ) {
            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generate ${project.preferredProxyResolution.label} Proxies for All Clips")
        }

        // 4. Per-Clip Original vs Proxy Linking List
        Text(
            text = "Clip Media Links (${project.clips.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        project.clips.forEach { clip ->
            val hasProxy = !clip.proxyPath.isNullOrBlank()
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = clip.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Original: ${clip.orientedWidth}×${clip.orientedHeight} • Proxy: ${if (hasProxy) clip.proxyResolution.label else "None"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { onGenerateProxyForClip(clip.id, project.preferredProxyResolution) },
                        enabled = !job.isRunning && clip.mediaAvailable
                    ) {
                        Text(if (hasProxy) "Rebuild" else "Build Proxy", maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun SmartQualityInspectorPanel(
    state: VideoStudioUiState,
    onRunInspection: () -> Unit,
    onCancelInspection: () -> Unit,
    onJumpToIssue: (QualityIssueReportItem) -> Unit,
    onApplyRepair: (QualityIssueReportItem) -> Unit
) {
    val scan = state.qualityScanStatus
    val report = state.inspectionReport
    var filterSeverity by remember { mutableStateOf<QualitySeverity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Action Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Smart Video Quality Inspector (14-Point Offline Check)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Scans black/frozen/dropped frames, flicker, over/underexposure, audio clipping/silence, A/V sync drift, codecs, aspect/resolution, missing media, and export settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (scan.isRunning) {
                    LinearProgressIndicator(progress = { scan.progress }, modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${scan.stageLabel} ${scan.activeClipName}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(onClick = onCancelInspection) {
                            Text("Cancel")
                        }
                    }
                } else {
                    Button(
                        onClick = onRunInspection,
                        enabled = state.activeProject.clips.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quality_run_inspection_btn")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run Pre-Export Quality Inspection")
                    }
                }
            }
        }

        if (report != null) {
            // Summary Counters + Severity Filters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterSeverity == null,
                    onClick = { filterSeverity = null },
                    label = { Text("All (${report.issues.size})") }
                )
                FilterChip(
                    selected = filterSeverity == QualitySeverity.CRITICAL,
                    onClick = { filterSeverity = QualitySeverity.CRITICAL },
                    label = { Text("Critical (${report.criticalCount})") }
                )
                FilterChip(
                    selected = filterSeverity == QualitySeverity.WARNING,
                    onClick = { filterSeverity = QualitySeverity.WARNING },
                    label = { Text("Warn (${report.warningCount})") }
                )
                FilterChip(
                    selected = filterSeverity == QualitySeverity.INFO,
                    onClick = { filterSeverity = QualitySeverity.INFO },
                    label = { Text("Info (${report.infoCount})") }
                )
            }

            Text(
                text = "Analyzed ${report.clipsScanned} clip(s), ${report.framesAnalyzed} frames, ${report.audioWindowsAnalyzed} PCM audio windows.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val visibleIssues = if (filterSeverity == null) {
                report.issues
            } else {
                report.issues.filter { it.severity == filterSeverity }
            }

            if (visibleIssues.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x1F4EDBA9)),
                    border = BorderStroke(1.dp, Color(0x554EDBA9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF2E9E76))
                        Text(
                            text = if (report.issues.isEmpty()) {
                                "All 14 quality checks passed! Your timeline is ready to export."
                            } else {
                                "No issues in this severity filter."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                visibleIssues.forEach { issue ->
                    QualityIssueCard(
                        issue = issue,
                        onJump = { onJumpToIssue(issue) },
                        onRepair = { onApplyRepair(issue) }
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun QualityIssueCard(
    issue: QualityIssueReportItem,
    onJump: () -> Unit,
    onRepair: () -> Unit
) {
    val (tint, icon) = when (issue.severity) {
        QualitySeverity.CRITICAL -> MaterialTheme.colorScheme.error to Icons.Rounded.ErrorOutline
        QualitySeverity.WARNING -> Color(0xFFD9822B) to Icons.Rounded.WarningAmber
        QualitySeverity.INFO -> MaterialTheme.colorScheme.primary to Icons.Rounded.Info
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quality_issue_${issue.type.name.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Text(
                    text = issue.type.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = tint.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "@ ${SmartVideoQualityInspector.formatShortTime(issue.timelineTimestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "${issue.clipName}: ${issue.title}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = issue.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Fix: ${issue.suggestedCorrection}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onJump) {
                    Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Jump to Timeline")
                }
                if (issue.repairKind != QualityRepairKind.NONE) {
                    FilledTonalButton(onClick = onRepair) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        val label = when (issue.repairKind) {
                            QualityRepairKind.TRIM_LEADING_ISSUE -> "Trim Lead"
                            QualityRepairKind.REDUCE_AUDIO_GAIN -> "Gain -3dB"
                            QualityRepairKind.MATCH_EXPORT_PROFILE -> "Match Source"
                            QualityRepairKind.RELINK_MEDIA -> "Relink File"
                            QualityRepairKind.NONE -> "Inspect"
                        }
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

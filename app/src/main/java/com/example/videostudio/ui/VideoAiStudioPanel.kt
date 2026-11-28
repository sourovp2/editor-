package com.example.videostudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videostudio.inspector.SmartVideoQualityInspector

private enum class AiStudioSubTab(val label: String, val icon: ImageVector) {
    DIRECTOR("AI Director", Icons.Rounded.MovieFilter),
    CAPTIONS("Auto Captions", Icons.Rounded.Subtitles),
    SCRIPT("Script & Hook", Icons.Rounded.Description),
    COLOR("AI Color", Icons.Rounded.ColorLens),
    CHAT("AI Coach", Icons.Rounded.SmartToy)
}

/**
 * Dedicated, separate AI Video Studio workspace powered by Gemini (Firebase AI Logic).
 * Features 5 real AI workflows with 1-tap apply to the live timeline:
 * 1. AI Director (analyzes keyframes -> complete look, FX, transitions, Pan/Zoom, Hook & Outro)
 * 2. AI Auto Captions (timed Bengali / English / Hindi animated subtitles)
 * 3. AI Viral Script & Hook (scroll-stopping hook, title, shot guide, description, hashtags)
 * 4. AI Color Match (mood-to-LUT color grading directly from your frame)
 * 5. AI Editing Coach (streaming Bengali/English Q&A grounded in current project)
 */
@Composable
fun VideoAiStudioPanel(
    state: VideoStudioUiState,
    onRunDirector: (String) -> Unit,
    onApplyDirectorPlan: () -> Unit,
    onRunCaptions: (String, String) -> Unit,
    onApplyCaptions: () -> Unit,
    onRunScript: (String, String) -> Unit,
    onApplyHookToTimeline: () -> Unit,
    onRunColorMatch: (String) -> Unit,
    onApplyColorMatch: () -> Unit,
    onAskAssistant: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ai = state.aiState
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val subTabs = AiStudioSubTab.entries

    var selectedLanguage by remember { mutableStateOf("Bengali (বাংলা)") }
    val languages = listOf("Bengali (বাংলা)", "English", "Hindi (हिन्दी)")

    var directorGoal by remember { mutableStateOf("") }
    var captionHint by remember { mutableStateOf("") }
    var scriptTopic by remember { mutableStateOf("") }
    var colorMood by remember { mutableStateOf("Warm cinematic golden-hour Bollywood vlog") }
    var chatInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E121D))
    ) {
        // Sub-Tab Pill Strip (5 Dedicated AI Tools)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF131928))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            subTabs.forEachIndexed { idx, tab ->
                val isSelected = selectedSubTab == idx
                Surface(
                    onClick = { selectedSubTab = idx },
                    color = if (isSelected) Color(0xFF281947) else Color(0xFF192032),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) Color(0xFFC084FC) else Color(0xFF2B354D)
                    ),
                    modifier = Modifier.testTag("ai_studio_tab_${tab.name.lowercase()}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFFE0B4FF) else Color(0xFF9EAAC2),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else Color(0xFFC2CCE0)
                        )
                    }
                }
            }
        }

        // Scrollable AI Tool Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTabs[selectedSubTab]) {
                // =========================================================
                // 1. AI DIRECTOR (1-TAP SMART EDIT BLUEPRINT)
                // =========================================================
                AiStudioSubTab.DIRECTOR -> {
                    Text(
                        text = "AI analyzes your video frames and generates a complete KineMaster/Filmora edit: filter, visual FX, transitions, Pan & Zoom, and title overlays.",
                        fontSize = 11.sp,
                        color = Color(0xFF9EAAC2)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf("Cinematic Vlog", "Viral Reels / Shorts", "Travel Montage", "Tech Review", "Retro Film").forEach { preset ->
                            AiQuickChip(label = preset) { directorGoal = preset }
                        }
                    }
                    AiDarkTextField(
                        value = directorGoal,
                        onValueChange = { directorGoal = it },
                        placeholder = "Editing style goal (e.g. Fast-paced cinematic travel reel)...",
                        testTag = "ai_director_goal_input"
                    )
                    AiGradientActionButton(
                        text = if (ai.isRunningDirector) "Analyzing Video Frames..." else "Generate AI Director Plan",
                        isLoading = ai.isRunningDirector,
                        testTag = "ai_director_run_btn",
                        onClick = { onRunDirector(directorGoal) }
                    )
                    ai.directorError?.let { AiErrorBanner(it) }
                    ai.directorPlan?.let { plan ->
                        Surface(
                            color = Color(0xFF171E2E),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF3E2D66)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(plan.styleSummary, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    AiBadge("Filter: ${plan.recommendedFilter.label}")
                                    AiBadge("FX: ${plan.recommendedVisualEffect.label}")
                                    AiBadge("Trans: ${plan.recommendedTransition.label}")
                                    AiBadge("Motion: ${plan.recommendedPanZoom.label}")
                                    AiBadge("Ratio: ${plan.recommendedAspectRatio.label}")
                                }
                                if (plan.hookTitle.isNotBlank()) {
                                    Text("Hook Title: \"${plan.hookTitle}\"", fontSize = 11.sp, color = Color(0xFFFFD54F), fontWeight = FontWeight.SemiBold)
                                }
                                if (plan.outroCta.isNotBlank()) {
                                    Text("Outro CTA: \"${plan.outroCta}\"", fontSize = 11.sp, color = Color(0xFF5EEAD4))
                                }
                                plan.editingTips.forEach { tip ->
                                    Text("• $tip", fontSize = 11.sp, color = Color(0xFFC2CCE0))
                                }
                                Button(
                                    onClick = onApplyDirectorPlan,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C2DF), contentColor = Color(0xFF051319)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_director_apply_btn")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("1-Tap Apply Entire Plan to Timeline", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // =========================================================
                // 2. AI AUTO CAPTIONS (BENGALI / ENGLISH / HINDI)
                // =========================================================
                AiStudioSubTab.CAPTIONS -> {
                    Text(
                        text = "Generate timed animated subtitles automatically matched to your video timeline.",
                        fontSize = 11.sp,
                        color = Color(0xFF9EAAC2)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        languages.forEach { lang ->
                            DarkPillChip(
                                label = lang,
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang }
                            )
                        }
                    }
                    AiDarkTextField(
                        value = captionHint,
                        onValueChange = { captionHint = it },
                        placeholder = "Optional topic / dialogue hint (বাংলা or English)...",
                        testTag = "ai_captions_hint_input"
                    )
                    AiGradientActionButton(
                        text = if (ai.isRunningCaptions) "Generating Timed Captions..." else "Generate AI Auto Captions",
                        isLoading = ai.isRunningCaptions,
                        testTag = "ai_captions_run_btn",
                        onClick = { onRunCaptions(selectedLanguage, captionHint) }
                    )
                    ai.captionsError?.let { AiErrorBanner(it) }
                    if (ai.generatedCaptions.isNotEmpty()) {
                        Surface(
                            color = Color(0xFF171E2E),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF3E2D66)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${ai.generatedCaptions.size} Timed Subtitles Ready",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                ai.generatedCaptions.forEach { cap ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${SmartVideoQualityInspector.formatShortTime(cap.startMs)}  ${cap.text}",
                                            fontSize = 11.sp,
                                            color = Color(0xFFE2E8F0),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = cap.animation.label,
                                            fontSize = 10.sp,
                                            color = Color(0xFFC084FC)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = onApplyCaptions,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC084FC), contentColor = Color(0xFF12071F)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_captions_apply_btn")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add All Subtitles to Timeline", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // =========================================================
                // 3. AI VIRAL SCRIPT, HOOK & HASHTAGS
                // =========================================================
                AiStudioSubTab.SCRIPT -> {
                    Text(
                        text = "Write a scroll-stopping hook, shot-by-shot editing guide, post description, and trending hashtags.",
                        fontSize = 11.sp,
                        color = Color(0xFF9EAAC2)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        languages.forEach { lang ->
                            DarkPillChip(
                                label = lang,
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang }
                            )
                        }
                    }
                    AiDarkTextField(
                        value = scriptTopic,
                        onValueChange = { scriptTopic = it },
                        placeholder = "Video topic (e.g. কলকাতার স্ট্রিট ফুড ভ্লগ / Smartphone Tips)...",
                        testTag = "ai_script_topic_input"
                    )
                    AiGradientActionButton(
                        text = if (ai.isRunningScript) "Writing Viral Script..." else "Generate Script & Viral Hook",
                        isLoading = ai.isRunningScript,
                        testTag = "ai_script_run_btn",
                        onClick = { onRunScript(scriptTopic.ifBlank { state.activeProject.name }, selectedLanguage) }
                    )
                    ai.scriptError?.let { AiErrorBanner(it) }
                    ai.viralScript?.let { script ->
                        Surface(
                            color = Color(0xFF171E2E),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF3E2D66)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Title: ${script.videoTitle}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("2-Sec Hook: \"${script.hookLine}\"", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFFD54F))
                                script.sceneGuide.forEachIndexed { i, scene ->
                                    Text("${i + 1}. $scene", fontSize = 11.sp, color = Color(0xFFD5DEF0))
                                }
                                if (script.description.isNotBlank()) {
                                    Text(script.description, fontSize = 11.sp, color = Color(0xFF9EAAC2))
                                }
                                if (script.hashtags.isNotEmpty()) {
                                    Text(script.hashtags.joinToString(" "), fontSize = 11.sp, color = Color(0xFF38BDF8))
                                }
                                Button(
                                    onClick = onApplyHookToTimeline,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107), contentColor = Color(0xFF1B1400)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_script_apply_hook_btn")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Place Hook Title on Timeline", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // =========================================================
                // 4. AI COLOR MATCH (MOOD TO LUT GRADING)
                // =========================================================
                AiStudioSubTab.COLOR -> {
                    Text(
                        text = "Describe any film mood — AI inspects your frame and creates custom Exposure, Contrast, Saturation, Temperature & Vignette grading.",
                        fontSize = 11.sp,
                        color = Color(0xFF9EAAC2)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf(
                            "Hollywood Teal & Orange",
                            "Dreamy Golden Sunset",
                            "Cyberpunk Neon Night",
                            "Moody Noir B&W",
                            "90s Retro VHS"
                        ).forEach { mood ->
                            AiQuickChip(label = mood) { colorMood = mood }
                        }
                    }
                    AiDarkTextField(
                        value = colorMood,
                        onValueChange = { colorMood = it },
                        placeholder = "Describe color mood (e.g. Moody monsoon cinema)...",
                        testTag = "ai_color_mood_input"
                    )
                    AiGradientActionButton(
                        text = if (ai.isRunningColorMatch) "Grading Frame..." else "Create AI Color Grade",
                        isLoading = ai.isRunningColorMatch,
                        testTag = "ai_color_run_btn",
                        onClick = { onRunColorMatch(colorMood) }
                    )
                    ai.colorMatchError?.let { AiErrorBanner(it) }
                    ai.colorMatchResult?.let { res ->
                        Surface(
                            color = Color(0xFF171E2E),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF3E2D66)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(res.lookName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                                Text(res.rationale, fontSize = 11.sp, color = Color(0xFFD5DEF0))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    AiBadge("LUT: ${res.colorGrade.preset.label}")
                                    AiBadge("Contrast: ${(res.colorGrade.contrast * 100).toInt()}%")
                                    AiBadge("Sat: ${(res.colorGrade.saturation * 100).toInt()}%")
                                    AiBadge("Vignette: ${(res.colorGrade.vignette * 100).toInt()}%")
                                    if (res.visualEffect.name != "NONE") AiBadge("FX: ${res.visualEffect.label}")
                                }
                                Button(
                                    onClick = onApplyColorMatch,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF), contentColor = Color(0xFF041A17)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_color_apply_btn")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Apply AI Color Grade to Clip", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // =========================================================
                // 5. STREAMING AI EDITING COACH CHAT
                // =========================================================
                AiStudioSubTab.CHAT -> {
                    Text(
                        text = "Ask anything about editing your video in বাংলা or English — AI streams live tips tailored to your timeline.",
                        fontSize = 11.sp,
                        color = Color(0xFF9EAAC2)
                    )
                    if (ai.chatMessages.isEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "আমার ভিডিওটা কিভাবে আরও প্রফেশনাল করবো?",
                                "Best transition & speed tips for Reels?",
                                "How to use Chroma Key green screen cleanly?"
                            ).forEach { prompt ->
                                AiQuickChip(label = prompt) { onAskAssistant(prompt) }
                            }
                        }
                    } else {
                        ai.chatMessages.forEach { msg ->
                            Surface(
                                color = if (msg.isUser) Color(0xFF281947) else Color(0xFF171E2E),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (msg.isUser) Color(0xFF7B2CBF) else Color(0xFF2A344B)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = if (msg.isUser) "You" else "AI Video Coach",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.isUser) Color(0xFFE0B4FF) else Color(0xFF00E5FF)
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = msg.text,
                                        fontSize = 12.sp,
                                        color = Color(0xFFF1F5F9)
                                    )
                                }
                            }
                        }
                    }
                    ai.chatError?.let { AiErrorBanner(it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text("Ask AI Coach (বাংলা / English)...", fontSize = 12.sp, color = Color(0xFF6B7791)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFC084FC),
                                unfocusedBorderColor = Color(0xFF2D374D),
                                focusedContainerColor = Color(0xFF171D2A),
                                unfocusedContainerColor = Color(0xFF171D2A)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_chat_input")
                        )
                        Surface(
                            onClick = {
                                val q = chatInput.trim()
                                if (q.isNotEmpty() && !ai.isStreamingChat) {
                                    chatInput = ""
                                    onAskAssistant(q)
                                }
                            },
                            shape = CircleShape,
                            color = if (ai.isStreamingChat) Color(0xFF334155) else Color(0xFFC084FC),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("ai_chat_send_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (ai.isStreamingChat) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send to AI Coach",
                                        tint = Color(0xFF12071F),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiDarkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 12.sp, color = Color(0xFF6B7791)) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFFC084FC),
            unfocusedBorderColor = Color(0xFF2D374D),
            focusedContainerColor = Color(0xFF171D2A),
            unfocusedContainerColor = Color(0xFF171D2A)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun AiGradientActionButton(
    text: String,
    isLoading: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF9333EA), Color(0xFFFF3B5C), Color(0xFF00C2DF))
                )
            )
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 14.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun AiQuickChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color(0xFF1A2234),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF2D3952))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color(0xFFD5DEF0),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AiBadge(label: String) {
    Surface(
        color = Color(0xFF252E44),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFE2E8F0),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun AiErrorBanner(message: String) {
    Surface(
        color = Color(0xFF33141E),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFFF5A79)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = Color(0xFFFF889E),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                fontSize = 11.sp,
                color = Color(0xFFFFD6DD)
            )
        }
    }
}

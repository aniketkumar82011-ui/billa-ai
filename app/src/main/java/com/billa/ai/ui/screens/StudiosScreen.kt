package com.billa.ai.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.billa.ai.ui.theme.*
import com.billa.ai.ui.viewmodel.MainViewModel

@Composable
fun StudiosScreen(vm: MainViewModel) {
    val tabs = listOf("YouTube", "Instagram", "Image AI", "Video AI")
    var selectedTab by remember { mutableIntStateOf(0) }
    val loading by vm.studioLoading.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .padding(14.dp)
    ) {
        Text(
            text = "CREATOR STUDIOS",
            color = CyanGlow,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = SurfaceCard,
            contentColor = CyanGlow,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BorderCyan, RoundedCornerShape(12.dp))
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            title,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == idx) CyanGlow else TextSecondary
                        )
                    }
                )
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = CyanGlow,
                trackColor = SurfaceCard
            )
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> YouTubeStudioContent(vm)
                1 -> InstagramStudioContent(vm)
                2 -> ImageStudioContent(vm)
                3 -> VideoStudioContent(vm)
            }
        }
    }
}

@Composable
private fun YouTubeStudioContent(vm: MainViewModel) {
    var url by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var task by remember { mutableStateOf("summary") }
    val meta by vm.youtubeMeta.collectAsState()
    val result by vm.youtubeResult.collectAsState()

    val tasks = listOf(
        "summary" to "Summary",
        "titles" to "Titles",
        "description" to "Description",
        "tags" to "Tags",
        "shorts_script" to "Shorts Script",
        "thumbnail" to "Thumbnail Ideas",
        "growth" to "Growth Strategy"
    )

    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("YouTube AI Analysis", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            TextButton(onClick = { vm.phoneControl.openYouTube() }) {
                Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp), tint = CyanSoft)
                Spacer(Modifier.width(4.dp))
                Text("Open App", color = CyanSoft, fontSize = 12.sp)
            }
        }
        StudioField(url, { url = it }, "YouTube Video URL (optional)")
        StudioField(topic, { topic = it }, "Video Topic / Channel Niche")
        StudioField(transcript, { transcript = it }, "Transcript / Comments (optional for deep summary)", minLines = 3)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tasks.forEach { (key, label) ->
                FilterChip(
                    selected = task == key,
                    onClick = { task = key },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { if (url.isNotBlank()) vm.loadYouTubeMetadata(url) },
                enabled = url.isNotBlank(),
                modifier = Modifier.weight(1f)
            ) { Text("Fetch Metadata", fontSize = 12.sp) }
            Button(
                onClick = { vm.analyzeYouTube(url, transcript, topic, task) },
                enabled = url.isNotBlank() || topic.isNotBlank() || transcript.isNotBlank(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
            ) { Text("Analyze AI", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }

    meta?.let { m ->
        if (m.accessible) {
            StudioCard {
                Text(m.title, style = MaterialTheme.typography.titleMedium)
                Text("Channel: ${m.authorName}", color = CyanSoft, fontSize = 12.sp)
                if (m.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = m.thumbnailUrl,
                        contentDescription = m.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                if (m.note.isNotBlank()) {
                    Text(m.note, color = TextSecondary, fontSize = 11.sp)
                }
            }
        } else if (m.error.isNotBlank()) {
            StudioCard { Text(m.error, color = AmberWarn, fontSize = 12.sp) }
        }
    }

    if (result.isNotBlank()) {
        StudioCard {
            Text("Analysis Output", style = MaterialTheme.typography.titleMedium, color = EmeraldOk)
            Text(result, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun InstagramStudioContent(vm: MainViewModel) {
    var topic by remember { mutableStateOf("") }
    var tone by remember { mutableStateOf("engaging and authentic") }
    var type by remember { mutableStateOf("caption") }
    val result by vm.instagramResult.collectAsState()

    val types = listOf(
        "caption" to "Caption",
        "hashtags" to "Hashtags",
        "post_ideas" to "Post Ideas",
        "reels_script" to "Reels Script",
        "reply" to "Reply Assist",
        "schedule" to "Schedule Plan"
    )

    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Instagram Assistant", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
            TextButton(onClick = { vm.phoneControl.openInstagram() }) {
                Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp), tint = CyanSoft)
                Spacer(Modifier.width(4.dp))
                Text("Open App", color = CyanSoft, fontSize = 12.sp)
            }
        }
        StudioField(topic, { topic = it }, "Post topic, Reel idea, or comment to reply to", minLines = 2)
        StudioField(tone, { tone = it }, "Tone (e.g., inspiring, funny, professional)")

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            types.forEach { (key, label) ->
                FilterChip(
                    selected = type == key,
                    onClick = { type = key },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        Button(
            onClick = { vm.generateInstagram(topic, type, tone) },
            enabled = topic.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
        ) { Text("Generate Content", fontWeight = FontWeight.Bold) }
        Text(
            "Posting always requires your review & manual confirmation in Instagram.",
            color = TextSecondary,
            fontSize = 11.sp
        )
    }

    if (result.isNotBlank()) {
        StudioCard {
            Text("Ready-to-Copy Output", style = MaterialTheme.typography.titleMedium, color = EmeraldOk)
            Text(result, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun ImageStudioContent(vm: MainViewModel) {
    var prompt by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("cinematic") }
    var ratio by remember { mutableStateOf("1:1") }
    val bitmap by vm.generatedBitmap.collectAsState()
    val caption by vm.generatedImageCaption.collectAsState()

    val styles = listOf(
        "cinematic" to "Cinematic",
        "krishna" to "Krishna Art",
        "3d" to "3D Render",
        "thumbnail" to "Thumbnail",
        "portrait" to "Portrait"
    )
    val ratios = listOf("1:1", "16:9", "9:16", "4:3", "3:4")

    StudioCard {
        Text("AI Image Studio", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
        StudioField(prompt, { prompt = it }, "Describe the image you want to create...", minLines = 3)

        Text("Style Preset", color = TextSecondary, fontSize = 11.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            styles.forEach { (key, label) ->
                FilterChip(
                    selected = style == key,
                    onClick = { style = key },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        Text("Aspect Ratio", color = TextSecondary, fontSize = 11.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ratios.forEach { r ->
                FilterChip(
                    selected = ratio == r,
                    onClick = { ratio = r },
                    label = { Text(r, fontSize = 11.sp) }
                )
            }
        }

        Button(
            onClick = { vm.generateImage(prompt, style, ratio) },
            enabled = prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
        ) {
            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Generate Image", fontWeight = FontWeight.Bold)
        }
    }

    bitmap?.let { bmp ->
        StudioCard {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Generated AI Image",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.saveGeneratedImageToGallery() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOk, contentColor = VoidBlack)
                ) {
                    Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { vm.shareGeneratedImage() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
    }

    if (caption.isNotBlank()) {
        StudioCard {
            Text(caption, color = if (bitmap == null) AmberWarn else TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun VideoStudioContent(vm: MainViewModel) {
    var idea by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("text_to_video") }
    var duration by remember { mutableStateOf("30") }
    val result by vm.videoStudioResult.collectAsState()

    val modes = listOf(
        "text_to_video" to "Text → Video",
        "image_to_video" to "Image → Video",
        "cinematic_scenes" to "Cinematic Scenes",
        "animation_3d" to "3D Animation",
        "voiceover_script" to "Voiceover Script"
    )

    StudioCard {
        Text("AI Video Studio", style = MaterialTheme.typography.titleMedium, color = CyanGlow)
        Text(
            "Generates detailed scene prompts, character consistency guides, camera moves & Hindi/English voiceover scripts. Direct MP4 rendering requires an external paid video API (Gemini Omni 1.2 Flash).",
            color = TextSecondary,
            fontSize = 11.sp
        )
        StudioField(idea, { idea = it }, "Describe your video concept or story...", minLines = 3)
        StudioField(duration, { duration = it.filter { c -> c.isDigit() } }, "Target duration (seconds)")

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            modes.forEach { (key, label) ->
                FilterChip(
                    selected = mode == key,
                    onClick = { mode = key },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        Button(
            onClick = { vm.generateVideoBlueprint(idea, mode, duration.toIntOrNull() ?: 30) },
            enabled = idea.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = VoidBlack)
        ) { Text("Generate Video Blueprint", fontWeight = FontWeight.Bold) }
    }

    if (result.isNotBlank()) {
        StudioCard {
            Text("Production Blueprint", style = MaterialTheme.typography.titleMedium, color = EmeraldOk)
            Text(result, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
fun StudioCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderCyan, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun StudioField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, fontSize = 12.sp, color = TextSecondary) },
        minLines = minLines,
        maxLines = minLines + 4,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanGlow,
            unfocusedBorderColor = BorderCyan,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = CyanGlow
        )
    )
}

package com.example.robloxai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen() }
    }
}
private val client = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()
private val jsonType = "application/json; charset=utf-8".toMediaType()

@Composable
private fun StudioScreen() {
    val context = LocalContext.current
    var server by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("9:16") }
    var duration by remember { mutableStateOf("5") }
    var quality by remember { mutableStateOf("1080p") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Ready to create") }
    var error by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf<String?>(null) }
    var taskId by remember { mutableStateOf<String?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9A8CFF), secondary = Color(0xFF37D7C3))) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0B1020)).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("ROBLOX AI STUDIO", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text("Create cinematic block-world videos from a text prompt.", color = Color.LightGray)
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = prompt, onValueChange = { if (it.length <= 2500) prompt = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 4,
                        label = { Text("Describe your video") },
                        placeholder = { Text("A blocky hero races through a futuristic city at sunset...") }
                    )
                    Text("Aspect ratio")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("9:16", "16:9", "1:1").forEach { v ->
                            FilterChip(selected = ratio == v, onClick = { ratio = v }, label = { Text(v) })
                        }
                    }
                    Text("Duration")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("5", "10", "15").forEach { v ->
                            FilterChip(selected = duration == v, onClick = { duration = v }, label = { Text("${v}s") })
                        }
                    }
                    Text("Resolution")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("720p", "1080p", "4k").forEach { v ->
                            FilterChip(selected = quality == v, onClick = { quality = v }, label = { Text(v) })
                        }
                    }
                    OutlinedTextField(
                        value = server, onValueChange = { server = it.trim() },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Your backend HTTPS URL") },
                        placeholder = { Text("https://your-server.example.com") }
                    )
                    Button(
                        onClick = {
                            error = ""; videoUrl = null; taskId = null
                            if (prompt.trim().length < 5) { error = "Enter a prompt with at least 5 characters."; return@Button }
                            if (!server.startsWith("https://")) { error = "Enter your deployed HTTPS backend URL."; return@Button }
                            busy = true; status = "Sending prompt..."
                            startTask(server, prompt, ratio, duration.toInt(), quality,
                                { id ->
                                    taskId = id; status = "Video generation queued..."
                                    pollTask(server, id,
                                        { s -> status = s },
                                        { url -> videoUrl = url; busy = false; status = "Video ready!" },
                                        { e -> error = e; busy = false; status = "Generation failed" })
                                },
                                { e -> error = e; busy = false; status = "Could not start generation" }
                            )
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "GENERATING..." else "GENERATE VIDEO") }
                }
            }
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("STATUS: $status")
                    if (taskId != null) Text("Task ID: $taskId")
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                    videoUrl?.let { url ->
                        VideoPreview(url)
                        Button(onClick = { saveVideo(context, url) }, modifier = Modifier.fillMaxWidth()) {
                            Text("SAVE VIDEO TO PHONE")
                        }
                    }
                }
            }
            Text("Video generation uses paid Kling API credits. Never put your API key in this app.", color = Color.LightGray)
        }
    }
}

private fun startTask(base: String, prompt: String, ratio: String, seconds: Int, resolution: String, ok: (String) -> Unit, fail: (String) -> Unit) {
    val body = JSONObject().put("prompt", prompt).put("aspectRatio", ratio)
        .put("duration", seconds).put("resolution", resolution).toString().toRequestBody(jsonType)
    val request = Request.Builder().url("${base.trimEnd('/')}/api/generate").post(body).build()
    client.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { android.os.Handler(android.os.Looper.getMainLooper()).post { fail(e.message ?: "Network error") } }
        override fun onResponse(call: Call, response: Response) {
            val obj = try { JSONObject(response.body?.string().orEmpty()) } catch (_: Exception) { JSONObject() }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (response.isSuccessful && obj.has("taskId")) ok(obj.getString("taskId"))
                else fail(obj.optString("error", "Server error ${response.code}"))
            }
        }
    })
}

private fun pollTask(base: String, id: String, update: (String) -> Unit, done: (String) -> Unit, fail: (String) -> Unit) {
    val handler = android.os.Handler(android.os.Looper.getMainLooper())
    var tries = 0
    lateinit var job: Runnable
    job = object : Runnable {
        override fun run() {
            tries++
            val request = Request.Builder().url("${base.trimEnd('/')}/api/tasks/$id").get().build()
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (tries < 60) handler.postDelayed(job, 12000) else handler.post { fail("Network timeout.") }
                }
                override fun onResponse(call: Call, response: Response) {
                    val obj = try { JSONObject(response.body?.string().orEmpty()) } catch (_: Exception) { JSONObject() }
                    handler.post {
                        if (!response.isSuccessful) { fail(obj.optString("error", "Could not check task.")); return@post }
                        when (obj.optString("status")) {
                            "succeeded" -> {
                                val url = obj.optString("videoUrl")
                                if (url.isNotBlank() && url != "null") done(url) else fail("No video URL returned.")
                            }
                            "failed" -> fail(obj.optString("message", "Video generation failed."))
                            else -> {
                                update("Generating video... (check $tries)")
                                if (tries < 60) handler.postDelayed(job, 12000) else fail("Timed out. Check the task later.")
                            }
                        }
                    }
                }
            })
        }
    }
    handler.post(job)
}

@Composable
private fun VideoPreview(url: String) {
    val context = LocalContext.current
    val exoPlayer = remember(url) { ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(url)); prepare() } }
    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }
    AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = exoPlayer; useController = true } }, modifier = Modifier.fillMaxWidth().height(220.dp))
}

private fun saveVideo(context: Context, url: String) {
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle("Roblox AI Studio video")
        .setDescription("Downloading generated video")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, "RobloxAI_${System.currentTimeMillis()}.mp4")
    (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
}

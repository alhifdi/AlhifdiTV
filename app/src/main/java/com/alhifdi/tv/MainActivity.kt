package com.alhifdi.tv

import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.launch
import java.net.URL

private val Navy = Color(0xFF07152F)
private val Panel = Color(0xFF12264A)
private val Blue = Color(0xFF168BFF)
private val Cyan = Color(0xFF35D6FF)
private const val DEFAULT_M3U = "https://iptv-org.github.io/iptv/index.m3u"

data class Channel(val name: String, val url: String, val group: String = "عام", val logo: String? = null)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AlhifdiApp() }
    }
}

@Composable
fun AlhifdiApp() {
    val context = LocalContext.current
    var playlistUrl by remember { mutableStateOf(DEFAULT_M3U) }
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var selected by remember { mutableStateOf<Channel?>(null) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("أدخل قائمة M3U ثم اضغط تحميل القنوات") }
    var loading by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf("الكل") }
    val player = remember { ExoPlayer.Builder(context).build() }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { player.release() } }

    val groups = listOf("الكل", "مباشر", "أفلام", "مسلسلات")
    val filtered = channels.filter {
        val q = query.trim()
        val matchesQuery = q.isEmpty() || it.name.contains(q, true) || it.group.contains(q, true)
        val g = it.group.lowercase()
        val typeMatch = when(section) {
            "أفلام" -> g.contains("movie") || g.contains("film") || g.contains("vod") || g.contains("أفلام")
            "مسلسلات" -> g.contains("series") || g.contains("show") || g.contains("مسلسلات")
            "مباشر" -> !(g.contains("movie") || g.contains("film") || g.contains("vod") || g.contains("series"))
            else -> true
        }
        matchesQuery && typeMatch
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Blue, secondary = Cyan, background = Navy, surface = Panel,
        onPrimary = Color.White, onBackground = Color.White, onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(Navy).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Alhifdi", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Text(" TV", color = Cyan, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                Text("مشاهدة مجانية • قوائمك الخاصة", color = Color.LightGray, fontSize = 14.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1.05f)) {
                    Text("مصدر القنوات M3U", color = Cyan, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = playlistUrl, onValueChange = { playlistUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("رابط M3U") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Blue, unfocusedBorderColor = Color.Gray,
                            focusedLabelColor = Cyan, unfocusedLabelColor = Color.LightGray
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            loading = true
                            status = "جارٍ تحميل القائمة..."
                            // Playlist fetch runs on IO; update Compose state on main dispatcher.
                            scope.launch(Dispatchers.Main) {
                                try {
                                    val result = withContext(Dispatchers.IO) { loadM3u(playlistUrl) }
                                    channels = result
                                    status = "تم تحميل ${result.size} عنصر"
                                } catch (e: Exception) {
                                    status = "تعذر تحميل القائمة: ${e.message ?: "تحقق من الرابط والاتصال"}"
                                } finally { loading = false }
                            }
                        },
                        enabled = !loading && playlistUrl.startsWith("https://"),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text(if (loading) "جارٍ التحميل..." else "تحميل القنوات") }
                    Spacer(Modifier.height(8.dp))
                    Text(status, color = Color.LightGray, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("بحث عن قناة أو فيلم") }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        groups.forEach { g ->
                            FilterChip(selected = section == g, onClick = { section = g }, label = { Text(g) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered) { item ->
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (selected == item || focused) Color(0xFF1C4780) else Panel, RoundedCornerShape(10.dp))
                                    .onFocusChanged { focused = it.isFocused }
                                    .clickable {
                                        selected = item
                                        player.setMediaItem(MediaItem.fromUri(item.url))
                                        player.prepare()
                                        player.play()
                                    }
                                    .focusable()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("▶", color = Cyan, fontSize = 16.sp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(item.group, color = Color.LightGray, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("المشغل", color = Cyan, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        AndroidView(
                            factory = { ctx -> PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            } },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (selected == null) Text("اختر قناة لبدء المشاهدة", color = Color.White)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(selected?.name ?: "لم يتم اختيار قناة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("ملاحظة: الأفلام والمسلسلات تظهر فقط إذا احتوت قائمة M3U على روابط VOD مصرح بها.", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun loadM3u(url: String): List<Channel> {
    val connection = URL(url).openConnection()
    connection.connectTimeout = 15000
    connection.readTimeout = 30000
    connection.setRequestProperty("User-Agent", "AlhifdiTV/1.0")
    val lines = connection.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readLines() }
    val result = mutableListOf<Channel>()
    var name = "قناة"
    var group = "عام"
    var logo: String? = null
    for (lineRaw in lines) {
        val line = lineRaw.trim()
        if (line.startsWith("#EXTINF", true)) {
            name = line.substringAfterLast(",").trim().ifBlank { "قناة" }
            group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1) ?: "عام"
            logo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1)
        } else if (line.isNotBlank() && !line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
            result.add(Channel(name, line, group, logo))
            name = "قناة"; group = "عام"; logo = null
        }
    }
    return result
}

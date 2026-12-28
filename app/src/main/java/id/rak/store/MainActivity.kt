package id.rak.store

import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

private val Accent = Color(0xFF5B4BDB)
private val Page = Color(0xFFF2F2F7)
private val tabs = listOf("★" to "Hari Ini", "▦" to "Aplikasi", "⌕" to "Cari")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Accent)) { Store() }
        }
    }

    // Hasil dari pemasang sistem
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action != "id.rak.store.INSTALL") return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.let { startActivity(it) }
            PackageInstaller.STATUS_SUCCESS ->
                Toast.makeText(this, "Terpasang", Toast.LENGTH_SHORT).show()
            else ->
                Toast.makeText(this, "Pemasangan gagal atau dibatalkan", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun Store() {
    val context = LocalContext.current
    val apps = remember { loadApps(context) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberGraphicsLayer()
    var tab by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<StoreApp?>(null) }
    var query by remember { mutableStateOf("") }

    BackHandler(selected != null) { selected = null }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                }
                .background(Page)
        ) {
            val app = selected
            if (app != null) {
                Detail(app, scope)
            } else key(tab) {
                LazyColumn(
                    Modifier.fillMaxSize().statusBarsPadding(),
                    contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, 140.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item { Text(tabs[tab].second, fontSize = 34.sp, fontWeight = FontWeight.Bold) }
                    when (tab) {
                        0 -> items(apps) { Banner(it) { selected = it } }
                        1 -> items(apps) { AppRow(it, scope) { selected = it } }
                        else -> {
                            item {
                                TextField(
                                    query, { query = it },
                                    Modifier.fillMaxWidth(),
                                    placeholder = { Text("Nama atau kategori") },
                                    singleLine = true
                                )
                            }
                            items(apps.filter {
                                it.name.contains(query, true) || it.category.contains(query, true)
                            }) { AppRow(it, scope) { selected = it } }
                        }
                    }
                }
            }
        }

        Glass(
            backdrop,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(68.dp)
        ) {
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, (icon, label) ->
                    val color = if (i == tab) Accent else Color(0xFF3A3A3C)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable { tab = i; selected = null },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(icon, fontSize = 22.sp, color = color)
                        Text(label, fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun Icon(app: StoreApp, modifier: Modifier) {
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, app.repo) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                URL("https://github.com/${app.owner}.png?size=160").openStream()
                    .use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFD9D6F5)), Alignment.Center) {
        val loaded = image
        if (loaded != null) Image(loaded, app.name, Modifier.fillMaxSize())
        else Text(app.name.take(1), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Accent)
    }
}

@Composable
fun GetButton(app: StoreApp, scope: CoroutineScope) {
    val context = LocalContext.current
    val percent = Downloader.progress[app.repo]
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE5E5EA))
            .clickable(enabled = percent == null) { scope.launch { Downloader.install(context, app) } }
            .padding(horizontal = 18.dp, vertical = 7.dp)
    ) {
        val label = when {
            percent == null -> "DAPATKAN"
            percent < 0 -> "…"
            else -> "$percent%"
        }
        Text(label, color = Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun AppRow(app: StoreApp, scope: CoroutineScope, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(app, Modifier.size(60.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(app.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(app.category, color = Color.Gray, fontSize = 13.sp)
        }
        GetButton(app, scope)
    }
}

@Composable
fun Banner(app: StoreApp, onClick: () -> Unit) {
    val palettes = listOf(
        listOf(Color(0xFF5B4BDB), Color(0xFFE0529C)),
        listOf(Color(0xFF007A78), Color(0xFF3FC1A0)),
        listOf(Color(0xFFE8590C), Color(0xFFF5A524))
    )
    val colors = palettes[(app.name.hashCode() and Int.MAX_VALUE) % palettes.size]
    Column(
        Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(colors)).clickable(onClick = onClick).padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(app, Modifier.size(72.dp))
        Column {
            Text(app.category.uppercase(), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Text(app.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(app.desc, color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
fun Detail(app: StoreApp, scope: CoroutineScope) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(app, Modifier.size(120.dp))
        Text(app.name, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        GetButton(app, scope)
        Text(app.desc, fontSize = 17.sp)
        Text("Sumber: github.com/${app.repo}", color = Color.Gray, fontSize = 13.sp)
    }
}

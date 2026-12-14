package com.timermulti

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

// Warna diambil dari logo baru: latar ungu sangat gelap dan ungu terang.
val Accent = Color(0xFFA33FE8)
val BgCenter = Color(0xFF211333)
val BgEdge = Color(0xFF150B23)
val CardBg = Color(0xFF2A1A3E)
val Chip = Color(0xFF3D2A55)
val Dim = Color(0xFF6A5A80)
val Gray = Color(0xFFB3A6C7)

sealed interface UpState {
    object Idle : UpState
    object Checking : UpState
    object Latest : UpState
    data class Available(val info: Updater.Info) : UpState
    data class Downloading(val progress: Float) : UpState
    data class Error(val msg: String) : UpState
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        TimerStore.init(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        TimerStore.poke()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(primary = Accent, background = BgEdge, surface = CardBg)
            ) { App() }
        }
    }
}

/** Mengambil Uri suara dari hasil pemilih suara bawaan HP. */
@Suppress("DEPRECATION")
private fun pickedRingtone(data: Intent?): Uri? =
    if (Build.VERSION.SDK_INT >= 33) {
        data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val timers by TimerStore.timers.collectAsState()
    val presets by TimerStore.presets.collectAsState()
    val settings by TimerStore.settings.collectAsState()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(250)
        }
    }

    var mode by remember { mutableIntStateOf(0) } // 0 = durasi, 1 = sampai jam
    // Nilai roda disimpan sebagai objek state dan HANYA dibaca di callback, supaya menggeser roda
    // tidak memicu penyusunan ulang layar utama.
    val hS = remember { mutableIntStateOf(0) }
    val mS = remember { mutableIntStateOf(5) }
    val sS = remember { mutableIntStateOf(0) }
    val plus1h = remember { Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) } }
    val chS = remember { mutableIntStateOf(plus1h.get(Calendar.HOUR_OF_DAY)) }
    val cmS = remember { mutableIntStateOf(plus1h.get(Calendar.MINUTE)) }
    var ver by remember { mutableIntStateOf(0) }
    var nameText by remember { mutableStateOf("") }

    var menu by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var presetEditing by remember { mutableStateOf<Preset?>(null) }
    var renameTarget by remember { mutableStateOf<TimerItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var iconUnit by remember { mutableStateOf(IconStyle.showUnit(ctx)) }
    var iconScale by remember { mutableIntStateOf(IconStyle.scale(ctx)) }
    var soundTitle by remember { mutableStateOf(SoundPrefs.title(ctx)) }
    var previewing by remember { mutableStateOf(false) }

    var up by remember { mutableStateOf<UpState>(UpState.Idle) }
    var showUp by remember { mutableStateOf(false) }

    // Pemilih suara bawaan HP (alarm, nada dering, notifikasi)
    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri = pickedRingtone(r.data)
            if (uri != null) {
                SoundPrefs.set(ctx, uri, SoundPrefs.ringtoneTitle(ctx, uri))
                soundTitle = SoundPrefs.title(ctx)
            }
        }
    }
    // Pemilih file suara dari memori HP
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            SoundPrefs.set(ctx, uri, SoundPrefs.displayName(ctx, uri))
            soundTitle = SoundPrefs.title(ctx)
        }
    }

    fun checkUpdate() {
        scope.launch {
            up = UpState.Checking
            up = try {
                val info = withContext(Dispatchers.IO) { Updater.check() }
                if (info != null && info.build > Updater.currentBuild(ctx)) UpState.Available(info) else UpState.Latest
            } catch (e: Exception) {
                UpState.Error(e.message ?: "tidak ada koneksi")
            }
        }
    }

    fun doUpdate(info: Updater.Info) {
        scope.launch {
            up = UpState.Downloading(0f)
            try {
                val f = withContext(Dispatchers.IO) {
                    Updater.download(ctx, info) { p -> up = UpState.Downloading(p) }
                }
                up = UpState.Available(info)
                if (Updater.install(ctx, f)) showUp = false
            } catch (e: Exception) {
                up = UpState.Error(e.message ?: "unduhan gagal")
            }
        }
    }

    LaunchedEffect(Unit) { checkUpdate() } // cek diam-diam saat aplikasi dibuka

    fun startNow() {
        val name = nameText.trim().ifBlank { DEFAULT_NAME }
        if (mode == 0) {
            val total = ((hS.intValue * 60L + mS.intValue) * 60 + sS.intValue) * 1000
            TimerStore.start(total, name, false)
        } else {
            val target = nextOccurrence(chS.intValue, cmS.intValue)
            val at = "Sampai %02d.%02d".format(chS.intValue, cmS.intValue)
            TimerStore.start(
                target - System.currentTimeMillis(),
                if (name == DEFAULT_NAME) at else "$name · $at", true
            )
        }
        nameText = ""
    }

    fun resetPicker() {
        if (mode == 0) {
            hS.intValue = 0; mS.intValue = 0; sS.intValue = 0
        } else {
            val c = Calendar.getInstance()
            chS.intValue = c.get(Calendar.HOUR_OF_DAY)
            cmS.intValue = c.get(Calendar.MINUTE)
        }
        ver++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(BgCenter, BgEdge), radius = 1500f))
            .systemBarsPadding()
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Pengatur Waktu", color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Filled.MoreVert, null, tint = Color.White)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit") }, onClick = {
                                menu = false; editMode = true; selected = emptySet()
                            })
                            DropdownMenuItem(text = { Text("Periksa pembaruan") }, onClick = {
                                menu = false; showUp = true
                                if (up !is UpState.Available && up !is UpState.Downloading) checkUpdate()
                            })
                            DropdownMenuItem(text = { Text("Pengaturan") }, onClick = {
                                menu = false; showSettings = true
                            })
                        }
                    }
                }
            }
            val upAvail = up as? UpState.Available
            if (upAvail != null) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF45206F))
                            .clickable { showUp = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pembaruan tersedia (build ${upAvail.info.build})", color = Color.White, modifier = Modifier.weight(1f))
                        Text("Perbarui", color = Color(0xFFD9A3F0), fontWeight = FontWeight.Medium)
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    listOf("Durasi", "Sampai jam").forEachIndexed { i, t ->
                        Text(
                            t,
                            color = if (mode == i) Color.White else Gray,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (mode == i) Accent else CardBg)
                                .clickable { mode = i }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        "Reset",
                        color = Color(0xFFFF8FA8),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(CardBg)
                            .clickable { resetPicker() }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it.take(30) },
                    singleLine = true,
                    label = { Text("Nama timer") },
                    placeholder = { Text(DEFAULT_NAME) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            item {
                key(ver, mode) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == 0) {
                            Wheel(100, hS)
                            Dot()
                            Wheel(60, mS)
                            Dot()
                            Wheel(60, sS)
                        } else {
                            Wheel(24, chS)
                            Dot()
                            Wheel(60, cmS)
                        }
                    }
                }
                if (mode == 1) {
                    ClockHint(chS, cmS, now)
                }
            }
            if (timers.isNotEmpty()) {
                item {
                    Text(
                        "Timer aktif", color = Gray, fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                items(timers, key = { it.id }) { t -> TimerCard(t, now) { renameTarget = t } }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Timer yang sering digunakan", color = Gray, fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (editMode) {
                        Text("Batalkan", color = Color(0xFFD9A3F0), fontSize = 14.sp,
                            modifier = Modifier.clickable { editMode = false; selected = emptySet() })
                    } else {
                        Text("Tambah", color = Color(0xFFD9A3F0), fontSize = 14.sp,
                            modifier = Modifier.clickable { presetEditing = null; showPresetDialog = true })
                    }
                }
            }
            items(presets, key = { it.id }) { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardBg)
                        .clickable {
                            if (editMode) {
                                selected = if (p.id in selected) selected - p.id else selected + p.id
                            } else {
                                val t = p.ms / 1000
                                hS.intValue = (t / 3600).toInt().coerceAtMost(99)
                                mS.intValue = ((t % 3600) / 60).toInt()
                                sS.intValue = (t % 60).toInt()
                                nameText = if (p.name == DEFAULT_NAME) "" else p.name
                                mode = 0
                                ver++
                            }
                        }
                        .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (editMode) {
                        Checkbox(checked = p.id in selected, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(p.name, color = Color.White, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                    Text(fmtClock(p.ms), color = Color.White)
                    if (editMode) {
                        IconButton(onClick = { presetEditing = p; showPresetDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Ubah", tint = Color(0xFFD9A3F0))
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }

        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) {
            if (editMode) {
                Button(
                    onClick = {
                        TimerStore.removePresets(selected)
                        selected = emptySet(); editMode = false
                    },
                    enabled = selected.isNotEmpty()
                ) { Text("Hapus (${selected.size})") }
            } else {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Accent).clickable { startNow() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
        }
    }

    if (showPresetDialog) {
        PresetDialog(
            initial = presetEditing,
            onDismiss = { showPresetDialog = false },
            onSave = { ms, name ->
                val e = presetEditing
                if (e == null) TimerStore.addPreset(ms, name) else TimerStore.updatePreset(e.id, ms, name)
                showPresetDialog = false
            }
        )
    }

    renameTarget?.let { t ->
        var text by remember(t.id) { mutableStateOf(if (t.label == DEFAULT_NAME) "" else t.label) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = CardBg,
            title = { Text("Ubah nama timer") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(30) },
                    singleLine = true,
                    placeholder = { Text(DEFAULT_NAME) }
                )
            },
            confirmButton = {
                TextButton(onClick = { TimerStore.rename(t.id, text); renameTarget = null }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batalkan") } }
        )
    }

    if (showSettings) {
        val promo = Promo.canPost(ctx)
        val previewText = if (iconUnit) "44m" else "44"
        val previewBmp = remember(previewText, iconScale) {
            IconStyle.render(previewText, iconScale).asImageBitmap()
        }
        // Coba bunyikan suara yang dipilih selama 4 detik
        LaunchedEffect(previewing) {
            if (previewing) {
                val uri = SoundPrefs.uri(ctx) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                val r = try {
                    RingtoneManager.getRingtone(ctx, uri)
                } catch (e: Exception) {
                    null
                }
                try {
                    try {
                        r?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                    } catch (e: Exception) {
                    }
                    r?.play()
                    delay(4000)
                } finally {
                    r?.stop()
                    previewing = false
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = CardBg,
            title = { Text("Pengaturan") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Suara alarm", color = Gray)
                    Text(soundTitle, color = Color.White, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.fillMaxWidth()) {
                        TextButton(onClick = {
                            val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                                    RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_NOTIFICATION
                                )
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih suara timer")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                SoundPrefs.uri(ctx)?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, it) }
                            }
                            try {
                                systemPicker.launch(i)
                            } catch (e: Exception) {
                            }
                        }) { Text("Suara HP") }
                        TextButton(onClick = {
                            try {
                                filePicker.launch(arrayOf("audio/*"))
                            } catch (e: Exception) {
                            }
                        }) { Text("File di memori") }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        TextButton(onClick = {
                            SoundPrefs.clear(ctx)
                            soundTitle = SoundPrefs.title(ctx)
                        }) { Text("Pakai bawaan") }
                        TextButton(onClick = { previewing = !previewing }) {
                            Text(if (previewing) "Hentikan" else "Coba bunyikan")
                        }
                    }

                    Text("Durasi dering", color = Gray, modifier = Modifier.padding(top = 12.dp))
                    listOf(60 to "1 menit", 180 to "3 menit", 300 to "5 menit", 600 to "10 menit").forEach { (sec, lbl) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { TimerStore.setSettings(settings.copy(ringSeconds = sec)) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = settings.ringSeconds == sec, onClick = { TimerStore.setSettings(settings.copy(ringSeconds = sec)) })
                            Text(lbl)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Getar", modifier = Modifier.weight(1f))
                        Switch(checked = settings.vibrate, onCheckedChange = { TimerStore.setSettings(settings.copy(vibrate = it)) })
                    }

                    Text("Ikon status bar", color = Gray, modifier = Modifier.padding(top = 16.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tampilkan satuan")
                            Text("Huruf j, m, d di samping angka. Dimatikan: angka lebih besar.", color = Gray, fontSize = 12.sp)
                        }
                        Switch(checked = iconUnit, onCheckedChange = { iconUnit = it; IconStyle.setShowUnit(ctx, it) })
                    }
                    Text("Ukuran teks: $iconScale%", modifier = Modifier.padding(top = 8.dp))
                    Slider(
                        value = iconScale.toFloat(),
                        onValueChange = { iconScale = it.toInt(); IconStyle.setScale(ctx, iconScale) },
                        valueRange = 50f..100f
                    )
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Chip)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("08.59", color = Color.White, fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Image(previewBmp, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        "Ukuran terbesar dibatasi kotak ikon dari sistem (100%).",
                        color = Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                    )

                    if (Build.VERSION.SDK_INT >= 36) {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Chip di status bar")
                                Text(
                                    if (promo == false) "Nonaktif, ketuk Atur lalu aktifkan" else "Aktif",
                                    color = Gray, fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = { Promo.openSettings(ctx) }) { Text("Atur") }
                        }
                    }
                    Text(
                        "Versi: build ${Updater.currentBuild(ctx)}",
                        color = Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Selesai") } }
        )
    }

    if (showUp) {
        val u = up
        AlertDialog(
            onDismissRequest = { if (u !is UpState.Downloading) showUp = false },
            containerColor = CardBg,
            title = { Text("Pembaruan aplikasi") },
            text = {
                Column {
                    Text("Versi terpasang: build ${Updater.currentBuild(ctx)}", color = Gray)
                    Spacer(Modifier.height(10.dp))
                    when (u) {
                        is UpState.Checking -> Text("Memeriksa pembaruan...")
                        is UpState.Latest -> Text("Aplikasi sudah versi terbaru.")
                        is UpState.Available -> Text("Tersedia: build ${u.info.build} (${u.info.size / 1_000_000} MB)")
                        is UpState.Downloading -> {
                            Text("Mengunduh... ${(u.progress * 100).toInt()}%")
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
                        }
                        is UpState.Error -> Text("Gagal: ${u.msg}")
                        else -> {}
                    }
                }
            },
            confirmButton = {
                when (u) {
                    is UpState.Available -> TextButton(onClick = { doUpdate(u.info) }) { Text("Unduh & pasang") }
                    is UpState.Latest, is UpState.Error, is UpState.Idle -> TextButton(onClick = { checkUpdate() }) { Text("Periksa lagi") }
                    else -> {}
                }
            },
            dismissButton = {
                TextButton(onClick = { showUp = false }, enabled = u !is UpState.Downloading) { Text("Tutup") }
            }
        )
    }
}

/** Dialog menambah atau mengubah timer favorit (nama + durasi). */
@Composable
fun PresetDialog(initial: Preset?, onDismiss: () -> Unit, onSave: (Long, String) -> Unit) {
    var name by remember { mutableStateOf(if (initial == null || initial.name == DEFAULT_NAME) "" else initial.name) }
    val startMs = initial?.ms ?: 900_000L
    val hS = remember { mutableIntStateOf((startMs / 3_600_000L).toInt().coerceAtMost(99)) }
    val mS = remember { mutableIntStateOf(((startMs % 3_600_000L) / 60_000L).toInt()) }
    val sS = remember { mutableIntStateOf(((startMs % 60_000L) / 1000L).toInt()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(if (initial == null) "Tambahkan timer" else "Ubah timer") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    singleLine = true,
                    label = { Text("Nama timer") },
                    placeholder = { Text(DEFAULT_NAME) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Wheel(100, hS, width = 64.dp)
                    Dot()
                    Wheel(60, mS, width = 64.dp)
                    Dot()
                    Wheel(60, sS, width = 64.dp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(((hS.intValue * 60L + mS.intValue) * 60 + sS.intValue) * 1000, name)
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batalkan") } }
    )
}

/** Teks "Berbunyi dalam ..." dipisah supaya perubahan jam/menit hanya menyusun ulang bagian kecil ini. */
@Composable
fun ClockHint(chS: MutableIntState, cmS: MutableIntState, now: Long) {
    Text(
        "Berbunyi dalam " + fmtHuman(nextOccurrence(chS.intValue, cmS.intValue, now) - now),
        color = Gray, fontSize = 15.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        textAlign = TextAlign.Center
    )
}

@Composable
fun Dot() {
    Text("·", color = Color.White, fontSize = 36.sp, modifier = Modifier.padding(horizontal = 2.dp))
}

@Composable
fun TimerCard(t: TimerItem, now: Long, onRename: () -> Unit) {
    val rem = t.remaining(now)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val frac = if (t.totalMs > 0 && t.state != TState.RINGING) {
            (rem.toFloat() / t.totalMs).coerceIn(0f, 1f)
        } else 0f
        Hourglass(
            fraction = frac,
            state = t.state,
            startedAt = t.id,
            cardColor = CardBg,
            modifier = Modifier.size(width = 44.dp, height = 63.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (t.state == TState.RINGING) "Selesai" else fmtClock(rem),
                color = if (t.state == TState.PAUSED) Gray else Color.White,
                fontSize = 28.sp
            )
            // Ketuk nama untuk mengganti nama timer yang sedang berjalan
            Row(
                Modifier.clickable(onClick = onRename).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (t.state == TState.PAUSED) "${t.label} · dijeda" else t.label,
                    color = Gray, fontSize = 13.sp, modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.Edit, contentDescription = "Ubah nama", tint = Gray, modifier = Modifier.size(13.dp))
            }
        }
        if (t.state == TState.RINGING) {
            Button(onClick = { TimerStore.dismissRinging() }) { Text("Hentikan") }
        } else {
            IconButton(
                onClick = { if (t.state == TState.RUNNING) TimerStore.pause(t.id) else TimerStore.resume(t.id) },
                modifier = Modifier.size(44.dp).background(Accent, CircleShape)
            ) {
                Icon(
                    if (t.state == TState.RUNNING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    null, tint = Color.White
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { TimerStore.cancel(t.id) },
                modifier = Modifier.size(44.dp).background(Chip, CircleShape)
            ) { Icon(Icons.Filled.Close, null, tint = Color.White) }
        }
    }
}

/**
 * Roda putar tak berujung dengan snap, dibuat ringan supaya geseran mulus:
 *  - ukuran dan keburaman tiap angka diatur lewat graphicsLayer (hanya fase gambar, tanpa
 *    menyusun ulang atau mengukur ulang teks saat digeser),
 *  - teks dibuat sekali di awal,
 *  - nilai terpilih ditulis ke state yang tidak dibaca saat penyusunan, jadi layar utama tidak
 *    ikut disusun ulang pada setiap angka yang lewat.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Wheel(
    count: Int,
    value: MutableIntState,
    width: Dp = 88.dp
) {
    val itemH = 56.dp
    val itemPx = with(LocalDensity.current) { itemH.toPx() }
    val initial = remember { Snapshot.withoutReadObservation { value.intValue } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = count * 500 + initial - 1)
    val fling = rememberSnapFlingBehavior(state)
    val labels = remember(count) { Array(count) { "%02d".format(it) } }

    LaunchedEffect(state) {
        snapshotFlow {
            state.firstVisibleItemIndex + 1 + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
        }.distinctUntilChanged().collect { value.intValue = ((it % count) + count) % count }
    }

    LazyColumn(state = state, flingBehavior = fling, modifier = Modifier.width(width).height(itemH * 3)) {
        items(count * 1000) { i ->
            Box(
                Modifier
                    .height(itemH)
                    .width(width)
                    .graphicsLayer {
                        val info = state.layoutInfo
                        val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                        val t = if (item == null) {
                            0f
                        } else {
                            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                            val d = abs(item.offset + item.size / 2f - mid) / item.size
                            (1f - d).coerceIn(0f, 1f)
                        }
                        val s = 0.714f + 0.286f * t
                        scaleX = s
                        scaleY = s
                        alpha = 0.38f + 0.62f * t
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(labels[i % count], fontSize = 42.sp, color = Color.White)
            }
        }
    }
}

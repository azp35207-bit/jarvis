package com.godeye.jarvis

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.godeye.jarvis.data.AppSettings
import com.godeye.jarvis.data.CameraDevice
import com.godeye.jarvis.service.JarvisVoiceService
import com.godeye.jarvis.ui.MainViewModel
import com.godeye.jarvis.ui.camera.RtspLivePlayer
import com.godeye.jarvis.ui.components.JarvisCoreAnimation
import com.godeye.jarvis.ui.components.MiniRadar
import com.godeye.jarvis.ui.components.VoiceWaveform
import com.godeye.jarvis.ui.theme.*
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var wakeReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisGodEyeTheme {
                JarvisApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        wakeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == JarvisVoiceService.ACTION_WAKE_DETECTED) {
                    val spoken = intent.getStringExtra(JarvisVoiceService.EXTRA_SPOKEN) ?: ""
                    // ViewModel'e erişim için composition'da handle edilecek; basit broadcast
                }
            }
        }
        val filter = IntentFilter(JarvisVoiceService.ACTION_WAKE_DETECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(wakeReceiver, filter)
        }
    }

    override fun onStop() {
        super.onStop()
        wakeReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
        wakeReceiver = null
    }
}

@Composable
fun JarvisApp(vm: MainViewModel = viewModel()) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val playingCamera by vm.playingCamera.collectAsState()
    val pendingCode by vm.pendingCode.collectAsState()

    // Wake word broadcast
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == JarvisVoiceService.ACTION_WAKE_DETECTED) {
                    val spoken = intent.getStringExtra(JarvisVoiceService.EXTRA_SPOKEN) ?: ""
                    vm.onWakeWordDetected(spoken)
                }
            }
        }
        val filter = IntentFilter(JarvisVoiceService.ACTION_WAKE_DETECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        vm.setListening(false)
        val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            vm.submitCommand(spoken)
        }
    }

    LaunchedEffect(Unit) {
        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // RTSP full-screen player
    if (playingCamera != null) {
        RtspLivePlayer(
            rtspUrl = playingCamera!!.rtspUrl,
            cameraName = playingCamera!!.name,
            onClose = { vm.stopCameraPlayer() }
        )
        return
    }

    // Kod onay dialogu
    if (pendingCode != null) {
        AlertDialog(
            onDismissRequest = { vm.cancelCodeExecution() },
            title = { Text("Güvenli Kod Çalıştırma Onayı", color = NeonCyan) },
            text = {
                Column {
                    Text("Dil: ${pendingCode!!.language}", color = BrightText)
                    Spacer(Modifier.height(8.dp))
                    Text("Kod:", color = SubtleText, fontSize = 12.sp)
                    Surface(
                        color = CardNavy,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderCyan),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            pendingCode!!.code.take(500),
                            color = BrightText,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Bu kod Windows bilgisayarınızda izole ortamda çalıştırılacak. Tehlikeli sistem komutları sunucu tarafında engellenir. Onaylıyor musunuz?",
                        color = SubtleText,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(onClick = { vm.confirmCodeExecution() }) {
                    Text("Onayla ve Çalıştır")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelCodeExecution() }) {
                    Text("İptal", color = AlertRed)
                }
            },
            containerColor = DeepNavy
        )
    }

    Scaffold(
        containerColor = VoidBlack,
        bottomBar = {
            NavigationBar(containerColor = DeepNavy) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Hub, contentDescription = "Merkez") },
                    label = { Text("GOD EYE") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Videocam, contentDescription = "Kameralar") },
                    label = { Text("Kamera") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Computer, contentDescription = "PC") },
                    label = { Text("PC Bağlantı") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Ayarlar") },
                    label = { Text("Ayarlar") }
                )
            }
        }
    ) { pad ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VoidBlack)
                .padding(pad)
        ) {
            when (selectedTab) {
                0 -> HomeScreen(
                    vm = vm,
                    onMicClick = {
                        vm.setListening(true)
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS sizi dinliyor...")
                        }
                        try {
                            speechLauncher.launch(intent)
                        } catch (_: Exception) {
                            vm.setListening(false)
                        }
                    },
                    onOpenMaps = {
                        val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
                        context.startActivity(mapIntent)
                    }
                )
                1 -> CamerasScreen(vm)
                2 -> PcBridgeScreen(vm)
                3 -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onMicClick: () -> Unit,
    onOpenMaps: () -> Unit
) {
    val metrics by vm.metrics.collectAsState()
    val messages by vm.messages.collectAsState()
    val isListening by vm.isListening.collectAsState()
    val wakeActive by vm.wakeServiceActive.collectAsState()
    var inputText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("JARVIS GOD EYE", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 2.sp)
                Text(
                    text = when {
                        isListening -> "● MİKROFON AKTİF"
                        wakeActive -> "● UYANDIRMA DİNLEMEDE"
                        else -> "● HAZIR"
                    },
                    color = when {
                        isListening -> SafeGreen
                        wakeActive -> NeonCyan
                        else -> SubtleText
                    },
                    fontSize = 11.sp
                )
            }
            MiniRadar()
        }

        Spacer(Modifier.height(8.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            JarvisCoreAnimation(isListening = isListening || wakeActive, modifier = Modifier.size(185.dp))
        }

        VoiceWaveform(active = isListening || wakeActive, modifier = Modifier.fillMaxWidth().height(28.dp))

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricChip("PİL", "%${metrics.batteryPercent}", Modifier.weight(1f))
            MetricChip("RAM", "${metrics.ramUsedMb}/${metrics.ramTotalMb}", Modifier.weight(1f))
            MetricChip("DEP", String.format(Locale.US, "%.0fG", metrics.storageFreeGb), Modifier.weight(1f))
            IconButton(
                onClick = onOpenMaps,
                modifier = Modifier.background(CardNavy, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Default.Map, contentDescription = "Harita", tint = NeonCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(messages) { msg ->
                Surface(
                    color = if (msg.isUser) ElectricBlue.copy(alpha = 0.22f) else CardNavy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (msg.isUser) ElectricBlue else BorderCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            text = if (msg.isUser) "SİZ • ${msg.timestamp}" else "JARVIS • ${msg.timestamp}",
                            color = NeonCyan,
                            fontSize = 10.sp
                        )
                        Text(text = msg.text, color = BrightText, fontSize = 13.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Komut veya soru yazın...", color = SubtleText) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = BorderCyan,
                    focusedTextColor = BrightText,
                    unfocusedTextColor = BrightText
                )
            )
            IconButton(
                onClick = {
                    vm.submitCommand(inputText)
                    inputText = ""
                },
                modifier = Modifier.background(ElectricBlue, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Default.Send, contentDescription = "Gönder", tint = Color.White)
            }
            IconButton(
                onClick = onMicClick,
                modifier = Modifier.background(if (isListening) AlertRed else NeonCyan, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Default.Mic, contentDescription = "Konuş", tint = VoidBlack)
            }
        }
    }
}

@Composable
fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = CardNavy,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderCyan),
        modifier = modifier
    ) {
        Column(Modifier.padding(vertical = 6.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = SubtleText, fontSize = 10.sp)
            Text(value, color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
fun CamerasScreen(vm: MainViewModel) {
    val cameras by vm.cameras.collectAsState()
    var name by remember { mutableStateOf("") }
    var rtsp by remember { mutableStateOf("") }
    var onvif by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("YETKİLİ KAMERALAR (RTSP / ONVIF)", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Canlı izlemek için kameranın yanındaki oynat butonuna basın. Yerel ağ RTSP desteklenir.",
            color = SubtleText,
            fontSize = 12.sp
        )
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Kamera Adı") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = rtsp, onValueChange = { rtsp = it }, label = { Text("RTSP URL (rtsp://...)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = onvif, onValueChange = { onvif = it }, label = { Text("ONVIF Host (opsiyonel)") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                vm.addCamera(name, rtsp, onvif)
                name = ""; rtsp = ""; onvif = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Kamera Ekle")
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cameras, key = { it.id }) { cam ->
                Surface(
                    color = CardNavy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BorderCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(cam.name, color = BrightText, fontWeight = FontWeight.Bold)
                            Text(cam.rtspUrl, color = SubtleText, fontSize = 11.sp)
                        }
                        IconButton(onClick = { vm.playCamera(cam) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Canlı İzle", tint = SafeGreen)
                        }
                        IconButton(onClick = { vm.removeCamera(cam.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Sil", tint = AlertRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PcBridgeScreen(vm: MainViewModel) {
    val pcStatus by vm.pcStatus.collectAsState()
    var codeText by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf("python") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("WINDOWS BİLGİSAYAR KÖPRÜSÜ", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Durum: $pcStatus", color = BrightText)
        Button(onClick = { vm.checkPcConnection() }, modifier = Modifier.fillMaxWidth()) {
            Text("Bağlantıyı Test Et / Yeniden Bağlan")
        }
        Button(onClick = { vm.sendPcAction("lock_screen") }, modifier = Modifier.fillMaxWidth()) {
            Text("Bilgisayar Ekranını Kilitle")
        }

        HorizontalDivider(color = BorderCyan)
        Text("GÜVENLİ KOD ÇALIŞTIRMA", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            "Kod kullanıcı onayı olmadan çalıştırılmaz. Tehlikeli sistem komutları Windows tarafında engellenir.",
            color = SubtleText,
            fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("python", "powershell", "cmd").forEach { lang ->
                FilterChip(
                    selected = selectedLang == lang,
                    onClick = { selectedLang = lang },
                    label = { Text(lang) }
                )
            }
        }
        OutlinedTextField(
            value = codeText,
            onValueChange = { codeText = it },
            label = { Text("Kod / Komut") },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            maxLines = 6
        )
        Button(
            onClick = {
                if (codeText.isNotBlank()) {
                    val action = when (selectedLang) {
                        "powershell" -> "run_powershell"
                        "cmd" -> "run_cmd"
                        else -> "run_python"
                    }
                    // Onay diyaloğu için pending'e koy
                    vm.submitCommand(
                        when (selectedLang) {
                            "powershell" -> "powershell çalıştır: $codeText"
                            "cmd" -> "cmd çalıştır: $codeText"
                            else -> "python çalıştır: $codeText"
                        }
                    )
                    codeText = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Kodu Gönder (Onay İstenecek)")
        }
        Text(
            "Not: Bilgisayar IP, port ve eşleşme token'ı Ayarlar bölümünden tanımlanır. " +
                "Windows tarafında pc_companion/jarvis_pc_server.py çalıştırılmalıdır.",
            color = SubtleText, fontSize = 12.sp
        )
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val current by vm.settings.collectAsState()
    val wakeActive by vm.wakeServiceActive.collectAsState()
    var wakeWord by remember(current) { mutableStateOf(current.wakeWord) }
    var sleepCmd by remember(current) { mutableStateOf(current.sleepCommand) }
    var rate by remember(current) { mutableFloatStateOf(current.speechRate) }
    var female by remember(current) { mutableStateOf(current.preferFemaleVoice) }
    var apiUrl by remember(current) { mutableStateOf(current.aiEndpointUrl) }
    var apiKey by remember(current) { mutableStateOf(current.aiApiKey) }
    var pcIp by remember(current) { mutableStateOf(current.pcHostIp) }
    var pcToken by remember(current) { mutableStateOf(current.pcPairingToken) }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("JARVIS AYARLARI", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp) }

        item {
            Text("UYANDIRMA KELİMESİ (ALWAYS-ON)", color = NeonCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        item {
            OutlinedTextField(
                value = wakeWord,
                onValueChange = { wakeWord = it },
                label = { Text("Uyandırma Kelimesi") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Her Zaman Dinle", color = BrightText)
                    Text(
                        if (wakeActive) "Servis aktif – arka planda dinliyor" else "Kapalı",
                        color = if (wakeActive) SafeGreen else SubtleText,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = wakeActive,
                    onCheckedChange = { enabled ->
                        if (enabled) vm.startWakeService() else vm.stopWakeService()
                    }
                )
            }
        }
        item {
            Text(
                "Not: Sürekli dinleme pil tüketir. Ultra-düşük güç için Porcupine gibi native model gerekir; bu sürüm SpeechRecognizer ile pratik always-on sağlar.",
                color = SubtleText,
                fontSize = 11.sp
            )
        }

        item { OutlinedTextField(value = sleepCmd, onValueChange = { sleepCmd = it }, label = { Text("Uyku Komutu") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Text("Konuşma Hızı: ${String.format(Locale.US, "%.1fx", rate)}", color = BrightText)
            Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.8f)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Kadın Sesi Tercih Et", color = BrightText)
                Switch(checked = female, onCheckedChange = { female = it })
            }
        }
        item { OutlinedTextField(value = apiUrl, onValueChange = { apiUrl = it }, label = { Text("AI API Endpoint URL") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("AI API Key (yerel kaydedilir)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = pcIp, onValueChange = { pcIp = it }, label = { Text("Windows PC IP Adresi") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = pcToken, onValueChange = { pcToken = it }, label = { Text("PC Eşleşme Token") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(
                onClick = {
                    vm.saveSettings(
                        AppSettings(
                            wakeWord = wakeWord,
                            sleepCommand = sleepCmd,
                            speechRate = rate,
                            preferFemaleVoice = female,
                            aiEndpointUrl = apiUrl,
                            aiApiKey = apiKey,
                            pcHostIp = pcIp,
                            pcPort = current.pcPort,
                            pcPairingToken = pcToken
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Ayarları Kaydet")
            }
        }
    }
}

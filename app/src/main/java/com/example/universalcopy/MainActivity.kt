package com.example.universalcopy

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.universalcopy.ui.theme.UniversalCopyTheme

private val Rose = Color(0xFF4169E1)
private val DeepRose = Color(0xFF1F3FA8)
private val Ink = Color(0xFF071A33)
private val MutedInk = Color(0xFF5D6F89)
private val Cream = Color(0xFFFFFFFF)
private val SoftPink = Color(0xFFEEF4FF)
private val Border = Color(0xFFC6D6FF)

data class SharedSnippet(val text: String, val source: String, val time: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val sharedText = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            else -> ""
        }
        val savedRoom = getSharedPreferences("copy_bloom", Context.MODE_PRIVATE).getString("room_code", "").orEmpty()
        if (sharedText.isNotBlank() && savedRoom.isNotBlank()) {
            ClipboardUploadWorker.enqueue(applicationContext, savedRoom, sharedText)
            Toast.makeText(this, "Sending to Universal Copy", Toast.LENGTH_SHORT).show()
            if (intent?.action == Intent.ACTION_PROCESS_TEXT) {
                setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, sharedText))
            }
            finish()
            return
        }
        setContent { UniversalCopyTheme { UniversalCopyApp(sharedText) } }
    }
}

@Composable
fun UniversalCopyApp(initialText: String = "") {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("copy_bloom", Context.MODE_PRIVATE) }
    val sync = remember { FirebaseClipboard(context.applicationContext) }
    var draft by remember { mutableStateOf(initialText) }
    var roomCode by remember { mutableStateOf(preferences.getString("room_code", "").orEmpty()) }
    var activeRoom by remember { mutableStateOf(roomCode) }
    var syncMessage by remember { mutableStateOf(if (sync.isConfigured) "Enter a code to connect" else "Firebase setup required") }
    var snippets by remember { mutableStateOf(emptyList<SharedSnippet>()) }
    var devices by remember { mutableStateOf(emptyList<ConnectedDevice>()) }
    DisposableEffect(Unit) { onDispose { sync.close() } }
    LaunchedEffect(activeRoom) {
        if (activeRoom.isNotEmpty()) {
            syncMessage = "Connecting…"
            sync.connect(activeRoom, onClips = { clips ->
                snippets = clips.map { SharedSnippet(it.text, it.device, "Synced") }
                syncMessage = "Connected — ${clips.size} copied item${if (clips.size == 1) "" else "s"}"
            }, onDevices = { devices = it }, onError = { syncMessage = it })
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Cream) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            TopBar(activeRoom.isNotEmpty(), devices.count { it.online })
            Spacer(Modifier.height(18.dp))
            WelcomeCard(
                roomCode = roomCode,
                activeRoom = activeRoom,
                status = syncMessage,
                onCodeChange = { roomCode = it.uppercase().filter(Char::isLetterOrDigit).take(12) },
                onConnect = {
                    if (roomCode.length < 4) syncMessage = "Use at least 4 letters or numbers"
                    else {
                        preferences.edit().putString("room_code", roomCode).apply()
                        activeRoom = roomCode
                    }
                },
                onCopyCode = { if (activeRoom.isNotEmpty()) copyText(context, activeRoom, "Room code copied") }
            )
            if (activeRoom.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                ConnectedDevicesCard(devices)
            }
            Spacer(Modifier.height(24.dp))
            Text("Share something", style = MaterialTheme.typography.titleLarge, color = Ink, fontWeight = FontWeight.Bold)
            Text("Paste text below and it’ll appear on your connected devices.", color = MutedInk, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            OutlinedTextField(
                value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 5,
                placeholder = { Text("Type or paste anything…", color = Color(0xFF7B8EA8)) }, shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Rose, unfocusedBorderColor = Border, focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                trailingIcon = { IconButton(onClick = { draft = readClipboard(context) }) { Text("▣", color = Rose, fontSize = 22.sp) } }
            )
            Button(
                onClick = {
                    if (activeRoom.isEmpty()) Toast.makeText(context, "Connect with a room code first", Toast.LENGTH_SHORT).show()
                    else if (draft.isBlank()) Toast.makeText(context, "Add some text first", Toast.LENGTH_SHORT).show()
                    else {
                        ClipboardUploadWorker.enqueue(context.applicationContext, activeRoom, draft.trim())
                        draft = ""
                        Toast.makeText(context, "Sending to Universal Copy…", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(54.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Rose)
            ) { Text("Send to my devices  ↑", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

            Row(modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent copies", style = MaterialTheme.typography.titleLarge, color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (activeRoom.isNotEmpty()) Text(
                    "Delete all", color = Rose, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        sync.clearClips(activeRoom) { error ->
                            Toast.makeText(context, error ?: "Shared clipboard cleared", Toast.LENGTH_SHORT).show()
                        }
                    }.padding(8.dp)
                ) else Text("Offline", color = MutedInk, modifier = Modifier.padding(8.dp))
            }
            if (snippets.isEmpty()) EmptyHistory() else snippets.take(5).forEach { snippet ->
                SnippetCard(snippet) { copyText(context, snippet.text) }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun TopBar(connected: Boolean, onlineCount: Int) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(Rose, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { Text("C", color = Color.White, fontWeight = FontWeight.Black, fontSize = 23.sp) }
        Column(Modifier.padding(start = 11.dp).weight(1f)) {
            Text("CopyBloom", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text("Your clipboard, everywhere", color = MutedInk, fontSize = 12.sp)
        }
        Box(Modifier.background(Color.White, CircleShape).padding(horizontal = 11.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(if (connected) Color(0xFF2E8B57) else Color(0xFFB6C3D4), CircleShape))
                Text(if (connected) "  $onlineCount online" else "  Offline", color = MutedInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ConnectedDevicesCard(devices: List<ConnectedDevice>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Connected devices", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (devices.isEmpty()) {
                Text("Looking for devices…", color = MutedInk, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            } else devices.sortedByDescending { it.online }.forEach { device ->
                Row(Modifier.fillMaxWidth().padding(top = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(if (device.online) Color(0xFF2E8B57) else Color(0xFFB6C3D4), CircleShape))
                    Text(device.name, color = Ink, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 9.dp).weight(1f))
                    Text(if (device.online) "Online" else "Offline", color = if (device.online) Color(0xFF4C8C61) else MutedInk, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(
    roomCode: String,
    activeRoom: String,
    status: String,
    onCodeChange: (String) -> Unit,
    onConnect: () -> Unit,
    onCopyCode: () -> Unit
) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SoftPink), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Text(if (activeRoom.isEmpty()) "JOIN A SHARED CLIPBOARD" else "CONNECTED & READY", color = DeepRose, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text("Your words, wherever\nyou need them.", color = Ink, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 7.dp))
            Text("Use the same private code on every device", color = MutedInk, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
            OutlinedTextField(
                value = roomCode, onValueChange = onCodeChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("e.g. BLOOM482") }, shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Rose, unfocusedBorderColor = Border, focusedContainerColor = Color.White.copy(.72f), unfocusedContainerColor = Color.White.copy(.72f))
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onConnect, colors = ButtonDefaults.buttonColors(containerColor = DeepRose), shape = RoundedCornerShape(12.dp)) { Text(if (activeRoom.isEmpty()) "Connect" else "Switch room") }
                if (activeRoom.isNotEmpty()) Text("Copy code", color = Rose, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onCopyCode).padding(12.dp))
            }
            Text(status, color = MutedInk, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun SnippetCard(snippet: SharedSnippet, onCopy: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onCopy), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(0.dp)) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(SoftPink, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Text("T", color = Rose, fontWeight = FontWeight.Black) }
            Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                Text(snippet.text, color = Ink, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                Text("${snippet.source}  ·  ${snippet.time}", color = MutedInk, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            }
            Text("□", color = Rose, fontSize = 20.sp)
        }
    }
}

@Composable
private fun EmptyHistory() {
    Box(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(17.dp)).padding(28.dp), contentAlignment = Alignment.Center) {
        Text("Nothing here yet — your shared text will appear here.", color = MutedInk)
    }
}

private fun readClipboard(context: Context): String {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
}

private fun copyText(context: Context, text: String, message: String = "Copied to clipboard") {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("CopyBloom text", text))
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun UniversalCopyPreview() { UniversalCopyTheme { UniversalCopyApp() } }

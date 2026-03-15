package com.example.healthagent.ui.screen

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.healthagent.data.model.Message
import com.example.healthagent.data.model.MessageRole
import com.example.healthagent.ui.navigation.Screen
import com.example.healthagent.ui.viewmodel.ChatViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(navController: NavController) {
    val viewModel: ChatViewModel = viewModel()
    val context = LocalContext.current

    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val error by viewModel.error.collectAsState()
    val showEmergencyDialog by viewModel.emergencyServicesDialogVisible.collectAsState()
    val emergencySummary by viewModel.emergencySummary.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val audioPermission = rememberPermissionState(Manifest.permission.RECORD_AUDIO)

    LaunchedEffect(Unit) { viewModel.showWelcomeMessageIfNeeded() }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            coroutineScope.launch { listState.animateScrollToItem(messages.size - 1) }
        }
    }

    // Emergency services dialog
    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissEmergencyServicesDialog() },
            icon = { Icon(Icons.Default.LocalHospital, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Contact Emergency Services?", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("This will call 911 and share your location.")
                    emergencySummary?.let {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Medical Summary for responders:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    } ?: run {
                        if (isLoading) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Preparing medical summary…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))
                        context.startActivity(callIntent)
                        viewModel.dismissEmergencyServicesDialog()
                        viewModel.clearEmergencySummary()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Call 911") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.dismissEmergencyServicesDialog()
                    viewModel.clearEmergencySummary()
                }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Health Assistant") },
                actions = {
                    IconButton(onClick = { navController.navigate(Screen.SymptomLog.route) }) {
                        Icon(Icons.Default.MonitorHeart, contentDescription = "Symptom Journal")
                    }
                    IconButton(onClick = { navController.navigate(Screen.MedicalProfile.route) }) {
                        Icon(Icons.Default.Person, contentDescription = "Medical Profile")
                    }
                    IconButton(onClick = { navController.navigate(Screen.EmergencyContacts.route) }) {
                        Icon(Icons.Default.Contacts, contentDescription = "Emergency Contacts")
                    }
                    IconButton(onClick = {
                        viewModel.showEmergencyServicesDialog()
                        viewModel.requestEmergencySummary()
                    }) {
                        Icon(Icons.Default.LocalHospital, contentDescription = "Emergency Services", tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            Column {
                error?.let { errorMsg ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = errorMsg,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearError() }) {
                                Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Type a message…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    if (inputText.isBlank()) {
                        // Mic button
                        FilledIconButton(
                            onClick = {
                                if (audioPermission.status.isGranted) {
                                    if (isRecording) viewModel.stopRecordingAndSend()
                                    else viewModel.startRecording()
                                } else {
                                    audioPermission.launchPermissionRequest()
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isRecording) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = if (isRecording) "Stop Recording" else "Record"
                            )
                        }
                    } else {
                        // Send button
                        FilledIconButton(
                            onClick = {
                                val text = inputText.trim()
                                if (text.isNotEmpty() && !isLoading) {
                                    viewModel.sendTextMessage(text)
                                    inputText = ""
                                }
                            },
                            enabled = !isLoading
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Your conversation starts here",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message = message)
                    }
                    if (isLoading) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                CircularProgressIndicator(modifier = Modifier.padding(8.dp).size(20.dp))
                            }
                        }
                    }
                }
            }

            if (isRecording) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 80.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Recording… tap mic to send",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: Message) {
    val isUser = message.role == MessageRole.USER
    val bubbleColor = if (isUser) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.secondaryContainer
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSecondaryContainer
    val shape = if (isUser) RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp)
    else RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
    val arrangement = if (isUser) Arrangement.End else Arrangement.Start
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val emotionLabel = if (!isUser && message.emotion.isNotBlank() && message.emotion != "neutral") {
        when (message.emotion) {
            "distress" -> "Responding with care"
            "anxiety" -> "Calm & reassuring"
            "sadness" -> "Gentle & supportive"
            "happiness" -> "Glad to hear"
            "encouragement" -> "Encouraging"
            else -> null
        }
    } else null

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = arrangement
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(bubbleColor)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            emotionLabel?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Text(text = message.content, color = textColor, style = MaterialTheme.typography.bodyMedium)
            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = timeFormat.format(Date(message.timestamp)),
                    color = textColor.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

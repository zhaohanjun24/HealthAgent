package com.example.healthagent.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.healthagent.data.model.Symptom
import com.example.healthagent.ui.viewmodel.SymptomViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomLogScreen(navController: NavController) {
    val viewModel: SymptomViewModel = viewModel()
    val symptoms by viewModel.symptoms.collectAsState()
    var showDialog by remember { mutableStateOf(false) }

    // Form state
    var symName by remember { mutableStateOf("") }
    var symSeverity by remember { mutableStateOf(0f) }
    var symDuration by remember { mutableStateOf("") }
    var symBodyArea by remember { mutableStateOf("") }
    var symNotes by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    val reset = {
        symName = ""; symSeverity = 0f; symDuration = ""; symBodyArea = ""; symNotes = ""
        nameError = false; showDialog = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Symptom Journal") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Log Symptom")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Log and track your symptoms over time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (symptoms.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No symptoms logged yet.\nTap + to add one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(symptoms, key = { it.id }) { symptom ->
                        SymptomCard(
                            symptom = symptom,
                            onResolve = { viewModel.resolveSymptom(symptom) },
                            onDelete = { viewModel.deleteSymptom(symptom) }
                        )
                    }
                }
            }
        }
    }

    // Add symptom dialog
    if (showDialog) {
        AlertDialog(
            onDismissRequest = reset,
            title = { Text("Log a Symptom") },
            text = {
                Column {
                    OutlinedTextField(
                        value = symName,
                        onValueChange = { symName = it; nameError = false },
                        label = { Text("Symptom *") },
                        placeholder = { Text("e.g. headache, nausea") },
                        isError = nameError,
                        supportingText = if (nameError) ({ Text("Required") }) else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Severity: ${symSeverity.toInt()} / 10",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = symSeverity,
                        onValueChange = { symSeverity = it },
                        valueRange = 0f..10f,
                        steps = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = symDuration,
                        onValueChange = { symDuration = it },
                        label = { Text("Duration (optional)") },
                        placeholder = { Text("e.g. 2 hours, since morning") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = symBodyArea,
                        onValueChange = { symBodyArea = it },
                        label = { Text("Body area (optional)") },
                        placeholder = { Text("e.g. head, chest, left arm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = symNotes,
                        onValueChange = { symNotes = it },
                        label = { Text("Notes (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (symName.isBlank()) { nameError = true; return@Button }
                    viewModel.addSymptom(symName, symSeverity.toInt(), symDuration, symBodyArea, symNotes)
                    reset()
                }) { Text("Log") }
            },
            dismissButton = { TextButton(onClick = reset) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SymptomCard(
    symptom: Symptom,
    onResolve: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val isResolved = symptom.status == "resolved"
    val severityColor = when {
        symptom.severity >= 7 -> MaterialTheme.colorScheme.error
        symptom.severity >= 4 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isResolved)
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = symptom.name.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SuggestionChip(
                        onClick = {},
                        label = {
                            Text(
                                "Severity ${symptom.severity}/10",
                                style = MaterialTheme.typography.labelSmall,
                                color = severityColor
                            )
                        }
                    )
                }
                if (symptom.bodyArea.isNotBlank()) {
                    Text(
                        text = "Area: ${symptom.bodyArea}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (symptom.duration.isNotBlank()) {
                    Text(
                        text = "Duration: ${symptom.duration}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (symptom.notes.isNotBlank()) {
                    Text(
                        text = symptom.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Text(
                    text = dateFormat.format(Date(symptom.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (isResolved) {
                    Text(
                        text = "Resolved",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (!isResolved) {
                IconButton(onClick = onResolve) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Mark resolved",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

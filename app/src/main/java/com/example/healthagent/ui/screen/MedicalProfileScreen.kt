package com.example.healthagent.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.healthagent.data.model.UserProfile
import com.example.healthagent.ui.navigation.Screen
import com.example.healthagent.ui.viewmodel.MedicalProfileViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalProfileScreen(navController: NavController) {
    val viewModel: MedicalProfileViewModel = viewModel()
    val existing by viewModel.profile.collectAsState()

    // Identity
    var preferredName by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf("") }
    // Physical
    var weight by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var bloodType by remember { mutableStateOf("") }
    // Medical
    var conditions by remember { mutableStateOf("") }
    var medications by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf("") }
    // Care
    var physician by remember { mutableStateOf("") }
    var insurance by remember { mutableStateOf("") }
    var emergencyEmail by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    LaunchedEffect(existing) {
        existing?.let {
            preferredName = it.preferredName; dob = it.dateOfBirth; age = it.age
            sex = it.sex; weight = it.weight; height = it.height
            bloodType = it.bloodType; conditions = it.conditions
            medications = it.medications; allergies = it.allergies
            physician = it.primaryPhysician; insurance = it.insuranceInfo
            emergencyEmail = it.emergencyEmail; notes = it.notes
        }
    }

    val goToChat = {
        navController.navigate(Screen.Chat.route) {
            popUpTo(Screen.MedicalProfile.route) { inclusive = true }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Medical Profile") },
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                "This helps your assistant provide better guidance.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            SectionHeader("Identity")
            ProfileField("Preferred name", preferredName) { preferredName = it }
            ProfileField("Date of birth (DD/MM/YYYY)", dob) { dob = it }
            ProfileField("Age", age) { age = it }
            ProfileField("Sex", sex, placeholder = "Male / Female / Other") { sex = it }

            SectionHeader("Physical")
            ProfileField("Weight (kg / lbs)", weight) { weight = it }
            ProfileField("Height (cm / ft)", height) { height = it }
            ProfileField("Blood type", bloodType, placeholder = "e.g. A+, O-") { bloodType = it }

            SectionHeader("Medical history")
            ProfileField("Chronic conditions", conditions, minLines = 2) { conditions = it }
            ProfileField("Current medications", medications, minLines = 2) { medications = it }
            ProfileField("Allergies", allergies) { allergies = it }

            SectionHeader("Care team & emergency")
            ProfileField("Primary physician", physician) { physician = it }
            ProfileField("Insurance info", insurance) { insurance = it }
            ProfileField("Emergency report email", emergencyEmail, placeholder = "Incident reports sent here") { emergencyEmail = it }

            SectionHeader("Other notes")
            ProfileField("Additional notes", notes, minLines = 3) { notes = it }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    viewModel.saveProfile(
                        UserProfile(
                            preferredName = preferredName.trim(),
                            dateOfBirth = dob.trim(),
                            age = age.trim(),
                            sex = sex.trim(),
                            weight = weight.trim(),
                            height = height.trim(),
                            bloodType = bloodType.trim(),
                            conditions = conditions.trim(),
                            medications = medications.trim(),
                            allergies = allergies.trim(),
                            primaryPhysician = physician.trim(),
                            insuranceInfo = insurance.trim(),
                            emergencyEmail = emergencyEmail.trim(),
                            notes = notes.trim()
                        ),
                        goToChat
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { Text("Save & Continue") }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { viewModel.skipProfile(goToChat) },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { Text("Skip for now") }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
    HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    placeholder: String = "",
    minLines: Int = 1,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        minLines = minLines,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    )
}

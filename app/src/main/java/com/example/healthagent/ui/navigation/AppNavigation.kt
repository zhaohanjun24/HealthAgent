package com.example.healthagent.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.healthagent.ui.screen.ChatScreen
import com.example.healthagent.ui.screen.EmergencyContactsScreen
import com.example.healthagent.ui.screen.MedicalProfileScreen
import com.example.healthagent.ui.screen.RegisterScreen
import com.example.healthagent.ui.screen.SplashScreen
import com.example.healthagent.ui.screen.SymptomLogScreen

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Register : Screen("register")
    object MedicalProfile : Screen("medical_profile")
    object Chat : Screen("chat")
    object EmergencyContacts : Screen("emergency_contacts")
    object SymptomLog : Screen("symptom_log")
}

@Composable
fun AppNavigation(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Screen.Splash.route) {
        composable(Screen.Splash.route) {
            SplashScreen(navController)
        }
        composable(Screen.Register.route) {
            RegisterScreen(navController)
        }
        composable(Screen.MedicalProfile.route) {
            MedicalProfileScreen(navController)
        }
        composable(Screen.Chat.route) {
            ChatScreen(navController)
        }
        composable(Screen.EmergencyContacts.route) {
            EmergencyContactsScreen(navController)
        }
        composable(Screen.SymptomLog.route) {
            SymptomLogScreen(navController)
        }
    }
}

package com.envisio.astra

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.billing.AccessSnapshot
import com.envisio.astra.auth.AuthRepository
import com.envisio.astra.profile.StudentProfile
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val email = intent.getStringExtra(EXTRA_EMAIL).orEmpty()
        val container = (application as AssistantApplication).container
        setContent {
            val drawer = rememberDrawerState(DrawerValue.Closed); val scope = rememberCoroutineScope()
            var profile by remember { mutableStateOf(StudentProfile(email = email)) }
            var access by remember { mutableStateOf<AccessSnapshot?>(null) }
            var editing by remember { mutableStateOf(false) }; var saving by remember { mutableStateOf(false) }; var message by remember { mutableStateOf("Loading account…") }
            var changingPassword by remember { mutableStateOf(false) }; var passwordSaving by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                runCatching {
                    withContext(Dispatchers.IO) { profile = container.profileClient.load(); val result = container.accessClient.snapshot(); if (result is com.envisio.astra.core.util.AppResult.Success) access = result.data }
                }.onSuccess { message = "" }.onFailure { message = "Profile could not be loaded." }
            }
            AstraTheme {
                ModalNavigationDrawer(drawerState = drawer, drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() }, { startActivity(Intent(this, SettingsActivity::class.java)) }, { startActivity(Intent(this, com.envisio.astra.payments.PaymentActivity::class.java).putExtra("email", email)) }, { }, { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() }, { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) }) {
                    Surface(Modifier.fillMaxSize(), color = MatteBlack) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                            IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                            ProfileHeader(profile, access); Spacer(Modifier.height(12.dp))
                            if (editing) ProfileEditor(profile, saving, { editing = false }) { first, last, phone, school, level ->
                                saving = true; scope.launch { runCatching { withContext(Dispatchers.IO) { container.profileClient.update(first, last, phone, school, level) } }.onSuccess { profile = it; editing = false; message = "Profile saved." }.onFailure { message = "Profile could not be saved." }; saving = false }
                            } else Button(onClick = { editing = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) { Text("Edit student profile") }
                            Spacer(Modifier.height(12.dp))
                            ProfileCard("Saved student information") { InfoRow("First name", profile.firstName?.ifBlank { "Not set" } ?: "Not set"); InfoRow("Last name", profile.lastName?.ifBlank { "Not set" } ?: "Not set"); InfoRow("Phone", profile.phone?.ifBlank { "Not set" } ?: "Not set"); InfoRow("School", profile.school?.ifBlank { "Not set" } ?: "Not set"); InfoRow("Class/course", profile.studyLevel?.ifBlank { "Not set" } ?: "Not set") }
                            Spacer(Modifier.height(12.dp))
                            ProfileCard("Study account") { InfoRow("Plan", access?.plan ?: "free_trial"); InfoRow("Credits remaining", access?.credits?.toString() ?: "—"); InfoRow("Email status", if (profile.emailVerifiedAt != null) "Verified" else "Unverified"); InfoRow("Referral code", profile.referralCode ?: "Not available") }
                            Spacer(Modifier.height(12.dp))
                            ProfileCard("Security & support") { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Security, null, tint = AccentPurple); Spacer(Modifier.width(8.dp)); Text("Change your password securely inside Astra.", color = TextSecondary, fontSize = 13.sp) }; Spacer(Modifier.height(8.dp)); Button(onClick = { changingPassword = !changingPassword }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) { Text(if (changingPassword) "Close password form" else "Change password") }; if (changingPassword) { Spacer(Modifier.height(10.dp)); PasswordEditor(passwordSaving) { newPassword -> passwordSaving = true; scope.launch { runCatching { withContext(Dispatchers.IO) { AuthRepository().updatePassword(newPassword) } }.onSuccess { message = "Password changed successfully."; changingPassword = false }.onFailure { message = "Password could not be changed. Sign in again and retry." }; passwordSaving = false } } }; Spacer(Modifier.height(8.dp)); Text("Forgot your password? Use Forgot password on the sign-in screen to receive a secure reset link.", color = TextSecondary, fontSize = 13.sp) }
                            if (message.isNotBlank()) Text(message, color = AccentPurple, modifier = Modifier.padding(top = 10.dp))
                            Text("Educational study assistant", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 18.dp))
                        }
                    }
                }
            }
        }
    }

    @Composable private fun ProfileHeader(profile: StudentProfile, access: AccessSnapshot?) {
        val displayName = (profile.firstName.orEmpty() + " " + profile.lastName.orEmpty()).trim().ifBlank { "Student account" }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface)) { Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.AccountCircle, null, tint = AccentPurple, modifier = Modifier.size(64.dp)); Text(displayName, color = TextPrimary, fontSize = 22.sp); Text(profile.email, color = TextSecondary, fontSize = 13.sp); Spacer(Modifier.height(6.dp)); Text(if (access?.verified == true) "Verified Astra student" else "Verification required", color = AccentPurple, fontSize = 12.sp) } }
    }

    @Composable private fun ProfileEditor(p: StudentProfile, saving: Boolean, cancel: () -> Unit, save: (String, String, String, String, String) -> Unit) {
        var first by remember(p) { mutableStateOf(p.firstName.orEmpty()) }; var last by remember(p) { mutableStateOf(p.lastName.orEmpty()) }; var phone by remember(p) { mutableStateOf(p.phone.orEmpty()) }; var school by remember(p) { mutableStateOf(p.school.orEmpty()) }; var level by remember(p) { mutableStateOf(p.studyLevel.orEmpty()) }
        ProfileCard("Student details") { Field("First name", first) { first = it }; Field("Last name", last) { last = it }; Field("Phone number", phone) { phone = it }; Field("School or institution", school) { school = it }; Field("Class, course, or level", level) { level = it }; Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ save(first, last, phone, school, level) }, enabled = !saving, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) { Text(if (saving) "Saving…" else "Save") }; OutlinedButton(cancel, enabled = !saving, modifier = Modifier.weight(1f)) { Text("Cancel") } } }
    }

    @Composable private fun Field(label: String, value: String, change: (String) -> Unit) { OutlinedTextField(value, change, label = { Text(label) }, modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp), singleLine = true) }
    @Composable private fun PasswordEditor(saving: Boolean, onSave: (String) -> Unit) { var password by remember { mutableStateOf("") }; var confirmation by remember { mutableStateOf("") }; Field("New password (8+ characters)", password) { password = it }; Field("Confirm new password", confirmation) { confirmation = it }; Button(onClick = { if (password.length >= 8 && password == confirmation) onSave(password) }, enabled = !saving && password.length >= 8 && password == confirmation, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)) { Text(if (saving) "Changing…" else "Save new password") } }
    @Composable private fun ProfileCard(title: String, body: @Composable () -> Unit) { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface)) { Column(Modifier.padding(18.dp)) { Text(title, color = TextPrimary, fontSize = 16.sp); Spacer(Modifier.height(10.dp)); body() } } }
    @Composable private fun InfoRow(label: String, value: String) { Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(label, color = TextSecondary, fontSize = 13.sp); Text(value, color = TextPrimary, fontSize = 13.sp) } }
    companion object { const val EXTRA_EMAIL = "email" }
}

package com.envisio.astra.referral

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.envisio.astra.AboutActivity
import com.envisio.astra.AssistantApplication
import com.envisio.astra.ProfileActivity
import com.envisio.astra.SettingsActivity
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReferralActivity : ComponentActivity() {
    private var referralCode by mutableStateOf("")
    private var inputCode by mutableStateOf("")
    private var message by mutableStateOf("")
    private var loading by mutableStateOf(true)

    private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
        focusedContainerColor = MatteSurface, unfocusedContainerColor = MatteSurface,
        focusedBorderColor = AccentPurple, unfocusedBorderColor = TextSecondary,
        cursorColor = AccentPurple,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AssistantApplication).container
        loadCode(container.referralClient)
        setContent {
            AstraTheme {
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                ModalNavigationDrawer(
                    drawerState = drawer,
                    drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() },
                        { startActivity(Intent(this, SettingsActivity::class.java)) },
                        { startActivity(Intent(this, com.envisio.astra.payments.PaymentActivity::class.java)) },
                        { startActivity(Intent(this, ProfileActivity::class.java)) },
                        { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() },
                        { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) },
                ) {
                    Surface(Modifier.fillMaxSize(), color = MatteBlack) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                            IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                            Text("Refer & earn", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Invite another student and both accounts receive study credits.", color = TextSecondary)
                            Spacer(Modifier.height(22.dp))
                            Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(18.dp)) {
                                    Text("Your referral code", color = TextSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Text(if (loading) "Loading..." else referralCode, color = AccentPurple, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    Text("You earn 50 credits. Your friend receives 25 welcome credits.", color = TextPrimary)
                                    Spacer(Modifier.height(14.dp))
                                    Button(onClick = { shareCode() }, enabled = referralCode.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                        Text("Share invite")
                                    }
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                            Text("Have a referral code?", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(inputCode, { inputCode = it.uppercase() }, label = { Text("Enter code") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { redeem(container.referralClient) }, enabled = inputCode.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth()) { Text("Redeem code") }
                            if (message.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(message, color = TextSecondary) }
                        }
                    }
                }
            }
        }
    }

    private fun loadCode(client: ReferralClient) = lifecycleScope.launch {
        loading = true
        runCatching { withContext(Dispatchers.IO) { client.code() } }
            .onSuccess { response -> referralCode = response.code.orEmpty(); if (referralCode.isBlank()) message = response.error ?: "Could not load referral code." }
            .onFailure { message = "Could not load referral code." }
        loading = false
    }

    private fun redeem(client: ReferralClient) = lifecycleScope.launch {
        loading = true
        val response = runCatching { withContext(Dispatchers.IO) { client.redeem(inputCode) } }.getOrNull()
        message = if (response?.ok == true) "Referral redeemed. You received ${response.welcomeCredits} credits." else response?.error ?: "Referral could not be redeemed."
        loading = false
    }

    private fun shareCode() {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Join me on Astra, the student study assistant. Use my referral code $referralCode to get 25 study credits: https://envisio.co.ke/astra")
        }, "Share Astra invite"))
    }
}

package com.envisio.astra.payments

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.envisio.astra.AboutActivity
import com.envisio.astra.AssistantApplication
import com.envisio.astra.ProfileActivity
import com.envisio.astra.SettingsActivity
import com.envisio.astra.billing.AstraPlan
import com.envisio.astra.billing.AstraPlans
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

class PaymentActivity : ComponentActivity() {
    private var phone by mutableStateOf("")
    private var firstName by mutableStateOf("")
    private var lastName by mutableStateOf("")
    private var selectedPlan by mutableStateOf(AstraPlans.all[1])
    private var message by mutableStateOf("")
    private var loading by mutableStateOf(false)

    private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
        focusedContainerColor = MatteSurface, unfocusedContainerColor = MatteSurface,
        focusedLabelColor = AccentPurpleLight, unfocusedLabelColor = TextSecondary,
        focusedBorderColor = AccentPurple, unfocusedBorderColor = TextSecondary,
        cursorColor = AccentPurple
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val email = intent.getStringExtra(EXTRA_EMAIL).orEmpty()
        val client = (application as AssistantApplication).container.paystackPaymentClient
        setContent {
            AstraTheme {
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                ModalNavigationDrawer(
                    drawerState = drawer,
                    drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() },
                        { startActivity(Intent(this, SettingsActivity::class.java)) }, { },
                        { startActivity(Intent(this, ProfileActivity::class.java).putExtra(ProfileActivity.EXTRA_EMAIL, email)) },
                        { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() },
                        { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) }
                ) {
                    Surface(Modifier.fillMaxSize(), color = MatteBlack) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp)) {
                            IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                            Text("Astra packages", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Choose a study package. Every new account starts with 10 free credits.", color = TextSecondary)
                            Spacer(Modifier.height(16.dp))
                            AstraPlans.all.drop(1).forEach { plan -> PlanCard(plan, plan == selectedPlan) { selectedPlan = plan } }
                            Spacer(Modifier.height(16.dp))
                            Text("Your details", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(firstName, { firstName = it }, label = { Text("First name", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(lastName, { lastName = it }, label = { Text("Last name", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(phone, { phone = it }, label = { Text("M-Pesa phone (07... or 2547...)", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), colors = fieldColors)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = {
                                if (firstName.isBlank() || lastName.isBlank() || phone.isBlank()) message = "Enter your name and Kenyan phone number."
                                else {
                                    loading = true; message = ""
                                    lifecycleScope.launch {
                                        val result = runCatching { withContext(Dispatchers.IO) { client.requestMpesaPrompt(PaymentRequest(email, phone, selectedPlan.priceKes.toDouble(), firstName.trim(), lastName.trim(), selectedPlan.code)) } }
                                        loading = false
                                        result.fold({ response ->
                                            if (response.ok) {
                                                message = response.display_text ?: "Prompt sent. Approve it on your phone."
                                                response.reference?.let { reference -> monitorPayment(client, reference) }
                                            } else {
                                                message = response.message ?: "Payment could not be started."
                                            }
                                        }, { message = "Payment could not be started. Please try again." })
                                    }
                                }
                            }, enabled = !loading, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Pay KES ${selectedPlan.priceKes} and get ${selectedPlan.credits} credits")
                            }
                            if (message.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(message, color = TextSecondary) }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    private fun monitorPayment(client: PaystackPaymentClient, reference: String) {
        lifecycleScope.launch {
            repeat(12) {
                delay(5_000)
                val status = runCatching { withContext(Dispatchers.IO) { client.paymentStatus(reference) } }.getOrNull()
                    ?: return@repeat
                when (status.status.lowercase()) {
                    "success" -> {
                        message = "Payment successful. ${selectedPlan.credits} credits are being added to your account."
                        return@launch
                    }
                    "failed", "cancelled" -> {
                        message = "Payment ${status.status}. ${status.message.orEmpty()}"
                        return@launch
                    }
                    else -> message = "Payment pending. Approve the prompt on your phone..."
                }
            }
            message = "Payment is still pending. You can refresh your access shortly."
        }
    }

    @Composable
    private fun PlanCard(plan: AstraPlan, selected: Boolean, onClick: () -> Unit) {
        Surface(Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable(onClick = onClick), color = MatteSurface, shape = RoundedCornerShape(14.dp), border = if (selected) BorderStroke(2.dp, AccentPurple) else null) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(plan.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(plan.description, color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(5.dp))
                    if (plan.priceKes > 0) {
                        Text("Includes ${plan.credits - plan.priceKes} bonus credits", color = TextSecondary, fontSize = 12.sp)
                    }
                    Text("${plan.credits} credits • ${plan.durationDays} days • KES ${plan.priceKes}", color = AccentPurple, fontWeight = FontWeight.SemiBold)
                }
                if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = AccentPurple)
            }
        }
    }

    companion object { const val EXTRA_EMAIL = "email" }
}

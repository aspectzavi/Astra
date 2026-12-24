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
import androidx.compose.material.icons.filled.Refresh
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
import com.envisio.astra.core.util.normalizeKenyanPhone
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateListOf

class PaymentActivity : ComponentActivity() {
    private var phone by mutableStateOf("")
    private var firstName by mutableStateOf("")
    private var lastName by mutableStateOf("")
    private var selectedPlan by mutableStateOf(AstraPlans.all[1])
    private var customAmount by mutableStateOf("")
    private var customCredits by mutableStateOf(0)
    private var customRate by mutableStateOf(1.5)
    private var customSelected by mutableStateOf(false)
    private var customPreviewLoading by mutableStateOf(false)
    private var pendingCredits by mutableStateOf(0)
    private var message by mutableStateOf("")
    private var loading by mutableStateOf(false)
    private val paymentHistory = mutableStateListOf<PaymentTransaction>()
    private var historyLoading by mutableStateOf(false)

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
        // Some secondary screens open Payments from their drawer without an
        // Intent extra. Always fall back to the active Supabase session so the
        // Edge Function never receives an empty email.
        val email = intent.getStringExtra(EXTRA_EMAIL)?.trim().orEmpty()
            .ifBlank { SupabaseClientProvider.client.auth.currentUserOrNull()?.email.orEmpty() }
        val client = (application as AssistantApplication).container.paystackPaymentClient
        loadPaymentHistory(client)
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
                            LaunchedEffect(customAmount) {
                                val amount = customAmount.toDoubleOrNull()
                                if (amount == null || amount < 10) {
                                    customCredits = 0
                                    customPreviewLoading = false
                                } else {
                                    customSelected = true
                                    customCredits = 0
                                    customPreviewLoading = true
                                    delay(250)
                                    runCatching { withContext(Dispatchers.IO) { client.previewCustomCredits(amount) } }
                                        .onSuccess { preview -> if (preview.ok) { customCredits = preview.credits; customRate = preview.rate } }
                                    customPreviewLoading = false
                                }
                            }
                            Row {
                                IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                                IconButton(onClick = { loadPaymentHistory(client) }) { Icon(Icons.Default.Refresh, "Refresh payments", tint = TextPrimary) }
                            }
                            Text("Astra packages", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Choose a study package. Every new account starts with 10 free credits.", color = TextSecondary)
                            Spacer(Modifier.height(16.dp))
                            AstraPlans.all.drop(1).forEach { plan -> PlanCard(plan, !customSelected && plan == selectedPlan) { customSelected = false; selectedPlan = plan } }
                            Surface(Modifier.fillMaxWidth().clickable { customSelected = true }, color = MatteSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(if (customSelected) 2.dp else 1.dp, AccentPurple)) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Pay a custom amount", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        if (customSelected) Icon(Icons.Default.CheckCircle, "Custom amount selected", tint = AccentPurple)
                                    }
                                    Text("Credits are calculated automatically at ${"%.2f".format(customRate)} credits per KES.", color = TextSecondary, fontSize = 13.sp)
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(customAmount, { customSelected = true; customAmount = it }, label = { Text("Amount in KES", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors)
                                    if (customPreviewLoading) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentPurple)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Calculating credits…", color = TextSecondary, fontSize = 13.sp)
                                        }
                                    } else if (customCredits > 0) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("KES ${customAmount.toDoubleOrNull()?.toInt() ?: 0} = $customCredits study credits", color = AccentPurple, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            OutlinedButton(onClick = { startActivity(Intent(this@PaymentActivity, com.envisio.astra.referral.ReferralActivity::class.java)) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Refer friends and earn credits")
                            }
                            Spacer(Modifier.height(16.dp))
                            Text("Your details", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(firstName, { firstName = it }, label = { Text("First name", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(lastName, { lastName = it }, label = { Text("Last name", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(phone, { phone = it }, label = { Text("M-Pesa phone (+254...)", color = TextSecondary) }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), colors = fieldColors)
                            Spacer(Modifier.height(14.dp))
                            val activeAmount = if (customSelected) customAmount.toDoubleOrNull() else selectedPlan.priceKes.toDouble()
                            val activeCredits = if (customSelected) customCredits else selectedPlan.credits
                            val activePlanCode = if (customSelected) "custom" else selectedPlan.code
                            val customReady = !customSelected || (activeAmount != null && activeAmount >= 10 && customCredits > 0 && !customPreviewLoading)
                            Button(onClick = {
                                val normalizedPhone = normalizeKenyanPhone(phone)
                                if (activeAmount == null || activeAmount < 10) message = "Enter a custom amount of at least KES 10."
                                else if (firstName.isBlank() || lastName.isBlank() || normalizedPhone == null) message = "Enter a valid Kenyan phone number, for example +254701845891."
                                else {
                                    phone = normalizedPhone
                                    loading = true; message = ""
                                    pendingCredits = activeCredits
                                    lifecycleScope.launch {
                                        val result = runCatching { withContext(Dispatchers.IO) { client.requestMpesaPrompt(PaymentRequest(email, normalizedPhone, activeAmount, firstName.trim(), lastName.trim(), activePlanCode)) } }
                                        loading = false
                                        result.fold({ response ->
                                            if (response.ok) {
                                                message = response.display_text ?: "Prompt sent. Approve it on your phone."
                                                response.reference?.let { reference -> monitorPayment(client, reference) }
                                            } else {
                                                message = paymentErrorMessage(response.message, response.code)
                                            }
                                        }, { error -> message = paymentErrorMessage(error) })
                                    }
                                }
                            }, enabled = !loading && customReady, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else if (customSelected && customPreviewLoading) Text("Calculating credits…")
                                else if (customSelected && customCredits > 0) Text("Pay KES ${activeAmount?.toInt()} and get $activeCredits credits")
                                else if (customSelected) Text("Enter a valid custom amount")
                                else Text("Pay KES ${selectedPlan.priceKes} and get ${selectedPlan.credits} credits")
                            }
                            if (message.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(message, color = TextSecondary) }
                            Spacer(Modifier.height(22.dp))
                            Text("My payments", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            if (historyLoading) {
                                Text("Loading payment history...", color = TextSecondary)
                            } else if (paymentHistory.isEmpty()) {
                                Text("Your payment history will appear here.", color = TextSecondary)
                            } else {
                                paymentHistory.forEach { transaction ->
                                    PaymentHistoryCard(transaction)
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    private fun monitorPayment(client: PaystackPaymentClient, reference: String) {
        lifecycleScope.launch {
            // Paystack's M-Pesa prompt can remain pending for up to 180
            // seconds. Verify repeatedly during that window rather than
            // making the user start a second charge.
            repeat(36) {
                delay(5_000)
                val status = runCatching { withContext(Dispatchers.IO) { client.paymentStatus(reference) } }.getOrNull()
                    ?: return@repeat
                when (status.status.lowercase()) {
                    "success" -> {
                        message = "Payment successful. $pendingCredits credits are being added to your account."
                        loadPaymentHistory(client)
                        return@launch
                    }
                    "failed", "cancelled" -> {
                        message = "Payment ${status.status}. ${status.message.orEmpty()}"
                        return@launch
                    }
                    else -> message = "Payment pending. Approve the prompt on your phone..."
                }
            }
            message = "Payment is still pending. Check your phone and refresh payment status shortly. Do not start another payment yet."
        }
    }

    private fun paymentErrorMessage(raw: String?, code: String? = null): String {
        val value = raw.orEmpty()
        val normalized = value.lowercase()
        return when {
            code == "email_mismatch" || code == "auth_required" ->
                "Your Astra session has expired. Return to Astra, sign in again, and retry the payment."
            code == "invalid_plan" ->
                "This package is no longer available. Refresh the packages and choose another one."
            code == "paystack_rejected" ->
                "Paystack could not start the M-Pesa prompt. Confirm the phone and amount, then try again."
            "ds timeout" in normalized || ("timeout" in normalized && "phone" in normalized) ->
                "M-Pesa could not reach that phone. Confirm it is a Safaricom M-Pesa number with signal, then request a new prompt."
            "timeout" in normalized || "timed out" in normalized || "unable to resolve" in normalized || "failed to connect" in normalized ->
                "The payment service took too long to respond. Check your phone first, then refresh before trying again."
            value.isNotBlank() -> value
            else -> "Payment could not be started. Please check your details and try again."
        }
    }

    private fun paymentErrorMessage(error: Throwable): String = paymentErrorMessage(error.message)

    private fun loadPaymentHistory(client: PaystackPaymentClient) {
        if (historyLoading) return
        lifecycleScope.launch {
            historyLoading = true
            runCatching { withContext(Dispatchers.IO) { client.transactions() } }
                .onSuccess { paymentHistory.apply { clear(); addAll(it) } }
            historyLoading = false
        }
    }

    @Composable
    private fun PaymentHistoryCard(transaction: PaymentTransaction) {
        val statusColor = when (transaction.status.lowercase()) {
            "success" -> AccentPurple
            "failed", "cancelled" -> MaterialTheme.colorScheme.error
            else -> TextSecondary
        }
        Surface(
            Modifier.fillMaxWidth(),
            color = MatteSurface,
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(transaction.planCode.replace('_', ' ').replaceFirstChar { it.uppercase() }, color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(transaction.status.replace('_', ' ').uppercase(), color = statusColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text("KES ${transaction.amountKes} • ${transaction.createdAt.replace('T', ' ').take(16)}", color = TextSecondary, fontSize = 12.sp)
                Text("Ref: ${transaction.providerReference}", color = TextSecondary, fontSize = 11.sp)
                TextButton(onClick = { shareReceipt(transaction) }) {
                    Text("Share receipt", color = AccentPurple)
                }
            }
        }
    }

    private fun shareReceipt(transaction: PaymentTransaction) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Astra payment receipt\nPackage: ${transaction.planCode}\nAmount: KES ${transaction.amountKes}\nStatus: ${transaction.status}\nReference: ${transaction.providerReference}\nDate: ${transaction.createdAt}")
        }, "Share payment receipt"))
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

package com.envisio.astra.payments

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.envisio.astra.AssistantApplication
import com.envisio.astra.presentation.theme.AstraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

class PaymentActivity : ComponentActivity() {
    private var amount by mutableStateOf("")
    private var phone by mutableStateOf("")
    private var firstName by mutableStateOf("")
    private var lastName by mutableStateOf("")
    private var message by mutableStateOf("")
    private var loading by mutableStateOf(false)
    private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.Black,
        unfocusedTextColor = Color.Black,
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedLabelColor = Color.DarkGray,
        unfocusedLabelColor = Color.DarkGray,
        focusedBorderColor = AccentPurple,
        unfocusedBorderColor = TextSecondary,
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
                    drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() }, { startActivity(android.content.Intent(this, com.envisio.astra.SettingsActivity::class.java)) }, { }, { startActivity(android.content.Intent(this, com.envisio.astra.ProfileActivity::class.java).putExtra(com.envisio.astra.ProfileActivity.EXTRA_EMAIL, email)) }, { startActivity(android.content.Intent(this, com.envisio.astra.AboutActivity::class.java)) }, { finish() }) }
                ) {
                  Surface(modifier = Modifier.fillMaxSize(), color = MatteBlack) {
                    Column(
                      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
                      verticalArrangement = Arrangement.Top
                    ) {
                    IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                    Spacer(Modifier.height(16.dp))
                    Text("Pay for Astra access", color = TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Enter a KES amount and the M-Pesa prompt will be sent to your phone.", color = TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it },
                        label = { Text("First name", color = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it },
                        label = { Text("Last name", color = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount (KES)", color = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("M-Pesa phone (07... or 2547...)", color = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        colors = fieldColors,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black)
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val parsed = amount.toDoubleOrNull()
                            if (parsed == null || parsed <= 0 || phone.isBlank() || firstName.isBlank() || lastName.isBlank()) {
                                message = "Enter your name, amount, and phone number."
                            } else {
                                loading = true
                                message = ""
                                lifecycleScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            client.requestMpesaPrompt(PaymentRequest(email, phone, parsed, firstName.trim(), lastName.trim()))
                                        }
                                    }
                                    loading = false
                                    message = result.fold(
                                        onSuccess = { response ->
                                            if (response.ok) response.display_text ?: "Check your phone and approve the prompt." else response.message ?: "Payment could not be started."
                                        },
                                        onFailure = { "Payment could not be started. Please try again." }
                                    )
                                }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (loading) CircularProgressIndicator()
                        else Text("Send payment prompt")
                    }
                    if (message.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(message, color = TextSecondary)
                    }
                    }
                  }
                }
            }
        }
    }

    companion object { const val EXTRA_EMAIL = "email" }
}

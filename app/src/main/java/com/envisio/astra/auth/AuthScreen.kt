package com.envisio.astra.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary

@Composable
fun AuthScreen(
    state: AuthUiState,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String, String, String) -> Unit,
    onResendVerification: () -> Unit,
    onForgotPassword: (String) -> Unit,
    onUpdatePassword: (String) -> Unit,
    onStartPasswordRecovery: () -> Unit,
    onCancelPasswordRecovery: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isSignUp by remember { mutableStateOf(false) }
    var isPasswordVisible by remember { mutableStateOf(false) }

    AstraTheme {
        Scaffold(containerColor = MatteBlack) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("A", color = AccentPurple, fontSize = 56.sp)
                Text("Welcome to Astra", color = TextPrimary, fontSize = 26.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        state.isPasswordUpdate -> "Choose a new password for your Astra account."
                        state.isPasswordRecovery -> "Enter your email to receive a secure reset link."
                        isSignUp -> "Create an account to use the screen assistant."
                        else -> "Sign in to continue to the screen assistant."
                    },
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))

                if (!state.isPasswordUpdate) {
                    if (isSignUp && !state.isPasswordRecovery) {
                        OutlinedTextField(
                            value = firstName,
                            onValueChange = { firstName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("First name") },
                            singleLine = true,
                            enabled = !state.isLoading
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = lastName,
                            onValueChange = { lastName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Last name") },
                            singleLine = true,
                            enabled = !state.isLoading
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Phone number (+254...)") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone),
                            enabled = !state.isLoading
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email") },
                        singleLine = true,
                        enabled = !state.isLoading
                    )
                }
                if (!state.isPasswordRecovery) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (state.isPasswordUpdate) "New password" else "Password") },
                        singleLine = true,
                        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                Icon(
                                    imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isPasswordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        enabled = !state.isLoading
                    )
                }
                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        when {
                            state.isPasswordRecovery -> onForgotPassword(email)
                            state.isPasswordUpdate -> onUpdatePassword(password)
                            isSignUp -> onSignUp(email, password, firstName, lastName, phone)
                            else -> onSignIn(email, password)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    enabled = !state.isLoading && when {
                        state.isPasswordRecovery -> email.isNotBlank()
                        state.isPasswordUpdate -> password.length >= 8
                        else -> email.isNotBlank() && password.length >= (if (isSignUp) 8 else 1) &&
                            (!isSignUp || (firstName.isNotBlank() && lastName.isNotBlank() && phone.isNotBlank()))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                ) {
                    if (state.isLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    else Text(
                        when {
                            state.isPasswordRecovery -> "Send reset email"
                            state.isPasswordUpdate -> "Update password"
                            isSignUp -> "Create account"
                            else -> "Sign in"
                        },
                        color = TextPrimary
                    )
                }

                if (!state.isPasswordRecovery && !state.isPasswordUpdate) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { isSignUp = !isSignUp },
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isSignUp) "Already have an account? Sign in" else "New to Astra? Sign up")
                    }
                    if (!isSignUp) {
                        OutlinedButton(
                            onClick = onStartPasswordRecovery,
                            enabled = !state.isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Forgot password?")
                        }
                    }
                } else if (state.isPasswordRecovery) {
                    OutlinedButton(
                        onClick = onCancelPasswordRecovery,
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to sign in")
                    }
                }

                if (state.pendingVerificationEmail != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Verify ${state.pendingVerificationEmail} using the email we sent you, then sign in.",
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(onClick = onResendVerification, enabled = !state.isLoading) {
                        Text("Resend verification email")
                    }
                }
                state.infoMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = AccentPurple, textAlign = TextAlign.Center)
                }
                state.errorMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

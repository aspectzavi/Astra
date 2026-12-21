package com.envisio.astra

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.launch

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val email = intent.getStringExtra(EXTRA_EMAIL).orEmpty()
        setContent {
            val drawer = rememberDrawerState(DrawerValue.Closed); val scope = rememberCoroutineScope()
            AstraTheme {
                ModalNavigationDrawer(drawerState = drawer, drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() }, { startActivity(Intent(this, SettingsActivity::class.java)) }, { startActivity(Intent(this, com.envisio.astra.payments.PaymentActivity::class.java).putExtra("email", email)) }, { }, { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() }, { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) }) {
                    Surface(Modifier.fillMaxSize(), color = MatteBlack) {
                    Column(Modifier.fillMaxSize().padding(20.dp)) {
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.AccountCircle, null, tint = AccentPurple, modifier = Modifier.size(72.dp))
                                Spacer(Modifier.height(12.dp)); Text("Profile & account", color = TextPrimary, fontSize = 22.sp)
                                Spacer(Modifier.height(8.dp)); Text(email, color = TextSecondary); Text("Email verified", color = AccentPurple)
                            }
                        }
                    }
                    }
                }
            }
        }
    }
    companion object { const val EXTRA_EMAIL = "email" }
}

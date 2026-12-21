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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.launch

class AboutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        setContent {
            val drawer = rememberDrawerState(DrawerValue.Closed); val scope = rememberCoroutineScope()
            AstraTheme {
                ModalNavigationDrawer(drawerState = drawer, drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() }, { startActivity(Intent(this, SettingsActivity::class.java)) }, { startActivity(Intent(this, com.envisio.astra.payments.PaymentActivity::class.java)) }, { startActivity(Intent(this, ProfileActivity::class.java)) }, { }, { finish() }, { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) }) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MatteBlack) {
                      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MatteSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(Modifier.padding(20.dp)) {
                            Icon(Icons.Default.Info, null, tint = AccentPurple, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp)); Text("About Astra", color = TextPrimary, fontSize = 28.sp)
                        Spacer(Modifier.height(8.dp)); Text("Astra is an educational AI study app that helps students understand lessons, revise notes, work through PDFs, practise quizzes, and get guidance while studying.", color = TextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
                        Spacer(Modifier.height(20.dp)); Text("Built for students", color = AccentPurple, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp)); Text("Use Astra to scan study notes, ask questions about learning materials, practise different quiz formats, and receive step-by-step tutoring support.", color = TextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
                        Spacer(Modifier.height(24.dp)); Text("Created by", color = TextSecondary, fontSize = 13.sp)
                        Text("Kevin Kamau", color = TextPrimary, fontSize = 17.sp)
                        Text("Mike Ondiala", color = TextPrimary, fontSize = 17.sp)
                        Text("Brian Onguti", color = TextPrimary, fontSize = 17.sp)
                        Spacer(Modifier.height(24.dp)); Text("envisio.co.ke", color = AccentPurple, fontSize = 15.sp)
                          }
                        }
                      }
                    }
                }
            }
        }
    }
}

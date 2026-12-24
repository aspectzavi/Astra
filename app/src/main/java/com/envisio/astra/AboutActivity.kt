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
                        Spacer(Modifier.height(8.dp)); Text("Astra is an educational AI study workspace for students. It helps you understand lessons, revise notes, work through PDFs, practise quizzes, research topics, and receive guided tutoring support.", color = TextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
                        Spacer(Modifier.height(20.dp)); Text("How to use Astra", color = AccentPurple, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp)); Text("1. Sign in and complete your profile so your study account and payment details are ready.\n\n2. Start the Screen Assistant from the home screen and grant overlay, notification, accessibility, and screen-capture permissions when requested.\n\n3. Tap Scan screen for one visible question. Astra extracts the text, sends it to the study service, and shows the answer in the floating panel. You can select and copy the answer, ask a follow-up question, or switch between Manual and Automatic modes.\n\n4. In Automatic mode, capture or scroll through linked quiz pages. Astra displays the number collected; tap Send pages when you are finished so all pages are answered together.\n\n5. Use Study Tools to import one or more PDFs, take a photo of handwritten notes, ask questions about your material, generate practice quizzes, create notes, and export your work.\n\n6. Open Books, Audio library, Dictionary, or Research & quizzes from the hamburger menu for additional learning resources.\n\n7. Monitor your credits in Profile or Payments. Choose a package or enter a custom KES amount; Astra calculates the credits before you confirm the M-Pesa prompt.", color = TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(20.dp)); Text("Study responsibly", color = AccentPurple, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp)); Text("Use Astra to learn the method, check your understanding, and revise explanations. Review important answers against your class notes, teacher, or official materials because AI responses can sometimes be incomplete.", color = TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(20.dp)); Text("Privacy and access", color = AccentPurple, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp)); Text("Your account, credits, study history, and saved content are tied to your signed-in profile. Keep your password private, sign out on shared devices, and use the password-reset flow if you lose access. The floating assistant only captures a screen when you request a scan.", color = TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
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

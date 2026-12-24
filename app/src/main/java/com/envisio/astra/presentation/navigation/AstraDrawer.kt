package com.envisio.astra.presentation.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuOpen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.BorderGray
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.MatteSurfaceVariant
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary

@Composable
fun AstraDrawerContent(
    onClose: () -> Unit,
    onOpenStudy: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit,
    onOpenHistory: (() -> Unit)? = null,
    onOpenBooks: (() -> Unit)? = null,
    onOpenDictionary: (() -> Unit)? = null,
    onOpenAudioBooks: (() -> Unit)? = null,
    onOpenResearch: (() -> Unit)? = null,
    onOpenWikipedia: (() -> Unit)? = null
) {
    val context = LocalContext.current
    // Keep the complete menu available on every screen. Secondary screens may
    // omit feature callbacks, so provide the standard routes here.
    val openHistory = onOpenHistory ?: { context.startActivity(Intent(context, com.envisio.astra.history.HistoryActivity::class.java)) }
    val openBooks = onOpenBooks ?: { context.startActivity(Intent(context, com.envisio.astra.books.BooksActivity::class.java)) }
    val openDictionary = onOpenDictionary ?: { context.startActivity(Intent(context, com.envisio.astra.dictionary.DictionaryActivity::class.java)) }
    val openAudioBooks = onOpenAudioBooks ?: { context.startActivity(Intent(context, com.envisio.astra.audiobooks.AudioBooksActivity::class.java)) }
    val openResearch = onOpenResearch ?: { context.startActivity(Intent(context, com.envisio.astra.research.ResearchActivity::class.java)) }
    val openWikipedia = onOpenWikipedia ?: { context.startActivity(Intent(context, com.envisio.astra.research.WikipediaActivity::class.java)) }
    var collapsed by rememberSaveable { mutableStateOf(false) }
    ModalDrawerSheet(drawerContainerColor = MatteSurface, modifier = Modifier.width(if (collapsed) 76.dp else 328.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 14.dp else 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(46.dp), RoundedCornerShape(14.dp), color = AccentPurple) {
                    Box(contentAlignment = Alignment.Center) { Text("A", color = TextPrimary, fontSize = 27.sp, fontWeight = FontWeight.Bold) }
                }
                if (!collapsed) Column(Modifier.padding(start = 12.dp)) {
                    Text("Astra", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Student workspace", color = TextSecondary, fontSize = 12.sp)
                }
            }
            IconButton(onClick = { collapsed = !collapsed }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Icon(if (collapsed) Icons.Default.MenuOpen else Icons.Default.Menu, if (collapsed) "Expand menu" else "Collapse menu", tint = TextSecondary) }
            Spacer(Modifier.height(8.dp))
            DrawerSectionLabel("STUDY", collapsed)
            DrawerItem("Study tools", Icons.Default.School, onClose, onOpenStudy, collapsed, selected = true)
            DrawerItem("Study history", Icons.Default.History, onClose, openHistory, collapsed)
            DrawerItem("Books library", Icons.Default.AutoStories, onClose, openBooks, collapsed)
            DrawerItem("Dictionary", Icons.Default.MenuBook, onClose, openDictionary, collapsed)
            DrawerItem("Audio library", Icons.Default.Headphones, onClose, openAudioBooks, collapsed)
            DrawerItem("Research & quizzes", Icons.Default.School, onClose, openResearch, collapsed)
            DrawerItem("Wikipedia reference", Icons.Default.Language, onClose, openWikipedia, collapsed)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderGray, modifier = Modifier.padding(horizontal = if (collapsed) 10.dp else 20.dp))
            DrawerSectionLabel("ACCOUNT", collapsed)
            DrawerItem("Profile & account", Icons.Default.AccountCircle, onClose, onOpenProfile, collapsed)
            DrawerItem("Payments & credits", Icons.Default.Payment, onClose, onOpenPayments, collapsed)
            DrawerItem("Settings & permissions", Icons.Default.Settings, onClose, onOpenSettings, collapsed)
            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = BorderGray, modifier = Modifier.padding(horizontal = if (collapsed) 10.dp else 20.dp))
            DrawerItem("About Astra", Icons.Default.Info, onClose, onOpenAbout, collapsed)
            DrawerItem("Sign out", Icons.Default.Logout, onClose, onSignOut, collapsed, destructive = true)
        }
    }
}

@Composable
private fun DrawerSectionLabel(label: String, collapsed: Boolean) {
    if (!collapsed) Text(label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp))
}

@Composable
private fun DrawerItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClose: () -> Unit,
    action: () -> Unit,
    collapsed: Boolean,
    selected: Boolean = false,
    destructive: Boolean = false
) {
    val danger = Color(0xFFFF8B8B)
    NavigationDrawerItem(
        label = { if (!collapsed) Text(label, color = if (destructive) danger else TextPrimary, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        icon = { Icon(icon, contentDescription = null, tint = if (destructive) danger else TextSecondary) },
        selected = selected,
        onClick = { onClose(); action() },
        modifier = Modifier.padding(horizontal = if (collapsed) 8.dp else 12.dp, vertical = 2.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MatteSurfaceVariant,
            selectedIconColor = AccentPurple,
            selectedTextColor = TextPrimary,
            unselectedContainerColor = Color.Transparent
        )
    )
}

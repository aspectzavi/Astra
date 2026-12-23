package com.envisio.astra.presentation.navigation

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
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    onOpenHistory: () -> Unit = {},
    onOpenBooks: () -> Unit = {},
    onOpenDictionary: (() -> Unit)? = null,
    onOpenAudioBooks: (() -> Unit)? = null
) {
    ModalDrawerSheet(drawerContainerColor = MatteSurface, modifier = Modifier.width(328.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(46.dp), RoundedCornerShape(14.dp), color = AccentPurple) {
                    Box(contentAlignment = Alignment.Center) { Text("A", color = TextPrimary, fontSize = 27.sp, fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("Astra", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Student workspace", color = TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            DrawerSectionLabel("STUDY")
            DrawerItem("Study tools", Icons.Default.School, onClose, onOpenStudy, selected = true)
            DrawerItem("Study history", Icons.Default.History, onClose, onOpenHistory)
            DrawerItem("Books library", Icons.Default.AutoStories, onClose, onOpenBooks)
            onOpenDictionary?.let { DrawerItem("Dictionary", Icons.Default.MenuBook, onClose, it) }
            onOpenAudioBooks?.let { DrawerItem("Audio library", Icons.Default.Headphones, onClose, it) }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderGray, modifier = Modifier.padding(horizontal = 20.dp))
            DrawerSectionLabel("ACCOUNT")
            DrawerItem("Profile & account", Icons.Default.AccountCircle, onClose, onOpenProfile)
            DrawerItem("Payments & credits", Icons.Default.Payment, onClose, onOpenPayments)
            DrawerItem("Settings & permissions", Icons.Default.Settings, onClose, onOpenSettings)
            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = BorderGray, modifier = Modifier.padding(horizontal = 20.dp))
            DrawerItem("About Astra", Icons.Default.Info, onClose, onOpenAbout)
            DrawerItem("Sign out", Icons.Default.Logout, onClose, onSignOut, destructive = true)
        }
    }
}

@Composable
private fun DrawerSectionLabel(label: String) {
    Text(label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp))
}

@Composable
private fun DrawerItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClose: () -> Unit,
    action: () -> Unit,
    selected: Boolean = false,
    destructive: Boolean = false
) {
    val danger = Color(0xFFFF8B8B)
    NavigationDrawerItem(
        label = { Text(label, color = if (destructive) danger else TextPrimary, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        icon = { Icon(icon, contentDescription = null, tint = if (destructive) danger else TextSecondary) },
        selected = selected,
        onClick = { onClose(); action() },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MatteSurfaceVariant,
            selectedIconColor = AccentPurple,
            selectedTextColor = TextPrimary,
            unselectedContainerColor = Color.Transparent
        )
    )
}

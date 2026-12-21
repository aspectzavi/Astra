package com.envisio.astra.presentation.navigation

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import androidx.compose.ui.text.font.FontWeight

@Composable
fun AstraDrawerContent(
    onClose: () -> Unit,
    onOpenStudy: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit,
    onOpenHistory: () -> Unit = {}
) {
    ModalDrawerSheet(drawerContainerColor = MatteSurface) {
        Spacer(Modifier.height(36.dp))
        Text("Astra AI", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 24.dp))
        Text("Your study assistant", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        Spacer(Modifier.height(24.dp))
        DrawerItem("Study tools", Icons.Default.School, onClose, onOpenStudy)
        DrawerItem("Study history", Icons.Default.History, onClose, onOpenHistory)
        DrawerItem("Settings & permissions", Icons.Default.Settings, onClose, onOpenSettings)
        DrawerItem("Payments", Icons.Default.Payment, onClose, onOpenPayments)
        DrawerItem("Profile & account", Icons.Default.AccountCircle, onClose, onOpenProfile)
        DrawerItem("About Astra", Icons.Default.Info, onClose, onOpenAbout)
        Spacer(Modifier.height(12.dp))
        DrawerItem("Sign out", Icons.Default.Logout, onClose, onSignOut)
    }
}

@Composable
private fun DrawerItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClose: () -> Unit, action: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label, color = TextPrimary, fontSize = 16.sp) },
        icon = { Icon(icon, contentDescription = null, tint = TextSecondary) },
        selected = false,
        onClick = { onClose(); action() },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
    )
}

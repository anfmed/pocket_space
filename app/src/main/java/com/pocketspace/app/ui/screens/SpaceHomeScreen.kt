package com.pocketspace.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketspace.app.model.InstalledApp
import com.pocketspace.app.model.VirtualSpace
import com.pocketspace.app.ui.components.PackageAppIcon
import com.pocketspace.app.ui.components.SystemTileIcon

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpaceHomeScreen(
    space: VirtualSpace,
    engineLinked: Boolean,
    isLocked: Boolean,
    onUnlock: (String) -> Boolean,
    onRefreshApps: () -> Unit,
    onOpenInstaller: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenIsolation: () -> Unit,
    onOpenSpaces: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onUninstallApp: (InstalledApp) -> Unit
) {
    if (isLocked) {
        var pin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${space.name} is locked",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Enter your space PIN",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = {
                    pin = it.filter(Char::isDigit).take(6)
                    error = false
                },
                label = { Text("PIN Code") },
                visualTransformation = PasswordVisualTransformation(),
                isError = error,
                singleLine = true
            )
            if (error) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Incorrect PIN",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (!onUnlock(pin)) error = true
                }
            ) {
                Text("Unlock space")
            }
        }
        return
    }

    var selectedAppForMenu by remember { mutableStateOf<InstalledApp?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = space.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Space #${space.userId} · ${space.installedApps.size} installed",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (engineLinked) "BlackBox engine active" else "BlackBox engine inactive",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (engineLinked) Color(0xFFA7F3D0) else Color(0xFFFDE68A)
                    )
                }
                Button(
                    onClick = onOpenSpaces,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.18f),
                        contentColor = Color.White
                    )
                ) {
                    Text("Switch")
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Apps in ${space.name}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = onRefreshApps) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh installed apps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Real installed apps inside BlackBoxCore (including microG, Play Store, Aurora Store if installed)
            items(space.installedApps, key = { it.packageId }) { app ->
                AppGridTile(
                    label = app.name,
                    onClick = { onLaunchApp(app) },
                    onLongClick = { selectedAppForMenu = app }
                ) {
                    PackageAppIcon(
                        packageId = app.packageId,
                        label = app.name,
                        apkPath = app.apkPath,
                        size = 54.dp
                    )
                }
            }

            // Real utility tiles
            item {
                AppGridTile(label = "Add Apps", onClick = onOpenInstaller) {
                    SystemTileIcon("install", size = 54.dp)
                }
            }
            item {
                AppGridTile(label = "Files", onClick = onOpenFiles) {
                    SystemTileIcon("files", size = 54.dp)
                }
            }
            item {
                AppGridTile(label = "Browser", onClick = onOpenBrowser) {
                    SystemTileIcon("browser", size = 54.dp)
                }
            }
            item {
                AppGridTile(label = "Settings", onClick = onOpenIsolation) {
                    SystemTileIcon("settings", size = 54.dp)
                }
            }
        }

        if (space.installedApps.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No apps installed in ${space.name} yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Clone real apps from your phone, install an APK file, or install open-source microG & Aurora Store inside this space.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenInstaller,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Install or Clone Apps")
                    }
                }
            }
        }
    }

    selectedAppForMenu?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedAppForMenu = null },
            title = { Text(app.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = app.packageId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (app.version.isNotBlank()) {
                        Text(
                            text = "Version ${app.version}${if (app.sizeMb > 0) " · ${app.sizeMb} MB" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    selectedAppForMenu = null
                    onLaunchApp(app)
                }) {
                    Text("Open")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        selectedAppForMenu = null
                        onUninstallApp(app)
                    }) {
                        Text("Uninstall")
                    }
                    TextButton(onClick = { selectedAppForMenu = null }) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridTile(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    iconContent: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        iconContent()
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

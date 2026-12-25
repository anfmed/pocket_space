package com.pocketspace.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketspace.app.model.HostAppInfo
import com.pocketspace.app.model.SpaceFileEntry
import com.pocketspace.app.model.VirtualSpace
import com.pocketspace.app.ui.components.PackageAppIcon

/**
 * Real App Installer & Cloner for PocketSpace.
 * Zero hardcoded fake catalog apps or fake progress bars:
 *  - Clone tab: lists real phone apps with real icons and clones via BlackBoxCore.installPackageAsUser(pkg, userId).
 *  - microG & Store tab: downloads real open-source microG (GitHub) & Aurora Store (F-Droid) APKs,
 *    or installs host Play Store/GMS via BlackBoxCore.installGms(userId).
 *  - APK File tab: sideloads real local .apk files directly into this virtual space.
 */
@Composable
fun PlayStoreScreen(
    space: VirtualSpace,
    engineLinked: Boolean,
    gmsInstalled: Boolean,
    microGInstalled: Boolean,
    playStoreInstalled: Boolean,
    auroraInstalled: Boolean,
    fdroidInstalled: Boolean,
    hostApps: List<HostAppInfo>,
    cloningPackages: Set<String>,
    busyTaskLabel: String?,
    downloadProgress: Int?,
    spaceFiles: List<SpaceFileEntry>,
    onCloneHostApp: (HostAppInfo) -> Unit,
    onRefreshHostApps: () -> Unit,
    onInstallMicroG: () -> Unit,
    onInstallAuroraStore: () -> Unit,
    onInstallFDroid: () -> Unit,
    onInstallHostGms: () -> Unit,
    onUninstallGms: () -> Unit,
    onCancelTask: () -> Unit,
    onUninstallApp: (String) -> Unit,
    onOpenApp: (String) -> Unit,
    onImportApkClick: () -> Unit,
    onInstallSavedApk: (SpaceFileEntry) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var confirmHostGmsOverwrite by remember { mutableStateOf(false) }

    val installedPkgIds = remember(space.installedApps) {
        space.installedApps.map { it.packageId }.toSet()
    }

    val filteredHostApps = remember(hostApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) hostApps
        else hostApps.filter {
            it.name.lowercase().contains(q) || it.packageId.lowercase().contains(q)
        }
    }

    val savedApks = remember(spaceFiles) {
        spaceFiles.filter { it.isApk }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Install & Clone",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (engineLinked) {
                        "${space.name} (Space #${space.userId}) · PocketSpace Core"
                    } else {
                        "PocketSpace Core inactive — restart app to retry"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onImportApkClick) {
                Icon(
                    imageVector = Icons.Rounded.FileUpload,
                    contentDescription = "Install APK file"
                )
            }
        }

        if (busyTaskLabel != null) {
            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = busyTaskLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancelTask) {
                            Text("Cancel")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (downloadProgress != null) {
                        LinearProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = {
                    activeTab = 0
                    onRefreshHostApps()
                },
                text = { Text("Clone (${hostApps.size})") }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("microG & Store") }
            )
            Tab(
                selected = activeTab == 2,
                onClick = { activeTab = 2 },
                text = { Text("APK File") }
            )
        }

        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            0 -> {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search installed apps on your phone") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = onRefreshHostApps) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(Modifier.height(8.dp))

                if (filteredHostApps.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching apps found on device",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredHostApps, key = { it.packageId }) { hostApp ->
                            val isCloned = hostApp.packageId in installedPkgIds
                            val isCloning = hostApp.packageId in cloningPackages
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PackageAppIcon(
                                        packageId = hostApp.packageId,
                                        label = hostApp.name,
                                        size = 44.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = hostApp.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("v${hostApp.version}")
                                                if (hostApp.sizeMb > 0) append(" · ${hostApp.sizeMb} MB")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = hostApp.packageId,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    when {
                                        isCloning -> {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.5.dp
                                            )
                                        }
                                        isCloned -> {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedButton(
                                                    onClick = { onOpenApp(hostApp.packageId) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Open")
                                                }
                                                IconButton(onClick = { onUninstallApp(hostApp.packageId) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = "Remove from space",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            Button(
                                                enabled = engineLinked && busyTaskLabel == null,
                                                onClick = { onCloneHostApp(hostApp) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Text("Clone")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        RuntimeInstallCard(
                            title = "microG Services & Companion (Recommended)",
                            subtitle = if (microGInstalled) {
                                "Installed in ${space.name}. Open-source Google Services replacement designed to work without root."
                            } else {
                                "Downloads official latest APKs from microG (GitHub & microg.org repo fallback) and installs them inside ${space.name}."
                            },
                            installed = microGInstalled,
                            openPackageId = if (playStoreInstalled) "com.android.vending" else "com.google.android.gms",
                            installLabel = "Install microG",
                            enabled = engineLinked && busyTaskLabel == null,
                            onInstall = onInstallMicroG,
                            onOpen = onOpenApp,
                            onRemove = {
                                if (microGInstalled) onUninstallApp("com.google.android.gms")
                            }
                        )
                    }

                    item {
                        RuntimeInstallCard(
                            title = "Aurora Store (Open-Source Play Client)",
                            subtitle = if (auroraInstalled) {
                                "Installed inside ${space.name}. Open it to browse & install apps from Google Play anonymously."
                            } else {
                                "Downloads the official open-source Aurora Store APK from F-Droid and installs it inside ${space.name}."
                            },
                            installed = auroraInstalled,
                            openPackageId = "com.aurora.store",
                            installLabel = "Install Aurora Store",
                            enabled = engineLinked && busyTaskLabel == null,
                            onInstall = onInstallAuroraStore,
                            onOpen = onOpenApp,
                            onRemove = { onUninstallApp("com.aurora.store") }
                        )
                    }

                    item {
                        RuntimeInstallCard(
                            title = "F-Droid (Open-Source App Store)",
                            subtitle = if (fdroidInstalled) {
                                "Installed inside ${space.name}. Open it to discover & install open-source Android apps."
                            } else {
                                "Downloads the official F-Droid client APK from f-droid.org and installs it inside ${space.name}."
                            },
                            installed = fdroidInstalled,
                            openPackageId = "org.fdroid.fdroid",
                            installLabel = "Install F-Droid",
                            enabled = engineLinked && busyTaskLabel == null,
                            onInstall = onInstallFDroid,
                            onOpen = onOpenApp,
                            onRemove = { onUninstallApp("org.fdroid.fdroid") }
                        )
                    }

                    item {
                        RuntimeInstallCard(
                            title = "Host Google Play / GMS (Experimental)",
                            subtitle = if (gmsInstalled && !microGInstalled) {
                                "Host GMS is installed in ${space.name}. Note: Host Play Store often crashes on unrooted Android 13+ — microG + Aurora Store is recommended."
                            } else {
                                "Warning: Overwrites microG because both use com.google.android.gms / com.android.vending. Host Play Store frequently fails without root."
                            },
                            installed = gmsInstalled && !microGInstalled,
                            openPackageId = "com.android.vending",
                            installLabel = "Install Host GMS (Experimental)",
                            enabled = engineLinked && busyTaskLabel == null,
                            onInstall = {
                                if (microGInstalled) {
                                    confirmHostGmsOverwrite = true
                                } else {
                                    onInstallHostGms()
                                }
                            },
                            onOpen = onOpenApp,
                            onRemove = onUninstallGms
                        )
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Install Any APK File",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Pick an .apk from your phone storage to install directly inside ${space.name} without installing it on main Android.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    enabled = engineLinked && busyTaskLabel == null,
                                    onClick = onImportApkClick,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text("Choose APK File")
                                }
                            }
                        }
                    }

                    if (savedApks.isNotEmpty()) {
                        item {
                            Text(
                                text = "APKs inside ${space.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(savedApks, key = { it.absolutePath }) { entry ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatApkSize(entry.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        enabled = engineLinked && busyTaskLabel == null,
                                        onClick = { onInstallSavedApk(entry) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Install")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmHostGmsOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmHostGmsOverwrite = false },
            title = { Text("Overwrite microG?") },
            text = {
                Text(
                    "Host Google Play Services uses the exact same package names as microG, so installing it will replace microG in ${space.name}. On unrooted Android 13+, Host Play Store often fails to open. Use Aurora Store + F-Droid with microG for best reliability."
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmHostGmsOverwrite = false
                    onInstallHostGms()
                }) {
                    Text("Replace Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmHostGmsOverwrite = false }) {
                    Text("Keep microG")
                }
            }
        )
    }
}

@Composable
private fun RuntimeInstallCard(
    title: String,
    subtitle: String,
    installed: Boolean,
    openPackageId: String,
    installLabel: String,
    enabled: Boolean,
    onInstall: () -> Unit,
    onOpen: (String) -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (installed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpen(openPackageId) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Open")
                    }
                    OutlinedButton(
                        enabled = enabled,
                        onClick = onInstall,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Reinstall")
                    }
                    TextButton(enabled = enabled, onClick = onRemove) {
                        Text("Remove")
                    }
                }
            } else {
                Button(
                    enabled = enabled,
                    onClick = onInstall,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(installLabel)
                }
            }
        }
    }
}

private fun formatApkSize(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}

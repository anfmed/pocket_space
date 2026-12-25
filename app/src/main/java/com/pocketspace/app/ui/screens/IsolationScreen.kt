package com.pocketspace.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketspace.app.model.IsolationConfig
import com.pocketspace.app.model.VirtualSpace

@Composable
fun IsolationScreen(
    space: VirtualSpace,
    hasAllFilesAccess: Boolean,
    onRequestStorageAccess: () -> Unit,
    onUpdateIsolation: ((IsolationConfig) -> IsolationConfig) -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onRestartEngine: () -> Unit
) {
    val iso = space.isolation

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Isolation & Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${space.name} · ${iso.deviceModel} (${iso.androidVersion})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ToggleRow(
                    title = "Dedicated Play Services",
                    subtitle = "Independent Play Store container entry",
                    checked = iso.separatePlayServices,
                    onCheckedChange = { checked ->
                        onUpdateIsolation { it.copy(separatePlayServices = checked) }
                    }
                )
                ToggleRow(
                    title = "Isolate storage",
                    subtitle = "Keep files under /files/spaces/${space.id}",
                    checked = iso.isolateStorage,
                    onCheckedChange = { checked ->
                        onUpdateIsolation { it.copy(isolateStorage = checked) }
                    }
                )
                ToggleRow(
                    title = "Isolate clipboard",
                    subtitle = "Block cross-space copy leaks",
                    checked = iso.isolateClipboard,
                    onCheckedChange = { checked ->
                        onUpdateIsolation { it.copy(isolateClipboard = checked) }
                    }
                )
                ToggleRow(
                    title = "Hide host apps",
                    subtitle = "Limit package visibility queries",
                    checked = iso.hideHostApps,
                    onCheckedChange = { checked ->
                        onUpdateIsolation { it.copy(hideHostApps = checked) }
                    }
                )
                ToggleRow(
                    title = "Lock space with PIN",
                    subtitle = "Prompt for PIN when opening ${space.name}",
                    checked = iso.requirePin,
                    onCheckedChange = { checked ->
                        onUpdateIsolation { it.copy(requirePin = checked) }
                    }
                )
                if (iso.requirePin) {
                    OutlinedTextField(
                        value = iso.pinCode,
                        onValueChange = { raw ->
                            val clean = raw.filter(Char::isDigit).take(6)
                            onUpdateIsolation { it.copy(pinCode = clean) }
                        },
                        label = { Text("Container PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.weight(1f)
            ) {
                Text("Clear cache")
            }
            Button(
                onClick = onExportBackup,
                modifier = Modifier.weight(1f)
            ) {
                Text("Export JSON")
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "File Picker & Storage Access",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (hasAllFilesAccess) {
                        "Granted. Apps inside ${space.name} (such as Messenger, Facebook, or browsers) can pick and send files from your phone storage."
                    } else {
                        "Grant All Files access so apps inside ${space.name} (like Messenger or Facebook) can open Android's file picker and attach photos or documents."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!hasAllFilesAccess) {
                    Button(
                        onClick = onRequestStorageAccess,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant File Access")
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Engine Info",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Powered by PocketSpace Core. Cloned apps, sideloaded APKs, microG, F-Droid, and Aurora Store run inside isolated containers (Space #${space.userId}). No Android Work Profile or DevicePolicyManager APIs are used.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onRestartEngine,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restart Engine (Fix Stuck Apps)")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

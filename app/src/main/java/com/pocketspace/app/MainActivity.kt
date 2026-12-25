package com.pocketspace.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketspace.app.core.engine.BlackBoxVirtualEngine
import com.pocketspace.app.ui.PocketSpaceApp
import com.pocketspace.app.ui.theme.PocketSpaceTheme
import com.pocketspace.app.ui.viewmodel.SpaceViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val previousCrash = PocketSpaceApplication.readCrashFile(this)
        val safeModeDiagnostic = PocketSpaceApplication.lastStartupDiagnostic
        val initError = BlackBoxVirtualEngine.initError

        val initialDiagnostic = safeModeDiagnostic ?: previousCrash ?: initError

        setContent {
            PocketSpaceTheme {
                var diagnostic by remember { mutableStateOf(initialDiagnostic) }

                LaunchedEffect(Unit) {
                    if (safeModeDiagnostic == null) {
                        PocketSpaceApplication.markLaunchOk(this@MainActivity)
                    }
                }

                if (diagnostic != null) {
                    DiagnosticScreen(
                        message = diagnostic ?: "",
                        title = when {
                            safeModeDiagnostic != null -> "Safe mode activated"
                            previousCrash != null -> "Last crash report"
                            else -> "Engine initialization issue"
                        },
                        onCopy = { text ->
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("PocketSpace Error", text))
                        },
                        onContinue = {
                            runCatching { File(filesDir, PocketSpaceApplication.CRASH_LOG_FILE).delete() }
                            diagnostic = null
                        },
                        onResetEngineFlag = {
                            PocketSpaceApplication.clearSafeModeForRetry(this@MainActivity)
                            diagnostic = null
                        }
                    )
                } else {
                    val spaceViewModel: SpaceViewModel = viewModel()
                    PocketSpaceApp(viewModel = spaceViewModel)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticScreen(
    message: String,
    title: String,
    onCopy: (String) -> Unit,
    onContinue: () -> Unit,
    onResetEngineFlag: () -> Unit
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Copy this report and share it so we can fix the exact engine issue.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(12.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    onCopy("${context.packageName}:\n$message")
                    copied = true
                }) {
                    Text(if (copied) "Copied" else "Copy Error")
                }
                OutlinedButton(onClick = onContinue) {
                    Text("Open App")
                }
                OutlinedButton(onClick = onResetEngineFlag) {
                    Text("Retry Engine")
                }
            }
        }
    }
}

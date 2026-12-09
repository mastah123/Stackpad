package com.stackpad.app.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.stackpad.app.R
import com.stackpad.app.data.db.PairedDeviceEntity
import com.stackpad.app.data.sync.SyncException
import com.stackpad.app.ui.icons.AppIcons
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(viewModel: SyncViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val paired by viewModel.paired.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var forgetting by remember { mutableStateOf<PairedDeviceEntity?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(describe(context, it)) }
    }

    val scanner = remember {
        GmsBarcodeScanning.getClient(
            context,
            GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.sync_howto),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ActionRow(
                icon = AppIcons.Refresh,
                title = R.string.sync_scan_title,
                subtitle = R.string.sync_scan_subtitle,
                enabled = !busy,
                onClick = {
                    scanner.startScan()
                        .addOnSuccessListener { viewModel.onScanned(it.rawValue) }
                        .addOnFailureListener { viewModel.onScanFailed() }
                },
            )
            if (busy) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.sync_working), style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader(R.string.sync_paired_header)
            if (paired.isEmpty()) {
                Text(
                    stringResource(R.string.sync_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            paired.forEach { device ->
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(device.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        device.lastSyncAt?.let { stringResource(R.string.sync_last, formatTime(it)) }
                            ?: stringResource(R.string.sync_never),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = !busy, onClick = { viewModel.syncNow(device) }) {
                            Text(stringResource(R.string.sync_now))
                        }
                        TextButton(enabled = !busy, onClick = { forgetting = device }) {
                            Text(stringResource(R.string.sync_forget))
                        }
                    }
                }
            }
        }
    }

    forgetting?.let { device ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.sync_forget_title, device.name)) },
            text = { Text(stringResource(R.string.sync_forget_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.forget(device); forgetting = null }) {
                    Text(stringResource(R.string.sync_forget))
                }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private fun formatTime(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

private fun describe(context: Context, message: SyncMessage): String = when (message) {
    is SyncMessage.Synced -> context.getString(
        R.string.sync_done, message.deviceName, message.outcome.received, message.outcome.sent, message.outcome.deletedHere,
    )
    is SyncMessage.Paired -> context.getString(
        R.string.sync_paired, message.deviceName, message.outcome.received, message.outcome.sent,
    )
    SyncMessage.NotACode -> context.getString(R.string.sync_not_code)
    SyncMessage.ScanFailed -> context.getString(R.string.sync_scan_failed)
    is SyncMessage.Failed -> when (message.error.kind) {
        SyncException.Kind.NETWORK -> context.getString(R.string.sync_err_network, message.error.message.orEmpty())
        SyncException.Kind.CERTIFICATE -> context.getString(R.string.sync_err_certificate)
        SyncException.Kind.REFUSED -> context.getString(R.string.sync_err_refused, message.error.message.orEmpty())
        SyncException.Kind.PEER -> context.getString(R.string.sync_err_peer, message.error.message.orEmpty())
        SyncException.Kind.PROTOCOL -> context.getString(R.string.sync_err_protocol)
    }
}

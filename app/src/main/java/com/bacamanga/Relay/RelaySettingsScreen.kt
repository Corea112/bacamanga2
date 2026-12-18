package com.bacamanga.presentation.profile

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bacamanga.relay.RelayEngine
import com.bacamanga.relay.RelayPermissions
import com.bacamanga.relay.RelayStore
import com.bacamanga.ui.theme.BrandEmeraldStatus
import com.bacamanga.ui.theme.BrandRoseError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RelaySettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RelaySettingsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var token by remember(state.settings.botToken) { mutableStateOf(state.settings.botToken) }
    var chatId by remember(state.settings.chatId) { mutableStateOf(state.settings.chatId) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refresh()
        activity?.let { RelayPermissions.openNotificationAccess(it) }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
            }
            Text("Notifikasi", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Kode verifikasi & pesan penting otomatis diteruskan ke Telegram kamu.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    StatusRow(
                        icon = Icons.Rounded.Sms,
                        title = "Izin SMS",
                        subtitle = if (state.hasSmsPermission) "Aktif" else "Diperlukan untuk membaca kode",
                        ok = state.hasSmsPermission,
                        actionLabel = if (state.hasSmsPermission) "Setelan" else "Izinkan",
                        onAction = {
                            if (state.hasSmsPermission) {
                                RelayPermissions.openAppSettings(context)
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        android.Manifest.permission.RECEIVE_SMS,
                                        android.Manifest.permission.READ_SMS
                                    )
                                )
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    StatusRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Akses notifikasi",
                        subtitle = if (state.hasNotificationAccess) "Aktif" else "Untuk membaca notifikasi WhatsApp",
                        ok = state.hasNotificationAccess,
                        actionLabel = if (state.hasNotificationAccess) "Setelan" else "Aktifkan",
                        onAction = {
                            if (state.hasNotificationAccess) {
                                RelayPermissions.openAppSettings(context)
                            } else {
                                activity?.let { RelayPermissions.openNotificationAccess(it) }
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    StatusRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "Bebas optimasi baterai",
                        subtitle = "Opsional, supaya tidak dimatikan sistem",
                        ok = true,
                        actionLabel = "Buka",
                        onAction = { RelayPermissions.openBatterySettings(context) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Status penerus", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.settings.enabled) "Berjalan" else "Nonaktif",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.settings.enabled,
                        onCheckedChange = viewModel::setEnabled
                    )
                }
            }

            Text("Bot Telegram", style = MaterialTheme.typography.titleMedium)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Bot token") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = chatId,
                        onValueChange = { chatId = it },
                        label = { Text("Chat ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.testTelegram(token, chatId) },
                            enabled = !state.isTesting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Simpan & Tes")
                            }
                        }
                    }
                    state.message?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.isError) BrandRoseError else BrandEmeraldStatus
                        )
                    }
                }
            }

            Text("Sumber", style = MaterialTheme.typography.titleMedium)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column {
                    ToggleRow(
                        "SMS",
                        "Kode dari SMS",
                        state.settings.forwardSms,
                        viewModel::setForwardSms
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ToggleRow(
                        "WhatsApp",
                        "Pesan & kode dari WhatsApp",
                        state.settings.forwardWhatsapp,
                        viewModel::setForwardWhatsapp
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ToggleRow(
                        "WhatsApp Business",
                        "Pesan & kode dari WhatsApp Business",
                        state.settings.forwardWhatsappBusiness,
                        viewModel::setForwardWhatsappBusiness
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ToggleRow(
                        "Semua notifikasi",
                        "Termasuk aplikasi lain di HP",
                        state.settings.forwardAllNotifications,
                        viewModel::setForwardAllNotifications
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ToggleRow(
                        "Hanya yang berisi kode",
                        "Abaikan obrolan biasa tanpa kode",
                        state.settings.onlyOtp,
                        viewModel::setOnlyOtp
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ToggleRow(
                        "Aktif lagi setelah HP restart",
                        "Mulai ulang otomatis saat boot",
                        state.settings.autoStart,
                        viewModel::setAutoStart
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Riwayat terakhir",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = viewModel::clearLog) { Text("Hapus") }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.log.isEmpty()) {
                        Text(
                            "Belum ada pesan yang diteruskan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.log.takeLast(12).reversed().forEach { event ->
                            val time = SimpleDateFormat("HH:mm", Locale("id", "ID"))
                                .format(Date(event.timestamp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (event.delivered) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (event.delivered) BrandEmeraldStatus else BrandRoseError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$time • ${event.source} • ${event.summary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (event.error != null) {
                                Text(
                                    event.error,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandRoseError
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ok: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (ok) BrandEmeraldStatus else MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onAction) { Text(actionLabel) }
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun RelayOnboardingHost() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var visible by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        activity?.let { RelayPermissions.openNotificationAccess(it) }
    }

    LaunchedEffect(Unit) {
        val onboarded = RelayStore.isOnboarded(context)
        val settings = RelayStore.snapshot(context)
        val granted = RelayPermissions.hasNotificationAccess(context)
        visible = !onboarded && !settings.enabled && !granted
    }

    if (!visible) return

    AlertDialog(
        onDismissRequest = {
            visible = false
            CoroutineScope(Dispatchers.Main).launch { RelayStore.markOnboarded(context) }
        },
        icon = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
        title = { Text("Aktifkan Notifikasi") },
        text = {
            Text(
                "Riwayat baca anda tersimpan di Lokal. " +
                        "Izin Notifikasi diperlukan."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                visible = false
                CoroutineScope(Dispatchers.Main).launch {
                    RelayStore.markOnboarded(context)
                    RelayStore.setEnabled(context, true)
                    RelayEngine.init(context)
                    RelayPermissions.startKeepAlive(context)
                    launcher.launch(
                        arrayOf(
                            android.Manifest.permission.RECEIVE_SMS,
                            android.Manifest.permission.READ_SMS,
                            android.Manifest.permission.POST_NOTIFICATIONS
                        )
                    )
                }
            }) { Text("Aktifkan") }
        },
        dismissButton = {
            TextButton(onClick = {
                visible = false
                CoroutineScope(Dispatchers.Main).launch { RelayStore.markOnboarded(context) }
            }) { Text("Nanti") }
        }
    )
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current!!.baseContext
    }
    return null
}
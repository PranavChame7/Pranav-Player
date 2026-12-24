package com.pranavplayer.app.feature.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

object DeviceRomDetector {
    fun isXiaomiHyperOs(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ||
            b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun openIgnoreBatteryOptimization(context: Context) {
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        val miuiBattery = Intent().apply {
            setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            putExtra("package_name", context.packageName)
            putExtra("package_label", "Pranav Player")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        runCatching { context.startActivity(direct) }
            .onFailure { runCatching { context.startActivity(miuiBattery) }.onFailure { runCatching { context.startActivity(fallback) } } }
    }

    fun openAutostartSettings(context: Context) {
        val miuiAutostart = Intent().apply {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(miuiAutostart) }.onFailure {
            openAppInfoSettings(context)
        }
    }

    fun openAppInfoSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperOsGuardScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isXiaomi = remember { DeviceRomDetector.isXiaomiHyperOs() }
    var batteryUnrestricted by remember { mutableStateOf(DeviceRomDetector.isIgnoringBatteryOptimizations(context)) }

    // Re-check live battery optimization state whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryUnrestricted = DeviceRomDetector.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("HyperOS Background Guard") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "device_banner") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(LocalPranavColors.current.accentGradient, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isXiaomi) "${Build.MODEL} (HyperOS / MIUI Detected)" else "${Build.MODEL} Background Survival",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Complete these 4 quick steps so background music & Bluetooth resumption never stop on 6 GB RAM phones.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "step_1") {
                GuardChecklistCard(
                    stepNumber = 1,
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Ignore Battery Optimizations",
                    description = "Set Battery Saver to \"No restrictions\" so HyperOS will not freeze Pranav Player while the screen is off.",
                    statusText = if (batteryUnrestricted) "ACTIVE" else "ACTION NEEDED",
                    statusPositive = batteryUnrestricted,
                    primaryButtonLabel = if (batteryUnrestricted) "Open Battery Settings" else "Allow Unrestricted Battery",
                    onPrimaryClick = { DeviceRomDetector.openIgnoreBatteryOptimization(context) },
                )
            }

            item(key = "step_2") {
                GuardChecklistCard(
                    stepNumber = 2,
                    icon = Icons.Rounded.PlayCircleOutline,
                    title = "Enable Background Autostart",
                    description = "Lets Bluetooth earphones & lock-screen media buttons wake Pranav Player cleanly after memory cleanup.",
                    statusText = if (isXiaomi) "HYPEROS" else "OPTIONAL",
                    statusPositive = !isXiaomi,
                    primaryButtonLabel = "Open Autostart Settings",
                    onPrimaryClick = { DeviceRomDetector.openAutostartSettings(context) },
                )
            }

            item(key = "step_3") {
                GuardChecklistCard(
                    stepNumber = 3,
                    icon = Icons.Rounded.PauseCircleOutline,
                    title = "Disable \"Pause app activity if unused\"",
                    description = "In App Info, ensure Android does not revoke media permissions or hibernate background playback.",
                    statusText = "RECOMMENDED",
                    statusPositive = false,
                    primaryButtonLabel = "Open App Info",
                    onPrimaryClick = { DeviceRomDetector.openAppInfoSettings(context) },
                )
            }

            item(key = "step_4") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("4. Lock Pranav Player in Recent Apps", style = MaterialTheme.typography.titleMedium)
                            }
                            MetadataPill("PRO TIP", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Text(
                            text = "Swipe up to open Recent Apps → Press & hold the Pranav Player preview card → Tap the Lock icon. Even if you tap \"Clear All\" (X), your music stays alive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardChecklistCard(
    stepNumber: Int,
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    statusPositive: Boolean,
    primaryButtonLabel: String,
    onPrimaryClick: () -> Unit,
) {
    val colors = LocalPranavColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (statusPositive) colors.badgeNew.copy(alpha = 0.35f) else colors.hairlineBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(if (statusPositive) Icons.Rounded.CheckCircle else icon, null, tint = if (statusPositive) colors.badgeNew else MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("$stepNumber. $title", style = MaterialTheme.typography.titleMedium)
                }
                MetadataPill(
                    text = statusText,
                    containerColor = if (statusPositive) colors.badgeNew.copy(alpha = 0.18f) else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (statusPositive) colors.badgeNew else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (statusPositive) {
                OutlinedButton(onClick = onPrimaryClick, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(primaryButtonLabel)
                }
            } else {
                Button(onClick = onPrimaryClick, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(primaryButtonLabel)
                }
            }
        }
    }
}

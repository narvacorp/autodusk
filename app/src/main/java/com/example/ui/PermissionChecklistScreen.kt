package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.permissions.PermissionChecklistItem
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionKind
import com.example.permissions.PermissionSnapshot
import com.example.ui.theme.CardStroke
import com.example.ui.theme.CoralMissing
import com.example.ui.theme.CoralMissingContainer
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.EmeraldOkContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LunarIndigo
import com.example.ui.theme.LunarIndigoContainer
import com.example.ui.theme.NocturnalAmber
import com.example.ui.theme.NocturnalAmberContainer
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceNight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PermissionChecklistScreen(
    permissions: PermissionSnapshot,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (!granted) {
            runCatching {
                context.startActivity(
                    PermissionHelper.buildSettingsIntent(context, PermissionKind.POST_NOTIFICATIONS)
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PermissionSummaryCard(permissions = permissions)
            }

            item {
                RestrictedSettingsInfoBanner(
                    onOpenAppInfo = {
                        runCatching {
                            context.startActivity(PermissionHelper.openAppInfoIntent(context))
                        }
                    }
                )
            }

            items(
                items = permissions.items,
                key = { it.kind.name }
            ) { item ->
                PermissionChecklistCard(
                    item = item,
                    onClickAction = {
                        if (
                            item.kind == PermissionKind.POST_NOTIFICATIONS &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !item.granted
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            runCatching {
                                context.startActivity(
                                    PermissionHelper.buildSettingsIntent(context, item.kind)
                                )
                            }
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PermissionSummaryCard(permissions: PermissionSnapshot) {
    val progress = permissions.grantedCount.toFloat() / permissions.totalCount.coerceAtLeast(1).toFloat()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardStroke),
        colors = CardDefaults.cardColors(containerColor = SurfaceNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (permissions.allGranted) EmeraldOkContainer else LunarIndigoContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = if (permissions.allGranted) EmeraldOk else LunarIndigo
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Centro Autorizzazioni",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = if (permissions.allGranted) {
                                "Tutti i permessi di protezione sono attivi"
                            } else {
                                "Verifica aggiornata automaticamente al rientro"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                Text(
                    text = "${permissions.grantedCount}/${permissions.totalCount}",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = JetBrainsMonoFamily,
                    color = if (permissions.allGranted) EmeraldOk else NocturnalAmber
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = if (permissions.allGranted) EmeraldOk else LunarIndigo,
                trackColor = SurfaceHigh
            )
        }
    }
}

@Composable
private fun RestrictedSettingsInfoBanner(
    onOpenAppInfo: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = NocturnalAmberContainer,
        border = BorderStroke(1.dp, NocturnalAmber.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = NocturnalAmber
                )
                Text(
                    text = "Android 13+: Impostazioni con restrizioni",
                    style = MaterialTheme.typography.titleMedium,
                    color = NocturnalAmber
                )
            }
            Text(
                text = "Per APK installati fuori dal Play Store, Android blocca per sicurezza Accessibilità e Accesso alle notifiche. Se l'interruttore risulta disabilitato: apri Info App → tocca i 3 puntini in alto a destra → seleziona \"Consenti impostazioni con restrizioni\".",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary.copy(alpha = 0.9f)
            )
            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_app_info_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NocturnalAmber.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.SettingsApplications,
                    contentDescription = null,
                    tint = NocturnalAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Apri Info App (3 puntini)",
                    color = NocturnalAmber,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistCard(
    item: PermissionChecklistItem,
    onClickAction: () -> Unit
) {
    val badgeColor = if (item.granted) EmeraldOk else CoralMissing
    val badgeBg = if (item.granted) EmeraldOkContainer else CoralMissingContainer

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission_card_${item.kind.name.lowercase()}"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.granted) EmeraldOk.copy(alpha = 0.25f) else CardStroke
        ),
        colors = CardDefaults.cardColors(containerColor = SurfaceNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SurfaceElevated,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = iconForPermission(item.kind),
                                contentDescription = null,
                                tint = if (item.granted) EmeraldOk else LunarIndigo,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (item.granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (item.granted) "Attivo" else "Mancante",
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeColor
                        )
                    }
                }
            }

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            if (item.granted) {
                OutlinedButton(
                    onClick = onClickAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("permission_button_${item.kind.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardStroke)
                ) {
                    Text(
                        text = "Apri impostazioni",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Button(
                    onClick = onClickAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("permission_button_${item.kind.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunarIndigo,
                        contentColor = OledBlack
                    )
                ) {
                    Text(
                        text = item.buttonLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun iconForPermission(kind: PermissionKind): ImageVector {
    return when (kind) {
        PermissionKind.POST_NOTIFICATIONS -> Icons.Rounded.NotificationsActive
        PermissionKind.EXACT_ALARM -> Icons.Rounded.Alarm
        PermissionKind.BATTERY_OPTIMIZATION -> Icons.Rounded.BatterySaver
        PermissionKind.SYSTEM_OVERLAY -> Icons.Rounded.Layers
        PermissionKind.DO_NOT_DISTURB -> Icons.Rounded.DoNotDisturbOn
        PermissionKind.FULL_SCREEN -> Icons.Rounded.Alarm
        PermissionKind.NOTIFICATION_LISTENER -> Icons.Rounded.NotificationsActive
        PermissionKind.ACCESSIBILITY_SERVICE -> Icons.Rounded.AccessibilityNew
    }
}

package com.rvh.vpn

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rvh.vpn.core.ProfileVault
import com.rvh.vpn.core.RvhVpnService
import com.rvh.vpn.core.TunnelPhase
import com.rvh.vpn.core.VpnProfile

private val Navy = Color(0xFF071426)
private val Panel = Color(0xFF10243B)
private val Blue = Color(0xFF398BFF)
private val Muted = Color(0xFF9DB0C8)
private val Teal = Color(0xFF35D0C2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 20, 38)
        window.navigationBarColor = android.graphics.Color.rgb(7, 20, 38)
        setContent { RvhVpnApp() }
    }
}

@Composable
private fun RvhVpnApp() {
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val vault = remember(appContext) { ProfileVault(appContext) }
    var profile by remember { mutableStateOf(VpnProfile()) }
    var hasLoaded by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("Enter your client UUID, then connect to RVH.") }
    val tunnelStatus by RvhVpnService.status.collectAsState()
    val validation = profile.validate()
    val isBusy = tunnelStatus.phase in setOf(
        TunnelPhase.CONNECTING,
        TunnelPhase.VERIFYING,
        TunnelPhase.DISCONNECTING,
        TunnelPhase.WAITING_FOR_PERMISSION
    )
    val isConnected = tunnelStatus.phase == TunnelPhase.CONNECTED
    val needsCleanup = tunnelStatus.phase == TunnelPhase.FAILED
    val profileLocked = isBusy || isConnected || needsCleanup

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            appContext.startForegroundService(
                Intent(appContext, RvhVpnService::class.java).setAction(RvhVpnService.ACTION_START)
            )
            notice = "Starting your encrypted connection…"
        } else {
            notice = "VPN permission was not granted. No connection was started."
        }
    }

    val startVpnAfterNotification = {
        val permissionIntent = VpnService.prepare(appContext)
        if (permissionIntent == null) {
            appContext.startForegroundService(
                Intent(appContext, RvhVpnService::class.java).setAction(RvhVpnService.ACTION_START)
            )
            notice = "Starting your encrypted connection…"
        } else {
            permissionLauncher.launch(permissionIntent)
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            notice = "Notifications are disabled; Android may hide the persistent VPN notice."
        }
        startVpnAfterNotification()
    }

    LaunchedEffect(vault) {
        runCatching { vault.load() }
            .onSuccess { saved -> if (saved != null) profile = saved }
            .onFailure { notice = "Saved profile could not be decrypted. Re-enter the profile and save again." }
        hasLoaded = true
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            secondary = Teal,
            background = Navy,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Navy) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = Blue.copy(alpha = .16f)) {
                        Icon(Icons.Default.Security, null, tint = Blue, modifier = Modifier.padding(12.dp).size(27.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("RVH", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("PRIVATE NETWORK", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    Surface(shape = CircleShape, color = Teal.copy(alpha = .12f)) {
                        Text(
                            when (tunnelStatus.phase) {
                                TunnelPhase.CONNECTED -> "SECURE"
                                TunnelPhase.CONNECTING, TunnelPhase.VERIFYING -> "LINKING"
                                TunnelPhase.DISCONNECTING -> "CLOSING"
                                TunnelPhase.FAILED -> "ATTENTION"
                                else -> "READY"
                            },
                            color = when (tunnelStatus.phase) {
                                TunnelPhase.CONNECTED -> Teal
                                TunnelPhase.FAILED -> Color(0xFFFF8B9A)
                                else -> Muted
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(30.dp))
                Box(Modifier.size(164.dp).background(Panel, CircleShape), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(132.dp).background(Blue.copy(alpha = if (isConnected) .20f else .10f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Lock, null, tint = if (isConnected) Teal else Blue, modifier = Modifier.size(52.dp))
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("Your connection,", color = Muted, fontSize = 17.sp)
                Text("your control.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Private access, built around the RVH network.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(24.dp))

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("CONNECTION STATUS", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when (tunnelStatus.phase) {
                                TunnelPhase.CONNECTED -> "Connected"
                                TunnelPhase.CONNECTING -> "Connecting"
                                TunnelPhase.VERIFYING -> "Verifying tunnel"
                                TunnelPhase.DISCONNECTING -> "Disconnecting"
                                TunnelPhase.FAILED -> "Connection failed"
                                TunnelPhase.WAITING_FOR_PERMISSION -> "Permission required"
                                TunnelPhase.IDLE -> "Not connected"
                            },
                            color = if (isConnected) Teal else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(tunnelStatus.message, color = Muted, fontSize = 12.sp)
                        Text(
                            "IPv4-only routing: IPv6 traffic is not yet included in the tunnel.",
                            color = Color(0xFFFFC66D),
                            fontSize = 11.sp
                        )
                        if (isBusy) {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Blue, trackColor = Blue.copy(alpha = .16f))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                Button(
                    enabled = !isBusy && (isConnected || needsCleanup || (hasLoaded && validation.isValid)),
                    onClick = {
                        if (isConnected || needsCleanup) {
                            appContext.startService(
                                Intent(appContext, RvhVpnService::class.java).setAction(RvhVpnService.ACTION_STOP)
                            )
                            notice = if (needsCleanup) "Retrying safe tunnel cleanup…" else "Disconnecting from RVH…"
                        } else {
                            runCatching { vault.save(profile) }
                                .onSuccess {
                                    if (Build.VERSION.SDK_INT >= 33 &&
                                        appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        startVpnAfterNotification()
                                    }
                                    notice = "Preparing your secure connection…"
                                }
                                .onFailure { notice = it.message ?: "Could not save the secure profile." }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (isConnected || needsCleanup) Color(0xFFB74758) else Blue)
                ) {
                    Text(
                        when {
                            isBusy -> "PLEASE WAIT"
                            isConnected -> "DISCONNECT"
                            needsCleanup -> "RETRY CLEANUP"
                            else -> "CONNECT TO RVH"
                        },
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(notice, color = if (validation.isValid) Teal else Muted, fontSize = 12.sp)

                Spacer(Modifier.height(22.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, null, tint = Teal)
                            Spacer(Modifier.width(9.dp))
                            Text("SERVER PROFILE", fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { showProfile = !showProfile }) {
                                Text(if (showProfile) "HIDE" else "EDIT")
                            }
                        }
                        if (showProfile) {
                            Spacer(Modifier.height(8.dp))
                            val profileEditable = !profileLocked
                            ProfileField("Server address", profile.serverAddress, enabled = profileEditable) { profile = profile.copy(serverAddress = it) }
                            ProfileField("Port", profile.port, enabled = profileEditable) { profile = profile.copy(port = it) }
                            ProfileField("Client UUID", profile.userId, "Required; stored securely on this device", profileEditable) { profile = profile.copy(userId = it) }
                            ProfileField("Server name (SNI)", profile.serverName, enabled = profileEditable) { profile = profile.copy(serverName = it) }
                            ProfileField("REALITY public key", profile.publicKey, enabled = profileEditable) { profile = profile.copy(publicKey = it) }
                            ProfileField("REALITY short ID", profile.shortId, enabled = profileEditable) { profile = profile.copy(shortId = it) }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("RVH VPN  •  PRIVATE ACCESS", color = Muted.copy(alpha = .65f), fontSize = 10.sp, letterSpacing = 1.2.sp)
            }
        }
    }
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    supporting: String? = null,
    enabled: Boolean = true,
    onValueChange: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(label, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            supportingText = supporting?.let { { Text(it) } },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Blue,
                unfocusedBorderColor = Muted.copy(alpha = .35f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Blue
            ),
            shape = RoundedCornerShape(13.dp)
        )
    }
}

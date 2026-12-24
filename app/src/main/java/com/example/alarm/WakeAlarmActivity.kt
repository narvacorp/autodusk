package com.example.alarm

import com.example.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.NightGuardTheme

class WakeAlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != ACTION_RING) {
            setContent {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { AlarmScreen() }
            }
            return
        }

        val sessionId = intent.data?.fragment
        if (sessionId == null || WakeAlarmState.session.value?.id != sessionId) {
            finish()
            return
        }
        showOverLockScreen()
        setContent {
            val session by WakeAlarmState.session.collectAsStateWithLifecycle()
            val ringing = session?.takeIf { it.id == sessionId }
            LaunchedEffect(ringing == null) { if (ringing == null) finish() }
            NightGuardTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                            .verticalScroll(rememberScrollState()).padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.alarm), style = MaterialTheme.typography.displaySmall)
                        ringing?.let { AlarmRingControls(it) }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    internal companion object {
        private const val ACTION_SETTINGS = "com.example.alarm.SETTINGS"

        fun settingsIntent(context: Context): Intent =
            Intent(context, WakeAlarmActivity::class.java).setAction(ACTION_SETTINGS)

        fun ringIntent(context: Context, sessionId: String): Intent =
            Intent(context, WakeAlarmActivity::class.java)
                .setAction(ACTION_RING)
                .setData(Uri.fromParts("wake-alarm", "ring", sessionId))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
internal fun AlarmRingControls(session: WakeAlarmSession) {
    val context = LocalContext.current
    // Tastoni grandi e ben distanziati: si premono da mezzi addormentati, senza mirare.
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        session.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        // Rimanda è il primo e il più evidente: da mezzi addormentati l'errore si recupera.
        Button(
            onClick = { WakeAlarmService.control(context, snooze = true, session.id) },
            modifier = Modifier.fillMaxWidth().height(180.dp),
            shape = RoundedCornerShape(36.dp),
        ) { Text(stringResource(R.string.alarm_snooze_for, session.snoozeMinutes), style = MaterialTheme.typography.headlineLarge) }
        OutlinedButton(
            onClick = { WakeAlarmService.control(context, snooze = false, session.id) },
            modifier = Modifier.fillMaxWidth().height(180.dp),
            shape = RoundedCornerShape(36.dp),
        ) { Text(stringResource(R.string.dismiss), style = MaterialTheme.typography.displaySmall) }
    }
}

package com.vehiclescanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vehiclescanner.data.AppLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LockBg = Color(0xFF05080E)
private val LockBlue = Color(0xFF2E9BFF)
private val LockCyan = Color(0xFF7FD4FF)
private val LockSilver = Color(0xFFC9CED6)
private val LockRed = Color(0xFFF87171)

/** Full-screen PIN pad with optional fingerprint. Always dark, matching the intro. */
@Composable
fun LockScreen(lock: AppLock, onRequestBiometric: (() -> Unit)?, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var blockedSec by remember { mutableIntStateOf((lock.blockedForMs() / 1000).toInt()) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { onRequestBiometric?.invoke() }
    LaunchedEffect(blockedSec) {
        if (blockedSec > 0) { delay(1000); blockedSec = (lock.blockedForMs() / 1000).toInt() }
    }

    fun submit() {
        if (lock.check(pin)) { onUnlocked(); return }
        pin = ""
        blockedSec = (lock.blockedForMs() / 1000).toInt()
        message = if (blockedSec > 0) null else "Wrong PIN · ${lock.attemptsLeft()} attempts left"
        scope.launch {
            for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45))
        }
    }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0A1424), LockBg, LockBg))).systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(Color(0xFF0E2A4C)).border(1.5.dp, LockBlue, CircleShape),
                contentAlignment = Alignment.Center) { Icon(Icons.Default.Lock, null, tint = LockCyan, modifier = Modifier.size(34.dp)) }
            Spacer(Modifier.height(18.dp))
            Text("VEHICLE SCANNER", color = LockSilver, fontSize = 18.sp, letterSpacing = 5.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(6.dp))
            Text(if (blockedSec > 0) "Too many attempts. Try again in $blockedSec s" else "Enter your PIN",
                color = if (blockedSec > 0) LockRed else LockCyan, fontSize = 14.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(26.dp))
            Row(Modifier.offset(x = shake.value.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val len = maxOf(4, pin.length)
                repeat(len) { i ->
                    val filled = i < pin.length
                    Box(Modifier.size(16.dp).clip(CircleShape)
                        .background(if (filled) LockCyan else Color.Transparent)
                        .border(1.5.dp, if (filled) LockCyan else LockSilver.copy(alpha = 0.5f), CircleShape))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(message ?: " ", color = LockRed, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))

            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
            val enabled = blockedSec <= 0
            for (row in 0 until 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    for (col in 0 until 3) {
                        val k = keys[row * 3 + col]
                        Key(k, enabled, showBio = onRequestBiometric != null) {
                            when (k) {
                                "del" -> { pin = pin.dropLast(1); message = null }
                                "bio" -> onRequestBiometric?.invoke()
                                else -> if (pin.length < 6) {
                                    pin += k; message = null
                                    // 4–6 digit PINs: try at 4, 5 and 6 digits.
                                    if (pin.length >= 4 && lock.checkLengthMatches(pin)) submit()
                                    else if (pin.length == 6) submit()
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Forgot PIN? Android Settings → Apps → Vehicle Scanner → Storage → Clear data (this also deletes the saved vehicles).",
                color = LockSilver.copy(alpha = 0.45f), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.width(300.dp))
        }
    }
}

@Composable
private fun Key(k: String, enabled: Boolean, showBio: Boolean, onClick: () -> Unit) {
    val visible = !(k == "bio" && !showBio)
    Box(
        Modifier.size(74.dp).clip(CircleShape)
            .then(if (visible && k != "bio" && k != "del") Modifier.background(Color(0xFF101C2E)).border(1.dp, Color(0xFF1E3554), CircleShape) else Modifier)
            .then(if (visible && enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            !visible -> {}
            k == "bio" -> Icon(Icons.Default.Fingerprint, "Fingerprint", tint = LockCyan, modifier = Modifier.size(34.dp))
            k == "del" -> Icon(Icons.AutoMirrored.Filled.Backspace, "Delete", tint = LockSilver, modifier = Modifier.size(26.dp))
            else -> Text(k, color = if (enabled) Color.White else Color.Gray, fontSize = 28.sp, fontWeight = FontWeight.Light)
        }
    }
}

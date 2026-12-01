package com.inkwell.notes.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inkwell.notes.data.InkStore
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.ui.theme.InkDanger
import com.inkwell.notes.util.Biometrics
import com.inkwell.notes.util.findFragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PIN_LENGTH = 4

@Composable
private fun PinDots(filled: Int, error: Boolean) {
    val c = Ink.colors
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(PIN_LENGTH) { i ->
            val on = i < filled
            val scale by animateFloatAsState(
                if (on) 1.2f else 1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "pinDot",
            )
            val tone = if (error) InkDanger else c.accent
            Box(
                Modifier.size(16.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape)
                    .background(if (on) tone else Color.Transparent)
                    .border(2.dp, if (on || error) tone else c.border, CircleShape),
            )
        }
    }
}

@Composable
private fun Key(onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val c = Ink.colors
    val base = Modifier.size(70.dp).clip(CircleShape)
    if (onClick == null) {
        Box(base)
    } else {
        Box(base.background(c.surface).border(1.dp, c.border, CircleShape).pressScale(onClick), contentAlignment = Alignment.Center) { content() }
    }
}

/** 4-digit PIN entry: title, 4 dots, a number pad. [onComplete] gets the 4 digits; [error] turns the dots red and shakes them. */
@Composable
fun PinEntry(
    title: String,
    message: String?,
    error: Boolean,
    errorTick: Int,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onStartTyping: () -> Unit = {},
    fingerprint: (() -> Unit)? = null,
) {
    val c = Ink.colors
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(errorTick) {
        if (errorTick > 0) for (t in listOf(-18f, 18f, -12f, 12f, -6f, 0f)) shake.animateTo(t, tween(55))
    }

    fun digit(d: Int) {
        if (!enabled || busy || pin.length >= PIN_LENGTH) return
        if (pin.isEmpty()) onStartTyping()
        pin += d
        if (pin.length == PIN_LENGTH) {
            busy = true
            scope.launch {
                delay(140)
                val done = pin
                pin = ""
                busy = false
                onComplete(done)
            }
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, tint = c.text, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            message ?: " ", color = if (error) InkDanger else c.subText, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(26.dp))
        Box(Modifier.offset { IntOffset(shake.value.roundToInt(), 0) }) { PinDots(pin.length, error) }
        Spacer(Modifier.height(34.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { d ->
                        Key({ digit(d) }) { Text(d.toString(), color = c.text, style = MaterialTheme.typography.headlineSmall) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (fingerprint != null) {
                    Key(fingerprint) { Icon(Icons.Rounded.Fingerprint, "Use fingerprint", tint = c.text, modifier = Modifier.size(30.dp)) }
                } else Key(null) {}
                Key({ digit(0) }) { Text("0", color = c.text, style = MaterialTheme.typography.headlineSmall) }
                Key({ if (!busy && pin.isNotEmpty()) pin = pin.dropLast(1) }) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete digit", tint = c.text, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

/** Covers the whole app until the PIN (or fingerprint) is right. Five wrong PINs in a row block it for 30 seconds. */
@Composable
fun LockScreen(store: InkStore) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val activity = remember(ctx) { ctx.findFragmentActivity() }
    var error by remember { mutableStateOf(false) }
    var errorTick by remember { mutableIntStateOf(0) }
    var fails by remember { mutableIntStateOf(0) }
    var blockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(blockedUntil) {
        while (System.currentTimeMillis() < blockedUntil) { now = System.currentTimeMillis(); delay(400) }
        now = System.currentTimeMillis()
    }
    val blocked = now < blockedUntil
    val canFingerprint = store.lockBiometric && Biometrics.available(ctx)

    fun askFingerprint() {
        val a = activity ?: return
        Biometrics.prompt(a, "Unlock Inkwell", null, onSuccess = { store.locked = false }, onFail = {})
    }

    LaunchedEffect(Unit) {
        focus.clearFocus()
        if (canFingerprint) { delay(300); askFingerprint() }
    }
    // Back must not reveal the app underneath: it just sends Inkwell to the background.
    BackHandler { activity?.moveTaskToBack(true) }

    Box(
        Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        PinEntry(
            title = "Inkwell is locked",
            message = when {
                blocked -> "Too many tries. Wait ${(((blockedUntil - now) / 1000) + 1).coerceAtLeast(1)} s"
                error -> "Wrong PIN, try again"
                else -> "Enter your PIN"
            },
            error = error || blocked,
            errorTick = errorTick,
            enabled = !blocked,
            onStartTyping = { error = false },
            onComplete = { pin ->
                if (store.verifyPin(pin)) {
                    store.locked = false
                } else {
                    error = true
                    errorTick++
                    fails++
                    if (fails >= 5) { fails = 0; blockedUntil = System.currentTimeMillis() + 30_000L; now = System.currentTimeMillis() }
                }
            },
            fingerprint = if (canFingerprint) ({ askFingerprint() }) else null,
        )
    }
}

/** Full-screen PIN step used while setting up, changing or removing the lock. */
@Composable
fun PinDialog(
    title: String,
    message: String?,
    error: Boolean,
    errorTick: Int,
    onComplete: (String) -> Unit,
    onDismiss: () -> Unit,
    onStartTyping: () -> Unit = {},
) {
    val c = Ink.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(c.bg), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PinEntry(title, message, error, errorTick, onComplete, onStartTyping = onStartTyping)
                Spacer(Modifier.height(20.dp))
                InkButton("Cancel", onDismiss, style = InkButtonStyle.Ghost)
            }
        }
    }
}

package com.harsh.glassreels.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.harsh.glassreels.data.AuthManager
import com.harsh.glassreels.data.LockMethod
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.delay
import kotlin.math.hypot

fun biometricAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

/** Official system BiometricPrompt. No custom fingerprint UI. */
fun showBiometric(activity: FragmentActivity, title: String, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(
        activity, ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText("Use PIN / pattern")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build(),
    )
}

@Composable
fun PatternPad(onComplete: (String) -> Unit, modifier: Modifier = Modifier, error: Boolean = false) {
    val colors = GlasmioTheme.colors
    var size by remember { mutableStateOf(IntSize.Zero) }
    var path by remember { mutableStateOf(listOf<Int>()) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val done = rememberUpdatedState(onComplete)
    fun center(i: Int): Offset = Offset((i % 3 + 0.5f) / 3f * size.width, (i / 3 + 0.5f) / 3f * size.height)
    fun hit(o: Offset): Int? = (0..8).firstOrNull { hypot(center(it).x - o.x, center(it).y - o.y) < size.width * 0.13f }
    val line = if (error) colors.destructive else colors.accent
    Canvas(
        modifier.size(270.dp).onSizeChanged { size = it }.pointerInput(size) {
            detectDragGestures(
                onDragStart = { o -> finger = o; path = listOfNotNull(hit(o)) },
                onDrag = { ch, _ -> finger = ch.position; hit(ch.position)?.let { if (it !in path) path = path + it } },
                onDragEnd = { val p = path; path = emptyList(); finger = null; if (p.isNotEmpty()) done.value(p.joinToString("")) },
                onDragCancel = { path = emptyList(); finger = null },
            )
        },
    ) {
        for (i in 0..8) {
            val on = i in path
            drawCircle(if (on) line else colors.tertiaryContent, radius = if (on) 14.dp.toPx() else 8.dp.toPx(), center = center(i))
        }
        for (k in 0 until path.size - 1) drawLine(line, center(path[k]), center(path[k + 1]), 5.dp.toPx(), StrokeCap.Round)
        val f = finger
        if (f != null && path.isNotEmpty()) drawLine(line.copy(alpha = 0.6f), center(path.last()), f, 5.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
fun PinPad(onSubmit: (String) -> Unit, modifier: Modifier = Modifier, error: Boolean = false, min: Int = 4) {
    val colors = GlasmioTheme.colors
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(error) { if (error) pin = "" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(pin.length.coerceAtLeast(4)) { i ->
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < pin.length) (if (error) colors.destructive else colors.content) else colors.tertiaryContent))
            }
        }
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                r.forEach { d -> GlasmioIconButton(onClick = { if (pin.length < 12) pin += d }, size = 68.dp) { Text(d, color = colors.content, fontSize = 24.sp, fontWeight = FontWeight.Medium) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            GlasmioIconButton(onClick = { pin = pin.dropLast(1) }, size = 68.dp) { SfIcon("delete.left", "Delete digit") }
            GlasmioIconButton(onClick = { if (pin.length < 12) pin += "0" }, size = 68.dp) { Text("0", color = colors.content, fontSize = 24.sp, fontWeight = FontWeight.Medium) }
            GlasmioIconButton(onClick = { if (pin.length >= min) { val p = pin; pin = ""; onSubmit(p) } }, size = 68.dp) { SfIcon("checkmark", "Confirm PIN") }
        }
    }
}

/** Full-screen unlock for the vault (and, later, the whole app). */
@Composable
fun LockScreen(auth: AuthManager, title: String, onSuccess: () -> Unit, onCancel: (() -> Unit)?) {
    val colors = GlasmioTheme.colors
    val activity = LocalContext.current as FragmentActivity
    var error by remember { mutableStateOf(false) }
    var lockout by remember { mutableStateOf(0) }
    val bio = auth.biometric && remember { biometricAvailable(activity) }
    LaunchedEffect(Unit) { if (bio) showBiometric(activity, title, onSuccess) }
    LaunchedEffect(lockout) { if (lockout > 0) { delay(1000); lockout = auth.lockoutSeconds() } }
    fun attempt(secret: String) {
        if (auth.verify(secret)) onSuccess() else { error = true; lockout = auth.lockoutSeconds() }
    }
    Column(
        Modifier.fillMaxSize().background(colors.groupedBackground).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        SfIcon("lock.fill", null, tint = colors.content, size = 40.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = colors.content, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            when {
                lockout > 0 -> "Too many attempts. Try again in ${lockout}s"
                error -> "Wrong ${if (auth.method == LockMethod.Pin) "PIN" else "pattern"}, try again"
                else -> if (auth.method == LockMethod.Pin) "Enter your PIN" else "Draw your pattern"
            },
            color = if (error || lockout > 0) colors.destructive else colors.secondaryContent, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (lockout == 0) {
            if (auth.method == LockMethod.Pin) PinPad(onSubmit = ::attempt, error = error)
            else PatternPad(onComplete = { if (it.length >= 4) attempt(it) else error = true }, error = error)
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (bio) GlasmioButton(onClick = { showBiometric(activity, title, onSuccess) }) { SfIcon("touchid", null, size = 20.dp); Text("  Fingerprint") }
            if (onCancel != null) GlasmioButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

/** First-time setup of the PIN / pattern (and optional fingerprint) used for the vault. */
@Composable
fun SecretSetup(auth: AuthManager, onDone: () -> Unit, onCancel: () -> Unit) {
    val colors = GlasmioTheme.colors
    val activity = LocalContext.current as FragmentActivity
    var method by remember { mutableStateOf(LockMethod.Pin) }
    var first by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var mismatch by remember { mutableStateOf(false) }
    val bioAvail = remember { biometricAvailable(activity) }
    var useBio by remember { mutableStateOf(true) }
    fun submit(secret: String) {
        val f = first
        if (f == null) { first = secret; mismatch = false }
        else if (f == secret) { auth.setSecret(method, secret); saved = true }
        else { mismatch = true; first = null }
    }
    Column(
        Modifier.fillMaxSize().background(colors.groupedBackground).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        SfIcon("lock.shield", null, tint = colors.content, size = 40.dp)
        Spacer(Modifier.height(12.dp))
        Text("Protect hidden videos", color = colors.content, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        if (!saved) {
            Text(
                when {
                    mismatch -> "They didn't match. Start again."
                    first == null -> "Choose how you want to unlock the Hidden vault."
                    else -> "Enter it once more to confirm."
                },
                color = if (mismatch) colors.destructive else colors.secondaryContent, fontSize = 14.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (first == null) {
                GlasmioSegmentedControl(
                    items = listOf(LockMethod.Pin to "PIN", LockMethod.Pattern to "Pattern"),
                    selected = method, onSelected = { method = it }, modifier = Modifier.fillWidth(0.6f),
                )
                Spacer(Modifier.height(16.dp))
            }
            if (method == LockMethod.Pin) PinPad(onSubmit = ::submit, error = mismatch)
            else PatternPad(onComplete = { if (it.length >= 4) submit(it) else mismatch = true }, error = mismatch)
            Spacer(Modifier.height(16.dp))
            GlasmioButton(onClick = onCancel) { Text("Cancel") }
        } else {
            Spacer(Modifier.height(16.dp))
            if (bioAvail) Row(Modifier.fillMaxWidth(0.8f), verticalAlignment = Alignment.CenterVertically) {
                Text("Also unlock with fingerprint", color = colors.content, fontSize = 15.sp, modifier = Modifier.weight(1f))
                GlasmioSwitch(useBio, { useBio = it })
            }
            Spacer(Modifier.height(20.dp))
            GlasmioButton(onClick = { auth.updateBiometric(bioAvail && useBio); onDone() }) { Text("Done") }
        }
    }
}

private fun Modifier.fillWidth(f: Float) = this.fillMaxWidth(f)


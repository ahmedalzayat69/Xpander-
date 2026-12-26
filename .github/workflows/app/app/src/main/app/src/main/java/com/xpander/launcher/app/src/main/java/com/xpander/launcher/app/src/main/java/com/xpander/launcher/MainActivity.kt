package com.xpander.launcher

import android.Manifest
import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

private const val TRAVEL_DUA_TEXT =
    "الله أكبر، الله أكبر، الله أكبر، سبحان الذي سخر لنا هذا وما كنا له مقرنين، وإنا إلى ربنا لمنقلبون"

class MainActivity : ComponentActivity() {

    private lateinit var oilTracker: OilTracker
    private var duaPlayer: MediaPlayer? = null
    private var gongPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wasOverspeed = false

    private val speedKmh = mutableIntStateOf(0)
    private val isBraking = mutableStateOf(false)
    private val remainingOilKm = mutableDoubleStateOf(10000.0)
    private var speedManager: LocationSpeedManager? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            speedManager?.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        oilTracker = OilTracker(this)
        remainingOilKm.doubleValue = oilTracker.remainingKm

        initTtsAndPlayDua()

        speedManager = LocationSpeedManager(this) { speed, braking, distKm ->
            speedKmh.intValue = speed
            isBraking.value = braking
            oilTracker.subtractDistanceKm(distKm)
            remainingOilKm.doubleValue = oilTracker.remainingKm
        }

        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )

        setContent {
            val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
            var showSplash by remember { mutableStateOf(true) }
            var speedLimit by remember { mutableIntStateOf(prefs.getInt("speed_limit", 120)) }
            var showOilDialog by remember { mutableStateOf(false) }
            var showSettingsDialog by remember { mutableStateOf(false) }
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val isNightMode = hour !in 6..17
            var lightsOn by remember { mutableStateOf(isNightMode) }

            val isOverspeed = speedKmh.intValue > speedLimit
            LaunchedEffect(isOverspeed) {
                if (isOverspeed && !wasOverspeed) {
                    playBmwGong()
                }
                wasOverspeed = isOverspeed
            }

            AnimatedContent(
                targetState = showSplash,
                transitionSpec = {
                    (fadeIn(tween(700)) + scaleIn(initialScale = 0.94f, animationSpec = tween(700))) togetherWith
                        (fadeOut(tween(650)) + scaleOut(targetScale = 1.05f, animationSpec = tween(650)))
                },
                label = "splash_to_dashboard"
            ) { splashVisible ->
                if (splashVisible) {
                    WelcomeSplashScreen(
                        durationSeconds = 5,
                        onReplayDua = { playTravelDua() },
                        onFinished = { showSplash = false }
                    )
                } else {
                    XpanderDashboard(
                        speed = speedKmh.intValue,
                        isBraking = isBraking.value,
                        isOverspeed = isOverspeed,
                        speedLimit = speedLimit,
                        remainingOilKm = remainingOilKm.doubleValue.toInt(),
                        remainingMonths = oilTracker.getRemainingMonths(),
                        isNightMode = isNightMode,
                        lightsOn = lightsOn,
                        onPlayDua = { playTravelDua() },
                        onToggleLights = { lightsOn = !lightsOn },
                        onOpenOilDialog = { showOilDialog = true },
                        onOpenSettings = { showSettingsDialog = true }
                    )
                }
            }

            if (showOilDialog) {
                OilEditDialog(
                    currentKm = remainingOilKm.doubleValue.toInt(),
                    onDismiss = { showOilDialog = false },
                    onSave = { newKm ->
                        oilTracker.remainingKm = newKm.toDouble()
                        remainingOilKm.doubleValue = newKm.toDouble()
                        showOilDialog = false
                    },
                    onReset = {
                        oilTracker.resetOilChange(10000.0, 6)
                        remainingOilKm.doubleValue = 10000.0
                        showOilDialog = false
                    }
                )
            }

            if (showSettingsDialog) {
                SettingsDialog(
                    currentLimit = speedLimit,
                    onDismiss = { showSettingsDialog = false },
                    onSave = { newLimit ->
                        speedLimit = newLimit
                        prefs.edit().putInt("speed_limit", newLimit).apply()
                        showSettingsDialog = false
                    }
                )
            }
        }
    }

    private fun initTtsAndPlayDua() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("ar"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                playTravelDua()
            }
        }
    }

    private fun playTravelDua() {
        try {
            val resId = resources.getIdentifier("travel_dua", "raw", packageName)
            if (resId != 0) {
                duaPlayer?.release()
                duaPlayer = MediaPlayer.create(this, resId)
                duaPlayer?.start()
                return
            }
        } catch (_: Exception) { }

        if (ttsReady) {
            tts?.speak(TRAVEL_DUA_TEXT, TextToSpeech.QUEUE_FLUSH, null, "travel_dua")
        }
    }

    private fun playBmwGong() {
        try {
            gongPlayer?.release()
            val resId = resources.getIdentifier("bmw_gong", "raw", packageName)
            if (resId != 0) {
                gongPlayer = MediaPlayer.create(this, resId)
                gongPlayer?.start()
            }
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        super.onDestroy()
        speedManager?.stop()
        duaPlayer?.release()
        gongPlayer?.release()
        tts?.stop()
        tts?.shutdown()
    }
}

@Composable
fun WelcomeSplashScreen(
    durationSeconds: Int,
    onReplayDua: () -> Unit,
    onFinished: () -> Unit
) {
    var secondsLeft by remember { mutableIntStateOf(durationSeconds) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF13293D), Color(0xFF060B11))
                )
            )
            .padding(32.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "MITSUBISHI MOTORS",
                color = Color(0xFF4CE3FF),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
            Text(
                text = "Welcome, Dr. Ahmed",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "مرحباً د. أحمد",
                color = Color(0xFFE0F4FF),
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x24FFFFFF)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = TRAVEL_DUA_TEXT,
                    color = Color.White,
                    fontSize = 21.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onReplayDua) {
                Text("إعادة دعاء السفر", color = Color(0xFF4CE3FF), fontSize = 16.sp)
            }
            Text(
                text = "جاري الدخول خلال ${secondsLeft}ث",
                color = Color.LightGray,
                fontSize = 15.sp
            )
            Button(
                onClick = onFinished,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CE3FF)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("دخول", color = Color(0xFF060B11), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private enum class CarVisualState {
    PARKED_OFF,
    PARKED_ON,
    DRIVE_OFF,
    DRIVE_ON,
    DRIVE_BRAKE
}

@Composable
fun XpanderDashboard(
    speed: Int,
    isBraking: Boolean,
    isOverspeed: Boolean,
    speedLimit: Int,
    remainingOilKm: Int,
    remainingMonths: Int,
    isNightMode: Boolean,
    lightsOn: Boolean,
    onPlayDua: () -> Unit,
    onToggleLights: () -> Unit,
    onOpenOilDialog: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
        while (true) {
            currentTime = fmt.format(Date())
            delay(1000)
        }
    }

    val carState = when {
        speed == 0 && lightsOn -> CarVisualState.PARKED_ON
        speed == 0 -> CarVisualState.PARKED_OFF
        isBraking -> CarVisualState.DRIVE_BRAKE
        lightsOn -> CarVisualState.DRIVE_ON
        else -> CarVisualState.DRIVE_OFF
    }

    val drawableName = when (carState) {
        CarVisualState.PARKED_OFF -> "xpander_parked_off"
        CarVisualState.PARKED_ON -> "xpander_parked_on"
        CarVisualState.DRIVE_OFF -> "xpander_drive_off"
        CarVisualState.DRIVE_ON -> "xpander_drive_on"
        CarVisualState.DRIVE_BRAKE -> "xpander_drive_brake"
    }

    val imageResId = remember(drawableName) {
        context.resources.getIdentifier(drawableName, "drawable", context.packageName)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "flash")
    val flashAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isOverspeed) 0.2f else 1f,
        animationSpec = infiniteRepeatable(tween(350), RepeatMode.Reverse),
        label = "alpha"
    )
    val speedColor = if (isOverspeed) Color(0xFFFF2A2A).copy(alpha = flashAlpha) else Color(0xFF4CE3FF)

    val roadGlowAlpha by animateFloatAsState(
        targetValue = if (speed > 0 && lightsOn) 0.45f else 0.12f,
        animationSpec = tween(600),
        label = "road_glow"
    )

    val bgColors = when {
        speed == 0 -> listOf(Color(0xFF0A111A), Color(0xFF101F2E))
        isNightMode -> listOf(Color(0xFF060B12), Color(0xFF102236))
        else -> listOf(Color(0xFF284766), Color(0xFF4A7399))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(bgColors))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlayDua,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0x334CE3FF)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text("دعاء السفر", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Text(currentTime, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)

            Text("XPANDER", color = Color(0xFF4CE3FF), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.weight(0.45f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable {
                            context.packageManager
                                .getLaunchIntentForPackage("com.google.android.apps.maps")
                                ?.let { context.startActivity(it) }
                        },
                    colors = CardDefaults.cardColors(containerColor = Color(0x28FFFFFF)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text("خرائط GPS (اضغط للفتح)", color = Color.White, fontSize = 18.sp)
                    }
                }

                Card(
                    modifier = Modifier.weight(0.7f).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0x28FFFFFF)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text("مشغل الموسيقى والبلوتوث", color = Color.White, fontSize = 16.sp)
                    }
                }
            }

            Column(
                modifier = Modifier.weight(0.55f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0x33000000), RoundedCornerShape(20.dp))
                        .padding(horizontal = 32.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$speed", color = speedColor, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
                        Text("km/h", color = Color.LightGray, fontSize = 16.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xFF4CE3FF).copy(alpha = roadGlowAlpha))
                            ),
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onToggleLights() },
                    contentAlignment = Alignment.Center
                ) {
                    Crossfade(
                        targetState = imageResId,
                        animationSpec = tween(550),
                        label = "car_state_crossfade"
                    ) { resId ->
                        val carScale by animateFloatAsState(
                            targetValue = if (speed > 0) 1.04f else 0.98f,
                            animationSpec = tween(550),
                            label = "car_scale"
                        )
                        if (resId != 0) {
                            Image(
                                painter = painterResource(id = resId),
                                contentDescription = "Xpander",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(carScale)
                                    .padding(8.dp)
                            )
                        } else {
                            val label = when (carState) {
                                CarVisualState.PARKED_ON -> "وضع الوقوف (النور شغال)"
                                CarVisualState.PARKED_OFF -> "وضع الوقوف (النور مطفي)"
                                CarVisualState.DRIVE_BRAKE -> "حركة - فرامل منورة!"
                                CarVisualState.DRIVE_ON -> "حركة (نور شغال)"
                                CarVisualState.DRIVE_OFF -> "حركة (نور مطفي)"
                            }
                            Text(label, color = Color(0xFF4CE3FF), fontSize = 18.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تنبيه: $speedLimit km/h",
                        color = if (isOverspeed) Color.Red else Color.LightGray,
                        fontSize = 14.sp
                    )

                    Card(
                        modifier = Modifier.clickable { onOpenOilDialog() },
                        colors = CardDefaults.cardColors(containerColor = Color(0x334CE3FF)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(
                                text = "باقي على الزيت: $remainingOilKm كم | $remainingMonths شهور",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x28FFFFFF), RoundedCornerShape(24.dp))
                .padding(vertical = 8.dp, horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onToggleLights) {
                Text(if (lightsOn) "إطفاء النور" else "تشغيل النور", color = Color.White)
            }
            TextButton(onClick = onOpenSettings) { Text("إعدادات السرعة", color = Color.White) }
            Text("Outside Temp: 24°C", color = Color(0xFF4CE3FF), fontSize = 14.sp)
            TextButton(onClick = onOpenOilDialog) { Text("تعديل الزيت", color = Color.White) }
        }
    }
}

@Composable
fun OilEditDialog(currentKm: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit, onReset: () -> Unit) {
    var input by remember { mutableStateOf(currentKm.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل قراءة غيار الزيت") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { c -> c.isDigit() } },
                label = { Text("المسافة المتبقية (كم)") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(input.toIntOrNull() ?: currentKm) }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onReset) { Text("تم غيار الزيت (تصفير)") }
        }
    )
}

@Composable
fun SettingsDialog(currentLimit: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var sliderVal by remember { mutableFloatStateOf(currentLimit.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحديد سرعة التنبيه (BMW Gong)") },
        text = {
            Column {
                Text("السرعة الحالية: ${sliderVal.toInt()} km/h")
                Slider(value = sliderVal, onValueChange = { sliderVal = it }, valueRange = 60f..180f)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(sliderVal.toInt()) }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

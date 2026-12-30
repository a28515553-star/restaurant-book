package com.ibrahim.restaurantbook

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.ibrahim.restaurantbook.platform.AppLock
import com.ibrahim.restaurantbook.platform.DailyWorker
import com.ibrahim.restaurantbook.ui.LockScreen
import com.ibrahim.restaurantbook.ui.RecurringScreen
import com.ibrahim.restaurantbook.ui.SettingsScreen
import com.ibrahim.restaurantbook.ui.CleaningScreen
import com.ibrahim.restaurantbook.ui.SuppliersScreen
import com.ibrahim.restaurantbook.ui.WasteScreen
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.ibrahim.restaurantbook.platform.SettingsStore
import com.ibrahim.restaurantbook.ui.AppLogo
import com.ibrahim.restaurantbook.ui.CountDot
import com.ibrahim.restaurantbook.ui.Ink
import com.ibrahim.restaurantbook.ui.Ivory
import com.ibrahim.restaurantbook.ui.Olive
import com.ibrahim.restaurantbook.ui.OliveSoft
import com.ibrahim.restaurantbook.ui.Paper
import com.ibrahim.restaurantbook.ui.Terracotta
import com.ibrahim.restaurantbook.ui.arabicDigits
import com.ibrahim.restaurantbook.ui.ThemeMode
import com.ibrahim.restaurantbook.ui.themeMode
import com.ibrahim.restaurantbook.ui.darkActive
import androidx.compose.runtime.LaunchedEffect
import com.ibrahim.restaurantbook.ui.rememberAttentionCount
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ibrahim.restaurantbook.ui.EmployeesScreen
import com.ibrahim.restaurantbook.ui.ExpensesScreen
import com.ibrahim.restaurantbook.ui.HealthCardsScreen
import com.ibrahim.restaurantbook.ui.HomeScreen
import com.ibrahim.restaurantbook.ui.IncomeScreen
import com.ibrahim.restaurantbook.ui.MainViewModel
import com.ibrahim.restaurantbook.ui.MonthBar
import com.ibrahim.restaurantbook.ui.MoreScreen
import com.ibrahim.restaurantbook.ui.NotesScreen
import com.ibrahim.restaurantbook.ui.QuantitiesScreen
import com.ibrahim.restaurantbook.ui.ReportScreen
import com.ibrahim.restaurantbook.ui.RestaurantTheme
import com.ibrahim.restaurantbook.ui.Screen
import com.ibrahim.restaurantbook.ui.TerracottaSoft
import com.ibrahim.restaurantbook.ui.CameraIcon
import com.ibrahim.restaurantbook.ui.rememberScanEntry

// FragmentActivity (still a ComponentActivity) because the fingerprint prompt needs it.
class MainActivity : FragmentActivity() {
    private lateinit var lock: AppLock
    private var locked by mutableStateOf(false)
    private var backgroundAt = 0L

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(this)
        arabicDigits = settings.arabicDigits
        themeMode = ThemeMode.entries.firstOrNull { it.name == settings.themeMode } ?: ThemeMode.SYSTEM
        setBars(dark = false)
        lock = AppLock(this)
        locked = savedInstanceState == null && lock.hasPin
        DailyWorker.schedule(this)
        askNotificationsOnce()
        setContent {
            RestaurantTheme {
                // Bar icons dark on the cream page, light on the dark one.
                val dark = darkActive
                LaunchedEffect(dark) { setBars(dark) }
                // Always right-to-left, even when the phone language is not Arabic.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    if (locked) {
                        LockScreen(
                            check = lock::check,
                            onBiometric = if (lock.biometric) ({ showBiometric() }) else null,
                            onUnlocked = { locked = false },
                        )
                    } else {
                        MainScreen()
                    }
                }
            }
        }
    }

    private fun setBars(dark: Boolean) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onStop() {
        super.onStop()
        backgroundAt = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // Re-lock after a minute away; short trips (file picker, sharing) don't ask again.
        if (lock.hasPin && backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > 60_000) locked = true
    }

    private fun showBiometric() {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("حِسبة")
                .setSubtitle("افتح بالبصمة")
                .setNegativeButtonText("الرقم السري")
                .build(),
        )
    }

    private fun askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(vm: MainViewModel = viewModel()) {
    var tab by rememberSaveable { mutableStateOf(Screen.HOME) }
    // A screen opened from الرئيسية or المزيد, shown over its tab with a back arrow.
    var sub by rememberSaveable { mutableStateOf<Screen?>(null) }
    val month by vm.month.collectAsStateWithLifecycle()
    val current = sub ?: tab
    val entry = rememberScanEntry(vm)

    val open: (Screen) -> Unit = { s ->
        if (s.tab) {
            tab = s
            sub = null
        } else {
            sub = s
        }
    }

    BackHandler(enabled = sub != null || tab != Screen.HOME) {
        if (sub != null) sub = null else tab = Screen.HOME
    }

    val attention = rememberAttentionCount(vm)

    Scaffold(
        containerColor = Paper,
        topBar = {
            Column(Modifier.background(Paper)) {
                CenterAlignedTopAppBar(
                    title = {
                        if (current == Screen.HOME) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppLogo(34)
                                Spacer(Modifier.width(10.dp))
                                Text("حِسبة", fontWeight = FontWeight.ExtraBold, color = Ink)
                            }
                        } else {
                            Text(current.title, fontWeight = FontWeight.Bold)
                        }
                    },
                    navigationIcon = {
                        if (sub != null) {
                            IconButton(onClick = { sub = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                            }
                        } else {
                            IconButton(onClick = entry.scan) {
                                Icon(CameraIcon, contentDescription = "تصوير فاتورة", tint = Terracotta)
                            }
                        }
                    },
                    actions = {
                        if (sub != null) {
                            IconButton(onClick = entry.scan) {
                                Icon(CameraIcon, contentDescription = "تصوير فاتورة", tint = Terracotta)
                            }
                        } else {
                            // Avatar: opens settings; the red dot counts things that need attention.
                            IconButton(onClick = { open(Screen.SETTINGS) }) {
                                Box {
                                    Box(
                                        Modifier.size(38.dp).background(OliveSoft, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.Person, contentDescription = "الحساب والإعدادات", tint = Olive)
                                    }
                                    CountDot(attention, Modifier.align(Alignment.TopEnd))
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Paper,
                        titleContentColor = Ink,
                        navigationIconContentColor = Olive,
                        actionIconContentColor = Olive,
                    ),
                )
                if (current.monthly) {
                    MonthBar(month, onPrevious = vm::previousMonth, onNext = vm::nextMonth)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Ivory, tonalElevation = 0.dp) {
                Screen.entries.filter { it.tab }.forEach { s ->
                    NavigationBarItem(
                        selected = tab == s,
                        onClick = { open(s) },
                        icon = { Icon(s.icon, contentDescription = null) },
                        label = { Text(s.title, fontWeight = if (tab == s) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = TerracottaSoft,
                            selectedIconColor = Terracotta,
                            selectedTextColor = Terracotta,
                            unselectedIconColor = Ink.copy(alpha = 0.55f),
                            unselectedTextColor = Ink.copy(alpha = 0.6f),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (current) {
                Screen.HOME -> HomeScreen(vm, open, entry.scan, entry.quick)
                Screen.EXPENSES -> ExpensesScreen(vm)
                Screen.INCOME -> IncomeScreen(vm)
                Screen.EMPLOYEES -> EmployeesScreen(vm)
                Screen.MORE -> MoreScreen(vm, open)
                Screen.REPORT -> ReportScreen(vm)
                Screen.QUANTITIES -> QuantitiesScreen(vm)
                Screen.HEALTH_CARDS -> HealthCardsScreen(vm)
                Screen.NOTES -> NotesScreen(vm)
                Screen.SUPPLIERS -> SuppliersScreen(vm)
                Screen.WASTE -> WasteScreen(vm)
                Screen.RECURRING -> RecurringScreen(vm)
                Screen.CLEANING -> CleaningScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
            }
        }
    }
}

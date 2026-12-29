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
import androidx.activity.enableEdgeToEdge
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
import com.ibrahim.restaurantbook.ui.TealSoft
import com.ibrahim.restaurantbook.ui.MicIcon
import com.ibrahim.restaurantbook.ui.rememberVoiceEntry

// FragmentActivity (still a ComponentActivity) because the fingerprint prompt needs it.
class MainActivity : FragmentActivity() {
    private lateinit var lock: AppLock
    private var locked by mutableStateOf(false)
    private var backgroundAt = 0L

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lock = AppLock(this)
        locked = savedInstanceState == null && lock.hasPin
        DailyWorker.schedule(this)
        askNotificationsOnce()
        setContent {
            RestaurantTheme {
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
                .setTitle("دفتر المطعم")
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
    val voice = rememberVoiceEntry(vm)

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

    Scaffold(
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            if (current == Screen.HOME) "دفتر المطعم" else current.title,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        if (sub != null) {
                            IconButton(onClick = { sub = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = voice) {
                            Icon(MicIcon, contentDescription = "تسجيل بالصوت")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                )
                if (current.monthly) {
                    MonthBar(month, onPrevious = vm::previousMonth, onNext = vm::nextMonth)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                Screen.entries.filter { it.tab }.forEach { s ->
                    NavigationBarItem(
                        selected = tab == s,
                        onClick = { open(s) },
                        icon = { Icon(s.icon, contentDescription = null) },
                        label = { Text(s.title) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = TealSoft),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (current) {
                Screen.HOME -> HomeScreen(vm, open, voice)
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

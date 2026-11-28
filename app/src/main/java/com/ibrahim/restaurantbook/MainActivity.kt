package com.ibrahim.restaurantbook

import android.os.Bundle
import androidx.activity.ComponentActivity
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RestaurantTheme {
                // Always right-to-left, even when the phone language is not Arabic.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MainScreen()
                }
            }
        }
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
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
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
                Screen.HOME -> HomeScreen(vm, open)
                Screen.EXPENSES -> ExpensesScreen(vm)
                Screen.INCOME -> IncomeScreen(vm)
                Screen.EMPLOYEES -> EmployeesScreen(vm)
                Screen.MORE -> MoreScreen(vm, open)
                Screen.REPORT -> ReportScreen(vm)
                Screen.QUANTITIES -> QuantitiesScreen(vm)
                Screen.HEALTH_CARDS -> HealthCardsScreen(vm)
                Screen.NOTES -> NotesScreen(vm)
            }
        }
    }
}

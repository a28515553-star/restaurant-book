package com.ibrahim.restaurantbook.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.vector.ImageVector

/** [monthly] screens show the month switcher; [tab] ones sit in the bottom bar. */
enum class Screen(val title: String, val icon: ImageVector, val monthly: Boolean, val tab: Boolean) {
    HOME("الرئيسية", Icons.Filled.Home, monthly = true, tab = true),
    EXPENSES("المصروفات", Icons.Filled.ShoppingCart, monthly = true, tab = true),
    INCOME("الدخل", Icons.Filled.AddCircle, monthly = true, tab = true),
    EMPLOYEES("الموظفين", Icons.Filled.Person, monthly = true, tab = true),
    MORE("المزيد", Icons.Filled.Menu, monthly = false, tab = true),
    REPORT("التقرير الشهري", Icons.AutoMirrored.Filled.List, monthly = true, tab = false),
    QUANTITIES("الكميات", Icons.Filled.ShoppingCart, monthly = true, tab = false),
    HEALTH_CARDS("الكروت الصحية", Icons.Filled.AccountBox, monthly = false, tab = false),
    NOTES("الملاحظات", Icons.Filled.Edit, monthly = false, tab = false),
    SUPPLIERS("الموردين", Icons.Filled.Person, monthly = false, tab = false),
    WASTE("الهدر", Icons.Filled.Delete, monthly = true, tab = false),
    RECURRING("المصروفات الثابتة", Icons.Filled.Refresh, monthly = false, tab = false),
    CLEANING("جدول النظافة", Icons.Filled.DateRange, monthly = false, tab = false),
    SETTINGS("الإعدادات", Icons.Filled.Settings, monthly = false, tab = false),
}

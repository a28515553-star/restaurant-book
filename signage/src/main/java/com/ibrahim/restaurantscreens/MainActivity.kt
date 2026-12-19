package com.ibrahim.restaurantscreens

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ibrahim.restaurantscreens.control.ControllerApp
import com.ibrahim.restaurantscreens.player.PlayerActivity

/** One app for both sides: each device is told once whether it is a display or the owner's phone. */
class MainActivity : ComponentActivity() {
    private var mode by mutableStateOf(Mode.NONE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = ModeStore.get(this)
        if (mode == Mode.PLAYER) {
            openPlayer()
            return
        }
        setContent {
            ScreensTheme {
                when (mode) {
                    Mode.CONTROLLER -> ControllerApp(onSwitchMode = { choose(Mode.PLAYER) })
                    else -> ChooseMode(onChoose = ::choose)
                }
            }
        }
    }

    private fun choose(m: Mode) {
        ModeStore.set(this, m)
        mode = m
        if (m == Mode.PLAYER) openPlayer()
    }

    private fun openPlayer() {
        startActivity(Intent(this, PlayerActivity::class.java))
        finish()
    }
}

@Composable
private fun ChooseMode(onChoose: (Mode) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Teal).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("شاشات المطعم", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "ثبّت التطبيق على كل الشاشات وعلى جوالك. كل جهاز تختار له مرة وحدة بس.",
            color = Color(0xDDFFFFFF), fontSize = 16.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Button(
                onClick = { onChoose(Mode.CONTROLLER) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Teal),
                modifier = Modifier.fillMaxWidth().height(76.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📱  هذا جوال التحكم", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("أرسل منه الصور والفيديو للشاشات", fontSize = 13.sp)
                }
            }
            Button(
                onClick = { onChoose(Mode.PLAYER) },
                colors = ButtonDefaults.buttonColors(containerColor = Saffron, contentColor = Ink),
                modifier = Modifier.fillMaxWidth().height(76.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📺  هذا الجهاز شاشة عرض", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("يعرض اللي يوصله من الجوال، على طول", fontSize = 13.sp)
                }
            }
        }
    }
}

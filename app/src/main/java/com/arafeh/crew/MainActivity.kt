package com.arafeh.crew

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.arafeh.crew.ui.CrewScreens
import com.arafeh.crew.ui.CrewTheme
import com.arafeh.crew.ui.Route
import com.arafeh.crew.ui.isDark

class CrewApp : Application() {
    lateinit var crew: Crew; private set
    override fun onCreate() { super.onCreate(); crew = Crew(this, ::makeLink) }
}

class MainActivity : ComponentActivity() {
    private val crew get() = (application as CrewApp).crew
    private val start = mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) begin(intent)
        setContent {
            val theme by crew.theme.collectAsState(); val dark = isDark(theme)
            LaunchedEffect(dark) { val clear = Color.TRANSPARENT; val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear); enableEdgeToEdge(style, style) }
            CrewTheme(dark) { CrewScreens(crew, start) }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); begin(intent) }
    override fun onStart() { super.onStart(); crew.visible(true) }
    override fun onStop() { super.onStop(); crew.visible(false) }
    /** Only a debug build listens to what it is started with. */
    private fun begin(i: Intent) { startsWith(crew, i)?.let { start.value = it } }
}

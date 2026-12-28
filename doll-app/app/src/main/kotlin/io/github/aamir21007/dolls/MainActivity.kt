package io.github.aamir21007.dolls

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.text.BasicText

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(); super.onCreate(state)
        setContent { BasicText("${dolls.art.Cast.all.size} dolls") }
    }
}

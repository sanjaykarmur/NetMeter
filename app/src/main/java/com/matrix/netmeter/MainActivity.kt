package com.matrix.netmeter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.components.LiquidBackground
import com.matrix.netmeter.ui.components.LocalIconLoader
import com.matrix.netmeter.ui.navigation.NetMeterRoot
import com.matrix.netmeter.ui.theme.NetMeterTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        // Re-check Usage Access and refresh stale data whenever the user comes back,
        // e.g. from the system Usage Access screen or after a day change.
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) = viewModel.onResume()
        })

        setContent {
            NetMeterTheme {
                CompositionLocalProvider(LocalIconLoader provides viewModel.iconLoader) {
                    Box(Modifier.fillMaxSize()) {
                        LiquidBackground(Modifier.fillMaxSize())
                        NetMeterRoot(viewModel)
                    }
                }
            }
        }
    }
}

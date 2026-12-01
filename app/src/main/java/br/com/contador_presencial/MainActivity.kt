package br.com.contador_presencial

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.com.contador_presencial.navigation.AppNavHost
import br.com.contador_presencial.ui.theme.Contador_presencialTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Contador_presencialTheme {
                AppNavHost()
            }
        }
    }
}

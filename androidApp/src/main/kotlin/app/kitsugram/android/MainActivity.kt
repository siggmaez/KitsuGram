package app.kitsugram.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.kitsugram.ui.KitsuGramRoot
import app.kitsugram.ui.i18n.Strings
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val telegram = (application as KitsuGramApplication).telegram
        val strings = Strings.forLanguage(Locale.getDefault().language)
        setContent { KitsuGramRoot(auth = telegram, strings = strings) }
    }
}

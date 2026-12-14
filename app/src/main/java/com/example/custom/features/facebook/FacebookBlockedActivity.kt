package com.example.custom.features.facebook

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassDisabled
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.ui.theme.CustomHubTheme
import com.example.custom.ui.theme.ThemePrefs
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.TransitButton as Button

class FacebookBlockedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val strings = AppStrings.forContext(this)
        ThemePrefs.load(this)
        val layoutDir = LanguageRepository.layoutDirection(LanguageRepository.load(this))
        val source = intent.getStringExtra(EXTRA_SOURCE).orEmpty().ifBlank { "Facebook" }
        val limitMinutes = intent.getIntExtra(EXTRA_LIMIT_MINUTES, 10)

        setContent {
            val themeMode by ThemePrefs.themeMode.collectAsState()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                1 -> false
                2 -> true
                else -> systemDark
            }
            CustomHubTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = TransitPalette.screen
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HourglassDisabled,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = TransitPalette.warning
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = strings.fbBlockedOverlayTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = strings.fbBlockedOverlayBody(limitMinutes, source),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(28.dp))
                            Button(
                                onClick = { goHome() },
                                shape = TransitShape
                            ) {
                                Text(strings.fbReturnHomeBtn)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_LIMIT_MINUTES = "limit_minutes"

        fun launch(context: Context, sourceLabel: String, limitMinutes: Int) {
            val intent = Intent(context, FacebookBlockedActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_SOURCE, sourceLabel)
                putExtra(EXTRA_LIMIT_MINUTES, limitMinutes)
            }
            context.startActivity(intent)
        }
    }
}

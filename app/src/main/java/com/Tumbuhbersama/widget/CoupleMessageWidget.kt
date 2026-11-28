package com.Tumbuhbersama.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.Tumbuhbersama.ui.theme.NightMossSurface
import com.Tumbuhbersama.ui.theme.NightInk
import com.Tumbuhbersama.ui.theme.NightInkMuted

class CoupleMessageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoupleMessageWidget()
}

class CoupleMessageWidget : GlanceAppWidget() {
    
    object PreferencesKeys {
        val LATEST_SENDER = stringPreferencesKey("widget_latest_sender")
        val LATEST_MESSAGE = stringPreferencesKey("widget_latest_message")
        val LATEST_TIME = stringPreferencesKey("widget_latest_time")
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                CoupleMessageWidgetContent()
            }
        }
    }
}

@Composable
private fun CoupleMessageWidgetContent() {
    val prefs = currentState<Preferences>()
    val sender = prefs[CoupleMessageWidget.PreferencesKeys.LATEST_SENDER] ?: "Pasangan"
    val message = prefs[CoupleMessageWidget.PreferencesKeys.LATEST_MESSAGE] ?: "Sapa pasanganmu di Tumbuh Berdua! 🌱"
    val time = prefs[CoupleMessageWidget.PreferencesKeys.LATEST_TIME] ?: "baru saja"

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(NightMossSurface.copy(alpha = 0.78f)))
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Horizontal.Start,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Text(
                    text = sender,
                    style = TextStyle(
                        color = ColorProvider(NightInk),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "· $time",
                    style = TextStyle(
                        color = ColorProvider(NightInkMuted),
                    ),
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            Text(
                text = message,
                style = TextStyle(
                    color = ColorProvider(NightInk),
                    fontWeight = FontWeight.Normal,
                ),
                maxLines = 2,
            )
        }
    }
}

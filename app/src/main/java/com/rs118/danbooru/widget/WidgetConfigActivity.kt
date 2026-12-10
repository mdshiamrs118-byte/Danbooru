package com.rs118.danbooru.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rs118.danbooru.AppSettings
import com.rs118.danbooru.Themes
import com.rs118.danbooru.ui.PinTheme
import com.rs118.danbooru.ui.WidgetEditor

/** Shown when a widget is placed (and when it is reconfigured from the home screen). */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val cancelled = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, cancelled)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        AppSettings.init(this)
        Themes.init(this)
        val kind = WidgetStore.kindOf(this, id) ?: WidgetKind.SLIDESHOW
        val initial = WidgetStore.get(this, id) ?: kind.base
        setContent {
            PinTheme {
                WidgetEditor(
                    title = kind.label,
                    initial = initial,
                    onSave = { cfg ->
                        WidgetStore.put(this, id, cfg)
                        WidgetEngine.enqueue(this, id, 4)
                        WidgetEngine.enqueueLater(this, id, 4, 3000)   // the home screen resets a new widget just after this
                        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                        finish()
                    },
                    onBack = { finish() },
                )
            }
        }
    }
}

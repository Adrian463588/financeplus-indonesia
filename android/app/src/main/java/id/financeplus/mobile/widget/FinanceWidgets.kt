package id.financeplus.mobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import id.financeplus.mobile.MainActivity
import id.financeplus.mobile.R

object FinanceWidgetStore {
    private const val PREFS = "financeplus_widget_snapshot"
    const val KEY_SAFE_TEXT = "safe_text"
    const val KEY_STATUS_TEXT = "status_text"
    const val KEY_NEEDS_PCT = "needs_pct"
    const val KEY_WANTS_PCT = "wants_pct"
    const val KEY_EF_TEXT = "ef_text"
    const val ACTION_QUICK_ADD = "id.financeplus.mobile.ACTION_QUICK_ADD"
    const val ACTION_SCAN = "id.financeplus.mobile.ACTION_SCAN"
    const val ACTION_VOICE = "id.financeplus.mobile.ACTION_VOICE"

    fun saveAndRefresh(
        context: Context,
        safeText: String,
        statusText: String,
        needsPct: Int,
        wantsPct: Int,
        efText: String,
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SAFE_TEXT, safeText)
            .putString(KEY_STATUS_TEXT, statusText)
            .putInt(KEY_NEEDS_PCT, needsPct.coerceIn(0, 100))
            .putInt(KEY_WANTS_PCT, wantsPct.coerceIn(0, 100))
            .putString(KEY_EF_TEXT, efText)
            .apply()
        val mgr = AppWidgetManager.getInstance(context)
        val safeIds = mgr.getAppWidgetIds(ComponentName(context, SafeToSpendWidgetProvider::class.java))
        if (safeIds.isNotEmpty()) SafeToSpendWidgetProvider.updateAll(context, mgr, safeIds)
        val envIds = mgr.getAppWidgetIds(ComponentName(context, EnvelopeProgressWidgetProvider::class.java))
        if (envIds.isNotEmpty()) EnvelopeProgressWidgetProvider.updateAll(context, mgr, envIds)
    }

    fun read(context: Context): android.content.SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal fun launchIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class SafeToSpendWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAll(context, manager, ids)
    }

    companion object {
        fun updateAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = FinanceWidgetStore.read(context)
            val safe = prefs.getString(FinanceWidgetStore.KEY_SAFE_TEXT, "Buka app") ?: "Buka app"
            val status = prefs.getString(FinanceWidgetStore.KEY_STATUS_TEXT, "Aman hari ini") ?: "Aman hari ini"
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_safe_to_spend).apply {
                    setTextViewText(R.id.widget_safe_amount, safe)
                    setTextViewText(R.id.widget_safe_status, status)
                    setOnClickPendingIntent(R.id.widget_btn_add, FinanceWidgetStore.launchIntent(context, FinanceWidgetStore.ACTION_QUICK_ADD, 101))
                    setOnClickPendingIntent(R.id.widget_btn_scan, FinanceWidgetStore.launchIntent(context, FinanceWidgetStore.ACTION_SCAN, 102))
                    setOnClickPendingIntent(R.id.widget_btn_voice, FinanceWidgetStore.launchIntent(context, FinanceWidgetStore.ACTION_VOICE, 103))
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

class EnvelopeProgressWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAll(context, manager, ids)
    }

    companion object {
        fun updateAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = FinanceWidgetStore.read(context)
            val needs = prefs.getInt(FinanceWidgetStore.KEY_NEEDS_PCT, 0)
            val wants = prefs.getInt(FinanceWidgetStore.KEY_WANTS_PCT, 0)
            val ef = prefs.getString(FinanceWidgetStore.KEY_EF_TEXT, "Dana Darurat: belum diatur") ?: "Dana Darurat: belum diatur"
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_envelope_progress).apply {
                    setTextViewText(R.id.widget_needs_label, "Kebutuhan $needs%")
                    setProgressBar(R.id.widget_needs_bar, 100, needs, false)
                    setTextViewText(R.id.widget_wants_label, "Keinginan $wants%")
                    setProgressBar(R.id.widget_wants_bar, 100, wants, false)
                    setTextViewText(R.id.widget_ef_label, ef)
                    setOnClickPendingIntent(R.id.widget_envelope_root, FinanceWidgetStore.launchIntent(context, Intent.ACTION_MAIN, 201))
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}

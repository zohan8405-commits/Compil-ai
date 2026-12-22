package com.catpilot

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 60, 40, 60) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
        fun button(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() }; box.addView(this) }
        status = TextView(this).apply { textSize = 16f; box.addView(this) }

        button("1. Select Merge Cats app") {
            val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
            AlertDialog.Builder(this).setItems(apps.map { it.loadLabel(packageManager) }.toTypedArray()) { _, i ->
                p.edit().putString("pkg", apps[i].activityInfo.packageName).apply(); refresh()
            }.show()
        }
        button("2. Enable Accessibility Service") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        val fields = listOf("left" to "5", "top" to "30", "right" to "95", "bottom" to "75",
            "rows" to "4", "cols" to "3", "buy" to "Buy").map { (key, def) ->
            box.addView(TextView(this).apply { text = if (key == "buy") "Text on buy button" else "Cat grid: $key" })
            key to EditText(this).apply { setText(p.getString(key, def)); box.addView(this) }
        }
        val free = CheckBox(this).apply { text = "Tap FREE (only if it never opens an ad)"; isChecked = p.getBoolean("free", false); box.addView(this) }

        button("3. START") {
            val e = p.edit().putBoolean("free", free.isChecked)
            fields.forEach { e.putString(it.first, it.second.text.toString().trim()) }
            e.apply()
            val game = p.getString("pkg", null)?.let { packageManager.getLaunchIntentForPackage(it) }
            val service = CatService.instance
            if (game == null || service == null) status.text = "Select the game and enable the service first."
            else { service.start(); startActivity(game) }
        }
    }
    override fun onResume() { super.onResume(); refresh() }
    private fun refresh() {
        val pkg = getSharedPreferences("cfg", MODE_PRIVATE).getString("pkg", "not selected")
        status.text = "Game: $pkg\nService: ${if (CatService.instance != null) "on" else "off"}\nLast status: ${CatService.status}"
    }
}

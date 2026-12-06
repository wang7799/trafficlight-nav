package com.xinglu.trafficlightnav

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Switch
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * 设置页 - 使用原生控件，不依赖 PreferenceFragmentCompat（避免兼容性闪退）。
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)

        // 返回
        findViewById<android.widget.Button>(R.id.btnBack).setOnClickListener {
            finish()
        }

        // ===== 背景颜色 =====
        val bgColorEntries = resources.getStringArray(R.array.bg_color_entries)
        val bgColorValues = resources.getStringArray(R.array.bg_color_values)
        val currentBgColor = prefs.getString("pref_bg_color", "#0B0E14")
        val spinnerBgColor = findViewById<Spinner>(R.id.spinnerBgColor)
        spinnerBgColor.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, bgColorEntries)
        spinnerBgColor.setSelection(bgColorValues.indexOf(currentBgColor).coerceAtLeast(0))
        spinnerBgColor.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putString("pref_bg_color", bgColorValues[position]).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // ===== 背景透明度 =====
        val opacityEntries = resources.getStringArray(R.array.opacity_entries)
        val opacityValues = resources.getStringArray(R.array.opacity_values)
        val currentOpacity = prefs.getString("pref_bg_opacity", "100")
        val spinnerBgOpacity = findViewById<Spinner>(R.id.spinnerBgOpacity)
        spinnerBgOpacity.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, opacityEntries)
        spinnerBgOpacity.setSelection(opacityValues.indexOf(currentOpacity).coerceAtLeast(0))
        spinnerBgOpacity.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putString("pref_bg_opacity", opacityValues[position]).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // ===== 提示音开关 =====
        val switchVoice = findViewById<Switch>(R.id.switchVoiceEnabled)
        switchVoice.isChecked = prefs.getBoolean("pref_voice_enabled", true)
        switchVoice.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("pref_voice_enabled", isChecked).apply()
        }

        // ===== 提示模式 =====
        val voiceModeEntries = resources.getStringArray(R.array.voice_mode_entries)
        val voiceModeValues = resources.getStringArray(R.array.voice_mode_values)
        val currentVoiceMode = prefs.getString("pref_voice_mode", "instant")
        val spinnerVoiceMode = findViewById<Spinner>(R.id.spinnerVoiceMode)
        spinnerVoiceMode.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, voiceModeEntries)
        spinnerVoiceMode.setSelection(voiceModeValues.indexOf(currentVoiceMode).coerceAtLeast(0))
        spinnerVoiceMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putString("pref_voice_mode", voiceModeValues[position]).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // ===== 版本 =====
        findViewById<TextView>(R.id.tvVersion).text = getString(R.string.pref_app_version_value)

        // ===== LinkID 配置 =====
        val etLinkIds = findViewById<EditText>(R.id.etLinkIds)
        val savedLinks = prefs.getString("pref_link_ids", "")
        if (!savedLinks.isNullOrEmpty()) {
            etLinkIds.setText(savedLinks)
        }
        etLinkIds.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val input = etLinkIds.text.toString().trim()
                prefs.edit().putString("pref_link_ids", input).apply()
            }
        }
    }
}

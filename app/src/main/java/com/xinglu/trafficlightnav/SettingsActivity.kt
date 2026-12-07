package com.xinglu.trafficlightnav

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.xinglu.trafficlightnav.location.LocationProvider
import com.xinglu.trafficlightnav.service.LiveTrafficLightEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 设置页 - 使用原生控件，不依赖 PreferenceFragmentCompat（避免车机兼容性闪退）。
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var engine: LiveTrafficLightEngine
    private lateinit var locationProvider: LocationProvider

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = getSharedPreferences(LiveTrafficLightEngine.PREFS_NAME, Context.MODE_PRIVATE)
        engine = LiveTrafficLightEngine.getInstance(this)
        locationProvider = LocationProvider(this)

        findViewById<Button>(R.id.btnBack).setOnClickListener { finish() }

        setupAk()
        setupCoordType()
        setupPollInterval()
        setupVoice()
        setupDisplay()

        findViewById<TextView>(R.id.tvVersion).text = getString(R.string.pref_app_version_value)
    }

    override fun onPause() {
        super.onPause()
        // 焦点没离开输入框就退出时也要保存
        findViewById<EditText>(R.id.etAk).text?.toString()?.trim()?.let { ak ->
            prefs.edit().putString(LiveTrafficLightEngine.KEY_AK, ak).apply()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ===== AK =====
    private fun setupAk() {
        val etAk = findViewById<EditText>(R.id.etAk)
        etAk.setText(prefs.getString(LiveTrafficLightEngine.KEY_AK, ""))
        etAk.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                prefs.edit()
                    .putString(LiveTrafficLightEngine.KEY_AK, etAk.text.toString().trim())
                    .apply()
            }
        }
    }

    // ===== 坐标系 =====
    private fun setupCoordType() {
        val values = resources.getStringArray(R.array.coord_type_values)
        val entries = resources.getStringArray(R.array.coord_type_entries)
        val spinner = findViewById<Spinner>(R.id.spinnerCoordType)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, entries)

        val current = prefs.getString(LiveTrafficLightEngine.KEY_COORD_TYPE, "gcj02") ?: "gcj02"
        spinner.setSelection(values.indexOf(current).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                prefs.edit()
                    .putString(LiveTrafficLightEngine.KEY_COORD_TYPE, values[position])
                    .apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val btnCalibrate = findViewById<Button>(R.id.btnCalibrate)
        val tvResult = findViewById<TextView>(R.id.tvCalibrateResult)

        btnCalibrate.setOnClickListener {
            if (!locationProvider.hasLocationPermission()) {
                locationProvider.requestLocationPermission(this)
                tvResult.visibility = View.VISIBLE
                tvResult.text = getString(R.string.calibrate_failed)
                return@setOnClickListener
            }

            btnCalibrate.isEnabled = false
            tvResult.visibility = View.VISIBLE
            tvResult.text = getString(R.string.calibrate_running)

            scope.launch {
                val result = try {
                    engine.calibrateCoordType()
                } catch (e: Exception) {
                    null
                }
                btnCalibrate.isEnabled = true
                if (result == null) {
                    tvResult.text = getString(R.string.calibrate_failed)
                } else {
                    val index = values.indexOf(result.coordType)
                    if (index >= 0) spinner.setSelection(index)
                    tvResult.text = getString(
                        R.string.calibrate_ok_fmt,
                        result.coordType,
                        result.snapDistanceMeters
                    )
                }
            }
        }
    }

    // ===== 刷新间隔 =====
    private fun setupPollInterval() {
        val values = resources.getStringArray(R.array.poll_interval_values)
        val entries = resources.getStringArray(R.array.poll_interval_entries)
        val spinner = findViewById<Spinner>(R.id.spinnerPollInterval)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, entries)

        val current = prefs.getString(LiveTrafficLightEngine.KEY_POLL_INTERVAL, "3") ?: "3"
        spinner.setSelection(values.indexOf(current).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                prefs.edit()
                    .putString(LiveTrafficLightEngine.KEY_POLL_INTERVAL, values[position])
                    .apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    // ===== 提示音 / 语音 =====
    private fun setupVoice() {
        val switchVoice = findViewById<Switch>(R.id.switchVoiceEnabled)
        switchVoice.isChecked = prefs.getBoolean("pref_voice_enabled", true)
        switchVoice.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("pref_voice_enabled", isChecked).apply()
        }

        val modeValues = resources.getStringArray(R.array.voice_mode_values)
        val modeEntries = resources.getStringArray(R.array.voice_mode_entries)
        val spinnerMode = findViewById<Spinner>(R.id.spinnerVoiceMode)
        spinnerMode.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, modeEntries)

        val currentMode = prefs.getString("pref_voice_mode", "instant") ?: "instant"
        spinnerMode.setSelection(modeValues.indexOf(currentMode).coerceAtLeast(0))
        spinnerMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                prefs.edit().putString("pref_voice_mode", modeValues[position]).apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val switchTts = findViewById<Switch>(R.id.switchTts)
        switchTts.isChecked = prefs.getBoolean("pref_tts", true)
        switchTts.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("pref_tts", isChecked).apply()
        }
    }

    // ===== 显示 =====
    private fun setupDisplay() {
        val colorEntries = resources.getStringArray(R.array.bg_color_entries)
        val colorValues = resources.getStringArray(R.array.bg_color_values)
        val spinnerColor = findViewById<Spinner>(R.id.spinnerBgColor)
        spinnerColor.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, colorEntries)

        val currentColor = prefs.getString("pref_bg_color", "#0B0E14") ?: "#0B0E14"
        spinnerColor.setSelection(colorValues.indexOf(currentColor).coerceAtLeast(0))
        spinnerColor.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                prefs.edit().putString("pref_bg_color", colorValues[position]).apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val opacityEntries = resources.getStringArray(R.array.opacity_entries)
        val opacityValues = resources.getStringArray(R.array.opacity_values)
        val spinnerOpacity = findViewById<Spinner>(R.id.spinnerBgOpacity)
        spinnerOpacity.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, opacityEntries)

        val currentOpacity = prefs.getString("pref_bg_opacity", "100") ?: "100"
        spinnerOpacity.setSelection(opacityValues.indexOf(currentOpacity).coerceAtLeast(0))
        spinnerOpacity.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                prefs.edit().putString("pref_bg_opacity", opacityValues[position]).apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }
}

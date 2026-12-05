package com.xinglu.trafficlightnav

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceFragmentCompat

/**
 * 红绿灯领航车机版 - 设置页。
 *
 * 包含：
 * - 背景颜色选择（深色/黑色/深海/炭黑）
 * - 背景透明度滑条
 * - 语音播报开关与播报模式（即时/轻柔/静音）
 *
 * 偏好设定保存在 SharedPreferences("app_settings")，MainActivity 在 onResume 时读取并应用。
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = getString(R.string.title_settings)

        supportFragmentManager
            .beginTransaction()
            .replace(android.R.id.content, SettingsFragment())
            .commit()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)
        }
    }
}

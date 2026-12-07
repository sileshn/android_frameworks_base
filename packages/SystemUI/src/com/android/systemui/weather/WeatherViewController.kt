/*
 * SPDX-FileCopyrightText: The AxionAOSP Project
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.weather

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.android.systemui.res.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.omnirom.omnijaws.client.OmniJawsClient

/**
 * Binds OmniJaws weather data to an icon + text pair on the lockscreen.
 *
 * Driven only by Settings.System keys (no TunerService), so the toggles can be flipped from the
 * Settings app or `adb shell settings put system <key> <0|1>`.
 */
class WeatherViewController(
    private val context: Context,
    private val weatherIcon: ImageView,
    private val weatherTemp: TextView,
    private val weatherInfoView: View,
) : OmniJawsClient.OmniJawsObserver {

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var updateJob: Job? = null
    private var observing = false
    private var settings = readSettings()

    private val settingsObserver =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                settings = readSettings()
                applySettings()
            }
        }

    fun init() {
        val resolver = context.contentResolver
        SETTING_KEYS.forEach { key ->
            resolver.registerContentObserver(
                Settings.System.getUriFor(key),
                false,
                settingsObserver,
                UserHandle.USER_ALL,
            )
        }
        applySettings()
    }

    fun removeObserver() {
        context.contentResolver.unregisterContentObserver(settingsObserver)
        stopObservingWeather()
        scope.cancel()
    }

    private fun applySettings() {
        if (settings.enabled) {
            if (!observing) {
                OmniJawsClient.get().addObserver(context, this)
                observing = true
            }
            updateWeather()
        } else {
            stopObservingWeather()
            setVisible(false)
        }
    }

    private fun stopObservingWeather() {
        if (observing) {
            OmniJawsClient.get().removeObserver(context, this)
            observing = false
        }
    }

    override fun weatherUpdated() = updateWeather()

    override fun weatherError(errorReason: Int) {
        if (errorReason == OmniJawsClient.EXTRA_ERROR_DISABLED) {
            weatherIcon.setImageDrawable(null)
            weatherTemp.text = ""
            setVisible(false)
        }
    }

    private fun updateWeather() {
        if (!settings.enabled) {
            setVisible(false)
            return
        }
        updateJob?.cancel()
        updateJob =
            scope.launch {
                // Content provider IPC: keep it off the main thread.
                val result =
                    withContext(Dispatchers.IO) {
                        try {
                            val client = OmniJawsClient.get()
                            client.queryWeather(context)
                            client.weatherInfo?.let { info ->
                                info to client.getWeatherConditionImage(context, info.conditionCode)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to query OmniJaws", e)
                            null
                        }
                    }

                if (result == null) {
                    // OmniJaws disabled, not configured yet, or no data: don't leave a gap.
                    setVisible(false)
                    return@launch
                }
                val (info, icon) = result
                weatherIcon.setImageDrawable(icon)
                weatherTemp.text = buildWeatherText(info)
                weatherTemp.isSelected = true
                setVisible(true)
            }
    }

    private fun setVisible(visible: Boolean) {
        val v = if (visible) View.VISIBLE else View.GONE
        listOf(weatherInfoView, weatherIcon, weatherTemp).forEach { it.visibility = v }
    }

    private fun buildWeatherText(info: OmniJawsClient.WeatherInfo): String {
        val s = settings
        return buildString {
            append(info.temp).append(info.tempUnits)
            if (s.showLocation && !info.city.isNullOrEmpty()) append(" • ").append(info.city)
            if (s.showText) append(" • ").append(conditionText(info.condition.orEmpty()))
            if (s.showWind) {
                append(" • ").append(info.windSpeed).append(' ').append(info.windUnits)
                info.pinWheel?.let { append(' ').append(it) }
            }
            if (s.showHumidity && !info.humidity.isNullOrEmpty()) {
                append(" • ").append(info.humidity)
            }
        }
    }

    private fun conditionText(raw: String): String {
        val condition = raw.lowercase()
        val locale = context.resources.configuration.locales[0]
        if (!locale.language.startsWith("en", ignoreCase = true)) {
            for ((key, res) in WEATHER_CONDITIONS) {
                if (condition.contains(key)) return context.getString(res)
            }
        }
        return condition.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercaseChar() }
        }
    }

    private fun readSettings() =
        WeatherSettings(
            enabled = getBool(LOCKSCREEN_WEATHER_ENABLED, 1),
            showLocation = getBool(LOCKSCREEN_WEATHER_LOCATION, 0),
            showText = getBool(LOCKSCREEN_WEATHER_TEXT, 1),
            showWind = getBool(LOCKSCREEN_WEATHER_WIND_INFO, 0),
            showHumidity = getBool(LOCKSCREEN_WEATHER_HUMIDITY_INFO, 0),
        )

    private fun getBool(key: String, def: Int) =
        Settings.System.getIntForUser(
            context.contentResolver,
            key,
            def,
            UserHandle.USER_CURRENT,
        ) != 0

    private data class WeatherSettings(
        val enabled: Boolean,
        val showLocation: Boolean,
        val showText: Boolean,
        val showWind: Boolean,
        val showHumidity: Boolean,
    )

    companion object {
        private const val TAG = "WeatherViewController"

        // Same keys crDroid uses, so its Settings fragments drop in unchanged.
        const val LOCKSCREEN_WEATHER_ENABLED = "lockscreen_weather_enabled"
        const val LOCKSCREEN_WEATHER_LOCATION = "lockscreen_weather_location"
        const val LOCKSCREEN_WEATHER_TEXT = "lockscreen_weather_text"
        const val LOCKSCREEN_WEATHER_WIND_INFO = "lockscreen_weather_wind_info"
        const val LOCKSCREEN_WEATHER_HUMIDITY_INFO = "lockscreen_weather_humidity_info"

        private val SETTING_KEYS =
            listOf(
                LOCKSCREEN_WEATHER_ENABLED,
                LOCKSCREEN_WEATHER_LOCATION,
                LOCKSCREEN_WEATHER_TEXT,
                LOCKSCREEN_WEATHER_WIND_INFO,
                LOCKSCREEN_WEATHER_HUMIDITY_INFO,
            )

        private val WEATHER_CONDITIONS =
            mapOf(
                "clouds" to R.string.weather_condition_clouds,
                "rain" to R.string.weather_condition_rain,
                "clear" to R.string.weather_condition_clear,
                "storm" to R.string.weather_condition_storm,
                "snow" to R.string.weather_condition_snow,
                "wind" to R.string.weather_condition_wind,
                "mist" to R.string.weather_condition_mist,
            )
    }
}

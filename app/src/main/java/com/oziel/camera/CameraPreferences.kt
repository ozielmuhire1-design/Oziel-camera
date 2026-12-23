package com.oziel.camera

import android.content.Context

class CameraPreferences(context: Context) {

    private val preferences = context.getSharedPreferences(
        "oziel_camera_preferences",
        Context.MODE_PRIVATE
    )

    var timerSeconds: Int
        get() = preferences.getInt("timer_seconds", 0).let {
            if (it in listOf(0, 3, 5, 10)) it else 0
        }
        set(value) {
            if (value in listOf(0, 3, 5, 10)) {
                preferences.edit()
                    .putInt("timer_seconds", value)
                    .apply()
            }
        }

    var gridEnabled: Boolean
        get() = preferences.getBoolean("grid_enabled", true)
        set(value) {
            preferences.edit()
                .putBoolean("grid_enabled", value)
                .apply()
        }

    var flashMode: Int
        get() = preferences.getInt("flash_mode", 0).let {
            if (it in 0..2) it else 0
        }
        set(value) {
            if (value in 0..2) {
                preferences.edit()
                    .putInt("flash_mode", value)
                    .apply()
            }
        }

    var lensFacing: Int
        get() = preferences.getInt("lens_facing", 1).let {
            if (it == 0 || it == 1) it else 1
        }
        set(value) {
            if (value == 0 || value == 1) {
                preferences.edit()
                    .putInt("lens_facing", value)
                    .apply()
            }
        }
}

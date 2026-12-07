/*
 * SPDX-FileCopyrightText: The AxionAOSP Project
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.weather

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import com.android.systemui.res.R

/** Lockscreen weather row (icon + text). Owns a [WeatherViewController] while attached. */
class WeatherInfoView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyle: Int = 0) :
    ConstraintLayout(context, attrs, defStyle) {

    // The controller cancels its scope on removeObserver(), so make a fresh one per attach.
    private var controller: WeatherViewController? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller?.removeObserver()
        controller =
            WeatherViewController(
                    context,
                    findViewById<ImageView>(R.id.weather_icon),
                    findViewById<TextView>(R.id.weather_temp),
                    this,
                )
                .also { it.init() }
    }

    override fun onDetachedFromWindow() {
        controller?.removeObserver()
        controller = null
        super.onDetachedFromWindow()
    }
}

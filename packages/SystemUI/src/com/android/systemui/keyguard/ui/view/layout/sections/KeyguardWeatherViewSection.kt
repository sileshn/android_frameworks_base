/*
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.keyguard.ui.view.layout.sections

import android.content.Context
import android.view.LayoutInflater
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.constraintlayout.widget.ConstraintSet.VISIBILITY_MODE_IGNORE
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.keyguard.shared.model.KeyguardSection
import com.android.systemui.keyguard.ui.viewmodel.KeyguardSmartspaceViewModel
import com.android.systemui.res.R
import com.android.systemui.shade.ShadeDisplayAware
import com.android.systemui.statusbar.lockscreen.LockscreenSmartspaceController
import com.android.systemui.weather.WeatherInfoView
import javax.inject.Inject

/**
 * OmniJaws weather row below the keyguard slice (date). Always inflated alongside the slice;
 * [WeatherInfoView] shows/hides itself live from Settings.System.lockscreen_weather_enabled.
 */
@SysUISingleton
class KeyguardWeatherViewSection
@Inject
constructor(
    @ShadeDisplayAware private val context: Context,
    private val layoutInflater: LayoutInflater,
    private val smartspaceController: LockscreenSmartspaceController,
    private val keyguardSmartspaceViewModel: KeyguardSmartspaceViewModel,
) : KeyguardSection() {
    // Non-null only while inflated, so later callbacks follow what addViews() decided.
    private var weatherView: WeatherInfoView? = null

    override fun addViews(constraintLayout: ConstraintLayout) {
        // Same condition as KeyguardSliceViewSection: we anchor to the slice view.
        if (smartspaceController.isEnabled) return
        weatherView =
            (layoutInflater.inflate(R.layout.keyguard_weather_area, null, false) as WeatherInfoView)
                .also { constraintLayout.addView(it) }
    }

    override fun bindData(constraintLayout: ConstraintLayout) {}

    override fun applyConstraints(constraintSet: ConstraintSet) {
        if (weatherView == null) return
        constraintSet.apply {
            connect(
                R.id.keyguard_weather_area,
                ConstraintSet.START,
                ConstraintSet.PARENT_ID,
                ConstraintSet.START,
                KeyguardSmartspaceViewModel.getDateWeatherStartMargin(context),
            )
            connect(
                R.id.keyguard_weather_area,
                ConstraintSet.END,
                if (keyguardSmartspaceViewModel.isFullWidthShade.value) {
                    ConstraintSet.PARENT_ID
                } else {
                    R.id.split_shade_guideline
                },
                ConstraintSet.END,
            )
            constrainWidth(R.id.keyguard_weather_area, ConstraintSet.MATCH_CONSTRAINT)
            constrainHeight(R.id.keyguard_weather_area, ConstraintSet.WRAP_CONTENT)
            // Visibility is owned by WeatherViewController; don't let blueprint re-applies
            // force the row VISIBLE when weather is off or has no data.
            setVisibilityMode(R.id.keyguard_weather_area, VISIBILITY_MODE_IGNORE)
            connect(
                R.id.keyguard_weather_area,
                ConstraintSet.TOP,
                R.id.keyguard_slice_view,
                ConstraintSet.BOTTOM,
            )
            // smart_space_barrier_bottom is (re)created by KeyguardSliceViewSection, which
            // includes this view, so notifications are pushed below the weather row.
        }
    }

    override fun removeViews(constraintLayout: ConstraintLayout) {
        weatherView?.let { constraintLayout.removeView(it) }
        weatherView = null
    }
}

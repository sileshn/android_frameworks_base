/*
 * Copyright (C) 2017 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settingslib.deviceinfo;

import android.content.Context;
import android.os.BatteryStats;
import android.os.Handler;
import android.os.Message;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.os.SystemClock;
import android.text.format.DateUtils;

import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.internal.app.IBatteryStats;
import com.android.settingslib.R;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;

import java.lang.ref.WeakReference;

/**
 * Preference controller for uptime
 */
public abstract class AbstractUptimePreferenceController extends AbstractPreferenceController
        implements LifecycleObserver, OnStart, OnStop {

    @VisibleForTesting
    static final String KEY_UPTIME = "up_time";
    private static final int EVENT_UPDATE_STATS = 500;

    private Preference mUptime;
    private Handler mHandler;
    private IBatteryStats mBatteryStats;

    public AbstractUptimePreferenceController(Context context, Lifecycle lifecycle) {
        super(context);
        if (lifecycle != null) {
            lifecycle.addObserver(this);
        }
    }

    @Override
    public void onStart() {
        getHandler().sendEmptyMessage(EVENT_UPDATE_STATS);
    }

    @Override
    public void onStop() {
        getHandler().removeMessages(EVENT_UPDATE_STATS);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getPreferenceKey() {
        return KEY_UPTIME;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mUptime = screen.findPreference(KEY_UPTIME);
        updateTimes();
    }

    private Handler getHandler() {
        if (mHandler == null) {
            mHandler = new MyHandler(this);
        }
        return mHandler;
    }

    private void updateTimes() {
        final long realtime = SystemClock.elapsedRealtime();
        final int deepSleepPercent =
                percent(realtime - SystemClock.uptimeMillis(), realtime);

        // Since boot counts every minute the screen was on, when the device
        // can't sleep. With the screen off since the last charge, it shows
        // how well the device sleeps when idle.
        final int screenOffPercent = getScreenOffDeepSleepPercent();

        final String deepSleep = screenOffPercent >= 0
                ? mContext.getString(R.string.status_deep_sleep_screen_off,
                        deepSleepPercent, screenOffPercent)
                : mContext.getString(R.string.status_deep_sleep, deepSleepPercent, "%");

        mUptime.setSummary(DateUtils.formatElapsedTime(realtime / 1000) + " " + deepSleep);
    }

    private int getScreenOffDeepSleepPercent() {
        if (mBatteryStats == null) {
            mBatteryStats = IBatteryStats.Stub.asInterface(
                    ServiceManager.getService(BatteryStats.SERVICE_NAME));
            if (mBatteryStats == null) {
                return -1;
            }
        }
        try {
            final long screenOffRealtime = mBatteryStats.computeBatteryScreenOffRealtimeMs();
            final long screenOffUptime = mBatteryStats.computeBatteryScreenOffUptimeMs();
            if (screenOffRealtime <= 0) {
                return -1;
            }
            return percent(screenOffRealtime - screenOffUptime, screenOffRealtime);
        } catch (RemoteException | SecurityException e) {
            return -1;
        }
    }

    private static int percent(long part, long whole) {
        if (whole <= 0) {
            return 0;
        }
        return Math.round(Math.max(part, 0L) * 100f / whole);
    }

    private static class MyHandler extends Handler {
        private WeakReference<AbstractUptimePreferenceController> mStatus;

        public MyHandler(AbstractUptimePreferenceController activity) {
            mStatus = new WeakReference<>(activity);
        }

        @Override
        public void handleMessage(Message msg) {
            AbstractUptimePreferenceController status = mStatus.get();
            if (status == null) {
                return;
            }

            switch (msg.what) {
                case EVENT_UPDATE_STATS:
                    status.updateTimes();
                    sendEmptyMessageDelayed(EVENT_UPDATE_STATS, 1000);
                    break;

                default:
                    throw new IllegalStateException("Unknown message " + msg.what);
            }
        }
    }
}

package com.android.systemui.volume.dialog.thinbar.domain

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogPlugin
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogPluginScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import lineageos.providers.LineageSettings

@VolumeDialogPluginScope
class VolumeDialogThinBarInteractor
@Inject
constructor(
    @Application private val context: Context,
    @VolumeDialogPlugin coroutineScope: CoroutineScope,
    secureSettingsRepository: SecureSettingsRepository,
) {
    val isEnabled: StateFlow<Boolean> =
        secureSettingsRepository
            .intSetting(SETTING_KEY, 0)
            .map { it == 1 }
            .stateIn(coroutineScope, SharingStarted.Eagerly, false)

    // VOLUME_PANEL_ON_LEFT lives in LineageSettings, not Settings.Secure, so it can't be read
    // through SecureSettingsRepository. Window gravity is still the primary source of truth in
    // VolumeDialogThinBarViewBinder; this is only the fallback.
    val isOnLeft: StateFlow<Boolean> =
        callbackFlow {
                fun read() =
                    LineageSettings.Secure.getIntForUser(
                        context.contentResolver,
                        LineageSettings.Secure.VOLUME_PANEL_ON_LEFT,
                        0,
                        UserHandle.USER_CURRENT,
                    ) != 0
                val observer =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(read())
                        }
                    }
                context.contentResolver.registerContentObserver(
                    LineageSettings.Secure.getUriFor(LineageSettings.Secure.VOLUME_PANEL_ON_LEFT),
                    false,
                    observer,
                    UserHandle.USER_ALL,
                )
                trySend(read())
                awaitClose { context.contentResolver.unregisterContentObserver(observer) }
            }
            .stateIn(coroutineScope, SharingStarted.Eagerly, false)

    private val mutableIsPill = MutableStateFlow(true)
    val isPill: StateFlow<Boolean> = mutableIsPill.asStateFlow()

    fun onDialogVisible() {
        mutableIsPill.value = !isEnabled.value
    }

    fun setPill(isPill: Boolean) {
        mutableIsPill.value = isPill
    }

    companion object {
        const val SETTING_KEY = "volume_panel_thin_bar"
    }
}

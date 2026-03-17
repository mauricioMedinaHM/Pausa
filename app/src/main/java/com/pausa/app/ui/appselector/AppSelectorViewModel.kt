package com.pausa.app.ui.appselector

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.pausa.app.data.LockPreferences
import com.pausa.app.model.AppInfo
import com.pausa.app.model.LockedAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppSelectorViewModel(application: Application) : AndroidViewModel(application) {

    private val _displayedApps = MutableLiveData<List<AppInfo>>()
    val displayedApps: LiveData<List<AppInfo>> = _displayedApps

    private val _lockedApps = MutableLiveData<List<LockedAppInfo>>()
    val lockedApps: LiveData<List<LockedAppInfo>> = _lockedApps

    private val lockPreferences = LockPreferences(application)

    companion object {
        private val PRIORITY_PACKAGES = listOf(
            "com.instagram.android",
            "com.zhiliaoapp.musically"
        )
    }

    init {
        cargarApps()
    }

    fun refreshLockedApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager
            val ahora = System.currentTimeMillis()

            val locked = lockPreferences.loadAllLockStates()
                .filter { state ->
                    val elapsed = ahora - state.startTimeMs
                    elapsed < state.durationMs
                }
                .mapNotNull { state ->
                    try {
                        val appInfo = pm.getApplicationInfo(state.packageName, 0)
                        LockedAppInfo(
                            packageName = state.packageName,
                            appName = pm.getApplicationLabel(appInfo).toString(),
                            icon = pm.getApplicationIcon(state.packageName),
                            startTimeMs = state.startTimeMs,
                            durationMs = state.durationMs
                        )
                    } catch (e: Exception) {
                        null
                    }
                }

            _lockedApps.postValue(locked)
        }
    }

    private fun cargarApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager

            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val packageNamesConLauncher = pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName }
                .toSet()

            val todasLasApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { it.packageName in packageNamesConLauncher }
                .filter { it.packageName != getApplication<Application>().packageName }
                .mapNotNull { appInfo ->
                    try {
                        AppInfo(
                            packageName = appInfo.packageName,
                            appName = pm.getApplicationLabel(appInfo).toString(),
                            icon = pm.getApplicationIcon(appInfo.packageName)
                        )
                    } catch (e: Exception) {
                        null
                    }
                }

            val prioritarias = PRIORITY_PACKAGES
                .mapNotNull { pkg -> todasLasApps.find { it.packageName == pkg } }

            val resto = todasLasApps
                .filter { it.packageName !in PRIORITY_PACKAGES }
                .sortedBy { it.appName.lowercase() }

            _displayedApps.postValue(prioritarias + resto)
        }
    }
}

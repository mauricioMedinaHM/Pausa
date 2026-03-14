package com.pausa.app.ui.appselector

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.pausa.app.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel para la pantalla de selección de app.
 * Carga la lista de apps instaladas en un hilo de IO.
 */
class AppSelectorViewModel(application: Application) : AndroidViewModel(application) {

    private val _displayedApps = MutableLiveData<List<AppInfo>>()
    val displayedApps: LiveData<List<AppInfo>> = _displayedApps

    companion object {
        // Apps prioritarias: se muestran primero si están instaladas
        private val PRIORITY_PACKAGES = listOf(
            "com.instagram.android",
            "com.zhiliaoapp.musically" // TikTok
        )
    }

    init {
        cargarApps()
    }

    /**
     * Carga las apps instaladas con launcher en segundo plano.
     * Pone Instagram y TikTok primero (si están) y el resto en orden alfabético.
     */
    private fun cargarApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager

            // Obtener todos los packages que tienen una actividad de launcher
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val packageNamesConLauncher = pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName }
                .toSet()

            // Mapear a AppInfo filtrando solo apps con launcher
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

            // Apps prioritarias primero (solo si están instaladas)
            val prioritarias = PRIORITY_PACKAGES
                .mapNotNull { pkg -> todasLasApps.find { it.packageName == pkg } }

            // Resto en orden alfabético, excluyendo las prioritarias
            val resto = todasLasApps
                .filter { it.packageName !in PRIORITY_PACKAGES }
                .sortedBy { it.appName.lowercase() }

            _displayedApps.postValue(prioritarias + resto)
        }
    }
}

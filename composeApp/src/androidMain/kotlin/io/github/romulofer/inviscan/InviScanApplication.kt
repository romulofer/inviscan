package io.github.romulofer.inviscan

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Dona do [AppContainer]: a tela e o trabalho agendado usam o mesmo, no mesmo processo. */
class InviScanApplication : Application() {
    val container: AppContainer by lazy { createAndroidContainer(this) }

    private var startedActivities = 0

    /** Com o app na frente do usuário, o sistema não o congela: os scans podem continuar. */
    val isVisible: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { startedActivities++ }
            override fun onActivityStopped(activity: Activity) { startedActivities-- }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        container.watchWindows()
        container.scope.launch(Dispatchers.IO) {
            container.monitors.restore()
            container.monitors.monitors.map { all -> all.any { it.enabled } }.distinctUntilChanged()
                .collect { needed -> MonitorWorker.schedule(this@InviScanApplication, needed) }
        }
    }
}

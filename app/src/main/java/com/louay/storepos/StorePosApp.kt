package com.louay.storepos

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.louay.storepos.data.backup.BackupRepository
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.data.session.SettingsRepository
import com.louay.storepos.util.CrashTrap
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.InvoicePdfGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Manual dependency container (no Hilt — deliberately simple and transparent). */
class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.get(application)
    val sessionRepository: SessionRepository = SessionRepository(application)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val storeRepository: StoreRepository = StoreRepository(database)
    val salesRepository: SalesRepository = SalesRepository(database)
    val backupRepository: BackupRepository = BackupRepository(application, database)
    val exportRepository: ExportRepository = ExportRepository(application, database)
    val imageStore: ImageStore = ImageStore(application)
    val pdfGenerator: InvoicePdfGenerator = InvoicePdfGenerator(application)
}

class StorePosApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Latest known value of the security master switch, kept warm by a
     * collector so the lifecycle observer below can decide SYNCHRONOUSLY in
     * onStop — a DataStore read round-trip there could lose the race against
     * the user returning to the app.
     */
    @Volatile
    private var securitySwitchOn: Boolean = false

    override fun onCreate() {
        // First line, before anything can throw: capture crash evidence for the developer.
        CrashTrap.install(this)
        super.onCreate()
        container = AppContainer(this)

        // Lock-on-exit (v1.9, owner: «يقفل في كل مرة يخرج منه صاحب المحل»):
        // when the security switch is ON, the moment the WHOLE app leaves
        // the foreground (ProcessLifecycleOwner ON_STOP — home button, task
        // switcher, or an external flow like the camera / gallery / share
        // sheet taking over) the in-memory unlock is cleared, so returning
        // always lands on the auth gate. Fingerprint is the fast path back
        // in. With the switch OFF nothing here ever fires.
        appScope.launch {
            securitySwitchOn = container.settingsRepository.securityEnabled.first()
            container.settingsRepository.securityEnabled.collect { securitySwitchOn = it }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                if (securitySwitchOn) container.sessionRepository.lock()
            }
        })
    }
}

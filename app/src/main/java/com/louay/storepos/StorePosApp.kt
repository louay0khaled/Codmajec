package com.louay.storepos

import android.app.Application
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

    override fun onCreate() {
        // First line, before anything can throw: capture crash evidence for the developer.
        CrashTrap.install(this)
        super.onCreate()
        container = AppContainer(this)
    }
}

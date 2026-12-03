package id.financeplus.mobile

import android.app.Application
import id.financeplus.mobile.core.bridge.FinanceRepository
import id.financeplus.mobile.core.platform.AppPreferencesRepository
import id.financeplus.mobile.core.platform.KeystoreManager
import java.io.File

class FinancePlusApplication : Application() {
    lateinit var preferencesRepository: AppPreferencesRepository
        private set

    lateinit var financeRepository: FinanceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = AppPreferencesRepository(this)
        val masterKeyHex = KeystoreManager.getOrCreateMasterKeyHex(this)
        val dataDir = File(filesDir, "financeplus_store")
        financeRepository = FinanceRepository(dataDir, masterKeyHex)
    }
}

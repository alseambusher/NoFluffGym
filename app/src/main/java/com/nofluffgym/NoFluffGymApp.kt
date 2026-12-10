package com.nofluffgym

import android.app.Application
import android.content.Context
import com.nofluffgym.data.local.NoFluffGymDatabase
import com.nofluffgym.data.preferences.UserPreferencesStore
import com.nofluffgym.data.repository.GymRepository
import com.nofluffgym.sync.NearbySyncManager
import com.nofluffgym.sync.PhoneWearableSyncManager
import com.nofluffgym.timer.RestTimerManager
import com.nofluffgym.timer.RestTimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val database: NoFluffGymDatabase = NoFluffGymDatabase.build(context)
    val preferencesStore: UserPreferencesStore = UserPreferencesStore(context)
    val repository: GymRepository = GymRepository(database, preferencesStore)
    val restTimerManager: RestTimerManager = RestTimerManager(
        scope = applicationScope,
        notificationBridge = RestTimerService.createBridge(context)
    )
    val nearbySyncManager: NearbySyncManager = NearbySyncManager(
        context = context,
        database = database,
        repository = repository,
        preferencesStore = preferencesStore,
        scope = applicationScope
    )
    val phoneWearableSyncManager: PhoneWearableSyncManager = PhoneWearableSyncManager(
        context = context,
        database = database,
        repository = repository,
        preferencesStore = preferencesStore,
        scope = applicationScope
    )

    init {
        applicationScope.launch(Dispatchers.IO) {
            repository.ensureStarterExercises()
        }
    }
}

class NoFluffGymApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

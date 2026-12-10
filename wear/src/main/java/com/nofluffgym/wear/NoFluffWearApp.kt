package com.nofluffgym.wear

import android.app.Application
import android.content.Context
import com.nofluffgym.wear.data.WearGymDatabase
import com.nofluffgym.wear.data.WearGymRepository
import com.nofluffgym.wear.sync.WearDataSyncManager
import com.nofluffgym.wear.timer.WearRestTimerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WearAppContainer(context: Context) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val database: WearGymDatabase = WearGymDatabase.build(context)
    val repository: WearGymRepository = WearGymRepository(context, database)
    val timerManager: WearRestTimerManager = WearRestTimerManager(
        scope = applicationScope,
        onFinishedHaptic = WearRestTimerManager.wristVibrate(context)
    )
    val syncManager: WearDataSyncManager = WearDataSyncManager(
        context = context,
        database = database,
        repository = repository,
        scope = applicationScope
    )

    init {
        applicationScope.launch(Dispatchers.IO) {
            repository.ensureStarterExercises()
        }
    }
}

class NoFluffWearApp : Application() {
    lateinit var container: WearAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = WearAppContainer(this)
    }
}

package com.scamshield.ai

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.scamshield.ai.data.ScanRepository
import com.scamshield.ai.guard.Guard
import com.scamshield.ai.guard.UpdatePush
import com.scamshield.ai.work.WorkScheduler
import com.scamshield.engine.Analyzer
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class ScamShieldApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var analyzer: Provider<Analyzer>
    @Inject lateinit var scans: Provider<ScanRepository>
    @Inject lateinit var scheduler: WorkScheduler
    @Inject lateinit var guard: Provider<Guard>
    @Inject lateinit var push: Provider<UpdatePush>
    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            analyzer.get()            // warm the model off the main thread so the first scan is instant
            scans.get().purgeUnsaved()
            scheduler.restore()
            guard.get().restore()
            push.get().restore()
        }
    }
}

package com.spectralis.app

import android.app.Application
import com.spectralis.learning.LessonCatalog
import com.spectralis.storage.LabStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.Locale

/** Composition root: the few long-lived objects the app shares, created by hand. */
class SpectralisApplication : Application() {
    val storage by lazy { LabStorage(this) }

    val lessons by lazy { LessonCatalog.load(Locale.getDefault().language) }

    /** Outlives screens, so a save that starts as one closes can still finish. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}

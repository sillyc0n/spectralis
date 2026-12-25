package com.photonlab.app

import android.app.Application
import com.photonlab.storage.LabStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Composition root: the few long-lived objects the app shares, created by hand. */
class PhotonLabApplication : Application() {
    val storage by lazy { LabStorage(this) }

    /** Outlives screens, so a save that starts as one closes can still finish. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}

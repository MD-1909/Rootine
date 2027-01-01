package com.whytshadow.rootine

import android.app.Application
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.notify.Notifier
import com.whytshadow.rootine.update.Updater
import kotlinx.coroutines.launch

class RootineApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Notifier.createChannels(this)
        Updater.createChannel(this)
        Updater.clearStaleNotification(this)
        Repo.scope.launch {
            Repo.prune()
            Repo.refresh()
        }
    }
}

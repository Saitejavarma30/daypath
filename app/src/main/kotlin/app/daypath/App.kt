package app.daypath

import android.app.Application
import app.daypath.ai.Claude
import app.daypath.ai.Planner
import app.daypath.data.Secrets
import app.daypath.data.Store
import app.daypath.work.RefreshWorker

class App : Application() {
    val store: Store by lazy { Store.get(this) }
    val secrets: Secrets by lazy { Secrets(this) }
    val planner: Planner by lazy { Planner(this, store, Claude(store, secrets)) }

    override fun onCreate() {
        super.onCreate()
        RefreshWorker.schedule(this)
    }
}

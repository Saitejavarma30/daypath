package app.daypath

import android.app.Application
import app.daypath.ai.Assistant
import app.daypath.ai.Ai
import app.daypath.ai.Planner
import app.daypath.data.Catalogue
import app.daypath.data.Pictures
import app.daypath.data.Secrets
import app.daypath.data.Store
import app.daypath.work.RefreshWorker
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient

class App : Application(), SingletonImageLoader.Factory {
    val store: Store by lazy { Store.get(this) }
    val secrets: Secrets by lazy { Secrets(this) }
    val catalogue: Catalogue by lazy { Catalogue(this) }
    val ai: Ai by lazy { Ai(store, secrets::get) }
    val planner: Planner by lazy { Planner(this, store, ai, catalogue) }
    val assistant: Assistant by lazy { Assistant(store, ai, planner, actions) }
    val actions: Actions by lazy { Actions(this) }

    override fun onCreate() {
        super.onCreate()
        // Scheduling can fail where there is no job scheduler, as in the JVM tests; the app works without it.
        runCatching { RefreshWorker.schedule(this) }
    }

    /** Pictures are fetched with a named client, which Wikimedia asks for, and kept on disk
     *  so that a session's photos are still there in a gym with no signal. */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", Pictures.USER_AGENT).build())
        }.build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .crossfade(true)
            .build()
    }
}

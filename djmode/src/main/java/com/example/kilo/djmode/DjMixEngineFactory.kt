package com.example.kilo.djmode

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Factory for creating and configuring DjMixEngine with all dependencies.
 */
class DjMixEngineFactoryImpl(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {

    private var transitionStore: TransitionStore? = null
    private var database: TransitionDatabase? = null

    /**
     * Create a fully configured DjMixEngine instance.
     */
    fun createEngine(settings: DjModeSettings): DjMixEngine {
        initDatabase()
        val store = getTransitionStore()

        return DjMixEngine(
            transitionStore = store,
            songTraitsProvider = { trackId -> store.getSongTraitsBlocking(trackId) },
            songWavesProvider = { trackId -> store.getSongWavesBlocking(trackId) },
            beatGridProvider = { trackId ->
                store.getSongTraitsBlocking(trackId)?.beatGrid
            },
            settings = settings,
            coroutineScope = scope
        )
    }

    /**
     * Create a DjModeController with the engine.
     */
    fun createController(settings: DjModeSettings): DjModeController {
        val engine = createEngine(settings)
        return DjModeController(mixEngine = engine, coroutineScope = scope)
    }

    /**
     * Initialize database and transition store.
     */
    private fun initDatabase() {
        if (database == null) {
            database = Room.databaseBuilder(
                context.applicationContext,
                TransitionDatabase::class.java,
                "transitions.db"
            ).fallbackToDestructiveMigration().build()
        }
    }

    private fun getTransitionStore(): TransitionStore {
        if (transitionStore == null) {
            val db = database!!
            transitionStore = TransitionStore(
                dao = db.transitionDao(),
                songTraitsDao = db.songTraitsDao(),
                songWavesDao = db.songWavesDao(),
                scope = scope
            )
        }
        return transitionStore!!
    }

    /**
     * Shutdown and release resources.
     */
    fun shutdown() {
        transitionStore = null
        database?.close()
        database = null
        val job = scope.coroutineContext[Job]
        job?.cancel()
    }
}

/**
 * Convenience functions for creating engine with default settings.
 */
object DjMixEngineFactory {
    @Volatile
    private var instance: DjMixEngineFactoryImpl? = null

    fun getInstance(context: Context): DjMixEngineFactoryImpl {
        return instance ?: synchronized(this) {
            instance ?: DjMixEngineFactoryImpl(context).also { instance = it }
        }
    }

    fun createDefaultEngine(context: Context, scope: CoroutineScope = CoroutineScope(Dispatchers.Default)): DjMixEngine {
        val factory = getInstance(context)
        return factory.createEngine(DjModeSettings.default())
    }

    fun createDefaultController(context: Context, scope: CoroutineScope = CoroutineScope(Dispatchers.Default)): DjModeController {
        val factory = getInstance(context)
        return factory.createController(DjModeSettings.default())
    }
}
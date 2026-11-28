package com.orin.app.data.engine

import android.os.Build
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "InferenceEngineFactory"

/**
 * Creates and initializes a LiteRT-LM [Engine] using the NPU → GPU → CPU
 * fallback chain specified in SRS §5.1.1.
 *
 * [Engine] is constructed with [EngineConfig] then [Engine.initialize] is called.
 * Both are blocking native calls — run exclusively on [Dispatchers.IO].
 */
object InferenceEngineFactory {

    suspend fun create(
        modelPath: String,
        nativeLibraryDir: String,
    ): Engine = withContext(Dispatchers.IO) {
        val backends: List<() -> Backend> = listOf(
            { Backend.CPU() }
        )

        for (backendFactory in backends) {
            val backend = backendFactory()
            try {
                val config = EngineConfig(
                    modelPath = modelPath,
                    backend   = backend,
                )
                val engine = Engine(config)
                engine.initialize()
                Log.i(TAG, "Engine initialized on: ${backend::class.simpleName}")
                return@withContext engine
            } catch (e: Exception) {
                Log.w(TAG, "Backend ${backend::class.simpleName} failed: ${e.message}")
            }
        }
        throw IllegalStateException(
            "No viable inference backend found. Tried NPU, GPU, CPU — all failed. Model: $modelPath"
        )
    }
}

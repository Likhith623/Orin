package com.orin.app.di

import android.content.Context
import com.orin.app.data.engine.AssistantToolSet
import com.orin.app.data.engine.InferenceEngine
import com.orin.app.data.engine.IntentActionManager
import com.orin.app.data.repository.MemoryRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for the LiteRT-LM inference layer.
 *
 * [InferenceEngine] is a singleton — holding multiple engine instances simultaneously
 * would consume too much RAM (Gemma 4 E2B ≈ 2 GB on-device footprint).
 *
 * [AssistantToolSet] is also a singleton: it is stateless, and sharing the
 * instance across sessions is safe because all tool calls are delegated to
 * injected repositories.
 */
@Module
@InstallIn(SingletonComponent::class)
object InferenceModule {

    @Provides
    @Singleton
    fun provideInferenceEngine(
        @ApplicationContext context: Context,
    ): InferenceEngine = InferenceEngine(context)

    @Provides
    @Singleton
    fun provideAssistantToolSet(
        memoryRepository: MemoryRepository,
        intentActionManager: IntentActionManager,
    ): AssistantToolSet = AssistantToolSet(memoryRepository, intentActionManager)
}

package com.orin.app.data.engine

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

@Singleton
class EmbeddingEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val EMB_DIM = 384 // bge-small output size
        const val CACHE_VERSION = 1
    }

    private val TAG = "EmbeddingEngine"
    private val lock = Any()
    
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var tokenizer: BertTokenizer? = null
    
    private val worthyEmbeddings = mutableListOf<FloatArray>()
    private val junkEmbeddings = mutableListOf<FloatArray>()

    private fun copyAssets() {
        val destDir = File(context.filesDir, "bge")
        if (!destDir.exists()) destDir.mkdirs()
        
        val filesToCopy = listOf("model_quantized.onnx", "model_quantized.onnx_data", "tokenizer.json")
        for (fileName in filesToCopy) {
            val destFile = File(destDir, fileName)
            if (!destFile.exists()) {
                context.assets.open("bge/$fileName").use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        if (session != null) return@withContext
        synchronized(lock) {
            if (session != null) return@synchronized
            try {
                Log.i(TAG, "Copying ONNX assets...")
                copyAssets()
                
                Log.i(TAG, "Loading ONNX Runtime and Tokenizer...")
                env = OrtEnvironment.getEnvironment()
                
                val modelFile = File(context.filesDir, "bge/model_quantized.onnx")
                val sessionOptions = OrtSession.SessionOptions()
                session = env!!.createSession(modelFile.absolutePath, sessionOptions)
                
                val tokenizerFile = File(context.filesDir, "bge/tokenizer.json")
                tokenizer = BertTokenizer(context, "bge/vocab.txt")
                
                Log.i(TAG, "ONNX Engine ready — bge-small")
                
                loadReferenceEmbeddings()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to init ONNX", e)
            }
        }
    }

    fun isReady(): Boolean = session != null && worthyEmbeddings.isNotEmpty()

    suspend fun embed(text: String): FloatArray? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            return@withContext embedInternal(text)
        }
    }

    private fun embedInternal(text: String): FloatArray? {
        val s = session ?: return null
        val t = tokenizer ?: return null
        val e = env ?: return null
        
        var idsTensor: OnnxTensor? = null
        var maskTensor: OnnxTensor? = null
        var typeIdsTensor: OnnxTensor? = null
        var result: OrtSession.Result? = null
        
        try {
            val encoding = t.encode(text)
            val ids = encoding.ids
            val mask = encoding.attentionMask
            val typeIds = encoding.typeIds
            
            idsTensor = OnnxTensor.createTensor(e, arrayOf(ids))
            maskTensor = OnnxTensor.createTensor(e, arrayOf(mask))
            typeIdsTensor = OnnxTensor.createTensor(e, arrayOf(typeIds))
            
            val inputs = mapOf(
                "input_ids" to idsTensor,
                "attention_mask" to maskTensor,
                "token_type_ids" to typeIdsTensor
            )
            
            result = s.run(inputs)
            
            val outputTensor = result[0].value
            val floats = if (outputTensor is Array<*>) {
                val batch = outputTensor[0]
                if (batch is Array<*>) {
                    batch[0] as FloatArray
                } else if (batch is FloatArray) {
                    batch
                } else {
                    throw IllegalStateException("Unexpected batch type")
                }
            } else {
                throw IllegalStateException("Unexpected output type")
            }
            
            return l2Normalize(floats)
        } catch (ex: Exception) {
            Log.e(TAG, "Embedding failed: ${ex.message} | text='${text.take(40)}'", ex)
            return null
        } finally {
            idsTensor?.close()
            maskTensor?.close()
            typeIdsTensor?.close()
            result?.close()
        }
    }

    suspend fun cosineSimilarity(emb1: FloatArray, emb2: FloatArray): Float = withContext(Dispatchers.Default) {
        if (emb1.size != emb2.size) return@withContext 0f
        var dot = 0f
        for (i in emb1.indices) {
            dot += emb1[i] * emb2[i]
        }
        dot
    }

    suspend fun isSpam(embedding: FloatArray, threshold: Float = 0.70f): Pair<Boolean, Float> {
        if (junkEmbeddings.isEmpty()) return Pair(false, 0f)
        var maxSim = -1f
        for (ref in junkEmbeddings) {
            val sim = cosineSimilarity(embedding, ref)
            if (sim > maxSim) maxSim = sim
        }
        return Pair(maxSim >= threshold, maxSim)
    }

    suspend fun isWorthy(embedding: FloatArray, threshold: Float = 0.65f): Pair<Boolean, Float> {
        if (worthyEmbeddings.isEmpty()) return Pair(false, 0f)
        var maxSim = -1f
        for (ref in worthyEmbeddings) {
            val sim = cosineSimilarity(embedding, ref)
            if (sim > maxSim) maxSim = sim
        }
        return Pair(maxSim >= threshold, maxSim)
    }

    private fun loadReferenceEmbeddings() {
        val destDir = File(context.filesDir, "bge")
        if (!destDir.exists()) destDir.mkdirs()

        // Clean old cache versions
        destDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".bin") && !file.name.contains("_v${CACHE_VERSION}.bin")) {
                file.delete()
                Log.d(TAG, "Deleted old cache file: ${file.name}")
            }
        }

        val worthyFile = File(destDir, "worthy_embeddings_v${CACHE_VERSION}.bin")
        val junkFile = File(destDir, "junk_embeddings_v${CACHE_VERSION}.bin")

        if (worthyFile.exists() && junkFile.exists()) {
            Log.i(TAG, "Loading cached reference embeddings...")
            worthyEmbeddings.clear()
            worthyEmbeddings.addAll(readEmbeddings(worthyFile))
            junkEmbeddings.clear()
            junkEmbeddings.addAll(readEmbeddings(junkFile))
            Log.i(TAG, "✅ Loaded ${worthyEmbeddings.size} worthy and ${junkEmbeddings.size} junk embeddings from cache.")
        } else {
            Log.i(TAG, "Precomputing reference embeddings (first launch or version update)...")
            val worthyPhrases = readAssetLines("bge/worthy.txt")
            val junkPhrases = readAssetLines("bge/junk.txt")

            worthyEmbeddings.clear()
            for (p in worthyPhrases) {
                embedInternal(p)?.let { worthyEmbeddings.add(it) }
            }
            junkEmbeddings.clear()
            for (p in junkPhrases) {
                embedInternal(p)?.let { junkEmbeddings.add(it) }
            }

            writeEmbeddings(worthyFile, worthyEmbeddings)
            writeEmbeddings(junkFile, junkEmbeddings)
            
            Log.i(TAG, "✅ Precomputed and cached ${worthyEmbeddings.size} worthy and ${junkEmbeddings.size} junk embeddings.")
        }
    }

    private fun readAssetLines(path: String): List<String> {
        val list = mutableListOf<String>()
        try {
            context.assets.open(path).bufferedReader().useLines { lines ->
                list.addAll(lines.filter { it.isNotBlank() })
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read asset $path", e)
        }
        return list
    }

    private fun writeEmbeddings(file: File, embeddings: List<FloatArray>) {
        DataOutputStream(file.outputStream()).use { out ->
            out.writeInt(embeddings.size)
            for (emb in embeddings) {
                out.writeInt(emb.size)
                for (f in emb) out.writeFloat(f)
            }
        }
    }

    private fun readEmbeddings(file: File): List<FloatArray> {
        val list = mutableListOf<FloatArray>()
        try {
            DataInputStream(file.inputStream()).use { input ->
                val size = input.readInt()
                for (i in 0 until size) {
                    val len = input.readInt()
                    val arr = FloatArray(len)
                    for (j in 0 until len) arr[j] = input.readFloat()
                    list.add(arr)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read embeddings cache", e)
        }
        return list
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0f
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm > 0f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }
}

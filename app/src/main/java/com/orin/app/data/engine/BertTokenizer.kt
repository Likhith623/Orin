package com.orin.app.data.engine

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

data class TokenizedResult(
    val ids: LongArray,
    val attentionMask: LongArray,
    val typeIds: LongArray
)

class BertTokenizer(context: Context, vocabAssetPath: String) {
    private val vocab = mutableMapOf<String, Long>()
    private val unkTokenId: Long = 100
    private val clsTokenId: Long = 101
    private val sepTokenId: Long = 102
    
    init {
        context.assets.open(vocabAssetPath).use { stream ->
            val reader = BufferedReader(InputStreamReader(stream))
            var index = 0L
            reader.forEachLine { line ->
                vocab[line] = index++
            }
        }
    }

    fun encode(text: String, maxLength: Int = 128): TokenizedResult {
        val tokens = mutableListOf<Long>()
        tokens.add(clsTokenId)
        
        val cleanText = text.lowercase().trim()
        // Split by whitespace and punctuation
        val words = cleanText.split(Regex("\\s+|(?=\\p{Punct})|(?<=\\p{Punct})")).filter { it.isNotBlank() }
        
        for (word in words) {
            var start = 0
            while (start < word.length) {
                var end = word.length
                var matchId: Long? = null
                
                while (start < end) {
                    val sub = word.substring(start, end)
                    val prefix = if (start > 0) "##$sub" else sub
                    matchId = vocab[prefix]
                    if (matchId != null) {
                        break
                    }
                    end--
                }
                
                if (matchId == null) {
                    tokens.add(unkTokenId)
                    break
                } else {
                    tokens.add(matchId)
                    start = end
                }
            }
        }
        
        tokens.add(sepTokenId)
        
        val finalTokens = if (tokens.size > maxLength) {
            val truncated = tokens.take(maxLength - 1).toMutableList()
            truncated.add(sepTokenId)
            truncated
        } else {
            tokens
        }
        
        val attentionMask = LongArray(finalTokens.size) { 1L }
        val typeIds = LongArray(finalTokens.size) { 0L }
        
        return TokenizedResult(
            ids = finalTokens.toLongArray(),
            attentionMask = attentionMask,
            typeIds = typeIds
        )
    }
}

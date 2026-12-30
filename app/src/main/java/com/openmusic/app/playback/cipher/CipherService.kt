package com.openmusic.app.playback.cipher

/**
 * High-level cipher contract for OpenMusic.
 * Decouples the application, stream resolver, and playback engine from the underlying
 * YouTube cipher / player rotation deobfuscation library (Zemer).
 */
interface CipherService {
    /**
     * Obtains the player signature timestamp (sts) that must be sent in the /player request
     * to ensure cipher parameter parity.
     */
    suspend fun getSignatureTimestamp(): Int?

    /**
     * Deobfuscates a ciphered stream URL format using signature deciphering.
     */
    suspend fun deobfuscateStreamUrl(signatureCipher: String, videoId: String): String?

    /**
     * Transforms the 'n' parameter in a streaming URL to avoid bandwidth throttling and 403 errors.
     */
    suspend fun transformNParam(streamUrl: String): String

    /**
     * Generates session and per-video PoToken (BotGuard) for web streaming clients.
     */
    suspend fun getPoTokens(videoId: String, sessionId: String): PoTokenPair?

    /**
     * Best-effort warmup of the cipher engine (fetches player.js & prepares WebView runtime).
     */
    suspend fun prewarm()

    /**
     * Refreshes the player configs after a stream rejection (e.g. 403 Forbidden).
     * Returns true if the player config table changed.
     */
    suspend fun refreshAfterStreamRejection(): Boolean

    /**
     * Diagnostic identifier of the player hash last used for deobfuscation.
     */
    val lastUsedPlayerHash: String?
}

data class PoTokenPair(
    val playerRequestPoToken: String,
    val streamingDataPoToken: String
)

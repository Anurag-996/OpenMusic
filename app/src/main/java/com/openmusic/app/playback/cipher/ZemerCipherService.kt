package com.openmusic.app.playback.cipher

import com.zemer.cipher.CipherDeobfuscator
import com.zemer.cipher.PlayerConfigStore
import com.zemer.cipher.potoken.PoTokenGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Production implementation of [CipherService] delegating to the official Zemer Cipher library.
 * This encapsulates Zemer's player configs, signature parsing, n-transform, and BotGuard tokens.
 */
class ZemerCipherService : CipherService {

    companion object {
        private const val TAG = "OM-Zemer"
    }

    private val poTokenGenerator by lazy { PoTokenGenerator() }

    /**
     * Retrieves the player signature timestamp (sts) from the active player configuration.
     */
    override suspend fun getSignatureTimestamp(): Int? = withContext(Dispatchers.IO) {
        try {
            CipherDeobfuscator.signatureTimestamp()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to get signature timestamp from Zemer")
            null
        }
    }

    /**
     * Deciphers an obfuscated signature cipher into a usable streaming URL for [videoId].
     */
    override suspend fun deobfuscateStreamUrl(signatureCipher: String, videoId: String): String? =
        withContext(Dispatchers.IO) {
            try {
                CipherDeobfuscator.deobfuscateStreamUrl(signatureCipher, videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to deobfuscate stream URL for videoId=%s", videoId)
                null
            }
        }

    /**
     * Transforms the 'n' parameter in [streamUrl] to prevent CDN bandwidth throttling.
     */
    override suspend fun transformNParam(streamUrl: String): String = withContext(Dispatchers.IO) {
        try {
            CipherDeobfuscator.transformNParamInUrl(streamUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to transform n-param for stream URL")
            streamUrl
        }
    }

    /**
     * Mints BotGuard session and per-video PoTokens required by web-based YouTube clients.
     */
    override suspend fun getPoTokens(videoId: String, sessionId: String): PoTokenPair? =
        withContext(Dispatchers.IO) {
            try {
                val result = poTokenGenerator.getWebClientPoToken(videoId, sessionId)
                if (result != null) {
                    PoTokenPair(
                        playerRequestPoToken = result.playerRequestPoToken,
                        streamingDataPoToken = result.streamingDataPoToken
                    )
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Could not generate PoToken for videoId=%s", videoId)
                null
            }
        }

    /**
     * Pre-warms the cipher engine and fetches player JS ahead of time to eliminate cold-start delay.
     */
    override suspend fun prewarm() {
        withContext(Dispatchers.IO) {
            try {
                CipherDeobfuscator.prewarm()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Cipher prewarm skipped")
            }
        }
    }

    /**
     * Triggers a remote player config refresh following a CDN rejection (HTTP 403).
     * Returns true if a newer player configuration was fetched and applied.
     */
    override suspend fun refreshAfterStreamRejection(): Boolean = withContext(Dispatchers.IO) {
        try {
            Timber.tag(TAG).d("Triggering refreshAfterStreamRejection")
            PlayerConfigStore.refreshAfterStreamRejection()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to refresh player configs after stream rejection")
            false
        }
    }

    override val lastUsedPlayerHash: String?
        get() = CipherDeobfuscator.lastUsedPlayerHash
}

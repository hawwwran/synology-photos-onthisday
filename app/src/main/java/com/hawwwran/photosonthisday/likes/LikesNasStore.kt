package com.hawwwran.photosonthisday.likes

import com.hawwwran.photosonthisday.api.Allowlist
import com.hawwwran.photosonthisday.api.ApiFailure
import com.hawwwran.photosonthisday.api.ApiLog
import com.hawwwran.photosonthisday.api.AppJson
import com.hawwwran.photosonthisday.api.MalformedDetail
import com.hawwwran.photosonthisday.api.SessionCredentials
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl

/** The durable copy of the likes, wherever it lives. An interface so the repository is tested without a NAS. */
interface LikesRemote {
    /**
     * Every state in the file, or an empty list when the file does not exist yet. A file that exists
     * but cannot be read throws [ApiFailure.Malformed]: decision 008 forbids overwriting it.
     */
    suspend fun pull(baseUrl: HttpUrl, folder: String, credentials: SessionCredentials): List<LikeState>

    suspend fun push(baseUrl: HttpUrl, folder: String, states: Collection<LikeState>, credentials: SessionCredentials)

    /**
     * Write the file only if the NAS has none, and answer whether it did. For the one case the
     * download cannot describe: on some accounts DSM answers a likes file that is not there with
     * no answer at all (plan 012), which looks exactly like a gateway that is down. The NAS knows
     * which it is, so it is asked to refuse rather than the app guessing and overwriting.
     */
    suspend fun createIfAbsent(
        baseUrl: HttpUrl,
        folder: String,
        states: Collection<LikeState>,
        credentials: SessionCredentials,
    ): Boolean
}

/**
 * The likes file on the NAS (decision 008): download it, parse it, write it back. The folder is a
 * setting so it can point at a share the account can write; the default is the account's home.
 */
class LikesNasStore(
    private val fileStation: FileStationClient,
    private val json: Json = AppJson,
) : LikesRemote {
    override suspend fun pull(baseUrl: HttpUrl, folder: String, credentials: SessionCredentials): List<LikeState> {
        val bytes = fileStation.download(baseUrl, "$folder/$FILE_NAME", credentials) ?: return emptyList()
        return try {
            json.decodeFromString(LikesFile.serializer(), bytes.decodeToString()).toStates()
        } catch (e: SerializationException) {
            throw unreadable()
        } catch (e: IllegalArgumentException) {
            throw unreadable()
        }
    }

    /** Present but not our shape: stop, so the sync never pushes over it. Logged as the call and a detail, no content. */
    private fun unreadable(): ApiFailure.Malformed =
        ApiFailure.Malformed(Allowlist.FS_DOWNLOAD, MalformedDetail.UNREADABLE_LIKES_FILE).also(ApiLog::failure)

    override suspend fun push(baseUrl: HttpUrl, folder: String, states: Collection<LikeState>, credentials: SessionCredentials) {
        fileStation.upload(baseUrl, folder, FILE_NAME, encode(states), credentials)
    }

    override suspend fun createIfAbsent(
        baseUrl: HttpUrl,
        folder: String,
        states: Collection<LikeState>,
        credentials: SessionCredentials,
    ): Boolean = try {
        fileStation.upload(baseUrl, folder, FILE_NAME, encode(states), credentials, overwrite = false)
        true
    } catch (e: ApiFailure.DsmError) {
        if (e.code == FILE_ALREADY_EXISTS) false else throw e
    }

    private fun encode(states: Collection<LikeState>): ByteArray =
        json.encodeToString(LikesFile.serializer(), states.toFile()).encodeToByteArray()

    private companion object {
        const val FILE_NAME = "likes.json"

        /** File Station's "file already exists", which is what `overwrite=false` answers. */
        const val FILE_ALREADY_EXISTS = 1805
    }
}

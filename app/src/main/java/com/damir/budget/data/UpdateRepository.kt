package com.damir.budget.data

import com.damir.budget.domain.Versioning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class UpdateException(message: String) : Exception(message)

data class UpdateRelease(
    val versionTag: String,
    val version: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val checksumUrl: String
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val release: UpdateRelease) : UpdateCheckResult
}

/**
 * Checks GitHub Releases and downloads the APK only when the user explicitly asks for it.
 * No background network requests are made anywhere in the app.
 */
class UpdateRepository(
    private val latestReleaseUrl: String = DEFAULT_LATEST_RELEASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class GhReleaseDto(
        val tag_name: String = "",
        val name: String = "",
        val body: String = "",
        val html_url: String = "",
        val assets: List<GhAssetDto> = emptyList()
    )

    @Serializable
    private data class GhAssetDto(
        val name: String = "",
        val size: Long = 0,
        val browser_download_url: String = ""
    )

    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val response = fetchText(latestReleaseUrl, "проверки обновлений")
        val release = parseRelease(response)
        val comparison = Versioning.compare(release.version, currentVersion)
            ?: throw UpdateException("Не удалось сравнить версии. Проверьте обновление на GitHub вручную.")
        if (comparison > 0) {
            UpdateCheckResult.UpdateAvailable(release)
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = Versioning.displayVersion(currentVersion),
                latestVersion = release.version
            )
        }
    }

    internal fun parseRelease(responseJson: String): UpdateRelease {
        val dto = try {
            json.decodeFromString<GhReleaseDto>(responseJson)
        } catch (e: Exception) {
            throw UpdateException("GitHub вернул неожиданный ответ. Попробуйте позже.")
        }
        if (dto.tag_name.isBlank() && dto.name.isBlank()) {
            throw UpdateException("В ответе GitHub нет информации о версии.")
        }
        val apk = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: throw UpdateException("В последнем релизе нет APK-файла.")
        val checksum = dto.assets.firstOrNull { it.name == "${apk.name}.sha256" }
            ?: dto.assets.firstOrNull { it.name.endsWith(".apk.sha256", ignoreCase = true) }
            ?: throw UpdateException("В релизе нет файла контрольной суммы — обновление недоступно.")
        if (apk.browser_download_url.isBlank() || checksum.browser_download_url.isBlank()) {
            throw UpdateException("В релизе не указаны ссылки на файлы обновления.")
        }
        val version = Versioning.displayVersion(dto.tag_name.ifBlank { dto.name })
        return UpdateRelease(
            versionTag = dto.tag_name,
            version = version,
            title = dto.name.ifBlank { "Бюджет $version" },
            notes = dto.body.trim(),
            htmlUrl = dto.html_url,
            apkUrl = apk.browser_download_url,
            apkName = apk.name,
            apkSize = apk.size,
            checksumUrl = checksum.browser_download_url
        )
    }

    /**
     * Downloads the APK into [targetDir], checks its SHA-256 against the checksum asset from
     * the release and returns the verified file. [onProgress] may be called from an IO thread.
     */
    suspend fun downloadUpdate(
        release: UpdateRelease,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw UpdateException("Не удалось создать папку для загрузки обновления.")
        }
        val expectedHash = fetchChecksum(release.checksumUrl)
        val safeVersion = release.version.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val partFile = File(targetDir, "Budget-$safeVersion.apk.part")
        val finalFile = File(targetDir, "Budget-$safeVersion.apk")
        partFile.delete()
        finalFile.delete()

        val digest = MessageDigest.getInstance("SHA-256")
        val connection = openConnection(release.apkUrl, "application/octet-stream", 20_000, 45_000)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw UpdateException(httpError(code, "скачивания обновления"))
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSize
            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt() else -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                    if (total > 0L && downloaded != total) {
                        throw UpdateException("Загрузка прервалась: размер файла не совпал с ожидаемым.")
                    }
                    onProgress(total.coerceAtLeast(downloaded), total.coerceAtLeast(downloaded))
                }
            }
        } catch (e: UpdateException) {
            partFile.delete()
            throw e
        } catch (e: IOException) {
            partFile.delete()
            throw UpdateException("Не удалось скачать обновление. Проверьте подключение к интернету.")
        } finally {
            connection.disconnect()
        }

        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
            partFile.delete()
            throw UpdateException("Контрольная сумма APK не совпала. Обновление отменено.")
        }
        if (!partFile.renameTo(finalFile)) {
            partFile.delete()
            throw UpdateException("Не удалось сохранить файл обновления.")
        }
        finalFile
    }

    private fun fetchChecksum(url: String): String {
        val text = fetchText(url, "загрузки контрольной суммы")
        val match = Regex("""\b([a-fA-F0-9]{64})\b""").find(text)
            ?: throw UpdateException("Не удалось прочитать контрольную сумму обновления.")
        return match.groupValues[1].lowercase()
    }

    private fun fetchText(url: String, action: String): String {
        val connection = openConnection(url, "application/vnd.github+json", 15_000, 25_000)
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw UpdateException(httpError(code, action))
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException("Не удалось подключиться к GitHub. Проверьте подключение к интернету.")
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(
        url: String,
        accept: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        return try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "Budget-Android")
            }
        } catch (e: Exception) {
            throw UpdateException("Некорректная ссылка на обновление.")
        }
    }

    private fun httpError(code: Int, action: String): String = when (code) {
        403, 429 -> "GitHub временно ограничил частоту запросов. Попробуйте позже."
        404 -> "Не удалось найти данные для $action на GitHub."
        else -> "GitHub ответил ошибкой $code при $action. Попробуйте позже."
    }

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/Xeney/Budget/releases/latest"
    }
}

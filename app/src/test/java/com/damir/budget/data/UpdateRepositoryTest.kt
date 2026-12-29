package com.damir.budget.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

class UpdateRepositoryTest {
    private data class Response(val status: Int, val body: ByteArray)

    private lateinit var serverSocket: ServerSocket
    private lateinit var serverThread: Thread
    private val responses = ConcurrentHashMap<String, Response>()
    private lateinit var baseUrl: String
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        responses.clear()
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
        tempDir = Files.createTempDirectory("budget-update-test").toFile()
        serverThread = thread(isDaemon = true, name = "test-http-server") {
            while (!serverSocket.isClosed) {
                try {
                    serverSocket.accept().use { socket -> handle(socket) }
                } catch (e: Exception) {
                    break
                }
            }
        }
    }

    @After
    fun tearDown() {
        runCatching { serverSocket.close() }
        tempDir.deleteRecursively()
    }

    private fun handle(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val requestLine = reader.readLine() ?: return
        val target = requestLine.split(" ").getOrNull(1) ?: "/"
        val path = if (target.startsWith("http://") || target.startsWith("https://")) {
            runCatching { java.net.URI(target).path }.getOrDefault(target)
        } else target
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
        }
        val response = responses[path] ?: Response(404, ByteArray(0))
        val reason = if (response.status == 200) "OK" else "Not Found"
        val header = "HTTP/1.1 ${response.status} $reason\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Length: ${response.body.size}\r\n" +
            "Connection: close\r\n\r\n"
        socket.getOutputStream().use { output ->
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            output.write(response.body)
            output.flush()
        }
    }

    private fun serve(path: String, body: ByteArray, status: Int = 200) {
        responses[path] = Response(status, body)
    }

    private fun releaseJson(tag: String, assets: String): String = """
        {
          "tag_name": "$tag",
          "name": "Бюджет ${tag.removePrefix("v")}",
          "body": "# Что нового\n- Обновления по кнопке",
          "html_url": "https://github.com/Xeney/Budget/releases/tag/$tag",
          "assets": [$assets]
        }
    """.trimIndent()

    private fun asset(name: String, url: String, size: Long): String =
        """{"name":"$name","size":$size,"browser_download_url":"$url"}"""

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `checkForUpdate returns update for newer release and up to date otherwise`() = runBlocking {
        val assets = listOf(
            asset("Budget-1.2.0.apk", "$baseUrl/app.apk", 123),
            asset("Budget-1.2.0.apk.sha256", "$baseUrl/app.apk.sha256", 80)
        ).joinToString(",")
        serve("/releases/latest", releaseJson("v1.2.0", assets).toByteArray(Charsets.UTF_8))
        val repo = UpdateRepository("$baseUrl/releases/latest")

        val available = repo.checkForUpdate("1.1.0")
        assertTrue(available is UpdateCheckResult.UpdateAvailable)
        val release = (available as UpdateCheckResult.UpdateAvailable).release
        assertEquals("1.2.0", release.version)
        assertEquals("v1.2.0", release.versionTag)
        assertEquals("Budget-1.2.0.apk", release.apkName)
        assertEquals("$baseUrl/app.apk", release.apkUrl)
        assertEquals("$baseUrl/app.apk.sha256", release.checksumUrl)
        assertEquals(123L, release.apkSize)
        assertTrue(release.notes.contains("Что нового"))

        val same = repo.checkForUpdate("1.2.0")
        assertTrue(same is UpdateCheckResult.UpToDate)
        assertEquals("1.2.0", (same as UpdateCheckResult.UpToDate).latestVersion)

        val olderCurrent = repo.checkForUpdate("1.1.0-debug")
        assertTrue(olderCurrent is UpdateCheckResult.UpdateAvailable)

        val newerCurrent = repo.checkForUpdate("1.3.0")
        assertTrue(newerCurrent is UpdateCheckResult.UpToDate)
        assertEquals("1.2.0", (newerCurrent as UpdateCheckResult.UpToDate).latestVersion)
    }

    @Test
    fun `release without checksum or apk is rejected`() = runBlocking {
        val noChecksum = listOf(asset("Budget-1.2.0.apk", "$baseUrl/app.apk", 10)).joinToString(",")
        serve("/no-checksum", releaseJson("v1.2.0", noChecksum).toByteArray(Charsets.UTF_8))
        val error1 = runCatching { UpdateRepository("$baseUrl/no-checksum").checkForUpdate("1.1.0") }.exceptionOrNull()
        assertTrue(error1 is UpdateException)
        assertTrue(error1!!.message!!.contains("контрольной суммы"))

        serve("/no-apk", releaseJson("v1.2.0", "").toByteArray(Charsets.UTF_8))
        val error2 = runCatching { UpdateRepository("$baseUrl/no-apk").checkForUpdate("1.1.0") }.exceptionOrNull()
        assertTrue(error2 is UpdateException)
        assertTrue(error2!!.message!!.contains("APK"))
    }

    @Test
    fun `http errors are reported clearly`() = runBlocking {
        serve("/missing", ByteArray(0), status = 404)
        val error = runCatching { UpdateRepository("$baseUrl/missing").checkForUpdate("1.1.0") }.exceptionOrNull()
        assertTrue(error is UpdateException)
        assertTrue(error!!.message!!.contains("Не удалось найти"))

        val badJson = runCatching { UpdateRepository("$baseUrl/app.apk").checkForUpdate("1.1.0") }.exceptionOrNull()
        // An unexpected 404 without release data must also be reported as UpdateException.
        assertTrue(badJson is UpdateException)
    }

    @Test
    fun `downloads apk verifies sha256 and reports progress`() = runBlocking {
        val payload = ByteArray(150_000) { (it % 251).toByte() }
        val checksumText = "${sha256(payload)}  Budget-1.2.0.apk\n"
        serve("/good.apk", payload)
        serve("/good.apk.sha256", checksumText.toByteArray(Charsets.UTF_8))
        val release = UpdateRelease(
            versionTag = "v1.2.0", version = "1.2.0", title = "Бюджет 1.2.0",
            notes = "", htmlUrl = "", apkUrl = "$baseUrl/good.apk", apkName = "Budget-1.2.0.apk",
            apkSize = payload.size.toLong(), checksumUrl = "$baseUrl/good.apk.sha256"
        )
        var lastDownloaded = 0L
        var lastTotal = 0L
        val updates = AtomicLong(0)
        val file = UpdateRepository().downloadUpdate(release, tempDir) { done, total ->
            lastDownloaded = done
            lastTotal = total
            updates.incrementAndGet()
        }
        assertEquals("Budget-1.2.0.apk", file.name)
        assertArrayEquals(payload, file.readBytes())
        assertEquals(payload.size.toLong(), lastDownloaded)
        assertEquals(payload.size.toLong(), lastTotal)
        assertTrue(updates.get() > 0)
        assertFalse(File(tempDir, "Budget-1.2.0.apk.part").exists())
    }

    @Test
    fun `download with wrong checksum fails and removes partial files`() = runBlocking {
        val payload = ByteArray(10_000) { 7 }
        val wrongHash = "0".repeat(64)
        serve("/bad.apk", payload)
        serve("/bad.apk.sha256", "$wrongHash  Budget-1.2.0.apk\n".toByteArray(Charsets.UTF_8))
        val release = UpdateRelease(
            versionTag = "v1.2.0", version = "1.2.0", title = "Бюджет 1.2.0",
            notes = "", htmlUrl = "", apkUrl = "$baseUrl/bad.apk", apkName = "Budget-1.2.0.apk",
            apkSize = payload.size.toLong(), checksumUrl = "$baseUrl/bad.apk.sha256"
        )
        val error = runCatching { UpdateRepository().downloadUpdate(release, tempDir) }.exceptionOrNull()
        assertTrue(error is UpdateException)
        assertTrue(error!!.message!!.contains("Контрольная сумма"))
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }
}

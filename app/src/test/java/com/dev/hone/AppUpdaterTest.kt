package com.dev.hone

import com.dev.hone.data.updater.AppChangelog
import com.dev.hone.data.updater.AppUpdater
import com.dev.hone.data.updater.PushManager
import com.dev.hone.data.updater.UpdateChannel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

class AppUpdaterTest {

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun streamAndVerifyApk_happyPathAndIndeterminateProgress() {
        val dir = Files.createTempDirectory("hone-upd-ok").toFile()
        try {
            val payload = "hello-hone-apk-bytes".repeat(1200).toByteArray()
            val expected = sha256Hex(payload)
            val part = File(dir, "hone-update-1.part")
            val finalFile = File(dir, AppUpdater.APK_FILE_NAME)
            val progressEvents = mutableListOf<Int>()

            val res = AppUpdater.streamAndVerifyApk(
                input = ByteArrayInputStream(payload),
                partFile = part,
                finalFile = finalFile,
                expectedSha256 = expected,
                declaredLen = -1L,
                onProgress = { progressEvents += it },
                isCancelled = { false },
            )
            assertTrue(res.isSuccess)
            assertTrue(finalFile.isFile)
            assertFalse(part.exists())
            assertEquals(-1, progressEvents.first())
            assertEquals(100, progressEvents.last())
            assertEquals(payload.size.toLong(), finalFile.length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun streamAndVerifyApk_mismatchCapAndCancelPreservePriorApk() {
        val dir = Files.createTempDirectory("hone-upd-fail").toFile()
        try {
            val finalFile = File(dir, AppUpdater.APK_FILE_NAME).apply { writeText("previous-good-apk") }
            val mismatchPart = File(dir, "hone-update-mismatch.part")
            val badRes = AppUpdater.streamAndVerifyApk(
                input = ByteArrayInputStream("corrupt".toByteArray()),
                partFile = mismatchPart,
                finalFile = finalFile,
                expectedSha256 = "0".repeat(64),
                declaredLen = 7L,
                onProgress = {},
                isCancelled = { false },
            )
            assertTrue(badRes.isFailure)
            assertFalse(mismatchPart.exists())
            assertEquals("previous-good-apk", finalFile.readText())

            val declaredCapPart = File(dir, "hone-update-cap.part")
            val declaredCapRes = AppUpdater.streamAndVerifyApk(
                input = ByteArrayInputStream(ByteArray(0)),
                partFile = declaredCapPart,
                finalFile = finalFile,
                expectedSha256 = "0".repeat(64),
                declaredLen = AppUpdater.MAX_APK_BYTES + 1L,
                onProgress = {},
                isCancelled = { false },
            )
            assertTrue(declaredCapRes.isFailure)
            assertFalse(declaredCapPart.exists())

            val streamingOverCap = object : InputStream() {
                var remaining = AppUpdater.MAX_APK_BYTES + 1024L
                override fun read(): Int = if (remaining-- > 0L) 1 else -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (remaining <= 0L) return -1
                    val n = minOf(len.toLong(), remaining).toInt()
                    remaining -= n
                    return n
                }
            }
            val streamCapPart = File(dir, "hone-update-streamcap.part")
            val streamCapRes = AppUpdater.streamAndVerifyApk(
                input = streamingOverCap,
                partFile = streamCapPart,
                finalFile = finalFile,
                expectedSha256 = "0".repeat(64),
                declaredLen = -1L,
                onProgress = {},
                isCancelled = { false },
            )
            assertTrue(streamCapRes.isFailure)
            assertTrue(streamCapRes.exceptionOrNull()?.message?.contains("50 MiB") == true)
            assertFalse(streamCapPart.exists())
            assertEquals("previous-good-apk", finalFile.readText())

            val cancelPart = File(dir, "hone-update-cancel.part")
            var threwCancel = false
            try {
                AppUpdater.streamAndVerifyApk(
                    input = ByteArrayInputStream("abc".toByteArray()),
                    partFile = cancelPart,
                    finalFile = finalFile,
                    expectedSha256 = sha256Hex("abc".toByteArray()),
                    declaredLen = 3L,
                    onProgress = {},
                    isCancelled = { true },
                )
            } catch (_: CancellationException) {
                threwCancel = true
            }
            assertTrue(threwCancel)
            assertFalse(cancelPart.exists())
            assertEquals("previous-good-apk", finalFile.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cleanupStaleUpdatesDirRemovesPartsAndOptionalApk() {
        val dir = Files.createTempDirectory("hone-upd-clean").toFile()
        try {
            val part = File(dir, "hone-update-123.part").apply { writeText("partial") }
            val apk = File(dir, AppUpdater.APK_FILE_NAME).apply { writeText("apk") }
            val unrelated = File(dir, "notes.txt").apply { writeText("keep") }

            AppUpdater.cleanupStaleUpdatesDir(dir, deleteVerifiedApk = false)
            assertFalse(part.exists())
            assertTrue(apk.exists())
            assertTrue(unrelated.exists())

            AppUpdater.cleanupStaleUpdatesDir(dir, deleteVerifiedApk = true)
            assertFalse(apk.exists())
            assertTrue(unrelated.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun openValidatedConnectionHandlesRedirects404ErrorsAndCleanup() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val base = "http://127.0.0.1:$port"
        server.createContext("/ok") { ex ->
            val body = "ok".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/redir-ok") { ex ->
            ex.responseHeaders.add("Location", "$base/ok")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.createContext("/redir-evil") { ex ->
            ex.responseHeaders.add("Location", "http://blocked.invalid/evil.apk")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.createContext("/missing") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.createContext("/boom") { ex ->
            ex.sendResponseHeaders(500, -1)
            ex.close()
        }
        server.start()
        try {
            val localOnly = { url: String, _: Boolean, _: Boolean -> url.startsWith(base) }
            val ref = AtomicReference<HttpURLConnection?>(null)

            val okConn = AppUpdater.openValidatedConnection("$base/redir-ok", isApi = false, ref, urlValidator = localOnly)
            assertEquals("ok", okConn!!.inputStream.bufferedReader().readText())
            okConn.disconnect()
            ref.set(null)

            var blocked = false
            try {
                AppUpdater.openValidatedConnection("$base/redir-evil", isApi = false, ref, urlValidator = localOnly)
            } catch (_: SecurityException) {
                blocked = true
            }
            assertTrue(blocked)
            assertNull(ref.get())

            assertNull(AppUpdater.openValidatedConnection("$base/missing", isApi = true, ref, urlValidator = localOnly))
            assertNull(ref.get())

            var got500 = false
            try {
                AppUpdater.openValidatedConnection("$base/boom", isApi = true, ref, urlValidator = localOnly)
            } catch (e: IllegalStateException) {
                got500 = e.message?.contains("500") == true
            }
            assertTrue(got500)
            assertNull(ref.get())

            // Use closed port to verify responseCode failure clears activeConnRef.
            val deadPort = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).let {
                val p = it.address.port
                it.stop(0)
                p
            }
            var ioFailed = false
            try {
                AppUpdater.openValidatedConnection(
                    "http://127.0.0.1:$deadPort/fail",
                    isApi = true,
                    ref,
                    urlValidator = { url, _, _ -> url.startsWith("http://127.0.0.1:$deadPort") },
                )
            } catch (_: IOException) {
                ioFailed = true
            }
            assertTrue(ioFailed)
            assertNull(ref.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun appChangelogEntriesAreValidAndStrictlyDescending() {
        val releases = AppChangelog.releases
        assertTrue(releases.isNotEmpty())
        val parsed = releases.map { rel ->
            assertTrue("Expected changes for ${rel.version}", rel.changes.isNotEmpty())
            assertTrue("Expected ISO date for ${rel.version}", Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rel.date))
            AppUpdater.parseVersion(rel.version) ?: error("Invalid changelog version: ${rel.version}")
        }
        for (i in 0 until parsed.lastIndex) {
            assertTrue(
                "Changelog must be ordered newest first: ${releases[i].version} vs ${releases[i + 1].version}",
                parsed[i] > parsed[i + 1],
            )
        }
    }

    @Test
    fun pushManagerTopicsPayloadAndDeliveryFilters() {
        assertEquals(setOf(PushManager.TOPIC_APP_STABLE), PushManager.fcmAppTopics(UpdateChannel.STABLE))
        assertEquals(
            setOf(PushManager.TOPIC_APP_STABLE, PushManager.TOPIC_APP_CI),
            PushManager.fcmAppTopics(UpdateChannel.CI),
        )

        assertNull(PushManager.parsePushPayloadMap(emptyMap()))
        assertNull(PushManager.parsePushPayloadMap(mapOf("type" to "app_update")))

        val ciMsg = PushManager.parsePushPayloadMap(
            mapOf(
                "type" to "APP_UPDATE",
                "repo" to "tekocheng/hone",
                "tag" to "v1.0.4-ci.2.abcdef0",
                "title" to "Hone update: v1.0.4-ci.2.abcdef0 (CI pre-release)",
                "body" to "Ready to install.",
            ),
        )
        assertTrue(ciMsg != null)
        assertEquals("app_update", ciMsg!!.type)
        assertTrue(ciMsg.prerelease)

        assertTrue(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4",
                isPrerelease = false,
                notifiedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4-ci.1.1234567",
                isPrerelease = true,
                notifiedTag = null,
            ),
        )
        assertTrue(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.CI,
                currentVersion = "1.0.4-ci.1.1234567",
                tag = "v1.0.4-ci.2.abcdef0",
                isPrerelease = true,
                notifiedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.CI,
                currentVersion = "1.0.4",
                tag = "v1.0.4-ci.9.abcdef0",
                isPrerelease = true,
                notifiedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4",
                isPrerelease = false,
                notifiedTag = "v1.0.4",
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4",
                isPrerelease = false,
                notifiedTag = null,
                repo = "tekocheng/bootkit",
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = false,
                autoCheckUpdates = true,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4",
                isPrerelease = false,
                notifiedTag = null,
            ),
        )
        assertFalse(
            PushManager.shouldDeliverPush(
                type = "app_update",
                setupCompleted = true,
                autoCheckUpdates = false,
                channel = UpdateChannel.STABLE,
                currentVersion = "1.0.3",
                tag = "v1.0.4",
                isPrerelease = false,
                notifiedTag = null,
            ),
        )
    }
}

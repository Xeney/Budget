@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.damir.budget.ui.dialogs

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.damir.budget.BuildConfig
import com.damir.budget.data.UpdateRelease
import com.damir.budget.data.UpdateRepository
import com.damir.budget.domain.Versioning
import com.damir.budget.ui.components.ProgressLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class UpdatePhase { PROMPT, DOWNLOADING, READY, ERROR }

/**
 * Shows release notes, downloads the APK (checking its SHA-256) and hands it to the
 * system package installer. The signature is verified by Android itself on install.
 */
@Composable
fun UpdateDialog(
    release: UpdateRelease,
    currentVersion: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { UpdateRepository() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var phase by remember { mutableStateOf(UpdatePhase.PROMPT) }
    var downloaded by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(0L) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var apkFile by remember { mutableStateOf<File?>(null) }
    var permissionNeeded by remember { mutableStateOf(false) }

    fun startDownload() {
        if (phase == UpdatePhase.DOWNLOADING) return
        phase = UpdatePhase.DOWNLOADING
        downloaded = 0L
        totalBytes = release.apkSize
        errorMessage = null
        permissionNeeded = false
        apkFile = null
        scope.launch {
            val result = runCatching {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { if (it.isFile) it.delete() }
                repository.downloadUpdate(release, dir) { done, total ->
                    mainHandler.post {
                        downloaded = done
                        totalBytes = total
                    }
                }
            }
            result.onSuccess { file ->
                val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info?.longVersionCode ?: 0L
                } else {
                    @Suppress("DEPRECATION")
                    (info?.versionCode?.toLong() ?: 0L)
                }
                when {
                    info == null || info.packageName != context.packageName -> {
                        file.delete()
                        errorMessage = if (info?.packageName != null && info.packageName != context.packageName) {
                            "Файл обновления относится к другому приложению."
                        } else {
                            "Не удалось проверить файл обновления."
                        }
                        phase = UpdatePhase.ERROR
                    }
                    archiveCode <= BuildConfig.VERSION_CODE.toLong() -> {
                        file.delete()
                        errorMessage = "Файл обновления не новее установленной версии."
                        phase = UpdatePhase.ERROR
                    }
                    else -> {
                        apkFile = file
                        phase = UpdatePhase.READY
                    }
                }
            }.onFailure { error ->
                errorMessage = error.message ?: "Не удалось скачать обновление."
                phase = UpdatePhase.ERROR
            }
        }
    }

    fun installOrRequestPermission() {
        val file = apkFile ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            permissionNeeded = true
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure {
                errorMessage = "Не удалось открыть настройки разрешений."
                phase = UpdatePhase.ERROR
            }
            return
        }
        permissionNeeded = false
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("apk", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            errorMessage = "Не удалось открыть системный установщик."
            phase = UpdatePhase.ERROR
        }
    }

    AlertDialog(
        onDismissRequest = { if (phase != UpdatePhase.DOWNLOADING) onDismiss() },
        title = { Text("Доступно обновление ${release.version}") },
        text = {
            Column {
                Text(
                    "Установлена версия $currentVersion · новая версия ${release.version}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))

                when (phase) {
                    UpdatePhase.PROMPT -> {
                        val notes = Versioning.releaseNotes(release.notes).ifBlank { "Описание изменений не указано." }
                        Text(
                            notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Приложение скачает APK с GitHub, проверит контрольную сумму SHA-256 и откроет системный установщик. Данные и настройки сохранятся.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    UpdatePhase.DOWNLOADING -> {
                        val fraction = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                        val percent = (fraction * 100f).toInt()
                        Spacer(Modifier.height(4.dp))
                        ProgressLine(progress = fraction)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (totalBytes > 0L && downloaded >= totalBytes) {
                                "Проверяем контрольную сумму…"
                            } else if (totalBytes > 0L) {
                                "Скачивание… $percent%"
                            } else {
                                "Скачивание…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Не закрывайте окно, пока идёт загрузка.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    UpdatePhase.READY -> {
                        Text(
                            "Файл скачан и проверен (SHA-256).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Нажмите «Установить обновление» и подтвердите установку в системном окне. Приложение закроется — это нормально. Все данные и настройки сохранятся.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (permissionNeeded) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Нужно разрешить установку из этого приложения: включите переключатель в открывшихся настройках телефона, вернитесь сюда и нажмите «Установить обновление» ещё раз.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    UpdatePhase.ERROR -> {
                        Text(
                            errorMessage ?: "Не удалось скачать обновление.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Можно повторить попытку или скачать APK вручную со страницы релиза на GitHub.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (phase) {
                UpdatePhase.PROMPT -> TextButton(onClick = { startDownload() }) { Text("Скачать и обновить") }
                UpdatePhase.DOWNLOADING -> Unit
                UpdatePhase.READY -> TextButton(onClick = { installOrRequestPermission() }) { Text("Установить обновление") }
                UpdatePhase.ERROR -> TextButton(onClick = { startDownload() }) { Text("Повторить") }
            }
        },
        dismissButton = {
            if (phase != UpdatePhase.DOWNLOADING) {
                TextButton(onClick = onDismiss) { Text(if (phase == UpdatePhase.PROMPT) "Позже" else "Закрыть") }
            }
        }
    )
}

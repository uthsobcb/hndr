package dev.uthsob.hndr.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import dev.uthsob.hndr.core.common.Reminder
import dev.uthsob.hndr.data.repository.BackupCodec
import dev.uthsob.hndr.data.repository.InvalidBackupException
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.domain.model.Settings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: SettingsRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun update(transform: (Settings) -> Settings) = viewModelScope.launch { repo.update(transform) }

    fun setReminder(enabled: Boolean, hour: Int) = viewModelScope.launch {
        repo.update { it.copy(reminderEnabled = enabled, reminderHour = hour) }
        Reminder.schedule(context, enabled, hour)
    }

    fun exportJson(uri: Uri) = io("Library exported", "Couldn't write the export file.") {
        val json = BackupCodec.encode(library.exportBackup())
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
    }

    fun exportLinks(uri: Uri) = io("Links exported", "Couldn't write the export file.") {
        val text = library.exportLinks()
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
    }

    fun import(uri: Uri) = viewModelScope.launch {
        val message = try {
            val raw = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    val bytes = input.readNBytesCompat(BackupCodec.MAX_BYTES + 1)
                    if (bytes.size > BackupCodec.MAX_BYTES) throw InvalidBackupException("This file is too large to be a HNDR backup.")
                    String(bytes, Charsets.UTF_8)
                }
            }
            val backup = withContext(Dispatchers.Default) { BackupCodec.decode(raw) }
            val added = library.importBackup(backup)
            "Imported ${backup.stories.size} stories ($added new)"
        } catch (e: InvalidBackupException) {
            e.message!!
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            "Import failed. Your existing library wasn't changed."
        }
        _messages.send(message)
    }

    fun clearDismissed() = io("Dismissed stories cleared", null) { library.clearDismissed() }
    fun clearHistory() = io("Reading history cleared", null) { library.clearReadingHistory() }
    fun clearCache() = io("Cache cleared", null) {
        library.clearCache()
        context.imageLoader.memoryCache?.clear()
        context.imageLoader.diskCache?.clear()
    }
    fun resetAll() = io("All HNDR data was reset", null) {
        library.resetAll()
        repo.reset()
        Reminder.schedule(context, enabled = false, hour = 0)
        repo.update { it.copy(onboardingDone = true) }
    }

    private fun io(success: String, failure: String?, block: suspend () -> Unit) = viewModelScope.launch {
        val msg = try {
            withContext(Dispatchers.IO) { block() }; success
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            failure ?: "That didn't work. Please try again."
        }
        _messages.send(msg)
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

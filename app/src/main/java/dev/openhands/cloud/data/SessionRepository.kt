package dev.openhands.cloud.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SessionRepository(
    private val store: SecureSnapshotStore,
    private val scope: CoroutineScope,
) {
    private val writeQueue = Channel<WriteOperation>(Channel.CONFLATED)
    private val mutex = Mutex()
    private val _last = MutableStateFlow<SessionSnapshot?>(null)
    val last: StateFlow<SessionSnapshot?> = _last.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            for (operation in writeQueue) {
                mutex.withLock {
                    when (operation) {
                        is WriteOperation.Save -> store.write(operation.snapshot.toJson())
                        WriteOperation.Clear -> store.delete()
                    }
                }
            }
        }
    }

    suspend fun load(): SessionSnapshot? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val snapshot = store.read()?.let(SessionSnapshot::fromJson)
            _last.value = snapshot
            snapshot
        }
    }

    fun saveAsync(snapshot: SessionSnapshot) {
        _last.value = snapshot
        writeQueue.trySend(WriteOperation.Save(snapshot))
    }

    suspend fun clear() {
        _last.value = null
        writeQueue.trySend(WriteOperation.Clear)
        withContext(Dispatchers.IO) {
            mutex.withLock { store.delete() }
        }
    }

    private sealed interface WriteOperation {
        data class Save(val snapshot: SessionSnapshot) : WriteOperation
        data object Clear : WriteOperation
    }
}

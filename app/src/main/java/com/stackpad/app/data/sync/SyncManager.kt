package com.stackpad.app.data.sync

import android.content.Context
import com.stackpad.app.data.NoteRepository
import com.stackpad.app.data.db.PairedDeviceDao
import com.stackpad.app.data.db.PairedDeviceEntity
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.prefs.SyncIdentity
import com.stackpad.app.domain.sync.PairingPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.net.ssl.SSLException

/** Pairs with a desktop and syncs with it. Only one sync runs at a time. */
class SyncManager(
    private val context: Context,
    private val repository: NoteRepository,
    private val media: MediaStorage,
    private val identity: SyncIdentity,
    private val devices: PairedDeviceDao,
) {
    private val lock = Mutex()

    /** First connection after scanning the QR code. The desktop is remembered only if it succeeds. */
    suspend fun pair(payload: PairingPayload): SyncOutcome = lock.withLock {
        val outcome = connectAndRun(payload.addresses, payload.port, payload.fingerprint, payload.token, payload.deviceId, null)
        devices.upsert(
            PairedDeviceEntity(
                deviceId = payload.deviceId,
                name = payload.deviceName,
                fingerprint = payload.fingerprint,
                pairedAt = System.currentTimeMillis(),
                lastSyncAt = outcome.finishedAt,
                addresses = payload.addresses.joinToString("\n"),
                port = payload.port,
            ),
        )
        outcome
    }

    /** Syncs with a desktop paired before, at the address it was last reached at. */
    suspend fun syncNow(device: PairedDeviceEntity): SyncOutcome = lock.withLock {
        val addresses = device.addresses.lines().filter { it.isNotBlank() }
        if (addresses.isEmpty() || device.port == 0) {
            throw SyncException(SyncException.Kind.NETWORK, "no address is known for this computer; scan its QR code again")
        }
        val outcome = connectAndRun(addresses, device.port, device.fingerprint, null, device.deviceId, device.lastSyncAt)
        devices.setLastSync(device.deviceId, outcome.finishedAt)
        outcome
    }

    private suspend fun connectAndRun(
        addresses: List<String>,
        port: Int,
        fingerprint: String,
        token: String?,
        expectPeer: String,
        lastSyncAt: Long?,
    ): SyncOutcome = withContext(Dispatchers.IO) {
        val own = DeviceCertificate.loadOrCreate(File(context.filesDir, "sync"))
        var failure: Exception? = null
        for (address in addresses) {
            val socket = try {
                PinnedTls.connect(address, port, own, fingerprint)
            } catch (e: SSLException) {
                failure = SyncException(SyncException.Kind.CERTIFICATE, "the computer's certificate does not match the paired one", e)
                continue
            } catch (e: IOException) {
                failure = SyncException(SyncException.Kind.NETWORK, e.message ?: "cannot connect", e)
                continue
            }
            socket.use {
                val session = SyncSession(repository, media, identity.deviceId(), identity.deviceName(), context.cacheDir)
                try {
                    return@withContext session.run(it.inputStream, it.outputStream, token, expectPeer, lastSyncAt)
                } catch (e: SSLException) {
                    throw SyncException(SyncException.Kind.CERTIFICATE, "the secure connection was refused", e)
                } catch (e: IOException) {
                    throw SyncException(SyncException.Kind.NETWORK, e.message ?: "connection lost", e)
                }
            }
        }
        throw failure ?: SyncException(SyncException.Kind.NETWORK, "no address to connect to")
    }

    suspend fun forget(deviceId: String) = devices.delete(deviceId)
}

package com.stackpad.app.data.sync

import com.stackpad.app.data.NoteRepository
import com.stackpad.app.data.backup.BackupFolder
import com.stackpad.app.data.backup.BackupNote
import com.stackpad.app.data.backup.backupJson
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.mediaFileNames
import com.stackpad.app.domain.backup.BackupRules
import com.stackpad.app.domain.sync.ClockSkew
import com.stackpad.app.domain.sync.Framing
import com.stackpad.app.domain.sync.SyncAction
import com.stackpad.app.domain.sync.SyncContext
import com.stackpad.app.domain.sync.SyncEntry
import com.stackpad.app.domain.sync.SyncPlanner
import com.stackpad.app.domain.sync.TombstoneKind
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Why a sync stopped. [message] comes from the desktop app for [Kind.PEER]. */
class SyncException(val kind: Kind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Kind { NETWORK, CERTIFICATE, REFUSED, PEER, PROTOCOL }
}

data class SyncOutcome(
    val peerDeviceId: String,
    val peerName: String,
    val received: Int,
    val sent: Int,
    val deletedHere: Int,
    val finishedAt: Long,
)

/**
 * One sync as the device that connected, following the desktop app's session: Hello, the
 * desktop's manifest, our plan, content both ways, missing pictures and recordings both ways,
 * Done. Everything is applied only after all media has arrived, so a stopped sync changes nothing
 * and can be run again.
 */
class SyncSession(
    private val repository: NoteRepository,
    private val media: MediaStorage,
    private val deviceId: String,
    private val deviceName: String,
    private val cacheDir: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private companion object {
        const val PROTOCOL = 1
    }

    private val noteList = ListSerializer(BackupNote.serializer())
    private val folderList = ListSerializer(BackupFolder.serializer())

    private fun send(out: OutputStream, frame: JsonObject) {
        Framing.write(out, frame.toString().toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun receive(input: InputStream): JsonObject {
        val frame = Json.parseToJsonElement(String(Framing.read(input), Charsets.UTF_8)).jsonObject
        if (frame.str("type") == "failure") throw SyncException(SyncException.Kind.PEER, frame.str("reason") ?: "")
        return frame
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.expect(type: String): JsonObject {
        if (str("type") != type) throw SyncException(SyncException.Kind.PROTOCOL, "expected $type")
        return this
    }

    private fun refuse(out: OutputStream, reason: String): SyncException {
        runCatching { send(out, buildJsonObject { put("type", "failure"); put("reason", reason) }) }
        return SyncException(SyncException.Kind.REFUSED, reason)
    }

    private fun strings(list: List<String>): JsonArray = buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }

    private fun names(frame: JsonObject): List<String> = frame["names"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()

    private fun entries(frame: JsonObject): List<SyncEntry> = frame["entries"]!!.jsonArray.mapNotNull { element ->
        val e = element.jsonObject
        val kind = TombstoneKind.entries.firstOrNull { it.wire == e.str("kind") } ?: return@mapNotNull null
        SyncEntry(kind, e.str("id")!!, e["updatedAt"]!!.jsonPrimitive.longOrNull!!, e["deleted"]!!.jsonPrimitive.booleanOrNull!!)
    }

    private class Content(val notes: List<BackupNote>, val folders: List<BackupFolder>)

    private fun missingMedia(notes: List<BackupNote>): List<String> =
        notes.flatMap { note -> note.blocks.flatMap { it.mediaFileNames() } }
            .filter { BackupRules.isSafeMediaName(it) && !media.exists(it) }
            .distinct()

    private fun sendMedia(out: OutputStream, wanted: List<String>) {
        val files = wanted.filter { BackupRules.isSafeMediaName(it) }.mapNotNull { name ->
            val bytes = media.open(name)?.use { it.readBytes() }
            if (bytes == null || bytes.size > Framing.MAX_FRAME) null else name to bytes
        }
        send(out, buildJsonObject { put("type", "mediaFiles"); put("names", strings(files.map { it.first })) })
        files.forEach { Framing.write(out, it.second) }
        out.flush()
    }

    private fun receiveMedia(input: InputStream, requested: List<String>) {
        val frame = receive(input).expect("mediaFiles")
        for (name in names(frame)) {
            val bytes = Framing.read(input)
            if (name in requested && BackupRules.isSafeMediaName(name) && !media.exists(name)) {
                val temp = File.createTempFile("sync", ".tmp", cacheDir)
                try {
                    temp.writeBytes(bytes)
                    media.install(name, temp)
                } finally {
                    temp.delete()
                }
            }
        }
    }

    /** Runs the sync over an open connection. [pairingToken] is set only the first time. */
    suspend fun run(
        input: InputStream,
        out: OutputStream,
        pairingToken: String?,
        expectPeer: String?,
        lastSyncAt: Long?,
    ): SyncOutcome {
        if (pairingToken != null) {
            send(out, buildJsonObject { put("type", "pair"); put("token", pairingToken); put("deviceId", deviceId); put("deviceName", deviceName) })
            receive(input).expect("paired")
        }
        val sentAt = now()
        send(out, buildJsonObject {
            put("type", "hello"); put("protocol", PROTOCOL); put("deviceId", deviceId); put("deviceName", deviceName); put("now", sentAt)
        })
        val hello = receive(input).expect("hello")
        val receivedAt = now()
        if (hello["protocol"]?.jsonPrimitive?.longOrNull != PROTOCOL.toLong()) {
            throw refuse(out, "the two apps use different sync versions; update both")
        }
        val peerId = hello.str("deviceId") ?: throw SyncException(SyncException.Kind.PROTOCOL, "no device id")
        if (expectPeer != null && expectPeer != peerId) throw refuse(out, "this is not the device that was paired")
        val offset = ClockSkew.offset(sentAt, hello["now"]!!.jsonPrimitive.longOrNull!!, receivedAt)
        if (!ClockSkew.isAcceptable(offset)) {
            throw refuse(out, "the clocks of the two devices differ by more than 5 minutes; set the time automatically on both")
        }

        val peerEntries = entries(receive(input).expect("manifest"))
        val local = repository.syncEntries()
        val steps = SyncPlanner.plan(local, peerEntries, SyncContext(lastSyncAt, offset, deviceId, peerId))
        fun deletedAt(list: List<SyncEntry>, kind: TombstoneKind, id: String) =
            list.firstOrNull { it.kind == kind && it.id == id && it.deleted }?.updatedAt ?: 0L

        val wantNotes = mutableListOf<String>()
        val wantFolders = mutableListOf<String>()
        val pushNotes = mutableListOf<String>()
        val pushFolders = mutableListOf<String>()
        val bothChanged = mutableListOf<String>()
        val keepHere = mutableSetOf<String>()
        val deleteThere = mutableListOf<Triple<TombstoneKind, String, Long>>()
        val deleteHere = mutableListOf<Triple<TombstoneKind, String, Long>>()
        for (step in steps) {
            when (step.action) {
                SyncAction.PULL -> if (step.kind == TombstoneKind.NOTE) {
                    wantNotes += step.id
                    if (step.keepLocalVersion) keepHere += step.id
                } else wantFolders += step.id
                SyncAction.PUSH -> if (step.kind == TombstoneKind.NOTE) {
                    pushNotes += step.id
                    if (step.keepLocalVersion) bothChanged += step.id
                } else pushFolders += step.id
                SyncAction.DELETE_PEER -> deleteThere += Triple(step.kind, step.id, deletedAt(local, step.kind, step.id))
                SyncAction.DELETE_LOCAL -> deleteHere += Triple(step.kind, step.id, deletedAt(peerEntries, step.kind, step.id))
            }
        }

        send(out, buildJsonObject { put("type", "plan"); put("notes", strings(wantNotes)); put("folders", strings(wantFolders)) })
        val content = receive(input).expect("content")
        val incoming = Content(
            backupJson.decodeFromJsonElement(noteList, content["notes"] ?: JsonArray(emptyList())),
            backupJson.decodeFromJsonElement(folderList, content["folders"] ?: JsonArray(emptyList())),
        )

        val outNotes = repository.notesForSync(pushNotes)
        val outFolders = repository.foldersForSync(pushFolders)
        val payload = buildJsonObject {
            put("notes", backupJson.encodeToJsonElement(noteList, outNotes))
            put("folders", backupJson.encodeToJsonElement(folderList, outFolders))
            put("deletions", buildJsonArray {
                deleteThere.forEach { (kind, id, at) ->
                    add(buildJsonObject { put("kind", kind.wire); put("id", id); put("deletedAt", at) })
                }
            })
        }
        send(out, buildJsonObject { put("type", "push"); put("payload", payload); put("bothChanged", strings(bothChanged)) })

        val needed = missingMedia(incoming.notes)
        send(out, buildJsonObject { put("type", "mediaWant"); put("names", strings(needed)) })
        receiveMedia(input, needed)
        val wanted = names(receive(input).expect("mediaWant"))
        sendMedia(out, wanted)

        send(out, buildJsonObject { put("type", "done") })
        receive(input).expect("done")

        incoming.folders.forEach { repository.applyPulledFolder(it) }
        incoming.notes.forEach { repository.applyPulledNote(it, it.id in keepHere) }
        deleteHere.forEach { (kind, id, at) -> repository.applyDeletion(kind, id, at) }
        return SyncOutcome(
            peerDeviceId = peerId,
            peerName = hello.str("deviceName") ?: "",
            received = incoming.notes.size + incoming.folders.size,
            sent = outNotes.size + outFolders.size,
            deletedHere = deleteHere.size,
            finishedAt = now(),
        )
    }
}

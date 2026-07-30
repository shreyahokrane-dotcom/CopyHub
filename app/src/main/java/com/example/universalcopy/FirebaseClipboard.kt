package com.example.universalcopy

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

data class RemoteClip(
    val id: String,
    val text: String,
    val device: String,
    val createdAt: Timestamp?
)

data class ConnectedDevice(
    val id: String,
    val name: String,
    val online: Boolean
)

class FirebaseClipboard(private val context: Context) {
    private var listener: ListenerRegistration? = null
    private var devicesListener: ListenerRegistration? = null
    private var connectedRoom: String? = null
    private var connectedUserId: String? = null

    val isConfigured: Boolean
        get() = FirebaseApp.getApps(context).isNotEmpty()

    fun connect(
        roomCode: String,
        onClips: (List<RemoteClip>) -> Unit,
        onDevices: (List<ConnectedDevice>) -> Unit,
        onError: (String) -> Unit
    ) {
        close()
        if (!isConfigured) {
            onError("Add app/google-services.json to connect Firebase")
            return
        }
        val auth = FirebaseAuth.getInstance()
        val ready: () -> Unit = {
            val database = FirebaseFirestore.getInstance()
            val userId = auth.currentUser!!.uid
            connectedRoom = roomCode
            connectedUserId = userId
            database.collection("rooms").document(roomCode).collection("devices").document(userId)
                .set(mapOf("name" to android.os.Build.MODEL, "online" to true, "lastSeen" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                .addOnFailureListener { onError(it.localizedMessage ?: "Could not register device") }

            devicesListener = database.collection("rooms").document(roomCode).collection("devices")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) onError(error.localizedMessage ?: "Device sync failed")
                    else onDevices(snapshot?.documents.orEmpty().map { document ->
                        ConnectedDevice(document.id, document.getString("name") ?: "Android device", document.getBoolean("online") == true)
                    })
                }

            listener = database
                .collection("rooms").document(roomCode).collection("clips")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) onError(error.localizedMessage ?: "Sync failed")
                    else onClips(snapshot?.documents.orEmpty().mapNotNull { document ->
                        val text = document.getString("text") ?: return@mapNotNull null
                        RemoteClip(document.id, text, document.getString("device") ?: "Another device", document.getTimestamp("createdAt"))
                    })
                }
        }
        if (auth.currentUser != null) ready()
        else auth.signInAnonymously().addOnSuccessListener { ready() }.addOnFailureListener {
            onError(it.localizedMessage ?: "Could not sign in")
        }
    }

    fun send(roomCode: String, text: String, onResult: (String?) -> Unit) {
        if (!isConfigured) {
            onResult("Firebase is not configured")
            return
        }
        val data = hashMapOf(
            "text" to text,
            "device" to android.os.Build.MODEL,
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "senderId" to FirebaseAuth.getInstance().currentUser?.uid
        )
        FirebaseFirestore.getInstance().collection("rooms").document(roomCode)
            .collection("clips").add(data)
            .addOnSuccessListener { onResult(null) }
            .addOnFailureListener { onResult(it.localizedMessage ?: "Send failed") }
    }

    fun clearClips(roomCode: String, onResult: (String?) -> Unit) {
        if (!isConfigured) {
            onResult("Firebase is not configured")
            return
        }
        val database = FirebaseFirestore.getInstance()
        val clips = database.collection("rooms").document(roomCode).collection("clips")
        clips.get().addOnSuccessListener { snapshot ->
            if (snapshot.isEmpty) onResult(null)
            else {
                val batch = database.batch()
                snapshot.documents.forEach { batch.delete(it.reference) }
                batch.commit().addOnSuccessListener { onResult(null) }
                    .addOnFailureListener { onResult(it.localizedMessage ?: "Could not clear clips") }
            }
        }.addOnFailureListener { onResult(it.localizedMessage ?: "Could not load clips") }
    }

    fun close() {
        listener?.remove()
        devicesListener?.remove()
        listener = null
        devicesListener = null
        val room = connectedRoom
        val userId = connectedUserId
        if (isConfigured && room != null && userId != null) {
            FirebaseFirestore.getInstance().collection("rooms").document(room).collection("devices").document(userId)
                .update("online", false, "lastSeen", com.google.firebase.firestore.FieldValue.serverTimestamp())
        }
        connectedRoom = null
        connectedUserId = null
    }
}

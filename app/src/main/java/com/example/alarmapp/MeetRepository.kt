package com.example.alarmapp

import android.content.Context
import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.osmdroid.util.GeoPoint
import kotlin.random.Random

data class RoomInfo(
    val roomCode: String,
    val name: String,
    val destLat: Double,
    val destLon: Double,
    val memberCount: Int,
    val status: String,
    val isHost: Boolean,
    val isParticipating: Boolean,
    val createdAt: Long
)

data class MeetMember(
    val id: String,
    val name: String,
    val location: GeoPoint,
    val color: Int,
    val path: List<GeoPoint> = emptyList(),
    val isParticipating: Boolean = true
)

class MeetRepository(private val context: Context) {
    private val database = FirebaseDatabase.getInstance().reference
    private val TAG = "MeetRepository"
    
    // Retrieve or generate a persistent ID for this app installation
    private val prefs = context.getSharedPreferences("meet_prefs", Context.MODE_PRIVATE)
    private val sessionId: String

    init {
        val existingId = prefs.getString("session_id", null)
        if (existingId != null) {
            sessionId = existingId
        } else {
            sessionId = java.util.UUID.randomUUID().toString()
            prefs.edit().putString("session_id", sessionId).apply()
        }
    }

    // Colors to assign to members
    private val colors = listOf(
        0xFF00E5FF.toInt(), 0xFFFF4081.toInt(), 0xFFFFC107.toInt(), 
        0xFF4CAF50.toInt(), 0xFF9C27B0.toInt(), 0xFFFF5722.toInt()
    )

    fun getCurrentUserId(): String? {
        return getUserId()
    }

    fun getUserId(): String {
        return prefs.getString("uuid", sessionId) ?: sessionId
    }

    fun getActiveRoomCode(): String? {
        return prefs.getString("active_room_code", null)
    }

    fun setActiveRoomCode(roomCode: String?) {
        if (roomCode == null) {
            prefs.edit().remove("active_room_code").apply()
        } else {
            prefs.edit().putString("active_room_code", roomCode).apply()
        }
    }

    fun getParticipatingRooms(): Set<String> {
        return prefs.getStringSet("participating_rooms", emptySet()) ?: emptySet()
    }

    fun setParticipatingRoom(roomCode: String, isParticipating: Boolean) {
        val current = getParticipatingRooms().toMutableSet()
        if (isParticipating) current.add(roomCode) else current.remove(roomCode)
        prefs.edit().putStringSet("participating_rooms", current).apply()
        
        try {
            val intent = android.content.Intent(context, StepCounterService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start StepCounterService", e)
        }
    }

    fun saveUserId(id: String) {
        prefs.edit().putString("uuid", id).apply()
    }

    fun hasProfile(): Boolean {
        return prefs.getString("user_name", null) != null
    }

    fun getUserName(): String {
        return prefs.getString("user_name", "User_${sessionId.take(4)}")!!
    }

    fun setUserName(name: String) {
        prefs.edit().putString("user_name", name).apply()
        // Save to Firebase globally
        database.child("users").child(getUserId()).child("name").setValue(name)
    }

    fun listenForInvites(onInviteReceived: (String) -> Unit) {
        database.child("users").child(getUserId()).child("invites")
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    for (child in snapshot.children) {
                        val roomCode = child.getValue(String::class.java)
                        if (roomCode != null) {
                            onInviteReceived(roomCode)
                            child.ref.removeValue()
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) {}
            })
    }

    fun sendInvite(targetUuid: String, roomCode: String) {
        database.child("users").child(targetUuid).child("invites").push().setValue(roomCode)
    }

    fun fetchUsers(onUsersFetched: (List<Pair<String, String>>) -> Unit) {
        database.child("users").addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val users = mutableListOf<Pair<String, String>>()
                for (child in snapshot.children) {
                    val id = child.key
                    val name = child.child("name").getValue(String::class.java)
                    if (id != null && name != null && id != getUserId()) {
                        users.add(Pair(id, name))
                    }
                }
                // Deduplicate users by nickname ignoring case to hide ghost accounts from previous installs
                val distinctUsers = users.distinctBy { it.second.lowercase() }
                onUsersFetched(distinctUsers)
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    fun signInAnonymously(onComplete: (Boolean) -> Unit) {
        // Bypass Firebase Auth for prototyping
        onComplete(true)
    }

    // Creates a new room and returns the room code
    fun createRoom(name: String, destination: GeoPoint, onComplete: (String?) -> Unit) {
        val hostId = getCurrentUserId() ?: return onComplete(null)
        val roomCode = "MEET-${Random.nextInt(1000, 9999)}"
        
        val roomData = mapOf(
            "name" to name,
            "status" to "ACTIVE",
            "destLat" to destination.latitude,
            "destLon" to destination.longitude,
            "hostId" to hostId,
            "createdAt" to System.currentTimeMillis()
        )
        
        database.child("meets").child(roomCode).setValue(roomData)
            .addOnSuccessListener {
                val memberData = mapOf(
                    "id" to hostId,
                    "name" to getUserName(),
                    "lat" to 0.0,
                    "lon" to 0.0,
                    "color" to colors.random(),
                    "isParticipating" to true
                )
                database.child("meets").child(roomCode).child("members").child(hostId).setValue(memberData)
                setActiveRoomCode(roomCode)
                setParticipatingRoom(roomCode, true)
                onComplete(roomCode)
            }
            .addOnFailureListener {
                onComplete(null)
            }
    }

    // Join a room and return a Flow of all members in that room
    fun joinRoom(roomCode: String): Flow<List<MeetMember>> = callbackFlow {
        val myId = getCurrentUserId() ?: return@callbackFlow
        
        setActiveRoomCode(roomCode)

        val membersRef = database.child("meets").child(roomCode).child("members")
        
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val memberList = mutableListOf<MeetMember>()
                if (!snapshot.hasChild(myId)) {
                    val memberData = mapOf(
                        "id" to myId,
                        "name" to getUserName(),
                        "lat" to 0.0,
                        "lon" to 0.0,
                        "color" to colors.random(),
                        "isParticipating" to true
                    )
                    membersRef.child(myId).setValue(memberData)
                    setParticipatingRoom(roomCode, true)
                }
                for (child in snapshot.children) {
                    try {
                        val id = child.child("id").getValue(String::class.java) ?: continue
                        val name = child.child("name").getValue(String::class.java) ?: "Unknown"
                        val lat = child.child("lat").getValue(Double::class.java) ?: continue
                        val lon = child.child("lon").getValue(Double::class.java) ?: continue
                        val color = child.child("color").getValue(Int::class.java) ?: 0xFF00E5FF.toInt()
                        
                        // Parse path
                        val pathList = mutableListOf<GeoPoint>()
                        child.child("path").children.forEach { pathNode ->
                            val pLat = pathNode.child("lat").getValue(Double::class.java)
                            val pLon = pathNode.child("lon").getValue(Double::class.java)
                            if (pLat != null && pLon != null) {
                                pathList.add(GeoPoint(pLat, pLon))
                            }
                        }

                        val isParticipating = child.child("isParticipating").getValue(Boolean::class.java) ?: true

                        memberList.add(MeetMember(id, name, GeoPoint(lat, lon), color, pathList, isParticipating))
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing member", e)
                    }
                }
                trySend(memberList)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Failed to read members.", error.toException())
            }
        }
        
        membersRef.addValueEventListener(listener)
        
        awaitClose {
            membersRef.removeEventListener(listener)
        }
    }

    // Update own location in a specific room
    fun updateLocation(roomCode: String, location: GeoPoint) {
        val myId = getCurrentUserId() ?: return
        
        val myRef = database.child("meets").child(roomCode).child("members").child(myId)
        
        val myColor = colors.random()
        
        val updates = mapOf(
            "id" to myId,
            "name" to getUserName(),
            "lat" to location.latitude,
            "lon" to location.longitude
        )
        
        // We use updateChildren so we don't overwrite color if it exists
        myRef.updateChildren(updates).addOnSuccessListener {
            // If color doesn't exist, set it
            myRef.child("color").get().addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    myRef.child("color").setValue(colors.random())
                }
            }
            // Add to path history
            val pathUpdates = mapOf(
                "lat" to location.latitude,
                "lon" to location.longitude
            )
            myRef.child("path").push().setValue(pathUpdates)
        }
    }
    
    // Get room destination
    fun getRoomDestination(roomCode: String, onComplete: (GeoPoint?) -> Unit) {
        database.child("meets").child(roomCode).get().addOnSuccessListener { snapshot ->
            if (snapshot.exists()) {
                val lat = snapshot.child("destLat").getValue(Double::class.java)
                val lon = snapshot.child("destLon").getValue(Double::class.java)
                if (lat != null && lon != null) {
                    onComplete(GeoPoint(lat, lon))
                    return@addOnSuccessListener
                }
            }
            onComplete(null)
        }.addOnFailureListener {
            onComplete(null)
        }
    }

    // Check if current user is the host
    fun isHost(roomCode: String, onComplete: (Boolean) -> Unit) {
        val myId = getCurrentUserId() ?: return onComplete(false)
        database.child("meets").child(roomCode).child("hostId").get().addOnSuccessListener { snapshot ->
            val hostId = snapshot.getValue(String::class.java)
            onComplete(myId == hostId)
        }.addOnFailureListener {
            onComplete(false)
        }
    }

    // Update destination (host only)
    fun updateDestination(roomCode: String, destination: GeoPoint) {
        val updates = mapOf(
            "destLat" to destination.latitude,
            "destLon" to destination.longitude
        )
        database.child("meets").child(roomCode).updateChildren(updates)
    }

    // Delete room (host: entirely, member: just leave)
    fun deleteRoom(roomCode: String) {
        val myId = getCurrentUserId() ?: return
        database.child("meets").child(roomCode).child("hostId").get().addOnSuccessListener { snapshot ->
            val hostId = snapshot.getValue(String::class.java)
            if (hostId == myId) {
                // Host: delete the entire room
                database.child("meets").child(roomCode).removeValue()
            } else {
                // Member: just leave the room
                database.child("meets").child(roomCode).child("members").child(myId).removeValue()
            }
            setParticipatingRoom(roomCode, false)
        }
    }

    // Observe destination changes (or room deletion)
    fun observeDestination(roomCode: String): Flow<GeoPoint?> = callbackFlow {
        val destRef = database.child("meets").child(roomCode)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                    return
                }
                val lat = snapshot.child("destLat").getValue(Double::class.java)
                val lon = snapshot.child("destLon").getValue(Double::class.java)
                if (lat != null && lon != null) {
                    trySend(GeoPoint(lat, lon))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(null)
            }
        }
        destRef.addValueEventListener(listener)
        awaitClose {
            destRef.removeEventListener(listener)
        }
    }



    fun changeRoomStatus(roomCode: String, newStatus: String) {
        database.child("meets").child(roomCode).child("status").setValue(newStatus)
    }

    fun changeRoomName(roomCode: String, newName: String) {
        database.child("meets").child(roomCode).child("name").setValue(newName)
    }

    fun observeRoomStatus(roomCode: String): Flow<String> = callbackFlow {
        val ref = database.child("meets").child(roomCode).child("status")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(String::class.java) ?: "ACTIVE")
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun updateParticipationStatus(roomCode: String, isParticipating: Boolean) {
        val myId = getCurrentUserId() ?: return
        database.child("meets").child(roomCode).child("members").child(myId).child("isParticipating").setValue(isParticipating)
        setParticipatingRoom(roomCode, isParticipating)
    }

    fun observeMyMeets(): Flow<List<RoomInfo>> = callbackFlow {
        val meetsRef = database.child("meets")
        val myId = getCurrentUserId() ?: return@callbackFlow
        
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val rooms = mutableListOf<RoomInfo>()
                for (child in snapshot.children) {
                    try {
                        val membersSnapshot = child.child("members")
                        val hostId = child.child("hostId").getValue(String::class.java)
                        
                        // Check if user is host or member
                        val isHost = hostId == myId
                        val isMember = membersSnapshot.hasChild(myId)
                        
                        if (isHost || isMember) {
                            val roomCode = child.key ?: continue
                            val name = child.child("name").getValue(String::class.java) ?: "이름 없음"
                            val status = child.child("status").getValue(String::class.java) ?: "ACTIVE"
                            val lat = child.child("destLat").getValue(Double::class.java) ?: 0.0
                            val lon = child.child("destLon").getValue(Double::class.java) ?: 0.0
                            val memberCount = membersSnapshot.childrenCount.toInt()
                            
                            val isParticipating = if (isMember) {
                                membersSnapshot.child(myId).child("isParticipating").getValue(Boolean::class.java) ?: true
                            } else true
                            
                            val createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                            
                            rooms.add(RoomInfo(roomCode, name, lat, lon, memberCount, status, isHost, isParticipating, createdAt))
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing room in observeMyMeets", e)
                    }
                }
                // Sort by createdAt descending so newer meets appear first
                trySend(rooms.sortedByDescending { it.createdAt })
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Failed to read active rooms.", error.toException())
            }
        }
        
        meetsRef.addValueEventListener(listener)
        awaitClose {
            meetsRef.removeEventListener(listener)
        }
    }
}

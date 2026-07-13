package com.example.alarmapp

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocation
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditLocation
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import kotlin.random.Random

// Data Models
enum class MeetState {
    LOBBY, CREATING_ROOM, IN_ROOM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetScreen(modifier: Modifier = Modifier, meetRepo: MeetRepository? = null, initialRoomCode: String? = null, onRoomJoined: () -> Unit = {}) {
    val context = LocalContext.current
    var meetState by remember { mutableStateOf(MeetState.LOBBY) }
    var roomCode by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf<GeoPoint?>(null) }
    var pendingMeetName by remember { mutableStateOf("") }
    
    // Set up OSM config
    LaunchedEffect(Unit) {
        Configuration.getInstance().load(context, androidx.preference.PreferenceManager.getDefaultSharedPreferences(context))
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🤝 Meet (모임)",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF00E5FF)
            )
            
            val nickname = meetRepo?.getUserName() ?: ""
            val displayNick = if (nickname.length > 10) nickname.take(10) else nickname
            if (displayNick.isNotEmpty()) {
                Text("👤 $displayNick", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        
        when (meetState) {
            MeetState.LOBBY -> {
                LobbyView(
                    meetRepo = meetRepo,
                    onCreateRoom = { meetName -> 
                        pendingMeetName = meetName
                        meetState = MeetState.CREATING_ROOM 
                    },
                    onJoinRoom = { code -> 
                        roomCode = code
                        // Fetch destination from Firebase
                        meetRepo?.getRoomDestination(code) { dest ->
                            if (dest != null) {
                                destination = dest
                                meetState = MeetState.IN_ROOM 
                            } else {
                                // Room not found or error
                            }
                        }
                    }
                )
            }
            MeetState.CREATING_ROOM -> {
                CreateRoomView(
                    onRoomCreated = { dest ->
                        meetRepo?.createRoom(pendingMeetName, dest) { newRoomCode ->
                            if (newRoomCode != null) {
                                destination = dest
                                roomCode = newRoomCode
                                meetState = MeetState.IN_ROOM
                            } else {
                                android.widget.Toast.makeText(context, "방 생성 실패. 파이어베이스 데이터베이스 연결 상태를 확인해주세요.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onCancel = { meetState = MeetState.LOBBY }
                )
            }
            MeetState.IN_ROOM -> {
                InRoomLiveMap(
                    roomCode = roomCode,
                    initialDestination = destination!!,
                    meetRepo = meetRepo,
                    onLeave = {
                        meetRepo?.setActiveRoomCode(null)
                        meetState = MeetState.LOBBY
                    }
                )
            }
        }
    }
}

@Composable
fun LobbyView(meetRepo: MeetRepository?, onCreateRoom: (String) -> Unit, onJoinRoom: (String) -> Unit) {
    var joinCode by remember { mutableStateOf("") }
    var meetName by remember { mutableStateOf("") }
    var myMeets by remember { mutableStateOf<List<RoomInfo>>(emptyList()) }
    var showRenameDialog by remember { mutableStateOf<RoomInfo?>(null) }
    var newRoomName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        meetRepo?.observeMyMeets()?.collect { rooms ->
            myMeets = rooms
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left Card: Create Meet
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0x33FFFFFF))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("새 모임 만들기", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    androidx.compose.material3.TextField(
                        value = meetName,
                        onValueChange = { meetName = it },
                        placeholder = { Text("Meet 명", color = Color(0x99FFFFFF)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0x33FFFFFF),
                            unfocusedContainerColor = Color(0x33FFFFFF),
                            cursorColor = Color(0xFF00E5FF),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { if (meetName.isNotBlank()) onCreateRoom(meetName) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4285F4)), // Blue similar to screenshot
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("만들기", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Right Card: Join Meet
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0x33FFFFFF))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("참여하기", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    androidx.compose.material3.TextField(
                        value = joinCode,
                        onValueChange = { joinCode = it },
                        placeholder = { Text("초대코드 입력", color = Color(0x99FFFFFF)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0x33FFFFFF),
                            unfocusedContainerColor = Color(0x33FFFFFF),
                            cursorColor = Color(0xFF00E5FF),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { if (joinCode.isNotBlank()) onJoinRoom(joinCode) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4285F4)),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("참여", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        // Meet History section
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            colors = CardDefaults.cardColors(containerColor = Color(0x3300E5FF))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text("Meet 이력", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(myMeets) { room ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .clickable { onJoinRoom(room.roomCode) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val shortName = if (room.name.length > 8) room.name.take(8) + "..." else room.name
                            Row(
                                modifier = Modifier.weight(2f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = shortName,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    fontSize = 14.sp
                                )
                                if (room.isHost) {
                                    IconButton(
                                        onClick = { 
                                            showRenameDialog = room
                                            newRoomName = ""
                                        },
                                        modifier = Modifier.size(28.dp).padding(start = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "이름 변경", tint = Color.LightGray, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            
                            Text(
                                text = "${room.memberCount}명",
                                color = Color.White,
                                modifier = Modifier.weight(0.5f),
                                fontSize = 12.sp
                            )
                            
                            if (room.isHost) {
                                // Host controls: Status Toggle + Delete
                                Button(
                                    onClick = {
                                        val newStatus = if (room.status == "ACTIVE") "ENDED" else "ACTIVE"
                                        meetRepo?.changeRoomStatus(room.roomCode, newStatus)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (room.status == "ACTIVE") Color(0xFF5C6BC0) else Color(0xFFD7CCC8)
                                    ),
                                    modifier = Modifier.height(32.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (room.status == "ACTIVE") "진행중" else "종료", 
                                        color = if (room.status == "ACTIVE") Color.White else Color.Gray, 
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(onClick = { meetRepo?.deleteRoom(room.roomCode) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "방 삭제", tint = Color.Gray, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                // Member controls: Read-only Status + Participate/Absent Toggle + Delete
                                val statusText = if (room.status == "ACTIVE") "진행중" else "종료"
                                val statusColor = if (room.status == "ACTIVE") Color(0xFF5C6BC0) else Color(0xFFD7CCC8)
                                val textColor = if (room.status == "ACTIVE") Color.White else Color.Gray
                                
                                Box(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .background(statusColor, shape = RoundedCornerShape(50))
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = statusText, color = textColor, fontSize = 11.sp)
                                }
                                
                                Spacer(modifier = Modifier.width(4.dp))
                                
                                Button(
                                    onClick = {
                                        meetRepo?.updateParticipationStatus(room.roomCode, !room.isParticipating)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (room.isParticipating) Color(0xFF00E5FF) else Color.Gray
                                    ),
                                    modifier = Modifier.height(32.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (room.isParticipating) "참여" else "불참", 
                                        color = if (room.isParticipating) Color.Black else Color.White, 
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(onClick = { meetRepo?.deleteRoom(room.roomCode) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "방 나가기", tint = Color.Gray, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRenameDialog = null },
            title = { Text("모임명 변경", color = Color.White) },
            text = {
                androidx.compose.material3.TextField(
                    value = newRoomName,
                    onValueChange = { newRoomName = it },
                    placeholder = { Text("새로운 모임명을 입력하세요", color = Color.Gray) },
                    singleLine = true,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0x33FFFFFF),
                        unfocusedContainerColor = Color(0x33FFFFFF),
                        cursorColor = Color(0xFF00E5FF),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (newRoomName.isNotBlank()) {
                        meetRepo?.changeRoomName(showRenameDialog!!.roomCode, newRoomName)
                    }
                    showRenameDialog = null
                }) {
                    Text("저장", color = Color(0xFF00E5FF))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showRenameDialog = null }) {
                    Text("취소", color = Color.Gray)
                }
            },
            containerColor = Color(0xFF2C3E50)
        )
    }
}

@Composable
fun CreateRoomView(onRoomCreated: (GeoPoint) -> Unit, onCancel: () -> Unit) {
    var tempDest by remember { mutableStateOf<GeoPoint?>(null) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Text("📍 목적지(모임 장소)를 지도에서 클릭해주세요.", color = Color.White, modifier = Modifier.padding(bottom = 8.dp))
        
        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds().clip(RoundedCornerShape(16.dp))) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setMultiTouchControls(true)
                        controller.setZoom(15.0)
                        controller.setCenter(GeoPoint(37.5665, 126.9780)) // Default Seoul
                        
                        // Add tap overlay
                        val mapEventsReceiver = object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                                tempDest = p
                                
                                // Update marker
                                this@apply.overlays.removeAll { it is Marker }
                                
                                val marker = Marker(this@apply)
                                marker.position = p
                                marker.title = "목적지"
                                // Removed icon override to use OSMDroid's default highly-visible pin
                                this@apply.overlays.add(marker)
                                this@apply.invalidate()
                                return true
                            }
                            override fun longPressHelper(p: GeoPoint): Boolean {
                                return false
                            }
                        }
                        overlays.add(MapEventsOverlay(mapEventsReceiver))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = onCancel) {
                Text("취소", color = Color.White)
            }
            Button(
                onClick = { tempDest?.let { onRoomCreated(it) } },
                enabled = tempDest != null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
            ) {
                Text("방 생성 및 초대코드 발급", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun InRoomLiveMap(roomCode: String, initialDestination: GeoPoint, meetRepo: MeetRepository?, onLeave: () -> Unit) {
    val context = LocalContext.current
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var members by remember { mutableStateOf<List<MeetMember>>(emptyList()) }
    var destination by remember { mutableStateOf(initialDestination) }
    var isHost by remember { mutableStateOf(false) }
    var isEditingDestination by remember { mutableStateOf(false) }
    var tempDestination by remember { mutableStateOf<GeoPoint?>(null) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var usersList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val memberPaths = remember { mutableStateMapOf<String, MutableList<GeoPoint>>() }
    var roomStatus by remember { mutableStateOf("ACTIVE") }

    LaunchedEffect(roomCode) {
        meetRepo?.observeRoomStatus(roomCode)?.collect { status ->
            roomStatus = status
        }
    }

    LaunchedEffect(showInviteDialog) {
        if (showInviteDialog) {
            meetRepo?.fetchUsers { users ->
                usersList = users
            }
        }
    }

    // Check host status
    LaunchedEffect(roomCode) {
        meetRepo?.isHost(roomCode) { host ->
            isHost = host
        }
    }

    // Observe destination changes
    LaunchedEffect(roomCode) {
        meetRepo?.observeDestination(roomCode)?.collect { newDest ->
            if (newDest == null) {
                android.widget.Toast.makeText(context, "방이 삭제되었습니다.", android.widget.Toast.LENGTH_LONG).show()
                onLeave()
            } else {
                destination = newDest
                mapViewRef?.invalidate()
            }
        }
    }

    // Listen to Firebase real-time updates
    LaunchedEffect(roomCode) {
        meetRepo?.joinRoom(roomCode)?.collect { newMembers ->
            members = newMembers
            mapViewRef?.invalidate()
        }
    }

    // Publish my own location
    DisposableEffect(roomCode) {
        val fusedLocationClient = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(context)
        val callback = object : com.google.android.gms.location.LocationCallback() {
            override fun onLocationResult(result: com.google.android.gms.location.LocationResult) {
                val location = result.lastLocation
                if (location != null && roomStatus == "ACTIVE") {
                    meetRepo?.updateLocation(roomCode, GeoPoint(location.latitude, location.longitude))
                }
            }
        }
        
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val locationRequest = com.google.android.gms.location.LocationRequest.Builder(
                com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, 5000L
            ).build()
            fusedLocationClient.requestLocationUpdates(locationRequest, callback, android.os.Looper.getMainLooper())
        }
        
        onDispose {
            fusedLocationClient.removeLocationUpdates(callback)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0x3300E5FF))
        ) {
            Row(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).clickable {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Room Code", roomCode))
                    android.widget.Toast.makeText(context, "초대 코드가 복사되었습니다.", android.widget.Toast.LENGTH_SHORT).show()
                }) {
                    Text("초대 코드 (터치하여 복사)", color = Color.Gray, fontSize = 10.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(roomCode, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color.White, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                    }
                    if (isHost && isEditingDestination) {
                        Text("지도에서 새 목적지를 클릭하세요", color = Color.Yellow, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier.size(40.dp).background(Color(0xFF4CAF50), shape = androidx.compose.foundation.shape.CircleShape)
                    ) { Icon(Icons.Default.PersonAdd, contentDescription = "초대하기", tint = Color.White) }

                    if (isHost) {
                        if (isEditingDestination) {
                            IconButton(
                                onClick = { isEditingDestination = false; tempDestination = null },
                                modifier = Modifier.size(40.dp).background(Color.Gray, shape = androidx.compose.foundation.shape.CircleShape)
                            ) { Icon(Icons.Default.Close, contentDescription = "취소", tint = Color.White) }
                            
                            IconButton(
                                onClick = { 
                                    tempDestination?.let { meetRepo?.updateDestination(roomCode, it) }
                                    isEditingDestination = false
                                    tempDestination = null
                                },
                                enabled = tempDestination != null,
                                modifier = Modifier.size(40.dp).background(Color(0xFF00E5FF), shape = androidx.compose.foundation.shape.CircleShape)
                            ) { Icon(Icons.Default.Check, contentDescription = "목적지 확정", tint = Color.Black) }
                        } else {
                            IconButton(
                                onClick = { isEditingDestination = true },
                                modifier = Modifier.size(40.dp).background(Color(0xFF00E5FF), shape = androidx.compose.foundation.shape.CircleShape)
                            ) { Icon(Icons.Default.EditLocation, contentDescription = "목적지 변경", tint = Color.Black) }
                            
                            IconButton(
                                onClick = { meetRepo?.deleteRoom(roomCode) },
                                modifier = Modifier.size(40.dp).background(Color(0xFFFF5252), shape = androidx.compose.foundation.shape.CircleShape)
                            ) { Icon(Icons.Default.Delete, contentDescription = "방 삭제", tint = Color.White) }
                        }
                    }

                    IconButton(
                        onClick = onLeave,
                        modifier = Modifier.size(40.dp).background(Color(0xFFFF5252), shape = androidx.compose.foundation.shape.CircleShape)
                    ) { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "나가기", tint = Color.White) }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds().clip(RoundedCornerShape(16.dp))) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        mapViewRef = this
                        setMultiTouchControls(true)
                        controller.setZoom(14.0)
                        controller.setCenter(destination)
                    }
                },
                update = { view ->
                    view.overlays.clear()
                    
                    // Destination Marker
                    val destMarker = Marker(view)
                    destMarker.position = tempDestination ?: destination
                    destMarker.title = "목적지"
                    
                    val flagBitmap = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(flagBitmap)
                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                    }
                    paint.color = android.graphics.Color.DKGRAY
                    paint.strokeWidth = 8f
                    canvas.drawLine(60f, 10f, 60f, 110f, paint)
                    
                    paint.color = android.graphics.Color.RED
                    val path = android.graphics.Path()
                    path.moveTo(60f, 10f)
                    path.lineTo(110f, 35f)
                    path.lineTo(60f, 60f)
                    path.close()
                    canvas.drawPath(path, paint)

                    destMarker.icon = android.graphics.drawable.BitmapDrawable(context.resources, flagBitmap)
                    destMarker.setAnchor(0.5f, 110f/120f)
                    
                    view.overlays.add(destMarker)
                    
                    // Member Markers and Polylines
                    for (member in members) {
                        if (!member.isParticipating) continue
                        
                        if (member.path.isNotEmpty()) {
                            val polyline = org.osmdroid.views.overlay.Polyline()
                            polyline.setPoints(member.path)
                            polyline.outlinePaint.color = member.color
                            polyline.outlinePaint.strokeWidth = 10f
                            view.overlays.add(polyline)
                        }

                        if (member.location.latitude != 0.0 || member.location.longitude != 0.0) {
                            val memberMarker = Marker(view)
                            memberMarker.position = member.location
                            val displayStr = if (member.id == meetRepo?.getCurrentUserId()) "${member.name} (나)" else member.name
                            memberMarker.title = displayStr
                            
                            val memBitmap = android.graphics.Bitmap.createBitmap(80, 80, android.graphics.Bitmap.Config.ARGB_8888)
                            val memCanvas = android.graphics.Canvas(memBitmap)
                            val memPaint = android.graphics.Paint().apply {
                                color = member.color
                                style = android.graphics.Paint.Style.FILL
                                isAntiAlias = true
                            }
                            memCanvas.drawCircle(40f, 40f, 30f, memPaint)
                            memPaint.style = android.graphics.Paint.Style.STROKE
                            memPaint.color = android.graphics.Color.WHITE
                            memPaint.strokeWidth = 4f
                            memCanvas.drawCircle(40f, 40f, 30f, memPaint)
                            
                            memberMarker.icon = android.graphics.drawable.BitmapDrawable(context.resources, memBitmap)
                            memberMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            view.overlays.add(memberMarker)
                        }
                    }

                    // Map tap listener for changing destination
                    val tapOverlay = object : org.osmdroid.views.overlay.Overlay() {
                        override fun onSingleTapConfirmed(e: android.view.MotionEvent, mapView: MapView): Boolean {
                            if (isEditingDestination) {
                                val p = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt()) as GeoPoint
                                tempDestination = p
                                mapView.invalidate()
                                return true
                            }
                            return false
                        }
                    }
                    view.overlays.add(tapOverlay)
                    
                    view.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        
        // Member List
        Card(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0x22FFFFFF))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("참여자 목록 (${members.size}명)", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(members) { member ->
                        val isMe = member.id == meetRepo?.getCurrentUserId()
                        val displayStr = if (isMe) "${member.name} (나)" else member.name
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .background(Color(member.color), shape = RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(displayStr, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("누구를 초대할까요?") },
            text = {
                if (usersList.isEmpty()) {
                    Text("초대할 수 있는 사용자를 불러오는 중이거나 아직 가입한 다른 사용자가 없습니다.")
                } else {
                    LazyColumn {
                        items(usersList) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        meetRepo?.sendInvite(user.first, roomCode)
                                        android.widget.Toast.makeText(context, "${user.second}님에게 초대 알림을 보냈습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                        showInviteDialog = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(user.second, fontWeight = FontWeight.Bold)
                                    Text("ID: ${user.first.take(8)}...", fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInviteDialog = false }) {
                    Text("닫기")
                }
            }
        )
    }
}

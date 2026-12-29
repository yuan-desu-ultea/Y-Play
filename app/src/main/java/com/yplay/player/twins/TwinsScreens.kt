package com.yplay.player.twins

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.components.YAccentButton
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.XiTrueQrCodec
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val MAX_PEOPLE_CHOICES = listOf(2, 4, 6, 8, 12)

/**
 * Full-screen **TWINS — by Y Play** hub matching every board in the approved HTML mockups:
 * MENU -> AUTH (Email+Password) -> OTP (6-digit) -> PROFILE (Private ID) -> FRIENDS / INVITE
 *      -> CREATE (LAN / Online E2EE + live QR + password strength) -> LOBBY (10s lock)
 *      -> JOIN (6-slot code + Scan QR) -> HISTORY (on-device, slide-left-to-delete).
 */
@Composable
fun TwinsHubScreen(
    twins: TwinsRoomController,
    settings: YPlaySettings,
    activeMediaUrl: String,
    activeMediaTitle: String,
    onOpenQrScanner: () -> Unit,
    onOpenPlayerWithChat: () -> Unit,
    onCopyText: (String, String) -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val step by twins.screenStep.collectAsState()
    val roomState by twins.roomState.collectAsState()
    val authSession by twins.authSession.collectAsState()
    val authLoading by twins.authLoading.collectAsState()
    val authError by twins.authError.collectAsState()
    val pendingOtpEmail by twins.pendingOtpEmail.collectAsState()
    val friends by twins.friends.collectAsState()
    val notifications by twins.notifications.collectAsState()
    val friendStatusMessage by twins.friendStatusMessage.collectAsState()
    val friendStatusIsError by twins.friendStatusIsError.collectAsState()
    val friendBusy by twins.friendBusy.collectAsState()
    val sessions by twins.sessions.collectAsState()
    val qrInvite by twins.pendingQrInvite.collectAsState()

    val displayName = settings.xitrueDisplayName.ifBlank { authSession.displayName.ifBlank { "You" } }
    val avatarPath = settings.profileAvatarPath

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 8 }) togetherWith
                (fadeOut(tween(130)) + slideOutHorizontally(tween(140)) { -it / 8 })
        },
        label = "twins_full_screen_step",
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = YTokens.Space16)
    ) { target ->
        val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .verticalScroll(rememberScrollState())
                .padding(
                    top = YTokens.Space8,
                    bottom = if (isImeVisible) YTokens.Space24 else bottomPadding.calculateBottomPadding() + YTokens.Space24
                ),
            verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
        ) {
            when (target) {
                TwinsScreenStep.MENU -> TwinsMenuView(
                    roomState = roomState,
                    authSession = authSession,
                    friends = friends,
                    unreadCount = notifications.size +
                        friends.count { it.status == TwinsFriendStatus.PENDING && it.isIncoming } +
                        roomState.pendingRequests.size,
                    onBack = { /* handled via system back or header back */ },
                    onCreate = { twins.navigateTo(TwinsScreenStep.CREATE) },
                    onJoin = { twins.navigateTo(TwinsScreenStep.JOIN) },
                    onLobby = { twins.navigateTo(TwinsScreenStep.LOBBY) },
                    onAccount = {
                        twins.navigateTo(if (authSession.isSignedIn) TwinsScreenStep.PROFILE else TwinsScreenStep.AUTH)
                    },
                    onFriends = { twins.navigateTo(TwinsScreenStep.FRIENDS) },
                    onNotifications = { twins.navigateTo(TwinsScreenStep.NOTIFICATIONS) },
                    onHistory = { twins.navigateTo(TwinsScreenStep.HISTORY) },
                    onInviteFriend = {
                        if (roomState.active) {
                            onCopyText("TWINS Room", "Code: ${roomState.roomCode}")
                        } else {
                            twins.navigateTo(TwinsScreenStep.CREATE)
                        }
                    }
                )

                TwinsScreenStep.AUTH -> TwinsAuthView(
                    defaultName = displayName,
                    loading = authLoading,
                    error = authError,
                    onSignIn = { email, pw -> twins.signIn(email, pw) },
                    onSignUp = { email, pw, name -> twins.signUp(email, pw, name) },
                    onSignInWithCode = { email ->
                        twins.sendLoginOtp(email) { ok ->
                            if (ok) twins.navigateTo(TwinsScreenStep.OTP)
                        }
                    },
                    onSendResetCode = { email, cb -> twins.sendPasswordResetCode(email, cb) },
                    onVerifyRecoveryCode = { email, code, cb -> twins.verifyRecoveryOtp(email, code, cb) },
                    onUpdatePassword = { tok, pw, cb -> twins.updatePassword(tok, pw, cb) },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.OTP -> TwinsOtpView(
                    email = pendingOtpEmail,
                    displayName = displayName,
                    loading = authLoading,
                    error = authError,
                    onVerify = { code -> twins.verifyOtp(code, displayName) },
                    onResend = { twins.resendOtp() },
                    onBack = { twins.navigateTo(TwinsScreenStep.AUTH) }
                )

                TwinsScreenStep.PROFILE -> TwinsProfileView(
                    session = authSession,
                    avatarPath = avatarPath,
                    twins = twins,
                    onCopyCode = { onCopyText("User ID", authSession.friendCode) },
                    onFriends = { twins.navigateTo(TwinsScreenStep.FRIENDS) },
                    onCreate = { twins.navigateTo(TwinsScreenStep.CREATE) },
                    onSignOut = { twins.signOut() },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.FRIENDS -> TwinsFriendsView(
                    friends = friends,
                    isSignedIn = authSession.isSignedIn,
                    myCode = authSession.friendCode,
                    friendBusy = friendBusy,
                    friendStatusMessage = friendStatusMessage,
                    friendStatusIsError = friendStatusIsError,
                    onSignIn = { twins.navigateTo(TwinsScreenStep.AUTH) },
                    onSendRequestByCode = { twins.sendFriendRequestByCode(it) },
                    onAccept = { twins.acceptFriend(it) },
                    onReject = { twins.rejectOrRemoveFriend(it) },
                    onBlock = { twins.blockFriend(it.internalUidForBackend()) },
                    onCopyMyCode = { onCopyText("User ID", authSession.friendCode) },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.INVITE -> TwinsInviteView(
                    roomState = roomState,
                    friends = friends.filter { it.canInviteToParty() },
                    onCopyRoom = {
                        onCopyText("TWINS Room", "Code: ${roomState.roomCode}")
                    },
                    onStart = {
                        twins.startWithCountdown(TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS, activeMediaUrl, activeMediaTitle)
                        twins.navigateTo(TwinsScreenStep.LOBBY)
                    },
                    onBack = { twins.navigateTo(TwinsScreenStep.LOBBY) }
                )

                TwinsScreenStep.CREATE -> TwinsCreateRoomView(
                    onlineConfigured = twins.supabaseConfig.isConfigured,
                    isSignedIn = authSession.isSignedIn,
                    error = roomState.error,
                    connecting = roomState.connecting,
                    onHost = { mode, name, pw, cap, code, autoBurn, hostOnly ->
                        twins.hostRoom(
                            mode = mode,
                            roomName = name,
                            password = pw,
                            maxPeople = cap,
                            displayName = displayName,
                            avatarUrl = avatarPath,
                            presetCode = code,
                            autoBurnChat = autoBurn,
                            hostControlsOnly = hostOnly
                        )
                    },
                    onOpenAuth = { twins.navigateTo(TwinsScreenStep.AUTH) },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.JOIN -> TwinsJoinRoomView(
                    defaultDisplayName = displayName,
                    scannedInvite = qrInvite,
                    onConsumeInvite = { twins.consumePendingQrInvite() },
                    connecting = roomState.connecting,
                    error = roomState.error,
                    onScanQr = onOpenQrScanner,
                    onJoin = { mode, code, ip, port, salt, pw, name ->
                        twins.joinRoom(mode, code, ip, port, salt, pw, name, avatarPath)
                    },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.LOBBY -> TwinsLobbyView(
                    roomState = roomState,
                    selfUserId = authSession.userId,
                    selfDisplayName = displayName,
                    selfAvatarPath = avatarPath,
                    onToggleReady = { twins.toggleSelfReady() },
                    onCopyCode = { onCopyText("TWINS Room Code", roomState.roomCode) },
                    onCopyPassword = { onCopyText("Room Password", roomState.hostPasswordLocal) },
                    onRevealPassword = { twins.revealHostPassword() },
                    onManualResync = { twins.manualResync() },
                    onInviteFriends = { twins.navigateTo(TwinsScreenStep.INVITE) },
                    onAdmitRequest = { twins.lanEngine.admitJoinRequest(it) },
                    onRejectRequest = { twins.lanEngine.rejectJoinRequest(it) },
                    onKickMember = { id, ban -> twins.kickOrBanMember(id, ban) },
                    onStartCountdown = {
                        twins.startWithCountdown(TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS, activeMediaUrl, activeMediaTitle)
                    },
                    onOpenChat = onOpenPlayerWithChat,
                    onLeave = {
                        twins.requestLeaveRoom()
                    }
                )

                TwinsScreenStep.HISTORY -> TwinsHistoryView(
                    sessions = sessions,
                    onDelete = { twins.deleteSession(it) },
                    onClearAll = { twins.clearAllSessions() },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )

                TwinsScreenStep.NOTIFICATIONS -> TwinsNotificationsView(
                    notifications = notifications,
                    incomingFriends = friends.filter { it.status == TwinsFriendStatus.PENDING && it.isIncoming },
                    roomJoinRequests = roomState.pendingRequests,
                    isSignedIn = authSession.isSignedIn,
                    onAcceptFriend = { twins.acceptFriend(it) },
                    onRejectFriend = { twins.rejectOrRemoveFriend(it) },
                    onAdmitJoin = { twins.lanEngine.admitJoinRequest(it) },
                    onRejectJoin = { twins.lanEngine.rejectJoinRequest(it) },
                    onDismissNotification = { twins.dismissNotification(it) },
                    onRefresh = {
                        twins.refreshNotifications()
                        twins.refreshFriends()
                    },
                    onSignIn = { twins.navigateTo(TwinsScreenStep.AUTH) },
                    onBack = { twins.navigateTo(TwinsScreenStep.MENU) }
                )
            }

            if (roomState.pendingRoomConflict != null) {
                TwinsRoomConflictDialog(
                    onStay = { twins.dismissRoomConflict() },
                    onLeaveAndCreate = { twins.confirmLeaveAndCreateRoom() }
                )
            }

            if (roomState.showHostExitDialog) {
                val nextMember = roomState.members.firstOrNull { it.id != authSession.userId && it.id.isNotBlank() }
                TwinsHostExitDialog(
                    nextHostName = nextMember?.displayName,
                    onPassHostAndLeave = {
                        nextMember?.let { twins.passHostAndLeave(it.id) }
                    },
                    onStay = { twins.dismissHostExitDialog() },
                    onEndRoom = { twins.endRoomForAll() }
                )
            }
        }
    }
}

@Composable
private fun TwinsMenuView(
    roomState: TwinsRoomState,
    authSession: TwinsAuthSession,
    friends: List<TwinsFriend>,
    unreadCount: Int,
    onBack: () -> Unit = {},
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onLobby: () -> Unit,
    onAccount: () -> Unit,
    onFriends: () -> Unit,
    onNotifications: () -> Unit,
    onHistory: () -> Unit,
    onInviteFriend: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val isMono = p.accent == Color.White
    val acceptedFriends = remember(friends) { friends.filter { it.canInviteToParty() } }
    val memberNames = remember(roomState.members) {
        roomState.members.map { it.displayName.lowercase() }.toSet()
    }
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    // Header: Back (48dp) + "TWINS" (28sp) + Add friend (48dp) + Notification bell (48dp) (Twins.png)
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(p.surfaceSolid)
                .border(1.dp, p.border, CircleShape)
                .clickable { backDispatcher?.onBackPressed() ?: onBack() },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(
                painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_back),
                contentDescription = "Back",
                tint = p.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = "TWINS",
            color = p.textPrimary,
            fontFamily = com.yplay.player.ui.theme.AunixDisplayFont,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, CircleShape)
                    .clickable(onClick = onFriends),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val sw = 1.7.dp.toPx()
                    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(p.textPrimary, radius = w * 0.16f, center = androidx.compose.ui.geometry.Offset(w * 0.38f, h * 0.32f), style = stroke)
                    drawArc(
                        color = p.textPrimary,
                        startAngle = 190f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.54f),
                        size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.44f),
                        style = stroke
                    )
                    drawLine(p.textPrimary, androidx.compose.ui.geometry.Offset(w * 0.78f, h * 0.36f), androidx.compose.ui.geometry.Offset(w * 0.78f, h * 0.62f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(p.textPrimary, androidx.compose.ui.geometry.Offset(w * 0.65f, h * 0.49f), androidx.compose.ui.geometry.Offset(w * 0.91f, h * 0.49f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(p.surfaceSolid)
                    .border(1.dp, p.border, CircleShape)
                    .clickable(onClick = onNotifications),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val sw = 1.8.dp.toPx()
                    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = sw,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                    // Top handle nub
                    drawLine(
                        color = p.textPrimary,
                        start = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.11f),
                        end = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.17f),
                        strokeWidth = sw,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    // Smooth flared bell silhouette
                    val bell = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.17f, h * 0.72f)
                        lineTo(w * 0.83f, h * 0.72f)
                        cubicTo(w * 0.76f, h * 0.64f, w * 0.74f, h * 0.54f, w * 0.74f, h * 0.42f)
                        cubicTo(w * 0.74f, h * 0.25f, w * 0.64f, h * 0.17f, w * 0.50f, h * 0.17f)
                        cubicTo(w * 0.36f, h * 0.17f, w * 0.26f, h * 0.25f, w * 0.26f, h * 0.42f)
                        cubicTo(w * 0.26f, h * 0.54f, w * 0.24f, h * 0.64f, w * 0.17f, h * 0.72f)
                        close()
                    }
                    drawPath(bell, color = p.textPrimary, style = stroke)
                    // Clapper arc at bottom
                    drawArc(
                        color = p.textPrimary,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.39f, h * 0.75f),
                        size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.14f),
                        style = stroke
                    )
                }
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(p.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadCount > 9) "9+" else "$unreadCount",
                            color = if (isMono) Color.Black else Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    // 2-Column Hero Action Cards: Host a party (crimson) & Jump in (emerald)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    if (isMono) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF232326), p.surfaceSolid))
                    else androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.accent, Color(0xFF7D0D1A)))
                )
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                .clickable(onClick = onCreate)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Host a party", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                Text("You pick what plays", color = Color.White.copy(alpha = 0.80f), fontSize = 11.sp, maxLines = 1)
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    if (isMono) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF232326), p.surfaceSolid))
                    else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF15803D), Color(0xFF0A321B)))
                )
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                .clickable(onClick = onJoin)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                TwinsQrIcon(tint = Color.White, size = 16.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Jump in", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = if (roomState.active) "${roomState.peerCount} watching now" else "Code or Scan QR",
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }

    if (roomState.active) {
        YSecondaryPill(
            text = "Open Lobby · ${roomState.roomCode} (${roomState.peerCount} live)",
            selected = true,
            onClick = onLobby,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // Friends quick roster (real accepted friends only)
    if (acceptedFriends.isNotEmpty()) {
        Text("Friends", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        YMatteCard {
            acceptedFriends.take(5).forEachIndexed { idx, fr ->
                val inActiveRoom = fr.displayName.lowercase() in memberNames
                if (idx > 0) Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TwinsAvatarPfp(initials = fr.initials, localAvatarPath = fr.avatarUrl, size = 34.dp)
                        Column {
                            Text(fr.displayName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (inActiveRoom) "Watching now" else "Friend",
                                color = if (inActiveRoom) p.gold else p.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    YSecondaryPill(text = if (roomState.active) "Invite" else "Party", onClick = onInviteFriend)
                }
            }
        }
    }

    com.yplay.player.ui.components.YMenuGroupCard {
        com.yplay.player.ui.components.YMenuRow(
            title = if (authSession.isSignedIn) authSession.displayName else "Sign In / Create Account",
            subtitle = if (authSession.isSignedIn) {
                if (authSession.username.isNotBlank()) "@${authSession.username} · ${authSession.friendCode}" else authSession.friendCode
            } else "Account & rooms",
            badgeBg = p.accentSoft,
            badgeContent = { TwinsShieldIcon(tint = p.accentText, size = 16.dp) },
            onClick = onAccount
        )
        com.yplay.player.ui.components.YMenuRow(
            title = "Friends",
            subtitle = "@username or code",
            badgeBg = p.infoSoft,
            badgeContent = { TwinsBrandIcon(tint = p.info, size = 18.dp) },
            showTopDivider = true,
            onClick = onFriends
        )
        com.yplay.player.ui.components.YMenuRow(
            title = "Notifications",
            subtitle = if (unreadCount > 0) "$unreadCount unread updates" else "Friend & room invites",
            badgeBg = p.accentSoft,
            badgeContent = { TwinsMailIcon(tint = p.accentText, size = 15.dp) },
            showTopDivider = true,
            onClick = onNotifications
        )
        com.yplay.player.ui.components.YMenuRow(
            title = "Session History",
            subtitle = "Past rooms & logs",
            badgeBg = p.goldSoft,
            badgeContent = { TwinsLockIcon(tint = p.gold, size = 15.dp) },
            showTopDivider = true,
            onClick = onHistory
        )
    }
}

@Composable
private fun TwinsAuthView(
    defaultName: String,
    loading: Boolean,
    error: String,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onSignInWithCode: (String) -> Unit,
    onSendResetCode: (String, (Boolean, String?) -> Unit) -> Unit,
    onVerifyRecoveryCode: (String, String, (String?, String?) -> Unit) -> Unit,
    onUpdatePassword: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var isSignUp by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(defaultName.takeIf { it != "You" }.orEmpty()) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    // §7 Sign-in: Back button only (no TWINS header, no large Sign In title, no empty red pill)
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(p.surfaceSolid)
                .border(1.dp, p.border, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(
                painter = androidx.compose.ui.res.painterResource(com.yplay.player.R.drawable.yp_back),
                contentDescription = "Back",
                tint = p.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }

    // One brand: AUNIX logo and name
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        com.yplay.player.ui.icons.YPlayBrandMark(modifier = Modifier.size(58.dp))
        Text(
            text = "AUNIX",
            color = p.textPrimary,
            fontFamily = com.yplay.player.ui.theme.AunixDisplayFont,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp
        )
    }

    com.yplay.player.ui.components.YSegmentedTabs(
        options = listOf("Sign In", "Create Account"),
        selectedIndex = if (isSignUp) 1 else 0,
        onSelect = { isSignUp = it == 1 }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(p.surfaceSolid)
            .border(1.dp, p.border, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isSignUp) {
            TwinsInputField(label = "Name", value = name, placeholder = "Alex", onValueChange = { name = it })
        }
        TwinsInputField(
            label = if (isSignUp) "Email" else "Email or @username",
            value = email,
            placeholder = if (isSignUp) "alex@email.com" else "alex@email.com or @alex.play",
            leading = { TwinsMailIcon(tint = p.textSecondary, size = 16.dp) },
            keyboardType = KeyboardType.Email,
            onValueChange = { email = it }
        )
        TwinsPasswordInput(
            label = "Password",
            value = password,
            visible = showPw,
            onToggleVisible = { showPw = !showPw },
            onValueChange = { password = it }
        )
        if (!isSignUp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Forgot password?",
                    color = p.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showResetDialog = true }
                )
            }
        }
        if (error.isNotBlank()) {
            Text(error, color = p.destructiveText, fontSize = 12.sp)
        }
    }

    YAccentButton(
        text = if (loading) "Please wait..." else if (isSignUp) "Create Account" else "Sign In",
        enabled = !loading,
        onClick = {
            if (isSignUp) onSignUp(email, password, name.ifBlank { "You" })
            else onSignIn(email, password)
        },
        modifier = Modifier.fillMaxWidth()
    )
    if (!isSignUp) {
        YSecondaryPill(
            text = "Sign in with code",
            onClick = { onSignInWithCode(email) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (showResetDialog) {
        TwinsResetPasswordDialog(
            initialEmail = if ('@' in email && !email.trim().startsWith("@")) email.trim() else "",
            onSendCode = onSendResetCode,
            onVerifyCode = onVerifyRecoveryCode,
            onUpdatePassword = onUpdatePassword,
            onDismiss = { showResetDialog = false }
        )
    }
}

@Composable
private fun TwinsOtpView(
    email: String,
    displayName: String,
    loading: Boolean,
    error: String,
    onVerify: (String) -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var otp by remember { mutableStateOf("") }
    var resendCooldown by remember { mutableIntStateOf(45) }

    LaunchedEffect(Unit) {
        while (resendCooldown > 0) {
            delay(1000L)
            resendCooldown--
        }
    }

    TwinsStepHeader(title = "Enter 6-Digit Code", badge = "Verify Email")

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(p.accentSoft)
                .border(1.dp, p.accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            TwinsMailIcon(tint = p.accentText, size = 28.dp)
        }
        Text("Enter 6-Digit Code", color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text("Sent to $email", color = p.textSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
    }

    YMatteCard {
        Text(
            text = "Sent to $email",
            color = p.textSecondary,
            fontSize = 12.5.sp
        )
        TwinsSixSlotInput(
            value = otp,
            digitsOnly = true,
            onValueChange = { otp = it.filter { ch -> ch.isDigit() }.take(6) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Expires in 10 min", color = p.textMuted, fontSize = 11.sp)
            Text(
                text = if (resendCooldown > 0) "Resend in ${resendCooldown}s" else "Resend code",
                color = if (resendCooldown > 0) p.textMuted else p.accentText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(enabled = resendCooldown == 0) {
                    onResend()
                    resendCooldown = 45
                }
            )
        }
        if (error.isNotBlank()) Text(error, color = p.destructiveText, fontSize = 12.sp)
    }

    TwinsPrivacyBar(text = "Verified before creating $displayName's private TWINS ID")
    YAccentButton(
        text = if (loading) "Verifying..." else "Verify & Continue",
        enabled = !loading && otp.length == 6,
        onClick = { onVerify(otp) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TwinsProfileView(
    session: TwinsAuthSession,
    avatarPath: String,
    twins: TwinsRoomController,
    onCopyCode: () -> Unit,
    onFriends: () -> Unit,
    onCreate: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val context = LocalContext.current
    var nameDraft by remember(session.displayName) { mutableStateOf(session.displayName) }
    var usernameDraft by remember(session.username) { mutableStateOf(session.username) }
    var unameStatus by remember { mutableStateOf<UsernameCheckResult?>(null) }
    var unameChecking by remember { mutableStateOf(false) }
    var unameErr by remember { mutableStateOf("") }
    var cropBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var showReset by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showPfpOptions by remember { mutableStateOf(false) }
    var showFullPfp by remember { mutableStateOf(false) }
    var showRemovePfpConfirm by remember { mutableStateOf(false) }
    val effectiveAvatar = session.avatarUrl.ifBlank { avatarPath }
    val hasAvatar = effectiveAvatar.isNotBlank()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            cropBitmap = AvatarCropEngine.decodeWithExifOrientation(context, uri)
        }
    }

    LaunchedEffect(usernameDraft) {
        val clean = usernameDraft.trim().removePrefix("@").lowercase()
        unameErr = ""
        if (clean.isBlank() || clean == session.username.lowercase()) {
            unameStatus = null
            unameChecking = false
            return@LaunchedEffect
        }
        unameChecking = true
        delay(380L)
        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            twins.authStore.checkUsernameAvailable(twins.supabaseConfig, clean)
        }
        unameChecking = false
        unameStatus = res.getOrNull()
    }

    // Approved 27_EditProfileAvatar.png ("Account info"): ZERO top tab menu, ZERO PFP preview!
    Text("Account info", color = p.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

    YMatteCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onCopyCode),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text("Permanent User ID", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = session.friendCode.ifBlank { session.userId.take(18).ifBlank { "AUNIX-ID" } },
                    color = p.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.pill)
                    .border(1.dp, p.border, CircleShape)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text("Tap to copy", color = p.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    YMatteCard {
        TwinsInputField(label = "Display name", value = nameDraft, placeholder = "Your name", onValueChange = { nameDraft = it.take(24) })

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Username · 7-day DB cooldown", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            if (session.usernameUpdatedAtIso.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFFFD60A).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFFFFD60A).copy(alpha = 0.30f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("7d lock", color = Color(0xFFFFD60A), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        TwinsInputField(label = "", value = usernameDraft, placeholder = "username", onValueChange = { usernameDraft = it.take(24) })
        when {
            unameChecking -> Text("Checking...", color = p.textSecondary, fontSize = 11.sp)
            unameErr.isNotBlank() -> Text(unameErr, color = p.destructiveText, fontSize = 11.sp)
            unameStatus != null -> {
                val ok = unameStatus!!.available
                Text(
                    text = if (ok) "● Available username (locked 7 days after change)" else "● ${if (unameStatus!!.reason == "invalid") "Invalid" else "Unavailable"}",
                    color = if (ok) Color(0xFF30D158) else p.destructiveText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = "Email stays private on Supabase Auth — never stored in plaintext or shown to others.",
            color = p.textMuted,
            fontSize = 11.sp
        )
        YAccentButton(
            text = "Save account info",
            enabled = (nameDraft.trim() != session.displayName && nameDraft.isNotBlank()) || (unameStatus?.available == true && !unameChecking),
            onClick = {
                if (nameDraft.trim() != session.displayName && nameDraft.isNotBlank()) {
                    twins.updateDisplayName(nameDraft)
                }
                if (unameStatus?.available == true) {
                    twins.saveUsername(usernameDraft) { ok, msg ->
                        if (!ok) unameErr = msg
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }

    // Reset password & Sign out side-by-side
    Spacer(Modifier.height(2.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        YSecondaryPill(text = "Reset password", onClick = { showReset = true }, modifier = Modifier.weight(1f))
        YSecondaryPill(text = "Sign out", onClick = { showSignOutConfirm = true }, modifier = Modifier.weight(1f))
    }

    Spacer(Modifier.height(10.dp))
    YSecondaryPill(text = "Delete account", destructive = true, onClick = { showDelete = true }, modifier = Modifier.fillMaxWidth())
    Text(
        text = "Photo crop & change lives directly on your Profile card.",
        color = p.textMuted,
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )

    if (showPfpOptions) {
        TwinsAvatarOptionsDialog(
            hasAvatar = hasAvatar,
            onView = { showFullPfp = true },
            onChange = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemove = { showRemovePfpConfirm = true },
            onDismiss = { showPfpOptions = false }
        )
    }
    if (showFullPfp) {
        TwinsPfpViewerDialog(
            displayName = session.displayName,
            username = session.username,
            avatarUrl = effectiveAvatar,
            cacheBustKey = session.updatedAtMs,
            onDismiss = { showFullPfp = false }
        )
    }
    if (showRemovePfpConfirm) {
        TwinsConfirmDialog(
            title = "Remove photo?",
            onDismiss = { showRemovePfpConfirm = false },
            onConfirm = { twins.removeAvatar() }
        )
    }

    cropBitmap?.let { bmp ->
        AvatarCropperModal(
            sourceBitmap = bmp,
            onCancel = { cropBitmap = null },
            onSaveWebp = { bytes ->
                cropBitmap = null
                twins.uploadAvatarWebp(bytes)
            }
        )
    }
    if (showReset) {
        TwinsResetPasswordDialog(
            onSendCode = { email, cb -> twins.sendPasswordResetCode(email, cb) },
            onVerifyCode = { email, code, cb -> twins.verifyRecoveryOtp(email, code, cb) },
            onUpdatePassword = { tok, pw, cb -> twins.updatePassword(tok, pw, cb) },
            onDismiss = { showReset = false }
        )
    }
    if (showSignOutConfirm) {
        TwinsConfirmDialog(
            title = "Sign out?",
            onDismiss = { showSignOutConfirm = false },
            onConfirm = onSignOut
        )
    }
    if (showDelete) {
        TwinsDeleteAccountDialog(
            expectedUsername = session.username.ifBlank { session.friendCode },
            onDismiss = { showDelete = false },
            onConfirmDelete = { twins.deleteAccount {} }
        )
    }
}

@Composable
private fun TwinsFriendsView(
    friends: List<TwinsFriend>,
    isSignedIn: Boolean,
    myCode: String,
    friendBusy: Boolean,
    friendStatusMessage: String,
    friendStatusIsError: Boolean,
    onSignIn: () -> Unit,
    onSendRequestByCode: (String) -> Unit,
    onAccept: (TwinsFriend) -> Unit,
    onReject: (TwinsFriend) -> Unit,
    onBlock: (TwinsFriend) -> Unit,
    onCopyMyCode: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var targetCode by remember { mutableStateOf("") }
    TwinsStepHeader(title = "Friends", badge = "")

    if (!isSignedIn) {
        YMatteCard {
            Text("Sign in to add friends and invite them to Online E2EE rooms.", color = p.textSecondary, fontSize = 13.sp)
            YAccentButton(text = "Sign In to TWINS", onClick = onSignIn, modifier = Modifier.fillMaxWidth())
        }
        return
    }

    YMatteCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Your friend code", color = p.textSecondary, fontSize = 11.5.sp)
                Text(myCode.ifBlank { "YP-0000" }, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            YSecondaryPill(text = "Copy", onClick = onCopyMyCode)
        }
    }

    YMatteCard {
        TwinsInputField(
            label = "Add friend by @username or code",
            value = targetCode,
            placeholder = "@username or YP-XXXX",
            onValueChange = { targetCode = it.take(25) }
        )
        YAccentButton(
            text = if (friendBusy) "Sending..." else "Send Request",
            enabled = !friendBusy && targetCode.trim().removePrefix("@").length >= 3,
            onClick = { onSendRequestByCode(targetCode) },
            modifier = Modifier.fillMaxWidth()
        )
        if (friendStatusMessage.isNotBlank()) {
            Text(
                text = friendStatusMessage,
                color = if (friendStatusIsError) p.destructiveText else p.success,
                fontSize = 11.5.sp
            )
        }
    }

    val pending = friends.filter { it.status == TwinsFriendStatus.PENDING }
    val accepted = friends.filter { it.status == TwinsFriendStatus.ACCEPTED }

    if (pending.isNotEmpty()) {
        Text("Requests (slide left to reject/cancel)", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        YMatteCard {
            pending.forEach { req ->
                TwinsSwipeRow(
                    key = "${req.isIncoming}_${req.displayName}_${req.hashCode()}",
                    actionLabel = if (req.isIncoming) "Reject" else "Cancel",
                    onSwiped = { onReject(req) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TwinsAvatarPfp(initials = req.initials, size = 34.dp)
                            Column {
                                Text(req.displayName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("ID hidden until accepted", color = p.textMuted, fontSize = 10.5.sp)
                            }
                        }
                        if (req.isIncoming) {
                            YSecondaryPill(text = "Accept", selected = true, onClick = { onAccept(req) })
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.surfaceSolid)
                                    .border(1.dp, p.border, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text("Pending", color = p.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    Text("Accepted friends (${accepted.size})", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    YMatteCard {
        if (accepted.isEmpty()) {
            Text("No accepted friends yet. Share your code above or scan inside a room.", color = p.textMuted, fontSize = 12.sp)
        } else {
            accepted.forEach { fr ->
                var showFriendProfile by remember { mutableStateOf(false) }
                var showFriendPfp by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showFriendProfile = true }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TwinsAvatarPfp(
                            initials = fr.initials,
                            localAvatarPath = fr.avatarUrl,
                            size = 34.dp,
                            modifier = Modifier.clickable { showFriendPfp = true }
                        )
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(fr.displayName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                TwinsTierBadgeIcon(tierLevel = fr.tierLevel, size = 16.dp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (fr.username.isNotBlank()) {
                                    Text("@${fr.username}", color = p.textSecondary, fontSize = 10.5.sp)
                                }
                                if (fr.streakDays > 0) {
                                    Text("🔥 ${fr.streakDays}d", color = Color(0xFFFFD60A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text("Remove", color = p.textMuted, fontSize = 11.sp, modifier = Modifier.clickable { onReject(fr) })
                }
                if (showFriendProfile) {
                    TwinsUserProfileDialog(
                        displayName = fr.displayName,
                        username = fr.username,
                        avatarUrl = fr.avatarUrl,
                        statusLabel = "Friend",
                        isOnline = false,
                        tierLevel = fr.tierLevel,
                        streakDays = fr.streakDays,
                        relationship = "friends",
                        inRoom = false, // Never show Mute/Kick/Ban from Friends list
                        isHostViewer = false,
                        onDismiss = { showFriendProfile = false },
                        onAddOrRemoveFriend = { onReject(fr) },
                        onInvite = {},
                        onBlock = { onBlock(fr) }
                    )
                }
                if (showFriendPfp) {
                    TwinsPfpViewerDialog(
                        displayName = fr.displayName,
                        username = fr.username,
                        avatarUrl = fr.avatarUrl,
                        onDismiss = { showFriendPfp = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun TwinsInviteView(
    roomState: TwinsRoomState,
    friends: List<TwinsFriend>,
    onCopyRoom: () -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var invitedKeys by remember { mutableStateOf(emptySet<String>()) }
    TwinsStepHeader(title = "Invite Friends", badge = "${roomState.roomCode} · ${roomState.peerCount} live")
    Text("Accepted friends only · Name & photo", color = p.textSecondary, fontSize = 12.sp)
    YMatteCard {
        if (friends.isEmpty()) {
            Text("Share room code ${roomState.roomCode} + password separately.", color = p.textSecondary, fontSize = 12.5.sp)
            YSecondaryPill(text = "Copy Code", onClick = onCopyRoom, modifier = Modifier.fillMaxWidth())
        } else {
            friends.forEach { fr ->
                val frKey = fr.initials + "_" + fr.displayName
                val isInvited = frKey in invitedKeys
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TwinsAvatarPfp(initials = fr.initials, localAvatarPath = fr.avatarUrl, size = 34.dp)
                        Column {
                            Text(fr.displayName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Friend", color = p.textMuted, fontSize = 10.5.sp)
                        }
                    }
                    YSecondaryPill(
                        text = if (isInvited) "Invited" else "Invite",
                        selected = !isInvited,
                        onClick = {
                            invitedKeys = invitedKeys + frKey
                            onCopyRoom()
                        }
                    )
                }
            }
        }
    }
    TwinsPrivacyBar(text = "End-to-end encrypted room · password never stored")
    YAccentButton(text = "Start (10s Sync)", onClick = onStart, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun TwinsCreateRoomView(
    onlineConfigured: Boolean,
    isSignedIn: Boolean,
    error: String,
    connecting: Boolean,
    onHost: (TwinsTransportMode, String, String, Int, String, Boolean, Boolean) -> Unit,
    onOpenAuth: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var mode by remember { mutableStateOf(TwinsTransportMode.LAN) }
    var roomName by remember { mutableStateOf("Movie Night") }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var maxPeople by remember { mutableIntStateOf(6) }
    var roomCode by remember { mutableStateOf(TwinsCrypto.generateNumericRoomCode()) }
    var autoBurn by remember { mutableStateOf(true) }
    var hostOnly by remember { mutableStateOf(true) }

    val qrBmp = remember(roomCode, mode, maxPeople) {
        val sampleState = TwinsRoomState(roomCode = roomCode, transportMode = mode, maxPeople = maxPeople)
        XiTrueQrCodec.buildPublicShareQrBitmap(sampleState.toQrPayload(), 240)?.asImageBitmap()
    }

    TwinsStepHeader(
        title = "Create Room",
        badge = ""
    )

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TwinsTransportMode.entries.forEach { m ->
            val sel = mode == m
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) p.accentSoft else p.surfaceSolid)
                    .border(1.dp, if (sel) p.accent.copy(alpha = 0.55f) else p.border, RoundedCornerShape(12.dp))
                    .clickable { mode = m },
                contentAlignment = Alignment.Center
            ) {
                Text(m.label, color = if (sel) p.accentText else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (mode == TwinsTransportMode.ONLINE_E2EE && (!onlineConfigured || !isSignedIn)) {
        TwinsPrivacyBar(
            text = if (!onlineConfigured) "Online relay keys not set in local.properties." else "Sign in with Email + OTP required for Online E2EE."
        )
        if (onlineConfigured && !isSignedIn) {
            YSecondaryPill(text = "Sign In Now", selected = true, onClick = onOpenAuth, modifier = Modifier.fillMaxWidth())
        }
    }

    YMatteCard {
        TwinsInputField(label = "Room name", value = roomName, placeholder = "Movie Night", onValueChange = { roomName = it })
        TwinsPasswordInput(
            label = "Password (required · min 4 chars)",
            value = password,
            visible = showPw,
            onToggleVisible = { showPw = !showPw },
            onValueChange = { password = it }
        )
        // 4-segment strength indicator
        val strength = when {
            password.length >= 10 -> 4
            password.length >= 7 -> 3
            password.length >= 4 -> 2
            password.isNotEmpty() -> 1
            else -> 0
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(4) { i ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i < strength) p.success else p.border)
                )
            }
        }

        Text("Max people", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MAX_PEOPLE_CHOICES.forEach { cap ->
                val sel = maxPeople == cap
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) p.accent else p.input)
                        .border(1.dp, if (sel) Color.Transparent else p.border, RoundedCornerShape(10.dp))
                        .clickable { maxPeople = cap },
                    contentAlignment = Alignment.Center
                ) {
                    val tc = if (sel && p.accent == Color.White) Color.Black else if (sel) Color.White else p.textSecondary
                    Text("$cap", color = tc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        YToggleRow(title = "Auto-burn chat on close", subtitle = "Nothing kept after leaving", checked = autoBurn, onCheckedChange = { autoBurn = it })
        YToggleRow(title = "Host controls play / seek", subtitle = "Synced playback timing", checked = hostOnly, onCheckedChange = { hostOnly = it })
    }

    YMatteCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Special 6-digit code", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = roomCode.chunked(1).joinToString(" "),
                color = if (p.accent == Color.White) Color.White else Color(0xFF22C55E),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YSecondaryPill(text = "New code", onClick = { roomCode = TwinsCrypto.generateNumericRoomCode() })
            }
        }
        if (qrBmp != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(134.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(bitmap = qrBmp, contentDescription = "Room QR", modifier = Modifier.fillMaxSize())
            }
        }
        Text(
            text = "Password is never inside the QR — share it separately.",
            color = p.textMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (error.isNotBlank()) Text(error, color = p.destructiveText, fontSize = 12.sp)

    YAccentButton(
        text = if (connecting) "Starting..." else "Start Room",
        enabled = !connecting,
        onClick = { onHost(mode, roomName, password, maxPeople, roomCode, autoBurn, hostOnly) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TwinsJoinRoomView(
    defaultDisplayName: String,
    scannedInvite: TwinsQrInvite?,
    onConsumeInvite: () -> Unit,
    connecting: Boolean,
    error: String,
    onScanQr: () -> Unit,
    onJoin: (TwinsTransportMode, String, String, Int, String, String, String) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var mode by remember { mutableStateOf(TwinsTransportMode.LAN) }
    var code by remember { mutableStateOf("") }
    var hostAddressPort by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(defaultDisplayName) }

    LaunchedEffect(scannedInvite) {
        if (scannedInvite != null) {
            mode = scannedInvite.mode
            code = scannedInvite.code
            hostAddressPort = if (scannedInvite.hostAddress.isNotBlank() && scannedInvite.port > 0) {
                "${scannedInvite.hostAddress}:${scannedInvite.port}"
            } else hostAddressPort
            salt = scannedInvite.saltBase64
            onConsumeInvite()
        }
    }

    TwinsStepHeader(
        title = "Join Room",
        badge = "Scan QR",
        badgeIcon = { TwinsQrIcon(tint = p.accentText, size = 13.dp) },
        onBadgeClick = onScanQr
    )

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TwinsTransportMode.entries.forEach { m ->
            val sel = mode == m
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) p.accentSoft else p.surfaceSolid)
                    .border(1.dp, if (sel) p.accent.copy(alpha = 0.55f) else p.border, RoundedCornerShape(12.dp))
                    .clickable { mode = m },
                contentAlignment = Alignment.Center
            ) {
                Text(m.label, color = if (sel) p.accentText else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    YMatteCard {
        Text("Room code", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        TwinsSixSlotInput(value = code, digitsOnly = false, onValueChange = { code = it.uppercase().take(6) })
        if (mode == TwinsTransportMode.LAN) {
            TwinsInputField(
                label = "Host IP & port (auto-filled by QR)",
                value = hostAddressPort,
                placeholder = "192.168.1.12:44556",
                onValueChange = { hostAddressPort = it }
            )
        }
        TwinsPasswordInput(
            label = "Password",
            value = password,
            visible = showPw,
            onToggleVisible = { showPw = !showPw },
            onValueChange = { password = it }
        )
        TwinsInputField(label = "Your name", value = name, placeholder = "Your name", onValueChange = { name = it })
    }

    if (error.isNotBlank()) Text(error, color = p.destructiveText, fontSize = 12.sp)

    YAccentButton(
        text = if (connecting) "Connecting..." else "Join Room",
        enabled = !connecting,
        onClick = {
            val parts = hostAddressPort.trim().split(":")
            onJoin(
                mode,
                code.trim(),
                parts.getOrNull(0).orEmpty(),
                parts.getOrNull(1)?.toIntOrNull() ?: 0,
                salt,
                password,
                name
            )
        },
        modifier = Modifier.fillMaxWidth()
    )
    YSecondaryPill(
        text = "Scan Room QR",
        leadingIcon = { TwinsQrIcon(tint = p.textPrimary, size = 16.dp) },
        onClick = onScanQr,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TwinsLobbyView(
    roomState: TwinsRoomState,
    selfUserId: String,
    selfDisplayName: String,
    selfAvatarPath: String,
    onToggleReady: () -> Unit,
    onCopyCode: () -> Unit,
    onCopyPassword: () -> Unit,
    onRevealPassword: () -> Unit = {},
    onManualResync: () -> Unit = {},
    onInviteFriends: () -> Unit,
    onAdmitRequest: (String) -> Unit,
    onRejectRequest: (String) -> Unit,
    onKickMember: (String, Boolean) -> Unit,
    onStartCountdown: () -> Unit,
    onOpenChat: () -> Unit,
    onLeave: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var showHostPw by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<TwinsMember?>(null) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    val qrBmp = remember(roomState.roomCode, roomState.hostAddress, roomState.port, roomState.saltBase64) {
        if (roomState.roomCode.isNotBlank()) {
            XiTrueQrCodec.buildPublicShareQrBitmap(roomState.toQrPayload(), 240)?.asImageBitmap()
        } else null
    }

    TwinsStepHeader(
        title = roomState.roomName.ifBlank { "Lobby" },
        badge = "${roomState.roomCode.ifBlank { "------" }} · ${roomState.peerCount} live"
    )
    if (!roomState.roomStarted && roomState.countdownSeconds == 0 && !roomState.connecting) {
        Text(
            text = if (roomState.isHost) "Share code & password, then start when ready" else "Waiting for host to start",
            color = p.textSecondary,
            fontSize = 12.sp
        )
    }

    if (roomState.connecting) {
        YMatteCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                Text("Connecting securely...", color = p.textSecondary, fontSize = 13.sp)
            }
        }
    }

    // Approved 29_TwinsLobby.png: NO countdown timer card — prominent emerald code, Drift ms, and green Sync now button!
    YMatteCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Room code", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = roomState.roomCode.chunked(1).joinToString(" "),
                    color = if (p.accent == Color.White) Color.White else Color(0xFF22C55E),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.accentSoft)
                        .border(1.dp, p.accent.copy(alpha = 0.34f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (roomState.isHost) "HOST" else "MEMBER",
                        color = p.accentText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "Drift: ${roomState.driftMs} ms",
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${roomState.peerCount} watching · ${if (roomState.transportMode == TwinsTransportMode.LAN && roomState.hostAddress.isNotBlank()) "${roomState.hostAddress}:${roomState.port}" else roomState.transportMode.label}",
                color = p.textMuted,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (p.accent == Color.White) Color.White else Color(0xFF22C55E))
                    .clickable(onClick = onManualResync)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Sync now",
                    color = if (p.accent == Color.White) Color.Black else Color(0xFF061A0E),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        if (roomState.isHost && roomState.hostPasswordLocal.isNotBlank()) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Host-only password", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (showHostPw) roomState.hostPasswordLocal else "••••••••",
                        color = p.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TwinsEyeIcon(
                        visible = showHostPw,
                        tint = p.textSecondary,
                        modifier = Modifier.clickable {
                            showHostPw = !showHostPw
                            if (showHostPw && roomState.hostPasswordLocal.isBlank()) onRevealPassword()
                        }
                    )
                    TwinsCopyIcon(tint = p.textSecondary, size = 14.dp, modifier = Modifier.clickable(onClick = onCopyPassword))
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YSecondaryPill(text = "Copy code", onClick = onCopyCode, modifier = Modifier.weight(1f))
            YSecondaryPill(text = "Invite", onClick = onInviteFriends, modifier = Modifier.weight(1f))
        }
        if (qrBmp != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(122.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(bitmap = qrBmp, contentDescription = "Room QR", modifier = Modifier.fillMaxSize())
            }
        }
    }

    YMatteCard {
        Text("Members (${roomState.peerCount} live)", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        val roster = roomState.members.ifEmpty {
            listOf(
                TwinsMember(
                    id = "self",
                    displayName = "You",
                    initials = "Y",
                    avatarUrl = selfAvatarPath,
                    status = if (roomState.isHost) TwinsMemberStatus.HOST else TwinsMemberStatus.READY
                )
            )
        }
        roster.forEach { m ->
            val isMe = (selfUserId.isNotBlank() && m.id == selfUserId) ||
                (roomState.isHost && m.status == TwinsMemberStatus.HOST) ||
                (!roomState.isHost && m.status != TwinsMemberStatus.HOST && m.displayName.equals(selfDisplayName, ignoreCase = true))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isMe) { selectedMember = m }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    TwinsAvatarPfp(
                        initials = m.initials,
                        localAvatarPath = if (isMe && m.avatarUrl.isBlank()) selfAvatarPath else m.avatarUrl,
                        size = 30.dp,
                        isSelf = isMe
                    )
                    Text(m.displayName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    TwinsTierBadgeIcon(tierLevel = m.tierLevel, size = 15.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (m.isReady) Color(0xFF30D158).copy(alpha = 0.14f) else p.input)
                            .border(1.dp, if (m.isReady) Color(0xFF30D158).copy(alpha = 0.32f) else p.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = m.status.label,
                            color = if (m.isReady) Color(0xFF30D158) else p.textSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        YSecondaryPill(
            text = if (roomState.selfReady) "Ready ✓" else "Mark Ready",
            selected = roomState.selfReady,
            onClick = onToggleReady,
            modifier = Modifier.fillMaxWidth()
        )
        selectedMember?.let { target ->
            TwinsUserProfileDialog(
                displayName = target.displayName,
                username = target.username,
                avatarUrl = target.avatarUrl,
                statusLabel = if (target.isReady) "Ready" else "In room",
                isOnline = true,
                tierLevel = target.tierLevel,
                streakDays = target.streakDays,
                relationship = "none",
                inRoom = true,
                isHostViewer = roomState.isHost,
                onDismiss = { selectedMember = null },
                onAddOrRemoveFriend = {},
                onInvite = onInviteFriends,
                onKick = { onKickMember(target.id, false) },
                onBan = { onKickMember(target.id, true) },
                onBlock = { onKickMember(target.id, true) }
            )
        }
        if (showLeaveConfirm) {
            TwinsConfirmDialog(
                title = "Leave room?",
                onDismiss = { showLeaveConfirm = false },
                onConfirm = onLeave
            )
        }
        if (roster.size <= 1 && roomState.error.isBlank() && !roomState.connecting) {
            Text(
                text = "Waiting for others to join with code ${roomState.roomCode} and the exact room password.",
                color = p.textMuted,
                fontSize = 11.sp
            )
        }
    }

    if (roomState.pendingRequests.isNotEmpty()) {
        Text("Requests (slide left to reject)", color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        YMatteCard {
            roomState.pendingRequests.forEach { req ->
                TwinsSwipeRow(key = req.id, actionLabel = "Reject", onSwiped = { onRejectRequest(req.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(req.peerName, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text(req.remoteAddress, color = p.textMuted, fontSize = 10.sp)
                        }
                        YSecondaryPill(text = "Admit", selected = true, onClick = { onAdmitRequest(req.id) })
                    }
                }
            }
        }
    }

    if (roomState.sourceUnavailable) {
        Text("Source unavailable on this device", color = p.destructiveText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    } else if (roomState.hostSilentPaused) {
        Text("Host silent (8s) — paused", color = p.destructiveText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    } else if (roomState.statusNote.isNotBlank()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${roomState.statusNote} · drift ${roomState.driftMs}ms",
                color = p.textMuted,
                fontSize = 11.sp
            )
            if (roomState.transportMode == TwinsTransportMode.ONLINE_E2EE) {
                Text(
                    text = "Resync",
                    color = p.accentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onManualResync)
                )
            }
        }
    }

    if (roomState.error.isNotBlank()) Text(roomState.error, color = p.destructiveText, fontSize = 12.sp)

    YAccentButton(
        text = if (roomState.isHost) "Pick video & launch room" else "Waiting for Host",
        enabled = roomState.isHost && !roomState.connecting,
        onClick = onStartCountdown,
        modifier = Modifier.fillMaxWidth()
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        YSecondaryPill(text = "Open Chat", onClick = onOpenChat, modifier = Modifier.weight(1f))
        YSecondaryPill(text = "Invite", onClick = onInviteFriends, modifier = Modifier.weight(1f))
    }
    YSecondaryPill(
        text = "Leave Room",
        destructive = true,
        enabled = !roomState.isLockedInRoom,
        onClick = onLeave,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TwinsHistoryView(
    sessions: List<TwinsSessionRecord>,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    val fmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    TwinsStepHeader(
        title = "Sessions",
        badge = ""
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("No chat text or passwords saved", color = p.textSecondary, fontSize = 12.sp)
        if (sessions.isNotEmpty()) {
            Text(
                text = "Clear all",
                color = p.accentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onClearAll)
            )
        }
    }

    if (sessions.isEmpty()) {
        YMatteCard {
            Text("No sessions yet", color = p.textMuted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp))
        }
    } else {
        YMatteCard {
            sessions.forEach { rec ->
                TwinsSwipeRow(key = rec.id, actionLabel = "Delete", onSwiped = { onDelete(rec.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                TwinsHeartsIcon(tint = p.accentText, size = 20.dp)
                            }
                            Column {
                                Text(rec.roomName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val d = fmt.format(Date(rec.endedAtMs))
                                Text("$d · ${formatDurationSec(rec.durationSec)} · ${rec.peerCount} live", color = p.textMuted, fontSize = 11.sp)
                            }
                        }
                        Text(
                            text = if (rec.mode.contains("Online", true)) "Online" else "LAN",
                            color = p.textSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
    TwinsPrivacyBar(text = "Slide any session left to delete · never synced")
}

/** Approved 12_Notifications.png inbox wired directly to Supabase `public.notifications`, friend requests & LAN join requests. */
@Composable
private fun TwinsNotificationsView(
    notifications: List<TwinsNotificationItem>,
    incomingFriends: List<TwinsFriend>,
    roomJoinRequests: List<TwinsJoinRequest>,
    isSignedIn: Boolean,
    onAcceptFriend: (TwinsFriend) -> Unit,
    onRejectFriend: (TwinsFriend) -> Unit,
    onAdmitJoin: (String) -> Unit,
    onRejectJoin: (String) -> Unit,
    onDismissNotification: (String) -> Unit,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalYPlayPalette.current
    var isRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(notifications.size, incomingFriends.size, roomJoinRequests.size) {
        isRefreshing = false
    }
    Text("Notifications", color = p.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            onRefresh()
        },
        modifier = Modifier.fillMaxWidth().height(420.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
    if (!isSignedIn && roomJoinRequests.isEmpty()) {
        YMatteCard {
            Text("Sign in to receive friend requests and TWINS room invites.", color = p.textSecondary, fontSize = 13.sp)
            YAccentButton(text = "Sign In", onClick = onSignIn, modifier = Modifier.fillMaxWidth())
        }
        return@Column
    }

    val total = roomJoinRequests.size + incomingFriends.size + notifications.size
    if (total == 0) {
        YMatteCard {
            Text(
                text = "You're all caught up",
                color = p.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            Text(
                text = "Pull down to refresh · Room join requests, invites, and friend requests appear here.",
                color = p.textSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }
        return@Column
    }

    roomJoinRequests.forEach { req ->
        YMatteCard(contentPadding = PaddingValues(13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TwinsAvatarPfp(initials = req.peerName.take(1).uppercase(), size = 38.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(req.peerName, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("Wants to join your room", color = p.gold, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
                YAccentButton(text = "Accept", onClick = { onAdmitJoin(req.id) })
                TwinsCloseIcon(tint = p.textMuted, size = 14.dp, modifier = Modifier.clickable { onRejectJoin(req.id) }.padding(6.dp))
            }
        }
    }

    incomingFriends.forEach { fr ->
        YMatteCard(contentPadding = PaddingValues(13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TwinsAvatarPfp(initials = fr.initials, localAvatarPath = fr.avatarUrl, size = 38.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(fr.displayName, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (fr.username.isNotBlank()) "Friend request · @${fr.username}" else "Friend request",
                        color = p.info,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                YAccentButton(text = "Accept", onClick = { onAcceptFriend(fr) })
                TwinsCloseIcon(tint = p.textMuted, size = 14.dp, modifier = Modifier.clickable { onRejectFriend(fr) }.padding(6.dp))
            }
        }
    }

    notifications.forEach { n ->
        YMatteCard(contentPadding = PaddingValues(13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    TwinsMailIcon(tint = p.accentText, size = 16.dp)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(n.title.ifBlank { "TWINS update" }, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    if (n.body.isNotBlank()) {
                        Text(n.body, color = p.textSecondary, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                TwinsCloseIcon(tint = p.textMuted, size = 14.dp, modifier = Modifier.clickable { onDismissNotification(n.id) }.padding(6.dp))
            }
        }
    }
    }
    }
}

// ---------------------------------------------------------------------------
// Shared Minimal Sub-Components
// ---------------------------------------------------------------------------

@Composable
private fun TwinsStepHeader(
    title: String,
    badge: String,
    badgeIcon: (@Composable () -> Unit)? = null,
    onBadgeClick: (() -> Unit)? = null
) {
    val p = LocalYPlayPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (badge.isNotBlank() || badgeIcon != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.accentSoft)
                    .border(1.dp, p.accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .let { if (onBadgeClick != null) it.clickable(onClick = onBadgeClick) else it }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (badgeIcon != null) badgeIcon()
                if (badge.isNotBlank()) {
                    Text(badge, color = p.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TwinsPrivacyBar(text: String) {
    val p = LocalYPlayPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.input)
            .border(1.dp, p.divider, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TwinsShieldIcon(tint = p.textSecondary, size = 15.dp)
        Text(text, color = p.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun TwinsInputField(
    label: String,
    value: String,
    placeholder: String,
    leading: (@Composable () -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leading != null) leading()
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = p.textMuted, fontSize = 13.sp)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TwinsPasswordInput(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    onValueChange: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.input)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TwinsLockIcon(tint = p.textSecondary, size = 15.dp)
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Enter password", color = p.textMuted, fontSize = 13.sp)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier.size(34.dp).clickable(onClick = onToggleVisible),
                contentAlignment = Alignment.Center
            ) {
                TwinsEyeIcon(visible = visible, tint = p.textSecondary)
            }
        }
    }
}

@Composable
private fun TwinsSixSlotInput(
    value: String,
    digitsOnly: Boolean,
    onValueChange: (String) -> Unit
) {
    val p = LocalYPlayPalette.current
    BasicTextField(
        value = value,
        onValueChange = { raw ->
            val clean = if (digitsOnly) raw.filter { it.isDigit() } else raw.filter { it.isLetterOrDigit() }.uppercase()
            onValueChange(clean.take(6))
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (digitsOnly) KeyboardType.Number else KeyboardType.Ascii),
        decorationBox = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(6) { idx ->
                    val ch = value.getOrNull(idx)?.toString().orEmpty()
                    val isActive = idx == value.length.coerceAtMost(5)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.input)
                            .border(1.2.dp, if (isActive) p.accent else p.border, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(ch, color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TwinsSwipeRow(
    key: String,
    actionLabel: String,
    onSwiped: () -> Unit,
    content: @Composable () -> Unit
) {
    val p = LocalYPlayPalette.current
    var offsetX by remember(key) { mutableFloatStateOf(0f) }
    val animX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "twins_swipe_row"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.accent)
    ) {
        Text(
            text = actionLabel,
            color = if (p.accent == Color.White) Color.Black else Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(animX.roundToInt(), 0) }
                .fillMaxWidth()
                .background(p.input)
                .pointerInput(key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (offsetX < -120f) onSwiped()
                            else offsetX = 0f
                        },
                        onHorizontalDrag = { _, drag ->
                            offsetX = (offsetX + drag).coerceAtMost(0f)
                        }
                    )
                }
        ) {
            content()
        }
    }
}

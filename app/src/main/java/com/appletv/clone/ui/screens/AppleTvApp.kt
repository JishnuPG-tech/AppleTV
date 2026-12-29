package com.appletv.clone.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.appletv.clone.ui.components.applePressScale
import com.appletv.clone.ui.components.appleSpring
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.appletv.clone.R
import com.appletv.clone.ui.components.GlassNavBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.appletv.clone.data.ExploreCategories
import com.appletv.clone.data.MediaItem
import com.appletv.clone.data.TvTab
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.theme.SfProRoundedFamily

private val LocalProfilePhotoUri = androidx.compose.runtime.compositionLocalOf { "" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppleTvApp(viewModel: AppleTvViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 0=Starting, 1=Email, 2=Password, 3=Welcome, 4=Tour(0..5), 5=Profile, 6=Genres, 7=Home
    var onboardingStep by remember { mutableStateOf(if (state.onboardingComplete) 7 else 0) }
    var tourPage by remember { mutableStateOf(0) }
    var signInEmail by remember { mutableStateOf(state.userEmail) }
    var signInPassword by remember { mutableStateOf("") }
    var profileName by remember { mutableStateOf(state.profileName) }
    var isKidsProfile by remember { mutableStateOf(false) }
    var selectedGenres by remember { mutableStateOf(setOf("Sci-Fi", "Drama", "Action")) }

    val hazeState = remember { HazeState() }

    BackHandler(
        enabled = state.playerItem != null ||
            state.showProfileSheet ||
            state.detailItem != null ||
            (onboardingStep == 7 && state.selectedTab != TvTab.HOME),
    ) {
        when {
            state.playerItem != null -> viewModel.closePlayer()
            state.showProfileSheet -> viewModel.closeProfileSheet()
            state.detailItem != null -> viewModel.closeDetail()
            state.selectedTab != TvTab.HOME -> viewModel.selectTab(TvTab.HOME)
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalProfilePhotoUri provides state.profilePhotoUri) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Instant, zero-bleed, opaque tab switch (prevents outgoing page sections from showing during transitions).
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                when (state.selectedTab) {
                    TvTab.HOME -> HomeScreen(state, viewModel)
                    TvTab.ORIGINALS -> OriginalsScreen(state, viewModel)
                    TvTab.STORE -> StoreScreen(state, viewModel)
                    TvTab.LIBRARY -> LibraryScreen(state, viewModel)
                    TvTab.SEARCH -> SearchScreen(state, viewModel)
                }
            }

            if (onboardingStep == 7 && state.playerItem == null && !state.showProfileSheet) {
                GlassNavBar(
                    haze = hazeState,
                    selectedTab = state.selectedTab,
                    onSelect = viewModel::selectTab,
                    onSearch = { viewModel.selectTab(TvTab.SEARCH) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp),
                )
            }

            // Floating Liquid Glass download feedback pill (Download started / Paused / Resumed / Already downloaded)
            AnimatedVisibility(
                visible = state.downloadBannerMessage != null,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it },
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 20.dp, end = 20.dp),
            ) {
                dev.liquiddroid.compose.LiquidPane {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = Color(0xFF3EA6FF),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.downloadBannerMessage.orEmpty(),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Detail Sheet
            val context = LocalContext.current
            state.detailItem?.let { item ->
                val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = viewModel::closeDetail,
                    sheetState = detailSheetState,
                    containerColor = Color.Black,
                ) {
                    DetailSheetContent(
                        item = item,
                        inWatchlist = item.id in state.watchlistIds,
                        onPlay = { viewModel.openPlayer(item) },
                        onToggleWatchlist = { viewModel.toggleWatchlist(item.id) },
                        onDownload = { viewModel.enqueueDownload(context, item) },
                        onPlayEpisode = { ep -> viewModel.openPlayer(item, ep) },
                        onDownloadEpisode = { ep ->
                            viewModel.enqueueDownload(
                                context = context,
                                item = item,
                                episode = ep,
                                downloadKey = "${item.id}_s${ep.season}_e${ep.number}",
                                displayTitle = "${item.title} S${ep.season}E${ep.number}",
                            )
                        },
                    )
                }
            }

            // Fast In-Tree Full-Screen Settings Overlay (0ms window creation lag)
            AnimatedVisibility(
                visible = state.showProfileSheet,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it },
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Settings",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { viewModel.closeProfile() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ProfileSheetContent(
                            darkTheme = state.darkTheme,
                            serverUrl = state.serverUrl,
                            apiKey = state.apiKey,
                            isSyncing = state.isSyncing,
                            syncStatus = state.syncStatus,
                            profilePhotoUri = state.profilePhotoUri,
                            onUpdateProfilePhoto = viewModel::updateProfilePhoto,
                            onToggleTheme = viewModel::toggleTheme,
                            onSaveAndSync = viewModel::saveServerConfigAndSync,
                            onSignOut = {
                                viewModel.signOut()
                                onboardingStep = 0
                            },
                        )
                    }
                }
            }

            // Fullscreen Player Overlay (Always on top of all windows, including ModalBottomSheet)
            val currentPlayerItem = state.playerItem
            if (currentPlayerItem != null) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = viewModel::closePlayer,
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false,
                    ),
                ) {
                    PlayerOverlay(
                        item = currentPlayerItem,
                        episodeTitle = state.playerEpisode?.title ?: "",
                        streamUrl = state.playerEpisode?.streamUrl ?: currentPlayerItem.streamUrl,
                        isPlaying = state.isPlaying,
                        progress = state.playerProgress,
                        onClose = viewModel::closePlayer,
                        onTogglePlay = viewModel::togglePlayPause,
                        onSeek = viewModel::seekTo,
                        onSaveProgress = { pos, dur ->
                            viewModel.saveProgressToServer(
                                itemId = currentPlayerItem.id,
                                episodeNumber = state.playerEpisode?.number ?: 0,
                                positionMs = pos,
                                durationMs = dur,
                            )
                        },
                    )
                }
            }

            // Full-screen opaque touch blocker: Home is completely hidden & unreachable until onboarding finishes
            if (onboardingStep in 0..6) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) {}
                )
            }

            // Frame 1 (Figma 12:117): Mobile Starting Page with REAL tilted poster mosaic & Ken Burns motion
            AnimatedVisibility(
                visible = onboardingStep == 0,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(350)),
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "mosaic_motion")
                val driftScale by infiniteTransition.animateFloat(
                    initialValue = 1.05f,
                    targetValue = 1.16f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(14000, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "drift_scale",
                )
                val driftX by infiniteTransition.animateFloat(
                    initialValue = -18f,
                    targetValue = 18f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(18000, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "drift_x",
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    val catalogPosters = remember(state.catalog) {
                        state.catalog.mapNotNull { it.posterUrl?.takeIf(String::isNotBlank) }.shuffled()
                    }
                    if (catalogPosters.size >= 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = -10f
                                    scaleX = driftScale + 0.14f
                                    scaleY = driftScale + 0.14f
                                    translationX = driftX
                                },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            repeat(3) { col ->
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    repeat(4) { row ->
                                        val url = catalogPosters[(col * 4 + row) % catalogPosters.size]
                                        AsyncImage(
                                            model = url,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp)),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Image(
                            painter = painterResource(R.drawable.starting_mosaic),
                            contentDescription = "Apple TV+ Featured Mosaic",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = driftScale
                                    scaleY = driftScale
                                    translationX = driftX
                                },
                        )
                    }

                    // Smooth dark scrim over mosaic (matches screenshot contrast)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.88f),
                                    0.18f to Color.Black.copy(alpha = 0.35f),
                                    0.55f to Color.Black.copy(alpha = 0.55f),
                                    0.85f to Color.Black.copy(alpha = 0.92f),
                                    1f to Color.Black,
                                )
                            ),
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top bar: rounded tv box + centered Apple TV+ (no top-right Sign in button)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.apple_tv_logo),
                                    contentDescription = "Apple TV",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Text("Apple TV+", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.size(34.dp))
                        }

                        // Left-aligned Apple TV logo above mosaic
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.CenterStart) {
                            Icon(
                                painter = painterResource(R.drawable.apple_tv_logo),
                                contentDescription = "Apple TV+",
                                tint = Color.White,
                                modifier = Modifier.size(92.dp),
                            )
                        }

                        // Bottom-left offer copy + #D9D9D9 rounded button
                        Column(modifier = Modifier.padding(bottom = 26.dp)) {
                            Text(
                                "Unlimited Cinema.\nFree on Your Server.",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Enjoy exclusive shows with movies and TV shows — with new releases and no ads.",
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { onboardingStep = 1 },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFD9D9D9),
                                    contentColor = Color.Black,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp).widthIn(min = 180.dp),
                            ) {
                                Text("Sign In", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Solid backdrop behind all sign-in/onboarding steps so HomeScreen never flashes through during crossfades
            if (onboardingStep in setOf(1, 2, 3, 4, 5, 6, 8)) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1C1C1E)))
            }

            // Step 1: Apple Account — Email or Phone Number (matches reference Image 1)
            AnimatedVisibility(
                visible = onboardingStep == 1,
                enter = fadeIn(tween(240)) + slideInVertically(tween(280)) { it / 10 },
                exit = fadeOut(tween(180)),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.92f)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(Color(0xFF1C1C1E))
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(
                                    onClick = { onboardingStep = 0 },
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Apple Account",
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Sign in with an email or phone number to use App Store, Apple TV, and other Apple services.",
                                color = Color(0xFFA6A6AC),
                                fontSize = 18.sp,
                                lineHeight = 23.sp,
                            )
                            Spacer(Modifier.height(28.dp))
                            OutlinedTextField(
                                value = signInEmail,
                                onValueChange = { signInEmail = it },
                                placeholder = { Text("Email or Phone Number", color = Color(0xFF8E8E93), fontSize = 16.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF2C2C2E),
                                    unfocusedContainerColor = Color(0xFF2C2C2E),
                                    focusedBorderColor = Color(0xFF0A84FF),
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Column {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Your Apple Account information is used to enable Apple services when you sign in, including syncing watch progress and your watchlist.",
                                color = Color(0xFF8E8E93),
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                            )
                            Text("See how your data is managed...", color = Color(0xFF0A84FF), fontSize = 11.5.sp)
                            Spacer(Modifier.height(18.dp))
                            val isEmailValid = android.util.Patterns.EMAIL_ADDRESS
                                .matcher(signInEmail.trim())
                                .matches()
                            if (signInEmail.isNotBlank() && !isEmailValid) {
                                Text(
                                    text = "Please enter a valid email address.",
                                    color = Color(0xFFFF453A),
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                            val canProceedEmail = isEmailValid
                            Button(
                                onClick = { if (canProceedEmail) onboardingStep = 2 },
                                enabled = canProceedEmail,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0A84FF),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFF3A3A3C),
                                    disabledContentColor = Color(0xFF8E8E93),
                                ),
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) { Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                            var showRegisterSheet by remember { mutableStateOf(false) }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Register",
                                color = Color(0xFF0A84FF),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .clickable { showRegisterSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            if (showRegisterSheet) {
                                com.appletv.clone.ui.components.RegisterSheet(
                                    onRegister = { name, email, password, photoUri, onDone ->
                                        viewModel.register(name, email, password, photoUri) { ok, err ->
                                            onDone(ok, err)
                                            if (ok) {
                                                showRegisterSheet = false
                                                onboardingStep = 7
                                            }
                                        }
                                    },
                                    onDismiss = { showRegisterSheet = false },
                                )
                            }
                        }
                    }
                }
            }

            // Step 2: Apple Account — Password (matches reference Image 2)
            AnimatedVisibility(
                visible = onboardingStep == 2,
                enter = fadeIn(tween(240)) + slideInVertically(tween(280)) { it / 12 },
                exit = fadeOut(tween(180)),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.92f)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(Color(0xFF1C1C1E))
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onboardingStep = 1 },
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { onboardingStep = 0 },
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Apple Account",
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Sign in with an email or phone number to use App Store, Apple TV, and other Apple services.",
                                color = Color(0xFFA6A6AC),
                                fontSize = 18.sp,
                                lineHeight = 23.sp,
                            )
                            Spacer(Modifier.height(28.dp))
                            // Grouped 2-row card: entered email + password
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF2C2C2E)),
                            ) {
                                Text(
                                    text = signInEmail.ifBlank { "name@example.com" },
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 16.sp,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                                var passwordVisible by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = signInPassword,
                                    onValueChange = { signInPassword = it },
                                    placeholder = { Text("Password", color = Color(0xFF8E8E93), fontSize = 16.sp) },
                                    visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                                tint = Color(0xFF8E8E93),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Column {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Your Apple Account information is used to enable Apple services when you sign in, including syncing watch progress and your watchlist.",
                                color = Color(0xFF8E8E93),
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                            )
                            Text("See how your data is managed...", color = Color(0xFF0A84FF), fontSize = 11.5.sp)
                            Spacer(Modifier.height(14.dp))
                            state.authError?.let { err ->
                                Text(
                                    text = err,
                                    color = Color(0xFFFF453A),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                )
                            }
                            val isPasswordValid = signInPassword.length >= 6
                            if (signInPassword.isNotEmpty() && !isPasswordValid) {
                                Text(
                                    text = "Password must be at least 6 characters.",
                                    color = Color(0xFFFF453A),
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                )
                            }
                            val canSignIn = isPasswordValid && !state.authLoading
                            Button(
                                onClick = {
                                    if (canSignIn) {
                                        viewModel.signIn(signInEmail, signInPassword) {
                                            onboardingStep = 8
                                        }
                                    }
                                },
                                enabled = canSignIn,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0A84FF),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFF3A3A3C),
                                    disabledContentColor = Color(0xFF8E8E93),
                                ),
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) { Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                            var showRegisterSheet by remember { mutableStateOf(false) }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Register",
                                color = Color(0xFF0A84FF),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .clickable { showRegisterSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            if (showRegisterSheet) {
                                com.appletv.clone.ui.components.RegisterSheet(
                                    onRegister = { name, email, password, photoUri, onDone ->
                                        viewModel.register(name, email, password, photoUri, onDone)
                                    },
                                    onDismiss = { showRegisterSheet = false },
                                )
                            }
                        }
                    }
                }
            }

            // Reliable parent-scoped timer for Step 8 ("Signing in..." animated screen)
            LaunchedEffect(onboardingStep) {
                if (onboardingStep == 8) {
                    kotlinx.coroutines.delay(3600)
                    onboardingStep = 3
                }
            }

            // Step 8: 4-ring wave-rippling rainbow DotHalo "Signing in…" screen
            com.appletv.clone.ui.components.SignInLoading(visible = onboardingStep == 8)

            // Step 3 (Image 2): Welcome to Apple TV (tailored to actual app features, no MLS)
            AnimatedVisibility(
                visible = onboardingStep == 3,
                enter = fadeIn(tween(520, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(240)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF1C1C1E))
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
                        Text(
                            "Welcome to Apple TV",
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                        )
                        Spacer(Modifier.height(34.dp))
                        listOf(
                            Triple(null, "TV Shows & Series", "Stream complete seasons with automatic episode grouping, descriptions, and artwork."),
                            Triple("apple_tv", "Apple TV Experience", "Smooth 4K HDR playback with fast seeking, audio tracks, and subtitles."),
                            Triple("movie", "Movies & Library", "Explore your entire movie collection with cast & crew, ratings, and synced watch progress."),
                        ).forEach { (kind, title, desc) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 26.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFF0A84FF).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when (kind) {
                                        "apple_tv" -> Icon(
                                            painter = painterResource(R.drawable.apple_tv_logo),
                                            contentDescription = "Apple TV",
                                            tint = Color(0xFF0A84FF),
                                            modifier = Modifier.size(24.dp),
                                        )
                                        "movie" -> Icon(Icons.Filled.Movie, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(22.dp))
                                        else -> Icon(Icons.Filled.Tv, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(desc, color = Color.White.copy(alpha = 0.58f), fontSize = 14.sp, lineHeight = 19.sp)
                                }
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Groups, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Your playback history and preferences are used to personalize your experience and keep your library in sync.",
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 15.sp,
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = {
                                viewModel.completeOnboarding(signInEmail, state.profileName)
                                onboardingStep = 7
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF), contentColor = Color.White),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(52.dp).requiredHeight(52.dp),
                        ) {
                            Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Step 4 (Image 3): Allow Notifications Screen
            AnimatedVisibility(
                visible = onboardingStep == 4,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(200)),
            ) {
                val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                ) { _ ->
                    viewModel.completeOnboarding(signInEmail, state.profileName)
                    onboardingStep = 7
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF141416))
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(Modifier.height(12.dp))

                    // Mock lock-screen notification card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(220.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color(0xFF232326)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(R.drawable.apple_tv_logo), contentDescription = "Apple TV", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                Box(Modifier.fillMaxWidth(0.45f).height(8.dp).clip(CircleShape).background(Color.White.copy(0.32f)))
                                Box(Modifier.fillMaxWidth(0.92f).height(7.dp).clip(CircleShape).background(Color.White.copy(0.20f)))
                                Box(Modifier.fillMaxWidth(0.76f).height(7.dp).clip(CircleShape).background(Color.White.copy(0.20f)))
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Keep Up with Your\nShows & Movies",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            lineHeight = 31.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Allow notifications about new movies, series premieres, and updates added to your library.",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp,
                        )
                        Spacer(Modifier.height(30.dp))
                        Button(
                            onClick = {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.completeOnboarding(signInEmail, state.profileName)
                                    onboardingStep = 7
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF), contentColor = Color.White),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = {
                            viewModel.completeOnboarding(signInEmail, state.profileName)
                            onboardingStep = 7
                        }) {
                            Text("Not Now", color = Color(0xFF0A84FF), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Step 5 (10th & 11th images): Profile Choosing Screen
            AnimatedVisibility(
                visible = onboardingStep == 5,
                enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 16 },
                exit = fadeOut(tween(220)),
            ) {
                val avatars = listOf(
                    "JP" to Color(0xFFCCC1F0),
                    "MK" to Color(0xFFA7F3D0),
                    "SK" to Color(0xFFFDE68A),
                    "AR" to Color(0xFFBFDBFE),
                    "KD" to Color(0xFFFBCFE8),
                )
                var selectedAvatar by remember { mutableStateOf(0) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.apple_tv_logo),
                            contentDescription = "Apple TV",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                        Text("Apple TV+", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }

                    Spacer(Modifier.height(34.dp))
                    Text("Create your first profile", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Choose your avatar and personalize your viewing experience",
                        color = Color(0xFFA6A6A6),
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    Spacer(Modifier.height(28.dp))
                    var createProfilePhotoUri by remember { mutableStateOf<android.net.Uri?>(null) }
                    val createPhotoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
                    ) { uri -> createProfilePhotoUri = uri }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        avatars.forEachIndexed { idx, (initials, bg) ->
                            val isSelected = idx == selectedAvatar && createProfilePhotoUri == null
                            val size by animateDpAsState(if (idx == selectedAvatar) 96.dp else 56.dp, tween(250), label = "av")
                            Box(
                                modifier = Modifier
                                    .size(size)
                                    .clip(CircleShape)
                                    .background(bg.copy(alpha = if (idx == selectedAvatar) 1f else 0.5f))
                                    .clickable {
                                        selectedAvatar = idx
                                        createProfilePhotoUri = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (idx == selectedAvatar && createProfilePhotoUri != null) {
                                    AsyncImage(
                                        model = createProfilePhotoUri,
                                        contentDescription = "Profile Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        initials,
                                        color = Color.Black,
                                        fontFamily = SfProRoundedFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isSelected) 28.sp else 16.sp,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    TextButton(
                        onClick = {
                            createPhotoPicker.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null, tint = Color(0xFF0A84FF), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (createProfilePhotoUri != null) "Change Photo from Device" else "Upload Photo from Device",
                            color = Color(0xFF0A84FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Name", color = Color(0xFFA1A0A0)) },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF444448),
                            unfocusedContainerColor = Color(0xFF444448),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF007AFF),
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Make this a kid's profile", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        dev.liquiddroid.compose.LiquidSwitch(checked = isKidsProfile, onCheckedChange = { isKidsProfile = it })
                    }

                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { onboardingStep = 6 },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF007AFF),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            // Step 6 (Figma 147:74): Mobile Genre Selection Screen
            AnimatedVisibility(
                visible = onboardingStep == 6,
                enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 16 },
                exit = fadeOut(tween(220)),
            ) {
                val allGenres = listOf(
                    "Action" to listOf(Color(0xFF450A0A), Color(0xFFDC2626)),
                    "Sci-Fi" to listOf(Color(0xFF0F172A), Color(0xFF2563EB)),
                    "Drama" to listOf(Color(0xFF3F1D2E), Color(0xFFBE123C)),
                    "Comedy" to listOf(Color(0xFF78350F), Color(0xFFF59E0B)),
                    "Thriller" to listOf(Color(0xFF1F2937), Color(0xFF4B5563)),
                    "Animation" to listOf(Color(0xFF1E1B4B), Color(0xFF7C3AED)),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.apple_tv_logo),
                            contentDescription = "Apple TV",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                        Text("Apple TV+", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(28.dp))
                    Text("Choose your favorite genres", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Pick genres to personalize your recommendations",
                        color = Color(0xFFA6A6A6),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(22.dp))
                    allGenres.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { (genre, colors) ->
                                val picked = genre in selectedGenres
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(colors))
                                        .clickable {
                                            selectedGenres = if (picked) selectedGenres - genre else selectedGenres + genre
                                        }
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        genre,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.align(Alignment.BottomStart),
                                    )
                                    if (picked) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.align(Alignment.TopEnd).size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { onboardingStep = 5 },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text("Back", color = Color.White)
                        }
                        Button(
                            onClick = {
                                viewModel.completeOnboarding(signInEmail, profileName)
                                onboardingStep = 7
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF007AFF), contentColor = Color.White),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text("Continue", fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
    }
}

private fun tabIcon(tab: TvTab): ImageVector = when (tab) {
    TvTab.HOME -> Icons.Filled.Home
    TvTab.ORIGINALS -> Icons.Filled.Tv
    TvTab.STORE -> Icons.Filled.ShoppingBag
    TvTab.LIBRARY -> Icons.Filled.VideoLibrary
    TvTab.SEARCH -> Icons.Filled.Search
}

@Composable
internal fun ScreenHeader(title: String, onProfileClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.50f),
                    1f to Color.Transparent,
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        )
        if (onProfileClick != null) {
            val currentPhotoUri = LocalProfilePhotoUri.current
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF7B93C9), Color(0xFF9EA8E0))))
                    .clickable(onClick = onProfileClick),
                contentAlignment = Alignment.Center,
            ) {
                if (currentPhotoUri.isNotBlank()) {
                    AsyncImage(
                        model = currentPhotoUri,
                        contentDescription = "Profile",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text("JP", color = Color.White, fontFamily = SfProRoundedFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}



@Composable
internal fun RailTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun LibraryRow(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun MediaCard(
    item: MediaItem,
    tall: Boolean,
    showProgress: Boolean,
    rank: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .width(162.dp)
            .applePressScale()
            .clickable(onClick = onClick),
    ) {
        val imageUrl = remember(item.posterUrl, item.backdropUrl, tall) {
            if (tall) item.posterUrl else (item.backdropUrl ?: item.posterUrl)
        }
        val context = LocalContext.current
        val imageRequest = remember(imageUrl, context) {
            if (imageUrl.isNullOrBlank()) null else {
                coil.request.ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(150)
                    .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                    .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                    .build()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (tall) 208.dp else 96.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1C1C1E)),
        ) {
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (rank != null) {
                Text(
                    "$rank",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                )
            }
            if (showProgress && item.progress > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(8.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(0.32f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.progress)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun appleSkeletonBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "apple_skeleton")
    val x by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeleton_x",
    )
    return Brush.linearGradient(
        colors = listOf(Color(0xFF141416), Color(0xFF242428), Color(0xFF141416)),
        start = androidx.compose.ui.geometry.Offset(x, 0f),
        end = androidx.compose.ui.geometry.Offset(x + 300f, 300f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroThemeSubtitle(item: MediaItem) {
    val isSeriesHero = item.genre.startsWith("Series", ignoreCase = true) ||
        item.genre.contains("TV", ignoreCase = true) ||
        item.episodes.size > 1
    val typeLabel = if (isSeriesHero) "TV Show" else "Movie"

    val genericTokens = setOf(
        "series", "movie", "movies", "tv show", "tv", "telegram", "apple",
        "original", "apple original", "store", "premiere", "4k", "4k premiere", "media",
    )

    val fromGenre = item.genre
        .split(",", "/", "·", "|", "-")
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.lowercase() !in genericTokens }

    val fromEyebrow = if (fromGenre.isEmpty()) {
        item.eyebrow
            .split(",", "/", "·", "|", "-")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in genericTokens }
            .map { token -> token.lowercase().replaceFirstChar { it.uppercase() } }
    } else {
        emptyList()
    }

    val themes = (fromGenre.ifEmpty { fromEyebrow }).distinct().take(2)
    val parts = buildList {
        add(typeLabel)
        if (themes.isNotEmpty()) {
            addAll(themes)
        } else if (item.year.isNotBlank() && item.year != "—") {
            add(item.year)
        }
    }

    val certBadge = item.rating.takeIf {
        it.isNotBlank() &&
            !it.contains(".") &&
            !it.equals("NR", ignoreCase = true) &&
            !it.equals("IMDb", ignoreCase = true) &&
            !it.equals("TMDB", ignoreCase = true)
    } ?: if (isSeriesHero) "TV-14" else "PG-13"

    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            text = parts.joinToString(" · "),
            color = Color.White.copy(0.88f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(
            modifier = Modifier
                .border(1.dp, Color.White.copy(0.75f), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = certBadge,
                color = Color.White.copy(0.88f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 10.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        val pLogo = item.providerLogoUrl
        if (!pLogo.isNullOrBlank()) {
            AsyncImage(
                model = pLogo,
                contentDescription = item.providerName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredSize(18.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}


@Composable
private fun ProfileSheetContent(
    darkTheme: Boolean,
    serverUrl: String,
    apiKey: String,
    isSyncing: Boolean,
    syncStatus: String,
    profilePhotoUri: String = "",
    onUpdateProfilePhoto: (String) -> Unit = {},
    onToggleTheme: () -> Unit,
    onSaveAndSync: (String, String) -> Unit,
    onSignOut: () -> Unit = {},
) {
    val photoCtx = LocalContext.current
    val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dest = java.io.File(photoCtx.filesDir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                // Clean up older avatar files so internal storage stays tidy
                photoCtx.filesDir.listFiles { f -> f.name.startsWith("profile_avatar_") }?.forEach { it.delete() }
                photoCtx.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() > 0L) {
                    onUpdateProfilePhoto(android.net.Uri.fromFile(dest).toString())
                }
            }
        }
    }
    var activePage by remember { mutableStateOf("main") }
    var urlInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var keyInput by remember(apiKey) { mutableStateOf(apiKey) }
    var wifiOnly by remember { mutableStateOf(true) }
    var downloadQuality by remember { mutableStateOf("High (1080p)") }
    var audioLang by remember { mutableStateOf("English") }
    var spatialAudio by remember { mutableStateOf(true) }
    var signLanguage by remember { mutableStateOf(false) }
    var restrictionsEnabled by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp).padding(bottom = 28.dp)) {
        if (activePage != "main") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { activePage = "main" }
                    .padding(bottom = 12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text("Settings", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
            }
        }

        val prefsCtx = LocalContext.current
        val apiCfg = remember(prefsCtx) { com.appletv.clone.data.ApiConfig(prefsCtx) }
        var profileName by remember(apiCfg.profileName) { mutableStateOf(apiCfg.profileName) }
        var avatarIndex by remember { mutableIntStateOf(0) }
        val avatarGradients = listOf(
            listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6)),
            listOf(Color(0xFFFF375F), Color(0xFFFF9F0A)),
            listOf(Color(0xFF30D158), Color(0xFF0A84FF)),
            listOf(Color(0xFFBF5AF2), Color(0xFFFF375F)),
        )
        val profileInitials = profileName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "TV" }

        when (activePage) {
            "main" -> {
                val prefsCtx = LocalContext.current
                val apiCfg = remember(prefsCtx) { com.appletv.clone.data.ApiConfig(prefsCtx) }
                val storedEmail = apiCfg.userEmail.ifBlank { "Apple Account" }
                var notifNewReleases by remember { mutableStateOf(apiCfg.notifNewReleases) }
                var notifReminders by remember { mutableStateOf(apiCfg.notifReminders) }
                var notifDownloads by remember { mutableStateOf(apiCfg.notifDownloads) }
                var downloadPath by remember { mutableStateOf(apiCfg.downloadPath) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Profile Card (matching reference Image 1 & 2)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .applePressScale()
                            .clickable { activePage = "account" }
                            .padding(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(avatarGradients[avatarIndex % avatarGradients.size])),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (profilePhotoUri.isNotBlank()) {
                                AsyncImage(
                                    model = profilePhotoUri,
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(profileInitials, color = Color.White, fontFamily = SfProRoundedFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(profileName, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(storedEmail, color = Color.White.copy(alpha = 0.56f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.4f))
                    }

                    // Grouped Streaming & Playback card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(horizontal = 14.dp),
                    ) {
                        SettingsNavRow("Account", "Edit name & profile photo") { activePage = "account" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Server & Sync", serverUrl.ifBlank { "Default Server" }) { activePage = "server" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Audio & Languages", "$audioLang · ${if (spatialAudio) "Atmos" else "Stereo"}") { activePage = "audio" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Downloads", "$downloadQuality · $downloadPath") { activePage = "downloads" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Notifications", if (notifNewReleases || notifReminders) "On" else "Off") { activePage = "notifications" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Content Restrictions", if (restrictionsEnabled) "Enabled" else "Off") { activePage = "restrictions" }
                    }

                    // Grouped Appearance, Privacy & Licenses card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(horizontal = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Dark Appearance", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                            dev.liquiddroid.compose.LiquidSwitch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Privacy Policy", "How your data is handled") { activePage = "privacy" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Licenses & Attribution", "TMDB, JustWatch & open source") { activePage = "licenses" }
                    }

                    // Bottom Sign out destructive pill card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .applePressScale()
                            .clickable {
                                apiCfg.onboardingComplete = false
                                apiCfg.userEmail = ""
                                apiCfg.authToken = ""
                                onSignOut()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color(0xFFFF453A), modifier = Modifier.size(18.dp))
                        Text("Sign out", color = Color(0xFFFF453A), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            "notifications" -> {
                val nCtx = LocalContext.current
                val nCfg = remember(nCtx) { com.appletv.clone.data.ApiConfig(nCtx) }
                var newRel by remember { mutableStateOf(nCfg.notifNewReleases) }
                var rems by remember { mutableStateOf(nCfg.notifReminders) }
                var dls by remember { mutableStateOf(nCfg.notifDownloads) }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Notifications", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(horizontal = 14.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("New Releases", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                                Text("Get notified when new movies & episodes arrive.", color = Color.White.copy(0.55f), fontSize = 12.5.sp)
                            }
                            dev.liquiddroid.compose.LiquidSwitch(checked = newRel, onCheckedChange = { newRel = it; nCfg.notifNewReleases = it })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Upcoming Reminders", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                                Text("Alerts for titles you tapped Remind Me on.", color = Color.White.copy(0.55f), fontSize = 12.5.sp)
                            }
                            dev.liquiddroid.compose.LiquidSwitch(checked = rems, onCheckedChange = { rems = it; nCfg.notifReminders = it })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Download Complete", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                                Text("Notify when offline downloads finish.", color = Color.White.copy(0.55f), fontSize = 12.5.sp)
                            }
                            dev.liquiddroid.compose.LiquidSwitch(checked = dls, onCheckedChange = { dls = it; nCfg.notifDownloads = it })
                        }
                    }
                }
            }

            "privacy" -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Privacy Policy", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Your Data Stays Yours", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Your profile name, custom photo, watchlist, watch progress, and preferences are stored locally on your device. No personal analytics or tracking data is sold or shared.",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }

            "licenses" -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Licenses & Attribution", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("TMDB & JustWatch", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "This product uses the TMDB API but is not endorsed or certified by TMDB. Streaming provider availability is supplied by JustWatch.",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        Text("Open Source Libraries", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Jetpack Compose · AndroidX Media3 ExoPlayer · Coil · Haze Liquid Glass · Axum · Grammers",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            "account" -> {
                val accCtx = LocalContext.current
                val accCfg = remember(accCtx) { com.appletv.clone.data.ApiConfig(accCtx) }
                var nameInput by remember { mutableStateOf(accCfg.profileName) }
                val emailText = accCfg.userEmail.ifBlank { "Not signed in" }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Account",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(22.dp))

                    // Clean circular avatar (no EDIT overlay, no 4 colored circle swatches)
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1C1C1E))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (profilePhotoUri.isNotBlank()) {
                            AsyncImage(
                                model = profilePhotoUri,
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = profileInitials,
                                color = Color.White,
                                fontFamily = SfProRoundedFamily,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = emailText,
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C1C1E), contentColor = Color.White),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 9.dp),
                    ) {
                        Text(
                            if (profilePhotoUri.isNotBlank()) "Edit photo" else "Add photo",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (profilePhotoUri.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Remove Photo",
                            color = Color(0xFFFF453A),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onUpdateProfilePhoto("") }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    // Unified #1C1C1E grouped card with prefilled Name & Email
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E)),
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = {
                                nameInput = it
                                accCfg.profileName = it.ifBlank { "Jishnu PG" }
                                profileName = accCfg.profileName
                            },
                            label = { Text("Full name", color = Color.White.copy(alpha = 0.52f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                        OutlinedTextField(
                            value = emailText,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Email", color = Color.White.copy(alpha = 0.52f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = Color.White.copy(alpha = 0.72f),
                                unfocusedTextColor = Color.White.copy(alpha = 0.72f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            "server" -> {
                Text("Server & Boot URL", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Server URL (Render / HF Space)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("API Key (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                dev.liquiddroid.compose.LiquidButton(
                    title = if (isSyncing) "Syncing…" else "Save & Sync Catalog",
                    onClick = { onSaveAndSync(urlInput, keyInput) },
                    enabled = !isSyncing,
                    loading = isSyncing,
                    style = dev.liquiddroid.liquid.ButtonStyle.Prominent,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(syncStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }

            "audio" -> {
                Text("Audio & Languages", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Spatial Audio / Atmos")
                    dev.liquiddroid.compose.LiquidSwitch(checked = spatialAudio, onCheckedChange = { spatialAudio = it })
                }
                listOf("English", "Malayalam", "Hindi", "Tamil").forEach { lang ->
                    SettingsNavRow(lang, if (audioLang == lang) "Selected" else "") { audioLang = lang }
                }
            }

            "downloads" -> {
                Text("Downloads", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Download over Wi-Fi Only")
                    dev.liquiddroid.compose.LiquidSwitch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                }
                listOf("High (1080p)", "4K HDR", "Fast (720p)").forEach { q ->
                    SettingsNavRow(q, if (downloadQuality == q) "Selected" else "") { downloadQuality = q }
                }
            }

            "restrictions" -> {
                Text("Content Restrictions", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable Parental Controls")
                    dev.liquiddroid.compose.LiquidSwitch(checked = restrictionsEnabled, onCheckedChange = { restrictionsEnabled = it })
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Movies Rating Limit")
                    Text("PG-13", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TV Shows Rating Limit")
                    Text("TV-14", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            "accessibility" -> {
                Text("Accessibility", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sign Language Interpretation")
                    dev.liquiddroid.compose.LiquidSwitch(checked = signLanguage, onCheckedChange = { signLanguage = it })
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}

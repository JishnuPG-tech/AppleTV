package com.appletv.clone.ui.screens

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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.appletv.clone.ui.components.applePressScale
import com.appletv.clone.ui.components.appleSpring
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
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

    androidx.compose.runtime.CompositionLocalProvider(LocalProfilePhotoUri provides state.profilePhotoUri) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Exact extracted Apple TV easing (fast_out_slow_in.xml) & 250ms duration
            val appleTvEasing = remember { CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f) }
            Box(modifier = Modifier.fillMaxSize().hazeSource(hazeState)) {
            AnimatedContent(
                targetState = state.selectedTab,
                transitionSpec = {
                    (fadeIn(tween(250, easing = appleTvEasing)) +
                        slideInVertically(tween(250, easing = appleTvEasing)) { it / 20 }) togetherWith
                        fadeOut(tween(180, easing = appleTvEasing))
                },
                label = "tab_transition",
            ) { tab ->
                when (tab) {
                    TvTab.HOME -> HomeScreen(state, viewModel)
                    TvTab.ORIGINALS -> OriginalsScreen(state, viewModel)
                    TvTab.STORE -> StoreScreen(state, viewModel)
                    TvTab.LIBRARY -> LibraryScreen(state, viewModel)
                    TvTab.SEARCH -> SearchScreen(state, viewModel)
                }
            }
            }

            if (onboardingStep == 7 && state.playerItem == null) {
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
                    )
                }
            }

            // Pure Full-Screen Settings (no draggable sheet)
            if (state.showProfileSheet) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = viewModel::closeProfile,
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false,
                    ),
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
                                    .applePressScale()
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
                            )
                        }
                    }
                }
            }

            // Fullscreen Player Overlay
            AnimatedVisibility(
                visible = state.playerItem != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                state.playerItem?.let { item ->
                    PlayerOverlay(
                        item = item,
                        episodeTitle = state.playerEpisode?.title ?: "",
                        streamUrl = state.playerEpisode?.streamUrl ?: item.streamUrl,
                        isPlaying = state.isPlaying,
                        progress = state.playerProgress,
                        onClose = viewModel::closePlayer,
                        onTogglePlay = viewModel::togglePlayPause,
                        onSeek = viewModel::seekTo,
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
                        Switch(checked = isKidsProfile, onCheckedChange = { isKidsProfile = it })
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
private fun ScreenHeader(title: String, onProfileClick: (() -> Unit)? = null) {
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
private fun HomeScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    if (state.isInitialLoading || state.catalog.isEmpty()) {
        // Dark shimmer skeleton loading (never flashes old demo catalog on startup)
        val infiniteTransition = rememberInfiniteTransition(label = "skeleton")
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "skeleton_alpha",
        )
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .background(Color(0xFF1C1C1E).copy(alpha = pulse)),
            ) {
                ScreenHeader("Home", vm::openProfile)
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .width(160.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2C2C2E).copy(alpha = pulse)),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .width(162.dp)
                            .height(208.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1C1C1E).copy(alpha = pulse)),
                    )
                }
            }
        }
        return
    }
    val heroItems = remember(state.catalog.map { it.id }) {
        state.catalog.shuffled().take(5)
    }
    val progressMap by com.appletv.clone.data.WatchProgressStore.entries.collectAsState()
    val continueItems = state.catalog.mapNotNull { item ->
        val mk = com.appletv.clone.data.WatchProgressStore.movieKey(item.id)
        val best = progressMap[mk] ?: item.episodes
            .mapNotNull { progressMap[com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, it.season, it.number)] }
            .maxByOrNull { it.updatedAt }
        if (best != null && best.progress > 0.01f && best.progress < 0.90f) {
            Triple(item.copy(progress = best.progress), best.updatedAt, best.progress)
        } else null
    }.sortedByDescending { it.second }.map { it.first }
    val pagerState = rememberPagerState(initialPage = state.heroIndex.coerceIn(0, (heroItems.size - 1).coerceAtLeast(0))) { heroItems.size }
    LaunchedEffect(pagerState.currentPage) {
        vm.selectHero(pagerState.currentPage)
    }
    // Auto-advance hero showcase smoothly every 5 seconds
    LaunchedEffect(heroItems.size) {
        if (heroItems.size > 1) {
            while (true) {
                delay(5000)
                val next = (pagerState.currentPage + 1) % heroItems.size
                pagerState.animateScrollToPage(
                    next,
                    animationSpec = tween(650, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                )
            }
        }
    }
    val activeHero = heroItems.getOrElse(pagerState.currentPage) { state.catalog.first() }
    val ambientTop by animateColorAsState(
        targetValue = activeHero.gradientColors.firstOrNull() ?: Color(0xFF0D111D),
        animationSpec = tween(550, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
        label = "ambient_top",
    )
    val ambientMid by animateColorAsState(
        targetValue = activeHero.gradientColors.getOrElse(1) { Color(0xFF211F1E) },
        animationSpec = tween(550, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
        label = "ambient_mid",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Dynamic ambient blurred background glow matching focused hero card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .background(
                    Brush.verticalGradient(
                        0f to ambientTop.copy(alpha = 0.85f),
                        0.45f to ambientMid.copy(alpha = 0.55f),
                        1f to MaterialTheme.colorScheme.background,
                    )
                )
                .blur(40.dp),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        val hero = heroItems[page]
                        val isWatchlisted = hero.id in state.watchlistIds
                        val checkRotation by animateFloatAsState(
                            targetValue = if (isWatchlisted) 360f else 0f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
                            label = "watchlist_rot",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(540.dp)
                                .graphicsLayer { clip = true }
                                .background(appleSkeletonBrush())
                                .clickable { vm.openDetail(hero) },
                        ) {
                            if (!hero.backdropUrl.isNullOrBlank() || !hero.posterUrl.isNullOrBlank()) {
                                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                val scaleSettle = 1f - (kotlin.math.abs(pageOffset) * 0.03f)
                                AsyncImage(
                                    model = hero.posterUrl ?: hero.backdropUrl,
                                    contentDescription = hero.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationX = pageOffset * size.width * 0.25f
                                            scaleX = scaleSettle
                                            scaleY = scaleSettle
                                        },
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Black.copy(0.35f),
                                            0.45f to Color.Transparent,
                                            0.82f to Color.Black.copy(0.72f),
                                            1f to Color.Black,
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    hero.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.displaySmall,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                HeroThemeSubtitle(hero)
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Button(
                                        onClick = { vm.openPlayer(hero) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                        shape = CircleShape,
                                        modifier = Modifier.height(46.dp).widthIn(min = 160.dp),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    }
                                    IconButton(
                                        onClick = { vm.toggleWatchlist(hero.id) },
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(0.24f)),
                                    ) {
                                        Icon(
                                            if (isWatchlisted) Icons.Filled.Check else Icons.Filled.Add,
                                            contentDescription = "Watchlist",
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer { rotationZ = checkRotation },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    repeat(heroItems.size) { i ->
                                        val dotWidth by animateDpAsState(
                                            targetValue = if (i == pagerState.currentPage) 18.dp else 6.dp,
                                            animationSpec = tween(250, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                                            label = "hero_dot",
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .height(6.dp)
                                                .width(dotWidth)
                                                .clip(CircleShape)
                                                .background(if (i == pagerState.currentPage) Color.White else Color.White.copy(0.4f)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Floating transparent "Home" header + avatar over the full-bleed hero
                    ScreenHeader("Home", vm::openProfile)
                }
                Spacer(Modifier.height(18.dp))
            }

        if (continueItems.isNotEmpty()) {
            item { RailTitle("Continue Watching") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(continueItems, key = { it.id }) { item ->
                        MediaCard(item = item, tall = false, showProgress = true, rank = null) { vm.openDetail(item) }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        item { RailTitle("Top Shows") }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(state.catalog.take(5)) { idx, item ->
                    MediaCard(item = item, tall = true, showProgress = false, rank = idx + 1) { vm.openDetail(item) }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        val moviesOnly = state.catalog.filter { !it.genre.equals("Series", ignoreCase = true) && it.episodes.size <= 1 }
        val seriesOnly = state.catalog.filter { it.genre.equals("Series", ignoreCase = true) || it.episodes.size > 1 }

        if (moviesOnly.isNotEmpty()) {
            item { RailTitle("Movies") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(moviesOnly) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        if (seriesOnly.isNotEmpty()) {
            item { RailTitle("Series") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = seriesOnly, key = { "series_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Top 10 Today (Apple TV+ / Netflix ranked poster rail)
        val topTen = state.catalog
            .sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }
            .take(10)
        if (topTen.size >= 3) {
            item { RailTitle("Top 10 Today") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        count = topTen.size,
                        key = { idx -> "top10_${topTen[idx].id}" },
                    ) { idx ->
                        val item = topTen[idx]
                        MediaCard(item = item, tall = true, showProgress = false, rank = idx + 1) { vm.openDetail(item) }
                    }
                }
            }
        }

        // User-based personalized recommendations ("Because You Watched <Title>" or "Trending Now")
        val watchedIds = progressMap.keys.map { it.substringBefore("::") }.toSet()
        val seedItems = state.catalog.filter { it.id in watchedIds || it.id in state.watchlistIds }
        val likedGenres = seedItems
            .flatMap { it.genre.split(",", "/", "·") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it != "movie" && it != "series" }
            .groupingBy { it }
            .eachCount()
        val recommended = state.catalog
            .filter { it.id !in watchedIds }
            .sortedByDescending { item ->
                val genreScore = item.genre.split(",", "/", "·")
                    .sumOf { likedGenres[it.trim().lowercase()] ?: 0 } * 3
                val ratingScore = item.rating.toDoubleOrNull()?.toInt() ?: 0
                genreScore + ratingScore
            }
            .take(10)
        if (recommended.isNotEmpty()) {
            val seedTitle = seedItems.firstOrNull()?.title
            val recTitle = if (seedTitle != null) "Because You Watched $seedTitle" else "Trending Now"
            item { RailTitle(recTitle) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = recommended, key = { "rec_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Your Watchlist rail
        val watchlistItems = state.catalog.filter { it.id in state.watchlistIds }
        if (watchlistItems.isNotEmpty()) {
            item { RailTitle("Your Watchlist") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = watchlistItems, key = { "wl_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Dynamic Genre / Theme Rails (only shown when >= 2 matching titles exist)
        val genreRails = listOf(
            "Action & Adventure" to listOf("action", "adventure"),
            "Sci-Fi & Thrillers" to listOf("sci-fi", "science fiction", "thriller"),
            "Drama & Mystery" to listOf("drama", "mystery", "crime"),
            "Comedy" to listOf("comedy"),
        )
        genreRails.forEach { (railLabel, keywords) ->
            val matching = state.catalog.filter { item ->
                val text = "${item.genre} ${item.eyebrow}".lowercase()
                keywords.any { kw -> text.contains(kw) }
            }
            if (matching.size >= 2) {
                item { RailTitle(railLabel) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(items = matching, key = { "${railLabel}_${it.id}" }) { item ->
                            MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun OriginalsScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val genres = listOf("All", "Series", "Sci-Fi", "Drama", "Comedy", "Action", "Thriller", "Horror", "Animation")
    val filtered = when (state.selectedGenre) {
        "All" -> state.catalog
        "Series" -> state.catalog.filter {
            it.genre.startsWith("Series", ignoreCase = true) || it.episodes.size > 1
        }
        "Sci-Fi" -> state.catalog.filter {
            it.genre.contains("Sci-Fi", ignoreCase = true) ||
                it.genre.contains("Science Fiction", ignoreCase = true) ||
                it.genre.contains("Sci", ignoreCase = true)
        }
        else -> state.catalog.filter {
            it.genre.contains(state.selectedGenre, ignoreCase = true)
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenHeader("Apple TV+", vm::openProfile) }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(genres) { genre ->
                    FilterChip(
                        selected = state.selectedGenre == genre,
                        onClick = { vm.selectGenre(genre) },
                        label = { Text(genre) },
                        shape = CircleShape,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        items(filtered.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { item ->
                    MediaCard(
                        item = item,
                        tall = true,
                        showProgress = false,
                        rank = null,
                        modifier = Modifier.weight(1f),
                    ) { vm.openDetail(item) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private data class UpcomingEntry(
    val id: String,
    val title: String,
    val type: String, // "Movie" or "TV Show"
    val region: String, // "Hollywood" or "Malayalam"
    val genres: String,
    val releaseBadge: String,
    val providerHint: String,
    val overview: String,
    val gradient: List<Color>,
    val posterUrl: String? = null,
    val providers: List<com.appletv.clone.data.WatchProviderInfo> = emptyList(),
)

@Composable
private fun StoreScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (state.upcomingItems.isEmpty()) vm.refreshUpcoming()
    }
    val upcomingItems = remember(state.upcomingItems) {
        if (state.upcomingItems.isNotEmpty()) {
            state.upcomingItems.map { u ->
                val provText = if (u.providers.isNotEmpty()) {
                    u.providers.joinToString(" · ") { it.name }
                } else {
                    "Theatrical · Expected OTT TBA"
                }
                val regionLabel = when (u.language.lowercase()) {
                    "ml" -> "Malayalam"
                    "hi" -> "Hindi"
                    "ta" -> "Tamil"
                    "te" -> "Telugu"
                    else -> "Hollywood"
                }
                UpcomingEntry(
                    id = u.id,
                    title = u.title,
                    type = if (u.kind == "tv") "TV Show" else "Movie",
                    region = regionLabel,
                    genres = u.genres.joinToString(" · ").ifBlank { if (u.kind == "tv") "Series" else "Movie" },
                    releaseBadge = u.releaseDate.let { raw ->
                        val p = raw.split("-")
                        if (p.size == 3) "${p[2]}-${p[1]}-${p[0]}" else raw.ifBlank { "COMING SOON" }
                    },
                    providerHint = provText,
                    overview = u.overview.ifBlank {
                        val prov = u.providers.firstOrNull()?.name
                        val kindWord = if (u.kind == "tv") "series" else "movie"
                        val genreWord = u.genres.joinToString(" & ").lowercase().takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
                        val onPart = prov?.let { " on $it" }.orEmpty()
                        val datePart = u.releaseDate.takeIf { it.isNotBlank() }?.let { ", premiering $it" }.orEmpty()
                        "Upcoming $regionLabel $genreWord$kindWord$onPart$datePart."
                    },
                    gradient = listOf(Color(0xFF141416), Color(0xFF242428), Color(0xFF141416)),
                    posterUrl = u.posterUrl,
                    providers = u.providers,
                )
            }
        } else {
            emptyList()
        }
    }

    val filters = listOf("All", "OTT", "Movies", "TV Shows", "Malayalam", "Tamil", "Hindi", "Hollywood")
    var selectedFilter by remember { mutableStateOf("All") }
    val remindedIds = state.remindedUpcomingIds
    var selectedUpcoming by remember { mutableStateOf<UpcomingEntry?>(null) }

    val filtered = remember(selectedFilter, upcomingItems) {
        when (selectedFilter) {
            "OTT" -> upcomingItems.filter { it.providers.isNotEmpty() || it.type == "TV Show" }
            "Movies" -> upcomingItems.filter { it.type == "Movie" }
            "TV Shows" -> upcomingItems.filter { it.type == "TV Show" }
            "Malayalam" -> upcomingItems.filter { it.region == "Malayalam" }
            "Tamil" -> upcomingItems.filter { it.region == "Tamil" }
            "Hindi" -> upcomingItems.filter { it.region == "Hindi" }
            "Hollywood" -> upcomingItems.filter { it.region == "Hollywood" }
            else -> upcomingItems
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                ScreenHeader("Upcoming", vm::openProfile)
                Spacer(Modifier.height(6.dp))
                // Outlined filter pills matching Apple TV+ tab exactly
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filters) { label ->
                        val active = label == selectedFilter
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color(0xFF4A4858) else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (active) Color.Transparent else Color.White.copy(alpha = 0.28f),
                                    shape = CircleShape,
                                )
                                .clickable { selectedFilter = label }
                                .padding(horizontal = 18.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Clean 2-column poster grid matching Apple TV+ tab pixel-for-pixel
        items(filtered.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .applePressScale()
                            .clickable { selectedUpcoming = entry },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.67f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(entry.gradient)),
                        ) {
                            if (!entry.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.posterUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = entry.title,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(14.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = entry.title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    // Same Apple TV-style detail sheet when clicking any upcoming poster
    val activeEntry = selectedUpcoming
    if (activeEntry != null) {
        val isReminded = activeEntry.id in remindedIds
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { selectedUpcoming = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .background(appleSkeletonBrush()),
                ) {
                    if (!activeEntry.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = activeEntry.posterUrl,
                            contentDescription = activeEntry.title,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.45f to Color.Transparent,
                                    1f to Color.Black,
                                ),
                            ),
                    )
                    // Floating circular glass back button
                    Box(
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable { selectedUpcoming = null }
                            .align(Alignment.TopStart),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    // Centered title + genre subtitle matching Apple TV detail design
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = activeEntry.title,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${activeEntry.type} · ${activeEntry.genres}",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Button(
                        onClick = {
                            vm.toggleUpcomingReminder(context, activeEntry.id, activeEntry.title, activeEntry.releaseBadge)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isReminded) Color.White.copy(alpha = 0.18f) else Color.White,
                            contentColor = if (isReminded) Color.White else Color.Black,
                        ),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp).applePressScale(),
                    ) {
                        Icon(
                            imageVector = if (isReminded) Icons.Filled.Check else Icons.Filled.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isReminded) "Reminder Set" else "Remind Me",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    com.appletv.clone.ui.components.ExpandableDescription(activeEntry.overview)
                    Spacer(Modifier.height(22.dp))

                    // Release & OTT details card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Release", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                            Text(activeEntry.releaseBadge, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Platform",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (activeEntry.providers.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    activeEntry.providers.take(3).forEach { prov ->
                                        AsyncImage(
                                            model = prov.logoUrl,
                                            contentDescription = prov.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .height(22.dp)
                                                .widthIn(max = 96.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    "TBA",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Region", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                            Text(activeEntry.region, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val saved = state.catalog.filter { it.id in state.watchlistIds }
    var editMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    if (saved.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            ScreenHeader("Library", vm::openProfile)
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Your Library Is Empty",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "TV shows and movies you save or download will appear here.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (editMode) "Downloaded" else "Library",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editMode) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable {
                                    selectedIds = if (selectedIds.size == saved.size) emptySet() else saved.map { it.id }.toSet()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text("Select All", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (selectedIds.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF453A).copy(alpha = 0.22f))
                                    .border(0.8.dp, Color(0xFFFF453A).copy(alpha = 0.5f), CircleShape)
                                    .clickable {
                                        selectedIds.forEach { vm.toggleWatchlist(it) }
                                        selectedIds = emptySet()
                                        editMode = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text("Delete", color = Color(0xFFFF453A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .clickable {
                                editMode = !editMode
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(if (editMode) "Cancel" else "Edit", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        items(saved, key = { it.id }) { item ->
            val isChecked = item.id in selectedIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isChecked) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable {
                        if (editMode) {
                            selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                        } else {
                            vm.openDetail(item)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (editMode) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isChecked) Color(0xFF0A84FF) else Color.Transparent)
                            .border(1.5.dp, if (isChecked) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isChecked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(appleSkeletonBrush()),
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    val dlCtx = LocalContext.current
                    val dlMap by com.appletv.clone.data.ParallelDownloader.downloads.collectAsState()
                    val dlState = dlMap[item.id]
                    val fmtMb: (Long) -> String = { b -> String.format("%.1f MB", b / (1024f * 1024f)) }
                    val fmtEta: (Long) -> String = { sec ->
                        when {
                            sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m"
                            sec >= 60 -> "${sec / 60}m ${sec % 60}s"
                            else -> "${sec}s"
                        }
                    }
                    val sub = when (dlState?.status) {
                        com.appletv.clone.data.DownloadStatus.DOWNLOADING -> {
                            val size = if (dlState.totalBytes > 0L) "${fmtMb(dlState.downloadedBytes)} / ${fmtMb(dlState.totalBytes)}" else fmtMb(dlState.downloadedBytes)
                            val mbps = String.format("%.1f MB/s", dlState.speedBytesPerSec / (1024f * 1024f))
                            val eta = if (dlState.etaSeconds > 0L) " · ${fmtEta(dlState.etaSeconds)} left" else ""
                            "${dlState.percent}% · $size · $mbps$eta"
                        }
                        com.appletv.clone.data.DownloadStatus.PAUSED -> {
                            val size = if (dlState.totalBytes > 0L) "${fmtMb(dlState.downloadedBytes)} / ${fmtMb(dlState.totalBytes)}" else fmtMb(dlState.downloadedBytes)
                            "Paused · ${dlState.percent}% · $size"
                        }
                        com.appletv.clone.data.DownloadStatus.COMPLETED -> {
                            val size = if (dlState.totalBytes > 0L) " · ${fmtMb(dlState.totalBytes)}" else ""
                            "Downloaded$size · Ready offline"
                        }
                        com.appletv.clone.data.DownloadStatus.FAILED -> "Paused · Tap resume"
                        else -> if (item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1) {
                            "${item.episodes.size.coerceAtLeast(1)} episode${if (item.episodes.size == 1) "" else "s"}"
                        } else {
                            "Movie · ${item.year}"
                        }
                    }
                    Text(sub, color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (dlState != null && (dlState.status == com.appletv.clone.data.DownloadStatus.DOWNLOADING || dlState.status == com.appletv.clone.data.DownloadStatus.PAUSED || dlState.status == com.appletv.clone.data.DownloadStatus.FAILED)) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(dlState.progress.coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        val u = dlState.url
                                        com.appletv.clone.data.ParallelDownloader.startOrToggle(dlCtx, item.id, item.title, u)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (dlState.status == com.appletv.clone.data.DownloadStatus.DOWNLOADING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (dlState.status == com.appletv.clone.data.DownloadStatus.DOWNLOADING) "Pause" else "Resume",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF453A).copy(alpha = 0.18f))
                                    .clickable {
                                        com.appletv.clone.data.ParallelDownloader.cancel(dlCtx, item.id)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Cancel",
                                    tint = Color(0xFFFF453A),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.09f), modifier = Modifier.padding(start = if (editMode) 118.dp else 82.dp, end = 16.dp))
        }
    }
}

@Composable
private fun SearchScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    var filterTab by remember { mutableStateOf("Top Results") }
    val q = state.searchQuery.trim()
    val rawHits = if (q.isEmpty()) emptyList() else state.catalog.filter {
        it.title.contains(q, ignoreCase = true) || it.genre.contains(q, ignoreCase = true)
    }
    val hits = when (filterTab) {
        "TV Shows" -> rawHits.filter { it.genre.equals("Series", ignoreCase = true) || it.episodes.size > 1 }
        "Movies" -> rawHits.filter { !it.genre.equals("Series", ignoreCase = true) && it.episodes.size <= 1 }
        else -> rawHits
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item { ScreenHeader("Search") }
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = vm::updateSearch,
                placeholder = { Text("Shows, Movies, and More") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
        if (q.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Top Results", "TV Shows", "Movies").forEach { tab ->
                        val active = filterTab == tab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color(0xFF0A84FF) else Color.Transparent)
                                .clickable { filterTab = tab }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                tab,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            items(hits, key = { it.id }) { item ->
                val isSeries = item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openDetail(item) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(appleSkeletonBrush()),
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${if (isSeries) "TV Show" else "Movie"} · ${item.genre}",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.Filled.MoreHoriz, contentDescription = "More", tint = Color.White.copy(alpha = 0.65f))
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.09f), modifier = Modifier.padding(start = 82.dp, end = 16.dp))
            }
        } else {
            item { RailTitle("Explore Categories") }
            items(ExploreCategories.chunked(2)) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { (name, colors) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(colors))
                                .clickable { vm.updateSearch(name) }
                                .padding(12.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(name, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailTitle(title: String) {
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
private fun MediaCard(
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
        val pulse by rememberInfiniteTransition(label = "card_shimmer").animateFloat(
            initialValue = 0.14f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "card_shimmer_alpha",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (tall) 208.dp else 96.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1C1C1E).copy(alpha = 0.9f))
                .background(Color.White.copy(alpha = if (item.posterUrl.isNullOrBlank()) pulse else 0.04f)),
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = if (tall) item.posterUrl else (item.backdropUrl ?: item.posterUrl),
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
private fun appleSkeletonBrush(): Brush {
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
private fun HeroThemeSubtitle(item: MediaItem) {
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
private fun DetailSheetContent(
    item: MediaItem,
    inWatchlist: Boolean,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDownload: () -> Unit,
    onPlayEpisode: (com.appletv.clone.data.Episode) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(appleSkeletonBrush()),
        ) {
            if (!item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.backdropUrl ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(0.92f)))
            )
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                HeroThemeSubtitle(item)
            }
        }
        Column(Modifier.padding(16.dp)) {
            val progressEntries by com.appletv.clone.data.WatchProgressStore.entries.collectAsState()
            val isMovie = !item.genre.equals("Series", ignoreCase = true) && item.episodes.size <= 1
            val nextEp = if (!isMovie) com.appletv.clone.data.WatchProgressStore.nextEpisode(item) else null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (!isMovie && nextEp != null) onPlayEpisode(nextEp) else onPlay()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = CircleShape,
                    modifier = Modifier.height(46.dp).widthIn(min = 168.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val playLabel = if (isMovie) {
                        val p = progressEntries[com.appletv.clone.data.WatchProgressStore.movieKey(item.id)]?.progress ?: 0f
                        if (p in 0.05f..0.89f) "Resume" else "Play"
                    } else {
                        "Play Episode ${nextEp?.number ?: 1}"
                    }
                    Text(playLabel, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(0.18f)),
                ) {
                    Icon(if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add, contentDescription = "Watchlist", tint = Color.White)
                }
                if (!item.streamUrl.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    val dlMap by com.appletv.clone.data.ParallelDownloader.downloads.collectAsState()
                    val dlState = dlMap[item.id]
                    val animatedProgress by animateFloatAsState(
                        targetValue = dlState?.progress ?: 0f,
                        animationSpec = tween(250),
                        label = "dl_ring",
                    )
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(0.18f))
                            .clickable(onClick = onDownload),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (dlState?.status) {
                            com.appletv.clone.data.DownloadStatus.DOWNLOADING -> {
                                CircularProgressIndicator(
                                    progress = { animatedProgress.coerceAtLeast(0.03f) },
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.22f),
                                    strokeWidth = 2.8.dp,
                                    modifier = Modifier.size(40.dp),
                                )
                                Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            com.appletv.clone.data.DownloadStatus.PAUSED,
                            com.appletv.clone.data.DownloadStatus.FAILED -> {
                                CircularProgressIndicator(
                                    progress = { animatedProgress.coerceAtLeast(0.03f) },
                                    color = Color.White.copy(alpha = 0.55f),
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    strokeWidth = 2.8.dp,
                                    modifier = Modifier.size(40.dp),
                                )
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            com.appletv.clone.data.DownloadStatus.COMPLETED -> {
                                Icon(Icons.Filled.Check, contentDescription = "Downloaded", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            else -> {
                                Icon(Icons.Filled.Download, contentDescription = "Download", tint = Color.White)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val synopsis = item.description.ifBlank { "${item.title} (${item.year}) · ${item.genre}" }
            com.appletv.clone.ui.components.ExpandableDescription(synopsis)
            Spacer(Modifier.height(12.dp))
            com.appletv.clone.ui.components.MetaRow(
                meta = com.appletv.clone.ui.components.MediaMeta(
                    year = item.year,
                    duration = item.runtime?.takeIf { it.isNotBlank() } ?: item.genre,
                    score = item.rating.takeIf { it.isNotBlank() && it != "NR" && it != "IMDb" && it != "TMDB" },
                    rating = "PG-13",
                    quality = "4K",
                    dolbyVision = true,
                    dolbyAtmos = true,
                    access = listOf("CC", "SDH", "AD"),
                ),
            )
            if (!isMovie) {
                val bySeason = item.episodes.groupBy { it.season }.toSortedMap()
                val seasonKeys = bySeason.keys.toList()
                var selectedSeason by remember(item.id) {
                    mutableIntStateOf(nextEp?.season ?: seasonKeys.firstOrNull() ?: 1)
                }
                var seasonMenuExpanded by remember { mutableStateOf(false) }
                val activeEpisodes = bySeason[selectedSeason].orEmpty().sortedBy { it.number }

                Spacer(Modifier.height(22.dp))
                // Interactive Season N ↕ Picker (Apple TV style)
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { if (seasonKeys.size > 1) seasonMenuExpanded = true }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Season $selectedSeason",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.UnfoldMore,
                            contentDescription = "Select Season",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = seasonMenuExpanded,
                        onDismissRequest = { seasonMenuExpanded = false },
                        containerColor = Color(0xFF1C1C1E),
                    ) {
                        seasonKeys.forEach { sNum ->
                            val sEps = bySeason[sNum].orEmpty()
                            val watchedCount = sEps.count {
                                val p = progressEntries[com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, it.season, it.number)]?.progress ?: 0f
                                p >= 0.90f
                            }
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Season $sNum",
                                            color = Color.White,
                                            fontWeight = if (sNum == selectedSeason) FontWeight.Bold else FontWeight.Normal,
                                        )
                                        Text(
                                            text = if (watchedCount > 0) "${sEps.size} eps · $watchedCount watched" else "${sEps.size} eps",
                                            color = Color.White.copy(alpha = 0.58f),
                                            fontSize = 12.sp,
                                        )
                                        if (sEps.isNotEmpty() && watchedCount == sEps.size) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Completed",
                                                tint = Color(0xFF30D158),
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    selectedSeason = sNum
                                    seasonMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Horizontal snapping 16:9 frosted episode cards (Apple Design momentum snap)
                val episodeListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val episodeSnap = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(lazyListState = episodeListState)
                LazyRow(
                    state = episodeListState,
                    flingBehavior = episodeSnap,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(
                        items = activeEpisodes,
                        key = { "${it.season}_${it.number}" },
                    ) { ep ->
                        val epKey = com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, ep.season, ep.number)
                        val epProgress = progressEntries[epKey]?.progress ?: 0f
                        val isWatched = epProgress >= 0.90f
                        val epLabel = ep.title.takeIf {
                            it.isNotBlank() &&
                                !it.contains(".mkv", ignoreCase = true) &&
                                !it.contains(".mp4", ignoreCase = true) &&
                                !it.contains("720p", ignoreCase = true) &&
                                !it.contains("1080p", ignoreCase = true) &&
                                !it.contains("WEBRip", ignoreCase = true)
                        } ?: "Episode ${ep.number}"
                        val epOverview = ep.overview
                            ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            ?: item.description.ifBlank { "${item.title} — Season ${ep.season}, Episode ${ep.number}." }
                        var epMenuExpanded by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .width(272.dp)
                                .height(292.dp)
                                .applePressScale()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1C1C1E))
                                .clickable { onPlayEpisode(ep) },
                        ) {
                            // Top 16:9 episode still artwork
                            val thumb = ep.thumbnailUrl
                                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                                ?: item.backdropUrl?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                                ?: item.posterUrl?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            if (!thumb.isNullOrBlank()) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = epLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .align(Alignment.TopCenter),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .align(Alignment.TopCenter)
                                        .background(appleSkeletonBrush()),
                                )
                            }

                            // Smooth Apple-style vertical gradient scrim fading into tinted dark bottom
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color.Transparent,
                                            0.38f to Color.Black.copy(alpha = 0.25f),
                                            0.58f to Color(0xFF141416).copy(alpha = 0.90f),
                                            1.0f to Color(0xFF111113),
                                        ),
                                    ),
                            )

                            // In-progress playback bar right below the image area
                            if (epProgress in 0.02f..0.89f) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(top = 152.dp, start = 14.dp, end = 14.dp)
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.26f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(epProgress.coerceIn(0.02f, 1f))
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                }
                            }

                            // Episode metadata & bottom action bar
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = "EPISODE ${ep.number}",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = epLabel,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = epOverview,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.5.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isWatched) Icons.Filled.Replay else Icons.Filled.PlayArrow,
                                            contentDescription = if (isWatched) "Replay" else "Play",
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = ep.duration.ifBlank { "—" },
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .clickable(onClick = onDownload),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDownward,
                                                contentDescription = "Download Episode",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        Box {
                                            Icon(
                                                imageVector = Icons.Filled.MoreHoriz,
                                                contentDescription = "More Options",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .clickable { epMenuExpanded = true }
                                                    .padding(4.dp),
                                            )
                                            val menuCtx = LocalContext.current
                                            DropdownMenu(
                                                expanded = epMenuExpanded,
                                                onDismissRequest = { epMenuExpanded = false },
                                                containerColor = Color(0xFF232220).copy(alpha = 0.96f),
                                                shape = RoundedCornerShape(18.dp),
                                            ) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Download", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        onDownload()
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Info, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Go to Episode", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        onPlayEpisode(ep)
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Share Episode", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(
                                                                android.content.Intent.EXTRA_TEXT,
                                                                "Watch ${item.title} — S${ep.season}E${ep.number}: ${ep.title} on Apple TV",
                                                            )
                                                        }
                                                        menuCtx.startActivity(android.content.Intent.createChooser(send, "Share Episode"))
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Share Show", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(
                                                                android.content.Intent.EXTRA_TEXT,
                                                                "Watch ${item.title} on Apple TV",
                                                            )
                                                        }
                                                        menuCtx.startActivity(android.content.Intent.createChooser(send, "Share Show"))
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text(if (isWatched) "Mark as Unwatched" else "Mark as Watched", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val key = com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, ep.season, ep.number)
                                                        if (isWatched) {
                                                            com.appletv.clone.data.WatchProgressStore.save(menuCtx, key, 0L, 100L)
                                                        } else {
                                                            com.appletv.clone.data.WatchProgressStore.save(menuCtx, key, 100L, 100L)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Trailers rail (matching reference Image 2)
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Trailers", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    Box(
                        modifier = Modifier
                            .width(236.dp)
                            .height(142.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E))
                            .clickable(onClick = onPlay),
                    ) {
                        val trailerArt = item.backdropUrl ?: item.posterUrl
                        if (!trailerArt.isNullOrBlank()) {
                            AsyncImage(
                                model = trailerArt,
                                contentDescription = "${item.title} Trailer",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.3f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.85f),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "${item.title}: Season $selectedSeason",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White.copy(0.85f), modifier = Modifier.size(14.dp))
                                Text("2m", color = Color.White.copy(0.82f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Apple TV Cast & Crew, About, Information, Languages & Accessibility sections
            val displayCast = if (item.cast.isNotEmpty()) {
                item.cast
            } else {
                listOf(
                    com.appletv.clone.data.CastMember("Lead Cast", "Starring"),
                    com.appletv.clone.data.CastMember("Director", "Direction"),
                )
            }
            var showCastListDialog by remember(item.id) { mutableStateOf(false) }

            Spacer(Modifier.height(22.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showCastListDialog = true }
                    .padding(vertical = 2.dp),
            ) {
                Text("Cast & Crew", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.Filled.ChevronRight, contentDescription = "View all Cast & Crew", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(20.dp))
            }

            if (showCastListDialog) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showCastListDialog = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                    ) {
                        // Apple TV Top Bar: circular glass '<' back + centered 'Cast & Crew'
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { showCastListDialog = false }
                                    .align(Alignment.CenterStart),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronLeft,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Text(
                                text = "Cast & Crew",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        // Vertical Cast & Crew list matching reference screenshot
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            items(displayCast.size) { idx ->
                                val member = displayCast[idx]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1C1C1E)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!member.profileUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = member.profileUrl,
                                                contentDescription = member.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text(
                                                text = member.name.take(1).uppercase(),
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = member.name,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (member.role.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = member.role,
                                                color = Color.White.copy(alpha = 0.56f),
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                // Inset hairline divider aligned with text column
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 80.dp),
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.12f),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                displayCast.forEach { member ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(82.dp)) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!member.profileUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = member.profileUrl,
                                    contentDescription = member.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White.copy(0.75f), modifier = Modifier.size(34.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(member.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.Center)
                        Text(member.role, color = Color.White.copy(0.55f), fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("About", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(16.dp),
            ) {
                Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(item.genre.uppercase(), color = Color.White.copy(0.5f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(8.dp))
                Text(item.description, color = Color.White.copy(0.82f), fontSize = 14.sp, lineHeight = 20.sp)
            }

            Spacer(Modifier.height(22.dp))
            Text("Information", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "Released" to item.year,
                    "Rated" to item.rating.ifBlank { "PG-13" },
                    "Category" to if (isMovie) "Movie" else "TV Show",
                ).forEach { (k, v) ->
                    Column {
                        Text(k, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(v, color = Color.White.copy(0.55f), fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Languages", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column {
                    Text("Audio", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Original Audio (Dolby Atmos, Dolby 5.1, AAC)", color = Color.White.copy(0.55f), fontSize = 13.sp)
                }
                Column {
                    Text("Subtitles", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("English (CC, SDH)", color = Color.White.copy(0.55f), fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Accessibility", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        "SDH",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(0.8.dp, Color.White.copy(0.6f), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Subtitles for the deaf and hard of hearing (SDH) include relevant non-dialogue information.",
                        color = Color.White.copy(0.55f),
                        fontSize = 13.sp,
                    )
                }
                Column {
                    Text(
                        "AD",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(0.8.dp, Color.White.copy(0.6f), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Audio descriptions (AD) narrate what is happening on screen for those who are blind or have low vision.",
                        color = Color.White.copy(0.55f),
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            var showFixMatch by remember(item.id) { mutableStateOf(false) }
            var fixTitle by remember(item.id) { mutableStateOf(item.title) }
            var fixYear by remember(item.id) { mutableStateOf(item.year) }
            var fixLang by remember(item.id) { mutableStateOf(item.language ?: "") }
            var fixTmdb by remember(item.id) { mutableStateOf(item.tmdbId?.toString() ?: "") }
            var fixIsSeries by remember(item.id) { mutableStateOf(!isMovie) }
            var fixSaving by remember(item.id) { mutableStateOf(false) }
            var fixStatus by remember(item.id) { mutableStateOf("") }
            val fixScope = rememberCoroutineScope()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .applePressScale()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable { showFixMatch = true }
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Fix Match", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            if (fixStatus.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(fixStatus, color = Color(0xFF30D158), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }

            if (showFixMatch) {
                androidx.compose.ui.window.Dialog(onDismissRequest = { if (!fixSaving) showFixMatch = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF1C1C1E))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Fix Match", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Enter the exact title, year, language, or TMDB ID to lock the right match permanently.",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                        )
                        // Movie / Series segmented pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(3.dp),
                        ) {
                            listOf(false to "Movie", true to "Series").forEach { (seriesFlag, label) ->
                                val active = fixIsSeries == seriesFlag
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFF0A84FF) else Color.Transparent)
                                        .clickable { fixIsSeries = seriesFlag }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = fixTitle,
                            onValueChange = { fixTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = fixYear,
                                onValueChange = { fixYear = it },
                                label = { Text("Year") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = fixLang,
                                onValueChange = { fixLang = it },
                                label = { Text("Language") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = fixTmdb,
                            onValueChange = { fixTmdb = it.filter(Char::isDigit) },
                            label = { Text("TMDB ID (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable(enabled = !fixSaving) { showFixMatch = false },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0A84FF))
                                    .clickable(enabled = !fixSaving) {
                                        fixSaving = true
                                        fixScope.launch {
                                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                runCatching {
                                                    val body = org.json.JSONObject().apply {
                                                        put("id", item.id)
                                                        put("title", fixTitle.trim())
                                                        put("year", fixYear.trim())
                                                        put("language", fixLang.trim())
                                                        put("is_series", fixIsSeries)
                                                        fixTmdb.toLongOrNull()?.let { put("tmdb_id", it) }
                                                    }.toString()
                                                    val conn = java.net.URL("${com.appletv.clone.data.ApiConfig.DEFAULT_BASE_URL.trimEnd('/')}/tg-stream/override")
                                                        .openConnection() as java.net.HttpURLConnection
                                                    conn.requestMethod = "POST"
                                                    conn.setRequestProperty("Content-Type", "application/json")
                                                    conn.doOutput = true
                                                    conn.connectTimeout = 10000
                                                    conn.readTimeout = 15000
                                                    conn.outputStream.use { it.write(body.toByteArray()) }
                                                    conn.responseCode in 200..299
                                                }.getOrDefault(false)
                                            }
                                            fixSaving = false
                                            showFixMatch = false
                                            fixStatus = if (ok) "Match updated! Refreshing…" else "Could not update match"
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (fixSaving) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Text("Save", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun PlayerOverlay(
    item: MediaItem,
    episodeTitle: String,
    streamUrl: String?,
    isPlaying: Boolean,
    progress: Float,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
) {
    val context = LocalContext.current
    if (!streamUrl.isNullOrBlank()) {
        var playerStatus by remember(streamUrl) { mutableStateOf("Connecting to stream…") }
        var showControls by remember(streamUrl) { mutableStateOf(true) }
        var isMuted by remember(streamUrl) { mutableStateOf(false) }
        var playerPlaying by remember(streamUrl) { mutableStateOf(true) }
        var positionMs by remember(streamUrl) { mutableLongStateOf(0L) }
        var durationMs by remember(streamUrl) { mutableLongStateOf(0L) }
        var activeTab by remember(streamUrl) { mutableStateOf<String?>(null) } // "info" | "insight" | "continue"
        var showShareMenu by remember(streamUrl) { mutableStateOf(false) }
        var showSubsMenu by remember(streamUrl) { mutableStateOf(false) }
        var showAudioMenu by remember(streamUrl) { mutableStateOf(false) }
        var showSpeedMenu by remember(streamUrl) { mutableStateOf(false) }
        var selectedSub by remember(streamUrl) { mutableStateOf("Off") }
        var selectedAudio by remember(streamUrl) { mutableStateOf("Auto") }
        var selectedSpeed by remember(streamUrl) { mutableFloatStateOf(1.0f) }
        var audioTracks by remember(streamUrl) { mutableStateOf<List<Pair<String, androidx.media3.common.TrackSelectionOverride>>>(emptyList()) }
        var textTracks by remember(streamUrl) { mutableStateOf<List<Pair<String, androidx.media3.common.TrackSelectionOverride>>>(emptyList()) }
        var useSoftwareDecoder by remember(streamUrl) { mutableStateOf(false) }
        var useVlc by remember(streamUrl) { mutableStateOf(false) }
        var vlcSeekToMs by remember(streamUrl) { mutableStateOf<Long?>(null) }
        var lastSeekAtMs by remember(streamUrl) { mutableLongStateOf(0L) }

        val exoPlayer = remember(streamUrl, useSoftwareDecoder) {
            val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 12_000,
                    /* maxBufferMs = */ 60_000,
                    /* bufferForPlaybackMs = */ 500,
                    /* bufferForPlaybackAfterRebufferMs = */ 1_500,
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
                .apply {
                    if (useSoftwareDecoder) {
                        setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                            val all = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                                .getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                            val sw = all.filter { info ->
                                info.name.startsWith("c2.android.", ignoreCase = true) ||
                                    info.name.startsWith("OMX.google.", ignoreCase = true)
                            }
                            if (sw.isNotEmpty()) sw else all
                        }
                    }
                }
            val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(30_000)
                .setReadTimeoutMs(30_000)
            val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(httpFactory)
            ExoPlayer.Builder(context, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .build()
                .apply {
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            android.util.Log.i("AppleTVPlayer", "state=$playbackState url=$streamUrl dur=$duration")
                            playerStatus = when (playbackState) {
                                Player.STATE_BUFFERING -> "Buffering…"
                                Player.STATE_READY -> ""
                                Player.STATE_ENDED -> "Ended"
                                else -> "Connecting…"
                            }
                            if (duration > 0) durationMs = duration
                        }

                        override fun onIsPlayingChanged(playing: Boolean) {
                            playerPlaying = playing
                        }

                        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                            val aList = mutableListOf<Pair<String, androidx.media3.common.TrackSelectionOverride>>()
                            val tList = mutableListOf<Pair<String, androidx.media3.common.TrackSelectionOverride>>()
                            var hasAudioGroup = false
                            var hasSupportedAudio = false
                            tracks.groups.forEach { group ->
                                if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) {
                                    hasAudioGroup = true
                                }
                                for (i in 0 until group.length) {
                                    val supported = group.isTrackSupported(i)
                                    if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && supported) {
                                        hasSupportedAudio = true
                                    }
                                    val fmt = group.getTrackFormat(i)
                                    val lang = fmt.language
                                        ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                        ?.let { code ->
                                            val loc = java.util.Locale.forLanguageTag(code)
                                            loc.getDisplayLanguage(java.util.Locale.ENGLISH)
                                                .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                                ?: code.uppercase()
                                        }
                                    val cleanLabel = fmt.label?.takeIf { raw ->
                                        raw.isNotBlank() &&
                                            !raw.contains("www.", ignoreCase = true) &&
                                            !raw.contains("http", ignoreCase = true) &&
                                            !raw.contains(".solar", ignoreCase = true) &&
                                            !raw.contains(".com", ignoreCase = true) &&
                                            !raw.contains("kbps", ignoreCase = true) &&
                                            !raw.contains("aac", ignoreCase = true) &&
                                            raw.length <= 24
                                    }
                                    val label = lang ?: cleanLabel ?: if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) "Audio ${aList.size + 1}" else "Subtitle ${tList.size + 1}"
                                    val ov = androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, i)
                                    when (group.type) {
                                        androidx.media3.common.C.TRACK_TYPE_AUDIO -> aList.add(label to ov)
                                        androidx.media3.common.C.TRACK_TYPE_TEXT -> tList.add(label to ov)
                                    }
                                }
                            }
                            audioTracks = aList
                            textTracks = tList
                            // Auto-switch to LibVLC if audio is unsupported (AC3 / EAC3 / DTS / TrueHD) so every movie has sound
                            if (!useVlc && hasAudioGroup && !hasSupportedAudio) {
                                android.util.Log.i("AppleTVPlayer", "Unsupported audio codec — switching to LibVLC for sound: $streamUrl")
                                pause()
                                stop()
                                useVlc = true
                            }
                        }

                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            android.util.Log.e("AppleTVPlayer", "error=${error.errorCodeName} vlc=$useVlc url=$streamUrl", error)
                            if (!useVlc &&
                                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
                            ) {
                                playerStatus = "Switching to LibVLC…"
                                pause()
                                stop()
                                useVlc = true
                            } else {
                                playerStatus = "Playback error: ${error.errorCodeName}"
                            }
                        }
                    })
                    setMediaItem(
                        ExoMediaItem.Builder()
                            .setUri(streamUrl)
                            .build()
                    )
                    prepare()
                    playWhenReady = true
                }
        }
        LaunchedEffect(exoPlayer, useVlc) {
            var tick = 0
            while (true) {
                if (!useVlc) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val recentlySeeked = (System.currentTimeMillis() - lastSeekAtMs) < 2_500L
                    val isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING
                    if (!(recentlySeeked && (pos == 0L || isBuffering))) {
                        positionMs = pos
                    }
                    if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
                }
                tick++
                if (tick % 4 == 0 && durationMs > 0L) {
                    com.appletv.clone.data.WatchProgressStore.save(
                        context,
                        com.appletv.clone.data.WatchProgressStore.movieKey(item.id),
                        positionMs,
                        durationMs,
                    )
                }
                kotlinx.coroutines.delay(500L)
            }
        }
        var speedBoostActive by remember { mutableStateOf(false) }
        var holdSpeedLevel by remember { mutableStateOf(2f) }
        var seekFeedbackText by remember { mutableStateOf<String?>(null) }
        val playerHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        LaunchedEffect(seekFeedbackText) {
            if (seekFeedbackText != null) {
                kotlinx.coroutines.delay(750L)
                seekFeedbackText = null
            }
        }
        DisposableEffect(exoPlayer) {
            val activity = context as? android.app.Activity
            val prevOrientation = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
            onDispose {
                activity?.requestedOrientation = prevOrientation
                exoPlayer.playWhenReady = false
                exoPlayer.volume = 0f
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { exoPlayer.release() }
                }
            }
        }

        fun formatTime(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val hrs = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return if (hrs > 0) String.format("%d:%02d:%02d", hrs, mins, secs)
            else String.format("%02d:%02d", mins, secs)
        }

        val glassBg = Color(0xFF1C1C1E).copy(alpha = 0.72f)
        val glassBorder = Color.White.copy(alpha = 0.16f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(exoPlayer, holdSpeedLevel) {
                    detectTapGestures(
                        onTap = {
                            if (speedBoostActive) {
                                speedBoostActive = false
                                exoPlayer.setPlaybackSpeed(1f)
                            }
                            showControls = !showControls
                        },
                        onDoubleTap = { offset ->
                            val isRight = offset.x > size.width / 2f
                            val delta = if (isRight) 10_000L else -10_000L
                            val target = (exoPlayer.currentPosition + delta).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            seekFeedbackText = if (isRight) "+10s »" else "« -10s"
                        },
                        onLongPress = { offset ->
                            if (offset.x > size.width / 2f) {
                                speedBoostActive = true
                                exoPlayer.setPlaybackSpeed(holdSpeedLevel)
                                playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (speedBoostActive) {
                                speedBoostActive = false
                                exoPlayer.setPlaybackSpeed(1f)
                            }
                        },
                    )
                },
        ) {
            // Speed boost pill (tap to cycle 2x / 3x / 4x while active)
            if (speedBoostActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable {
                            holdSpeedLevel = when (holdSpeedLevel) {
                                2f -> 3f
                                3f -> 4f
                                else -> 2f
                            }
                            exoPlayer.setPlaybackSpeed(holdSpeedLevel)
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text("${holdSpeedLevel.toInt()}× Speed »", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // Double-tap ±10s feedback pill
            val activeSeekPill = seekFeedbackText
            if (activeSeekPill != null) {
                Box(
                    modifier = Modifier
                        .align(if (activeSeekPill.startsWith("+")) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(activeSeekPill, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (useVlc) {
                com.appletv.clone.ui.components.VlcVideoSurface(
                    streamUrl = streamUrl,
                    isPlaying = playerPlaying,
                    isMuted = isMuted,
                    playbackSpeed = selectedSpeed,
                    seekToMs = vlcSeekToMs,
                    onSeekConsumed = { vlcSeekToMs = null },
                    onProgress = { pos, dur ->
                        positionMs = pos
                        if (dur > 0L) durationMs = dur
                    },
                    onStatus = { playerStatus = it },
                    onPlayingChanged = { playerPlaying = it },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Scrim when controls or tabs are visible
            if (showControls || activeTab != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.55f),
                                0.35f to Color.Black.copy(alpha = 0.15f),
                                0.65f to Color.Black.copy(alpha = 0.25f),
                                1f to Color.Black.copy(alpha = 0.85f),
                            )
                        )
                )
            }

            // Buffering / status badge
            if (playerStatus.isNotEmpty() && !showControls) {
                Text(
                    playerStatus,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            if (showControls || activeTab != null) {
                // TOP BAR: Close + [PiP | AirPlay | Share] + Mute
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .applePressScale()
                                .clickable {
                                    exoPlayer.playWhenReady = false
                                    exoPlayer.volume = 0f
                                    onClose()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Icon(
                                Icons.Filled.PictureInPictureAlt,
                                contentDescription = "PiP",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp).clickable {
                                    val activity = context as? android.app.Activity
                                    if (activity != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                        activity.enterPictureInPictureMode(
                                            android.app.PictureInPictureParams.Builder()
                                                .setAspectRatio(android.util.Rational(16, 9))
                                                .build(),
                                        )
                                    }
                                },
                            )
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "Share",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp).clickable {
                                    showShareMenu = !showShareMenu
                                    showSubsMenu = false
                                    showSpeedMenu = false
                                },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // SHARE POPOVER
                if (showShareMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 70.dp, top = 66.dp)
                            .width(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F22).copy(alpha = 0.94f))
                            .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 6.dp),
                    ) {
                        listOf("Share Episode", "Share Show").forEach { label ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showShareMenu = false
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, "Watching ${item.title}")
                                        }
                                        context.startActivity(android.content.Intent.createChooser(intent, label))
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(0.75f), modifier = Modifier.size(16.dp))
                                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // CENTER TRANSPORT: Replay 10 | Play/Pause | Forward 10
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                val target = (positionMs - 10_000L).coerceAtLeast(0L)
                                positionMs = target
                                if (useVlc) vlcSeekToMs = target else exoPlayer.seekTo(target)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable {
                                if (useVlc) {
                                    playerPlaying = !playerPlaying
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playerStatus == "Buffering…" || playerStatus == "Connecting to stream…") {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(34.dp),
                            )
                        } else {
                            Icon(
                                if (playerPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playerPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                val target = (positionMs + 10_000L)
                                val clamped = if (durationMs > 0) target.coerceAtMost(durationMs) else target
                                positionMs = clamped
                                if (useVlc) vlcSeekToMs = clamped else exoPlayer.seekTo(clamped)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }

                // BOTTOM CONTROLS: Title + Controls Pill + Scrubber + Info/InSight/Continue Watching
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    // Title row
                    Column(Modifier.fillMaxWidth()) {
                        if (episodeTitle.isNotBlank() && episodeTitle != item.title) {
                            Text(
                                episodeTitle,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        Text(
                            item.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Slim Apple TV Scrubber row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            formatTime(positionMs),
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        val sliderFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .height(20.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(sliderFraction)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Slider(
                                value = sliderFraction,
                                onValueChange = { frac ->
                                    if (durationMs > 0) {
                                        val target = (frac * durationMs).toLong()
                                        positionMs = target
                                        lastSeekAtMs = System.currentTimeMillis()
                                        if (useVlc) {
                                            vlcSeekToMs = target
                                        } else if (!exoPlayer.isCurrentMediaItemSeekable) {
                                            exoPlayer.pause()
                                            exoPlayer.stop()
                                            vlcSeekToMs = target
                                            useVlc = true
                                        } else {
                                            exoPlayer.seekTo(target)
                                        }
                                    }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.Transparent,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().height(20.dp),
                            )
                        }
                        Text(
                            if (durationMs > 0) "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}" else "--:--",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Split bottom bar: Speed icon-pill on left, Audio + Subtitles icon-only pill on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .clickable {
                                    showSpeedMenu = !showSpeedMenu
                                    showAudioMenu = false
                                    showSubsMenu = false
                                    showShareMenu = false
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Filled.Speed, contentDescription = "Speed", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("${selectedSpeed}×", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Icon(
                                Icons.Filled.GraphicEq,
                                contentDescription = "Audio",
                                tint = if (showAudioMenu || selectedAudio != "Auto") Color(0xFF3EA6FF) else Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        showAudioMenu = !showAudioMenu
                                        showSubsMenu = false
                                        showSpeedMenu = false
                                        showShareMenu = false
                                    },
                            )
                            Icon(
                                Icons.Filled.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = if (showSubsMenu || selectedSub != "Off") Color(0xFF3EA6FF) else Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        showSubsMenu = !showSubsMenu
                                        showAudioMenu = false
                                        showSpeedMenu = false
                                        showShareMenu = false
                                    },
                            )
                        }
                    }
                }

                // AUDIO POPOVER (Translucent Apple TV style)
                if (showAudioMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 18.dp, bottom = 72.dp)
                            .width(230.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.30f),
                                    0.5f to Color.White.copy(alpha = 0.08f),
                                    1f to Color.White.copy(alpha = 0.22f),
                                ),
                                RoundedCornerShape(22.dp),
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            "Audio",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                        val audioOptions: List<Pair<String, androidx.media3.common.TrackSelectionOverride?>> =
                            listOf("Auto" to null) + audioTracks
                        audioOptions.forEach { (label, ov) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAudio = label
                                        val builder = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                                        if (ov != null) builder.addOverride(ov)
                                        exoPlayer.trackSelectionParameters = builder.build()
                                        showAudioMenu = false
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.width(18.dp)) {
                                    if (selectedAudio == label) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = if (selectedAudio == label) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }

                // SUBTITLES POPOVER (Translucent Apple TV style)
                if (showSubsMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 18.dp, bottom = 72.dp)
                            .width(230.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.30f),
                                    0.5f to Color.White.copy(alpha = 0.08f),
                                    1f to Color.White.copy(alpha = 0.22f),
                                ),
                                RoundedCornerShape(22.dp),
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            "Subtitles",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                        val subOptions: List<Pair<String, androidx.media3.common.TrackSelectionOverride?>> =
                            listOf("Off" to null) + (if (textTracks.isNotEmpty()) textTracks else listOf("English" to null, "English CC" to null))
                        subOptions.forEach { (track, ov) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSub = track
                                        val builder = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                                        if (track == "Off") {
                                            builder.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                                            builder.setPreferredTextLanguage(null)
                                            builder.setIgnoredTextSelectionFlags(0)
                                        } else {
                                            builder.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                                            if (ov != null) builder.addOverride(ov)
                                        }
                                        exoPlayer.trackSelectionParameters = builder.build()
                                        showSubsMenu = false
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.width(18.dp)) {
                                    if (selectedSub == track) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(track, color = Color.White, fontSize = 15.sp, fontWeight = if (selectedSub == track) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }

                // SPEED POPOVER
                if (showSpeedMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 56.dp, bottom = 140.dp)
                            .width(130.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F22).copy(alpha = 0.95f))
                            .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            "Speed",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSpeed = speed
                                        if (!useVlc) exoPlayer.setPlaybackSpeed(speed)
                                        showSpeedMenu = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.width(16.dp)) {
                                    if (selectedSpeed == speed) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text("${speed}×", color = Color.White, fontSize = 14.sp, fontWeight = if (selectedSpeed == speed) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(item.gradientColors.map { it.copy(alpha = 0.55f) })),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(item.title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(episodeTitle, color = Color.White.copy(0.75f), fontSize = 12.sp)
                }
                IconButton(onClick = {}) {
                    Icon(Icons.Filled.ClosedCaption, contentDescription = "Subtitles", tint = Color.White)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onSeek(progress - 0.05f) }) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.width(24.dp))
                FilledIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(68.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.width(24.dp))
                IconButton(onClick = { onSeek(progress + 0.05f) }) {
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
            Column {
                Slider(value = progress, onValueChange = onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val curSec = (progress * 3000).toInt()
                    Text("%02d:%02d".format(curSec / 60, curSec % 60), color = Color.White.copy(0.75f), fontSize = 12.sp)
                    Text("50:00", color = Color.White.copy(0.75f), fontSize = 12.sp)
                }
            }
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

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).padding(bottom = 28.dp)) {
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

        var profileName by remember { mutableStateOf("Jishnu PG") }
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
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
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
                            Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Privacy Policy", "How your data is handled") { activePage = "privacy" }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        SettingsNavRow("Licenses & Attribution", "TMDB, JustWatch & open source") { activePage = "licenses" }
                    }

                    // Bottom Sign out destructive pill card (matching reference Image 3)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF2C2C2E))
                            .applePressScale()
                            .clickable {
                                apiCfg.onboardingComplete = false
                                apiCfg.userEmail = ""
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
                            Switch(checked = newRel, onCheckedChange = { newRel = it; nCfg.notifNewReleases = it })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Upcoming Reminders", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                                Text("Alerts for titles you tapped Remind Me on.", color = Color.White.copy(0.55f), fontSize = 12.5.sp)
                            }
                            Switch(checked = rems, onCheckedChange = { rems = it; nCfg.notifReminders = it })
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Download Complete", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                                Text("Notify when offline downloads finish.", color = Color.White.copy(0.55f), fontSize = 12.5.sp)
                            }
                            Switch(checked = dls, onCheckedChange = { dls = it; nCfg.notifDownloads = it })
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
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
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
                Button(
                    onClick = { onSaveAndSync(urlInput, keyInput) },
                    enabled = !isSyncing,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isSyncing) "Syncing…" else "Save & Sync Catalog")
                }
                Spacer(Modifier.height(8.dp))
                Text(syncStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }

            "audio" -> {
                Text("Audio & Languages", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Spatial Audio / Atmos")
                    Switch(checked = spatialAudio, onCheckedChange = { spatialAudio = it })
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
                    Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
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
                    Switch(checked = restrictionsEnabled, onCheckedChange = { restrictionsEnabled = it })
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
                    Switch(checked = signLanguage, onCheckedChange = { signLanguage = it })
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

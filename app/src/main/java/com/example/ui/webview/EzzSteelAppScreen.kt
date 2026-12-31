package com.example.ui.webview

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firebase.ShiftNotesRepository
import com.example.ui.notes.ShiftNotesSheet
import com.example.ui.notes.ShiftNotesViewModel
import com.example.ui.theme.BrushedSteel
import com.example.ui.theme.ForgedCharcoal
import com.example.ui.theme.ForgedObsidian
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TextMutedOnDark
import com.example.ui.theme.TextOnDark
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EzzSteelAppScreen(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    onSignOut: () -> Unit,
    viewModel: WebAppViewModel = viewModel(key = "web_$currentUserId"),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val shiftNotesViewModel: ShiftNotesViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShiftNotesViewModel(ShiftNotesRepository(db), currentUserId)
            }
        },
    )
    val notesState by shiftNotesViewModel.notesState.collectAsStateWithLifecycle()
    val isSavingNote by shiftNotesViewModel.isSaving.collectAsStateWithLifecycle()

    val controller = remember { WebViewController() }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val networkMonitor = remember(context) { NetworkMonitor(context) }

    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    var showNotesSheet by remember { mutableStateOf(false) }

    val backExitHint = stringResource(R.string.back_exit_hint)
    val shareChooserTitle = stringResource(R.string.share_chooser_title)
    val appName = stringResource(R.string.app_name)
    val externalUnavailableText = stringResource(R.string.external_app_unavailable)
    val downloadStartedText = stringResource(R.string.download_started)
    val noteSavedText = stringResource(R.string.notes_saved_snackbar)
    val noteDeletedText = stringResource(R.string.notes_deleted_snackbar)
    val noteErrorGenericText = stringResource(R.string.notes_error_generic)

    LaunchedEffect(currentUserId, userDisplayName) {
        shiftNotesViewModel.syncProfile(
            displayName = userDisplayName,
            lastVisitedUrl = WebAppConfig.HOME_URL,
        )
    }

    // Observe real-time connectivity
    LaunchedEffect(networkMonitor) {
        networkMonitor.isOnlineFlow.collect { isOnline ->
            val wasOfflineError = viewModel.uiState.value.errorState is WebErrorState.Offline
            viewModel.onConnectivityChanged(isOnline)
            if (isOnline && wasOfflineError) {
                viewModel.clearErrorForRetry()
                controller.reload()
            }
        }
    }

    // Guarantee splash overlay dismisses cleanly even on slow networks
    LaunchedEffect(Unit) {
        delay(2200L)
        viewModel.dismissSplash()
    }

    // Handle system Back: navigate inside WebView or double-tap to exit
    BackHandler {
        if (controller.goBack()) {
            return@BackHandler
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPressTime <= 2000L) {
            (context as? Activity)?.finish()
        } else {
            lastBackPressTime = now
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(backExitHint)
            }
        }
    }

    val shareCurrentPage: () -> Unit = {
        val shareUrl = controller.currentUrl()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, appName)
            putExtra(Intent.EXTRA_TEXT, "$appName\n$shareUrl")
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, shareChooserTitle))
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ForgedCharcoal),
        ) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = ForgedCharcoal,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding(),
                    )
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        EzzBottomDock(
                            canGoBack = uiState.canGoBack,
                            isLoading = uiState.isLoading,
                            notesSheetOpen = showNotesSheet,
                            onHomeClick = {
                                viewModel.clearErrorForRetry()
                                controller.goHome()
                            },
                            onBackClick = { controller.goBack() },
                            onRefreshClick = {
                                viewModel.clearErrorForRetry()
                                controller.reload()
                            },
                            onNotesClick = { showNotesSheet = true },
                            onShareClick = shareCurrentPage,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavigationRail) {
                        EzzNavigationRail(
                            canGoBack = uiState.canGoBack,
                            notesSheetOpen = showNotesSheet,
                            onHomeClick = {
                                viewModel.clearErrorForRetry()
                                controller.goHome()
                            },
                            onBackClick = { controller.goBack() },
                            onRefreshClick = {
                                viewModel.clearErrorForRetry()
                                controller.reload()
                            },
                            onNotesClick = { showNotesSheet = true },
                            onShareClick = shareCurrentPage,
                        )
                        VerticalDivider(color = SteelOutline.copy(alpha = 0.6f), thickness = 1.dp)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .imePadding(),
                    ) {
                        WebViewContainer(
                            controller = controller,
                            onPageStarted = viewModel::onPageStarted,
                            onProgressChanged = viewModel::onProgressChanged,
                            onPageFinished = viewModel::onPageFinished,
                            onTitleChanged = viewModel::onTitleChanged,
                            onMainFrameError = viewModel::onMainFrameError,
                            onSslError = viewModel::onSslError,
                            onExternalOpenFailed = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(externalUnavailableText)
                                }
                            },
                            onDownloadRequested = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(downloadStartedText)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("main_webview"),
                        )

                        // Sleek molten-orange top progress line while loading
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.isLoading && !uiState.showSplash && uiState.errorState == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.TopCenter),
                        ) {
                            LinearProgressIndicator(
                                progress = { (uiState.progress / 100f).coerceIn(0.08f, 1f) },
                                color = MoltenOrange,
                                trackColor = ForgedObsidian.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .testTag("loading_progress_bar"),
                            )
                        }

                        // Non-intrusive connectivity pill when offline mid-session
                        OfflineStatusBanner(
                            visible = !uiState.isOnline && uiState.errorState == null && !uiState.showSplash,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )

                        // Full-screen branded recovery overlay on main-frame or SSL failure
                        uiState.errorState?.let { error ->
                            EzzSteelErrorScreen(
                                errorState = error,
                                onRetry = {
                                    viewModel.clearErrorForRetry()
                                    controller.reload()
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            // Branded cold-start splash overlay covering the whole window cleanly
            EzzSteelSplashOverlay(
                visible = uiState.showSplash,
                modifier = Modifier.fillMaxSize(),
            )

            if (showNotesSheet) {
                ShiftNotesSheet(
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    currentPageUrl = controller.currentUrl(),
                    notesState = notesState,
                    isSaving = isSavingNote,
                    onAddNote = { title, note, pageUrl ->
                        shiftNotesViewModel.addNote(
                            title = title,
                            note = note,
                            pageUrl = pageUrl,
                            onSuccess = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(noteSavedText)
                                }
                            },
                            onError = { err ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(err ?: noteErrorGenericText)
                                }
                            },
                        )
                    },
                    onToggleResolved = { noteId, resolved ->
                        shiftNotesViewModel.toggleResolved(
                            noteId = noteId,
                            resolved = resolved,
                            onError = { err ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(err ?: noteErrorGenericText)
                                }
                            },
                        )
                    },
                    onDeleteNote = { noteId ->
                        shiftNotesViewModel.deleteNote(
                            noteId = noteId,
                            onSuccess = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(noteDeletedText)
                                }
                            },
                            onError = { err ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(err ?: noteErrorGenericText)
                                }
                            },
                        )
                    },
                    onOpenUrl = { url ->
                        showNotesSheet = false
                        viewModel.clearErrorForRetry()
                        controller.loadUrl(url)
                    },
                    onSignOut = {
                        showNotesSheet = false
                        onSignOut()
                    },
                    onDismiss = { showNotesSheet = false },
                )
            }
        }
    }
}

@Composable
private fun EzzBottomDock(
    canGoBack: Boolean,
    isLoading: Boolean,
    notesSheetOpen: Boolean,
    onHomeClick: () -> Unit,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onNotesClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    Surface(
        color = ForgedObsidian,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_navigation_dock"),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                color = SteelOutline.copy(alpha = 0.65f),
                thickness = 1.dp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockActionButton(
                    icon = Icons.Rounded.Home,
                    label = stringResource(R.string.nav_home),
                    contentDescription = stringResource(R.string.cd_nav_home),
                    highlighted = !notesSheetOpen,
                    enabled = true,
                    onClick = onHomeClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_home_button"),
                )
                DockActionButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = stringResource(R.string.nav_back),
                    contentDescription = stringResource(R.string.cd_nav_back),
                    highlighted = false,
                    enabled = canGoBack,
                    onClick = onBackClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_back_button"),
                )
                DockActionButton(
                    icon = Icons.Rounded.Refresh,
                    label = stringResource(R.string.nav_refresh),
                    contentDescription = stringResource(R.string.cd_nav_refresh),
                    highlighted = isLoading,
                    enabled = true,
                    onClick = onRefreshClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_refresh_button"),
                )
                DockActionButton(
                    icon = Icons.Rounded.CloudDone,
                    label = stringResource(R.string.nav_notes),
                    contentDescription = stringResource(R.string.cd_nav_notes),
                    highlighted = notesSheetOpen,
                    enabled = true,
                    onClick = onNotesClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_notes_button"),
                )
                DockActionButton(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.nav_share),
                    contentDescription = stringResource(R.string.cd_nav_share),
                    highlighted = false,
                    enabled = true,
                    onClick = onShareClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_share_button"),
                )
            }
        }
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = when {
        !enabled -> TextMutedOnDark.copy(alpha = 0.38f)
        highlighted -> MoltenOrange
        else -> TextOnDark
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun EzzNavigationRail(
    canGoBack: Boolean,
    notesSheetOpen: Boolean,
    onHomeClick: () -> Unit,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onNotesClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MoltenOrange,
        selectedTextColor = MoltenOrange,
        indicatorColor = BrushedSteel,
        unselectedIconColor = TextOnDark,
        unselectedTextColor = TextMutedOnDark,
        disabledIconColor = TextMutedOnDark.copy(alpha = 0.38f),
        disabledTextColor = TextMutedOnDark.copy(alpha = 0.38f),
    )

    NavigationRail(
        containerColor = ForgedObsidian,
        contentColor = TextOnDark,
        header = {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_ezz_logo_1798700755430)
            } else {
                null
            }
            AsyncImage(
                model = R.drawable.img_ezz_logo_1798700755430,
                contentDescription = stringResource(R.string.cd_brand_logo),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 12.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .width(80.dp)
            .testTag("navigation_rail"),
    ) {
        NavigationRailItem(
            selected = !notesSheetOpen,
            onClick = onHomeClick,
            icon = { Icon(Icons.Rounded.Home, contentDescription = stringResource(R.string.cd_nav_home)) },
            label = { Text(stringResource(R.string.nav_home), style = MaterialTheme.typography.labelSmall) },
            colors = railItemColors,
            modifier = Modifier.testTag("nav_home_button"),
        )
        NavigationRailItem(
            selected = false,
            enabled = canGoBack,
            onClick = onBackClick,
            icon = {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_nav_back),
                )
            },
            label = { Text(stringResource(R.string.nav_back), style = MaterialTheme.typography.labelSmall) },
            colors = railItemColors,
            modifier = Modifier.testTag("nav_back_button"),
        )
        NavigationRailItem(
            selected = false,
            onClick = onRefreshClick,
            icon = { Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_nav_refresh)) },
            label = { Text(stringResource(R.string.nav_refresh), style = MaterialTheme.typography.labelSmall) },
            colors = railItemColors,
            modifier = Modifier.testTag("nav_refresh_button"),
        )
        NavigationRailItem(
            selected = notesSheetOpen,
            onClick = onNotesClick,
            icon = { Icon(Icons.Rounded.CloudDone, contentDescription = stringResource(R.string.cd_nav_notes)) },
            label = { Text(stringResource(R.string.nav_notes), style = MaterialTheme.typography.labelSmall) },
            colors = railItemColors,
            modifier = Modifier.testTag("nav_notes_button"),
        )
        NavigationRailItem(
            selected = false,
            onClick = onShareClick,
            icon = { Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_nav_share)) },
            label = { Text(stringResource(R.string.nav_share), style = MaterialTheme.typography.labelSmall) },
            colors = railItemColors,
            modifier = Modifier.testTag("nav_share_button"),
        )
    }
}

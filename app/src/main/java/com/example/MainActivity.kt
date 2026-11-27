package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.bridge.StudioTransferAction
import com.example.data.ThemePreference
import com.example.photostudio.ui.PhotoEditorScreen
import com.example.photostudio.ui.PhotoStudioHomeScreen
import com.example.photostudio.ui.PhotoStudioViewModel
import com.example.security.configureAppCheck
import com.example.ui.components.ExternalAiConsentDialog
import com.example.ui.components.StudioSplashOverlay
import com.example.ui.icons.StudioIcons
import com.example.ui.screens.AiLabScreen
import com.example.ui.screens.LocalToolsScreen
import com.example.ui.screens.PrivacyVaultScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.DocuGeniusTheme
import com.example.videostudio.ui.VideoEditorScreen
import com.example.videostudio.ui.VideoStudioHomeScreen
import com.example.videostudio.ui.VideoStudioViewModel
import com.example.viewmodel.WorkspaceViewModel

private const val ROUTE_STUDIO = "studio_home"
private const val ROUTE_LOCAL_TOOLS = "local_tools"
private const val ROUTE_PHOTO_STUDIO = "photo_studio"
private const val ROUTE_PHOTO_EDITOR = "photo_editor"
private const val ROUTE_VIDEO_STUDIO = "video_studio"
private const val ROUTE_VIDEO_EDITOR = "video_editor"
private const val ROUTE_AI_LAB = "ai_lab"
private const val ROUTE_PRIVACY_VAULT = "privacy_vault"

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopDestinations = listOf(
    TopDestination(ROUTE_STUDIO, R.string.nav_studio, StudioIcons.NavHomeFilled, StudioIcons.NavHome),
    TopDestination(ROUTE_LOCAL_TOOLS, R.string.nav_tools, StudioIcons.NavPdfFilled, StudioIcons.NavPdf),
    TopDestination(ROUTE_PHOTO_STUDIO, R.string.nav_photo_studio, StudioIcons.NavPhotoFilled, StudioIcons.NavPhoto),
    TopDestination(ROUTE_VIDEO_STUDIO, R.string.nav_video_studio, StudioIcons.NavVideoFilled, StudioIcons.NavVideo),
    TopDestination(ROUTE_AI_LAB, R.string.nav_ai_lab, StudioIcons.NavSmartAiFilled, StudioIcons.NavSmartAi),
    TopDestination(ROUTE_PRIVACY_VAULT, R.string.nav_privacy, StudioIcons.NavVaultFilled, StudioIcons.NavVault)
)

class MainActivity : ComponentActivity() {

    private val viewModel: WorkspaceViewModel by viewModels()
    private val photoViewModel: PhotoStudioViewModel by viewModels()
    private val videoViewModel: VideoStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring with launch intent BEFORE UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val useDarkTheme = when (uiState.themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            DocuGeniusTheme(darkTheme = useDarkTheme) {
                SmartEditingToolsAppRoot(
                    viewModel = viewModel,
                    photoViewModel = photoViewModel,
                    videoViewModel = videoViewModel
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.sweepIfExpired()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartEditingToolsAppRoot(
    viewModel: WorkspaceViewModel,
    photoViewModel: PhotoStudioViewModel,
    videoViewModel: VideoStudioViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isFullScreenEditor = currentDestination?.route == ROUTE_PHOTO_EDITOR ||
        currentDestination?.route == ROUTE_VIDEO_EDITOR

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(Unit) {
        photoViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(Unit) {
        videoViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openPhotoEditor() {
        navController.navigate(ROUTE_PHOTO_EDITOR) {
            launchSingleTop = true
        }
    }

    fun openVideoStudio() {
        navigateTopLevel(ROUTE_VIDEO_STUDIO)
    }

    fun openVideoEditor() {
        navController.navigate(ROUTE_VIDEO_EDITOR) {
            launchSingleTop = true
        }
    }

    // Decoupled Bridge Dispatcher handling Workflows A, B, C, D, and E
    fun handleStudioTransfer(action: StudioTransferAction) {
        when (action) {
            is StudioTransferAction.OpenImageInPhotoStudio -> {
                photoViewModel.openBridgedImageFromPdfStudio(
                    imageFile = action.imageFile,
                    displayName = action.displayName,
                    pdfReturnContext = action.pdfReturnContext,
                    onOpened = { openPhotoEditor() }
                )
            }
            is StudioTransferAction.InsertImageIntoPdfStudio -> {
                viewModel.receiveImageFromPhotoStudio(
                    imageFile = action.imageFile,
                    displayName = action.displayName,
                    createPdfImmediately = false
                )
                navigateTopLevel(ROUTE_LOCAL_TOOLS)
            }
            is StudioTransferAction.CreateNewPdfFromPhotoImage -> {
                viewModel.receiveImageFromPhotoStudio(
                    imageFile = action.imageFile,
                    displayName = action.displayName,
                    createPdfImmediately = true
                )
                navigateTopLevel(ROUTE_LOCAL_TOOLS)
            }
            is StudioTransferAction.ApplyEditedPageToNewPdfCopy -> {
                viewModel.applyEditedPageToNewPdfCopy(
                    editedImageFile = action.editedImageFile,
                    returnContext = action.returnContext,
                    replaceTargetPage = action.replaceTargetPage
                )
                navigateTopLevel(ROUTE_LOCAL_TOOLS)
            }
        }
    }

    // Mandatory explicit consent modal whenever user triggers an optional Smart AI action
    val pendingConsent = uiState.pendingAiConsent
    if (pendingConsent != null) {
        ExternalAiConsentDialog(
            pending = pendingConsent,
            onConfirm = { viewModel.confirmAndExecutePendingAiOperation() },
            onDismiss = { viewModel.dismissAiConsent() }
        )
    }

    var showLaunchSplash by rememberSaveable { mutableStateOf(true) }

    Box(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isFullScreenEditor) {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_smart_studio_logo),
                                    contentDescription = stringResource(id = R.string.cd_app_brand_logo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = stringResource(id = R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.shredWorkspace() },
                                modifier = Modifier.testTag("topbar_clear_workspace_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = stringResource(id = R.string.cd_clear_workspace),
                                    tint = if (uiState.workspaceFileCount > 0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!useNavRail && !isFullScreenEditor) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TopDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes),
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isFullScreenEditor) Modifier else Modifier.padding(innerPadding))
            ) {
                if (useNavRail && !isFullScreenEditor) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(id = dest.labelRes),
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = dest.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO,
                        modifier = if (isFullScreenEditor) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxSize()
                                .widthIn(max = 820.dp)
                        }
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioHomeScreen(
                                uiState = uiState,
                                onOpenLocalTool = { tool ->
                                    viewModel.selectLocalTool(tool)
                                    navigateTopLevel(ROUTE_LOCAL_TOOLS)
                                },
                                onOpenPhotoStudio = {
                                    navigateTopLevel(ROUTE_PHOTO_STUDIO)
                                },
                                onOpenVideoStudio = {
                                    openVideoStudio()
                                },
                                onOpenAiOperation = { op ->
                                    viewModel.selectAiOperation(op)
                                    navigateTopLevel(ROUTE_AI_LAB)
                                },
                                onShredWorkspace = { viewModel.shredWorkspace() }
                            )
                        }
                        composable(ROUTE_LOCAL_TOOLS) {
                            LocalToolsScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                workspaceManager = viewModel.workspaceManager,
                                onTransferAction = ::handleStudioTransfer
                            )
                        }
                        composable(ROUTE_PHOTO_STUDIO) {
                            PhotoStudioHomeScreen(
                                photoViewModel = photoViewModel,
                                onOpenEditor = { openPhotoEditor() }
                            )
                        }
                        composable(ROUTE_PHOTO_EDITOR) {
                            PhotoEditorScreen(
                                photoViewModel = photoViewModel,
                                onBackToPhotoStudio = {
                                    if (!navController.popBackStack(ROUTE_PHOTO_STUDIO, inclusive = false)) {
                                        navigateTopLevel(ROUTE_PHOTO_STUDIO)
                                    }
                                },
                                onTransferAction = ::handleStudioTransfer
                            )
                        }
                        composable(ROUTE_VIDEO_STUDIO) {
                            VideoStudioHomeScreen(
                                videoViewModel = videoViewModel,
                                onOpenEditor = { openVideoEditor() },
                                onBackHome = null
                            )
                        }
                        composable(ROUTE_VIDEO_EDITOR) {
                            VideoEditorScreen(
                                videoViewModel = videoViewModel,
                                onBackToVideoHome = {
                                    if (!navController.popBackStack(ROUTE_VIDEO_STUDIO, inclusive = false)) {
                                        openVideoStudio()
                                    }
                                }
                            )
                        }
                        composable(ROUTE_AI_LAB) {
                            AiLabScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                workspaceManager = viewModel.workspaceManager
                            )
                        }
                        composable(ROUTE_PRIVACY_VAULT) {
                            PrivacyVaultScreen(
                                uiState = uiState,
                                onRetentionChange = { viewModel.setRetentionMinutes(it) },
                                onThemeChange = { viewModel.setThemePreference(it) },
                                onShredAll = { viewModel.shredWorkspace() }
                            )
                        }
                    }
                }
            }
        }
    }

    StudioSplashOverlay(
        visible = showLaunchSplash,
        onFinished = { showLaunchSplash = false }
    )
    }
}

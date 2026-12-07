package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Surface
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.auth.authStateFlow
import com.example.data.model.BookingStatus
import com.example.data.repository.FirebaseBackupManager
import com.example.data.repository.QuickServeRepository
import com.example.ui.screens.AdminCredentialsDialog
import com.example.ui.screens.AdminPortalScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.CustomerProfileScreen
import com.example.ui.screens.RegistrationOnboardingScreen
import com.example.ui.screens.ServicesCatalogScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.BookingNotificationHelper
import com.example.util.WhatsAppLauncher
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ProviderDeepLinkPayload(
  val bookingId: String,
  val bookingCode: String,
  val suggestedStatus: BookingStatus
)

class MainActivity : ComponentActivity() {

  private val _deepLinkFlow = MutableStateFlow<ProviderDeepLinkPayload?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    BookingNotificationHelper.ensureChannel(this)
    extractProviderDeepLink(intent)

    setContent {
      MyApplicationTheme {
        val deepLink by _deepLinkFlow.asStateFlow().collectAsStateWithLifecycle()
        QuickServeAppRoot(
          deepLinkPayload = deepLink,
          onConsumeDeepLink = { _deepLinkFlow.value = null }
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractProviderDeepLink(intent)
  }

  private fun extractProviderDeepLink(intent: Intent?) {
    val data = intent?.data ?: return

    // Unwrap nested target if passed via redirect gateway (e.g. postman-echo.com/redirect-to?url=quickserve%3A%2F%2F...)
    val targetUri: android.net.Uri = if (data.getQueryParameter("url") != null) {
      try {
        android.net.Uri.parse(data.getQueryParameter("url"))
      } catch (_: Exception) {
        data
      }
    } else {
      data
    }

    val isAppScheme = targetUri.scheme == "quickserve" &&
      (targetUri.host == "booking-response" || targetUri.path?.contains("booking-response") == true)
    val isHttpScheme = (targetUri.scheme == "https" || targetUri.scheme == "http") &&
      (targetUri.host in listOf("quickserve.app", "adspro.app", "quickserve.adspro.app", "postman-echo.com", "tinyurl.com") ||
       targetUri.path?.contains("booking-response") == true ||
       targetUri.path?.contains("redirect-to") == true)

    if (isAppScheme || isHttpScheme) {
      val bookingId = (targetUri.getQueryParameter("bookingId") ?: data.getQueryParameter("bookingId"))
        ?.takeIf { it.isNotBlank() } ?: return
      val code = (targetUri.getQueryParameter("code") ?: data.getQueryParameter("code")).orEmpty()
      val action = targetUri.getQueryParameter("action") ?: data.getQueryParameter("action")
      val status = if (action.equals("REJECTED", ignoreCase = true)) {
        BookingStatus.REJECTED
      } else {
        BookingStatus.CONFIRMED
      }
      _deepLinkFlow.value = ProviderDeepLinkPayload(bookingId, code, status)
    }
  }
}

@Composable
fun QuickServeAppRoot(
  deepLinkPayload: ProviderDeepLinkPayload?,
  onConsumeDeepLink: () -> Unit
) {
  val auth = Firebase.auth
  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

  var showSplash by rememberSaveable { mutableStateOf(deepLinkPayload == null) }
  var isAdminPortalOpen by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(deepLinkPayload) {
    if (deepLinkPayload != null) {
      showSplash = false
    }
  }

  AnimatedContent(
    targetState = showSplash && !isAdminPortalOpen,
    transitionSpec = {
      fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(400))
    },
    label = "splash_transition"
  ) { isShowingSplash ->
    if (isShowingSplash) {
      SplashScreenView(onFinished = { showSplash = false })
    } else if (isAdminPortalOpen) {
    val adminViewModel: AdminViewModel = viewModel(
      factory = viewModelFactory {
        initializer {
          val app = checkNotNull(this[APPLICATION_KEY])
          val databaseId = app.getString(R.string.firestore_database_id)
          val db = FirebaseFirestore.getInstance(databaseId)
          val prefs = app.getSharedPreferences(QuickServeRepository.LOCAL_ADMIN_PREFS, 0)
          val repo = QuickServeRepository(db, prefs)
          val backupManager = FirebaseBackupManager(db, repo)
          AdminViewModel(
            repository = repo,
            backupManager = backupManager,
            databaseId = databaseId,
            projectId = db.app.options.projectId.orEmpty()
          )
        }
      }
    )

    LaunchedEffect(currentUser?.uid) {
      adminViewModel.onCloudAuthChanged(currentUser != null, currentUser?.uid)
    }

    val adminSettings by adminViewModel.adminSettings.collectAsStateWithLifecycle()
    val configs by adminViewModel.serviceConfigs.collectAsStateWithLifecycle()
    val bookings by adminViewModel.bookingsState.collectAsStateWithLifecycle()
    val feedback by adminViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val savingId by adminViewModel.savingServiceId.collectAsStateWithLifecycle()
    val isSavingGlobal by adminViewModel.isSavingGlobalSettings.collectAsStateWithLifecycle()
    val syncStatus by adminViewModel.realtimeSyncStatus.collectAsStateWithLifecycle()

    AdminPortalScreen(
      viewModel = adminViewModel,
      adminSettings = adminSettings,
      serviceConfigs = configs,
      bookingsState = bookings,
      feedbackMessage = feedback,
      savingServiceId = savingId,
      isSavingGlobalSettings = isSavingGlobal,
      realtimeSyncStatus = syncStatus,
      isSignedInWithGoogle = currentUser != null,
      signedInEmail = currentUser?.email,
      signedInUid = currentUser?.uid,
      onGoogleConnected = {
        adminViewModel.onCloudAuthChanged(true, auth.currentUser?.uid)
      },
      onExitAdmin = { isAdminPortalOpen = false }
    )
    } else {
      val user = currentUser
      if (user == null) {
        AuthScreen(
          onAuthSuccess = {},
          onAdminLoginSuccess = { isAdminPortalOpen = true }
        )
      } else {
        AuthenticatedCustomerHost(
          currentUserId = user.uid,
          userDisplayName = user.displayName.orEmpty(),
          userEmail = user.email.orEmpty(),
          deepLinkPayload = deepLinkPayload,
          onConsumeDeepLink = onConsumeDeepLink,
          onOpenAdminPortal = { isAdminPortalOpen = true }
        )
      }
    }
  }
}

@Composable
private fun SplashScreenView(
  onFinished: () -> Unit
) {
  val context = LocalContext.current
  val currentOnFinished by rememberUpdatedState(onFinished)
  var finishedTriggered by remember { mutableStateOf(false) }
  var videoStarted by remember { mutableStateOf(false) }

  val finishOnce: () -> Unit = remember {
    {
      if (!finishedTriggered) {
        finishedTriggered = true
        currentOnFinished()
      }
    }
  }

  val videoAlpha by animateFloatAsState(
    targetValue = if (videoStarted) 1f else 0f,
    animationSpec = tween(durationMillis = 250),
    label = "splash_video_fade"
  )

  val mediaPlayerHolder = remember { arrayOfNulls<MediaPlayer>(1) }
  val activeSurfaceHolder = remember { arrayOfNulls<Surface>(1) }

  // Safety timeout fallback in case hardware/emulator decoder stalls on splash video
  LaunchedEffect(Unit) {
    delay(7500L)
    finishOnce()
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching {
        mediaPlayerHolder[0]?.apply {
          if (isPlaying) stop()
          reset()
          release()
        }
      }
      mediaPlayerHolder[0] = null
      runCatching { activeSurfaceHolder[0]?.release() }
      activeSurfaceHolder[0] = null
    }
  }

  val splashVideoDesc = stringResource(R.string.splash_video_desc)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .clickable { finishOnce() }
      .testTag("splash_screen_root"),
    contentAlignment = Alignment.Center
  ) {
    AndroidView(
      factory = { viewContext ->
        TextureView(viewContext).apply {
          val textureView = this
          isOpaque = false
          surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
              surfaceTexture: SurfaceTexture,
              width: Int,
              height: Int
            ) {
              val videoSurface = Surface(surfaceTexture)
              activeSurfaceHolder[0] = videoSurface
              try {
                val player = MediaPlayer().apply {
                  setSurface(videoSurface)
                  val videoUri = Uri.parse(
                    "android.resource://${context.packageName}/${R.raw.splash_video}"
                  )
                  setDataSource(context, videoUri)
                  setOnVideoSizeChangedListener { _, videoW, videoH ->
                    applyFitCenterTransform(textureView, videoW, videoH)
                  }
                  setOnPreparedListener { mp ->
                    applyFitCenterTransform(textureView, mp.videoWidth, mp.videoHeight)
                    videoStarted = true
                    mp.start()
                  }
                  setOnCompletionListener {
                    finishOnce()
                  }
                  setOnErrorListener { _, _, _ ->
                    finishOnce()
                    true
                  }
                  prepareAsync()
                }
                mediaPlayerHolder[0] = player
              } catch (_: Exception) {
                finishOnce()
              }
            }

            override fun onSurfaceTextureSizeChanged(
              surfaceTexture: SurfaceTexture,
              width: Int,
              height: Int
            ) {
              val player = mediaPlayerHolder[0]
              if (player != null) {
                runCatching {
                  applyFitCenterTransform(textureView, player.videoWidth, player.videoHeight)
                }
              }
            }

            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
              runCatching {
                mediaPlayerHolder[0]?.apply {
                  if (isPlaying) stop()
                  reset()
                  release()
                }
              }
              mediaPlayerHolder[0] = null
              runCatching { activeSurfaceHolder[0]?.release() }
              activeSurfaceHolder[0] = null
              return true
            }

            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
          }
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .alpha(videoAlpha)
        .semantics { contentDescription = splashVideoDesc }
        .testTag("splash_video_view")
    )

    Surface(
      shape = RoundedCornerShape(50),
      color = Color.White.copy(alpha = 0.16f),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(16.dp)
        .minimumInteractiveComponentSize()
        .clickable { finishOnce() }
        .testTag("splash_skip_button")
    ) {
      Text(
        text = "Skip →",
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
      )
    }
  }
}

private fun applyFitCenterTransform(
  textureView: TextureView,
  videoWidth: Int,
  videoHeight: Int
) {
  if (videoWidth <= 0 || videoHeight <= 0) return
  val viewWidth = textureView.width.toFloat()
  val viewHeight = textureView.height.toFloat()
  if (viewWidth <= 0f || viewHeight <= 0f) return

  val aspectVideo = videoWidth.toFloat() / videoHeight.toFloat()
  val aspectView = viewWidth / viewHeight

  val scaleX: Float
  val scaleY: Float
  if (aspectVideo > aspectView) {
    scaleX = 1f
    scaleY = aspectView / aspectVideo
  } else {
    scaleX = aspectVideo / aspectView
    scaleY = 1f
  }

  val matrix = Matrix()
  matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
  textureView.setTransform(matrix)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedCustomerHost(
  currentUserId: String,
  userDisplayName: String,
  userEmail: String,
  deepLinkPayload: ProviderDeepLinkPayload?,
  onConsumeDeepLink: () -> Unit,
  onOpenAdminPortal: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val viewModel: CustomerViewModel = viewModel(
    key = currentUserId,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY])
        val databaseId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        val prefs = app.getSharedPreferences("quickserve_admin_service_configs", 0)
        CustomerViewModel(QuickServeRepository(db, prefs), currentUserId)
      }
    }
  )

  // Request Android 13+ notification permission once signed in so real-time status notifications arrive
  val notificationPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = {}
  )
  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val hasPerm = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
      if (!hasPerm) {
        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val adminSettings by viewModel.adminSettingsState.collectAsStateWithLifecycle()
  val serviceConfigsState by viewModel.serviceConfigsState.collectAsStateWithLifecycle()
  val serviceCardMenus by viewModel.serviceCardMenusState.collectAsStateWithLifecycle()
  val serviceProfileCards by viewModel.serviceProfileCardsState.collectAsStateWithLifecycle()
  val bookingsState by viewModel.bookingsState.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var selectedNavTab by rememberSaveable { mutableIntStateOf(0) }
  var startProfileInEdit by rememberSaveable { mutableStateOf(false) }
  var showAdminPromptDialog by rememberSaveable { mutableStateOf(false) }

  // Real-time provider confirmation/rejection notification listener
  LaunchedEffect(viewModel) {
    viewModel.statusNotificationEvents.collect { updatedBooking ->
      BookingNotificationHelper.notifyBookingStatusChanged(context, updatedBooking)
      snackbarHostState.showSnackbar(
        "Update: ${updatedBooking.serviceName} (${updatedBooking.bookingCode}) is now ${updatedBooking.parsedStatus.displayLabel}!"
      )
    }
  }

  LaunchedEffect(actionMessage) {
    if (!actionMessage.isNullOrBlank()) {
      snackbarHostState.showSnackbar(actionMessage!!)
      viewModel.clearMessage()
    }
  }

  val signOutHandler: () -> Unit = {
    GoogleAuthHelper.signOut(
      credentialManager = credentialManager,
      onSignOutComplete = {},
      scope = scope
    )
  }

  when (val pState = profileState) {
    is UiState.Loading -> {
      Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { pad ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(pad),
          contentAlignment = Alignment.Center
        ) {
          CircularProgressIndicator()
        }
      }
    }

    is UiState.Error -> {
      Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { pad ->
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(pad)
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Text(pState.message, color = MaterialTheme.colorScheme.error)
          OutlinedButton(
            onClick = signOutHandler,
            modifier = Modifier
              .padding(top = 16.dp)
              .minimumInteractiveComponentSize()
          ) {
            Text(stringResource(R.string.sign_out_action))
          }
        }
      }
    }

    is UiState.Success -> {
      val profile = pState.data
      // REGISTRATION GATE: Booking is strictly locked until Name, Mobile, Address, and Location are saved
      if (profile == null || !profile.isComplete) {
        Scaffold(
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPad ->
          Box(modifier = Modifier.padding(innerPad)) {
            RegistrationOnboardingScreen(
              initialName = userDisplayName,
              userEmail = userEmail,
              existingProfile = profile,
              isSubmitting = isSubmitting,
              onSaveRegistration = { name, mobile, address, location, mapsLink ->
                viewModel.saveCustomerProfile(name, mobile, address, location, mapsLink)
              },
              onOpenAdminLogin = { showAdminPromptDialog = true },
              onSignOut = signOutHandler
            )
          }
        }
      } else {
        val configs = (serviceConfigsState as? UiState.Success)?.data.orEmpty()
        val pendingCount = (bookingsState as? UiState.Success)?.data
          ?.count { it.parsedStatus == BookingStatus.PENDING } ?: 0
        val activeBusinessName = adminSettings.businessName.ifBlank { "Ads Pro" }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val isExpandedScreen = maxWidth >= 600.dp

          Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
              TopAppBar(
                title = {
                  Text(
                    text = when (selectedNavTab) {
                      0 -> stringResource(R.string.app_name)
                      1 -> stringResource(R.string.nav_bookings)
                      else -> stringResource(R.string.nav_profile)
                    },
                    style = MaterialTheme.typography.titleLarge
                  )
                },
                actions = {
                  IconButton(
                    onClick = { showAdminPromptDialog = true },
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .testTag("main_admin_login_button")
                  ) {
                    Icon(
                      imageVector = Icons.Filled.AdminPanelSettings,
                      contentDescription = stringResource(R.string.admin_login_button)
                    )
                  }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.surface
                )
              )
            },
            bottomBar = {
              if (!isExpandedScreen) {
                NavigationBar {
                  NavigationBarItem(
                    selected = selectedNavTab == 0,
                    onClick = {
                      startProfileInEdit = false
                      selectedNavTab = 0
                    },
                    icon = {
                      Icon(
                        imageVector = if (selectedNavTab == 0) Icons.Filled.GridView else Icons.Outlined.GridView,
                        contentDescription = stringResource(R.string.nav_services)
                      )
                    },
                    label = { Text(stringResource(R.string.nav_services)) },
                    modifier = Modifier.testTag("nav_services_tab")
                  )
                  NavigationBarItem(
                    selected = selectedNavTab == 1,
                    onClick = {
                      startProfileInEdit = false
                      selectedNavTab = 1
                    },
                    icon = {
                      BadgedBox(
                        badge = {
                          if (pendingCount > 0) {
                            Badge { Text(pendingCount.toString()) }
                          }
                        }
                      ) {
                        Icon(
                          imageVector = if (selectedNavTab == 1) Icons.AutoMirrored.Filled.EventNote else Icons.AutoMirrored.Outlined.EventNote,
                          contentDescription = stringResource(R.string.nav_bookings)
                        )
                      }
                    },
                    label = { Text(stringResource(R.string.nav_bookings)) },
                    modifier = Modifier.testTag("nav_bookings_tab")
                  )
                  NavigationBarItem(
                    selected = selectedNavTab == 2,
                    onClick = { selectedNavTab = 2 },
                    icon = {
                      Icon(
                        imageVector = if (selectedNavTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                        contentDescription = stringResource(R.string.nav_profile)
                      )
                    },
                    label = { Text(stringResource(R.string.nav_profile)) },
                    modifier = Modifier.testTag("nav_profile_tab")
                  )
                }
              }
            }
          ) { innerPadding ->
            Row(
              modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
            ) {
              if (isExpandedScreen) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                  NavigationRailItem(
                    selected = selectedNavTab == 0,
                    onClick = {
                      startProfileInEdit = false
                      selectedNavTab = 0
                    },
                    icon = {
                      Icon(
                        imageVector = if (selectedNavTab == 0) Icons.Filled.GridView else Icons.Outlined.GridView,
                        contentDescription = stringResource(R.string.nav_services)
                      )
                    },
                    label = { Text(stringResource(R.string.nav_services)) }
                  )
                  NavigationRailItem(
                    selected = selectedNavTab == 1,
                    onClick = {
                      startProfileInEdit = false
                      selectedNavTab = 1
                    },
                    icon = {
                      BadgedBox(
                        badge = {
                          if (pendingCount > 0) {
                            Badge { Text(pendingCount.toString()) }
                          }
                        }
                      ) {
                        Icon(
                          imageVector = if (selectedNavTab == 1) Icons.AutoMirrored.Filled.EventNote else Icons.AutoMirrored.Outlined.EventNote,
                          contentDescription = stringResource(R.string.nav_bookings)
                        )
                      }
                    },
                    label = { Text(stringResource(R.string.nav_bookings)) }
                  )
                  NavigationRailItem(
                    selected = selectedNavTab == 2,
                    onClick = { selectedNavTab = 2 },
                    icon = {
                      Icon(
                        imageVector = if (selectedNavTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                        contentDescription = stringResource(R.string.nav_profile)
                      )
                    },
                    label = { Text(stringResource(R.string.nav_profile)) }
                  )
                }
              }

              Box(modifier = Modifier.weight(1f)) {
                when (selectedNavTab) {
                  0 -> ServicesCatalogScreen(
                    profile = profile,
                    serviceConfigs = configs,
                    adminSettings = adminSettings,
                    isBookingInProgress = isSubmitting,
                    onBookService = { serviceId, notes ->
                      viewModel.bookService(profile, serviceId, notes) { createdBooking ->
                        WhatsAppLauncher.launchBookingDispatchToProvider(
                          context = context,
                          booking = createdBooking,
                          businessName = activeBusinessName,
                          scope = scope,
                          onResultMessage = { viewModel.postMessage(it) }
                        )
                        selectedNavTab = 1
                      }
                    },
                    onNavigateToEditProfile = {
                      startProfileInEdit = true
                      selectedNavTab = 2
                    },
                    serviceCardMenus = serviceCardMenus,
                    serviceProfileCards = serviceProfileCards,
                    onActionMessage = { viewModel.postMessage(it) }
                  )

                  1 -> BookingsScreen(
                    bookingsState = bookingsState,
                    onResendWhatsApp = { booking ->
                      WhatsAppLauncher.launchBookingDispatchToProvider(
                        context = context,
                        booking = booking,
                        businessName = activeBusinessName,
                        scope = scope,
                        onResultMessage = { viewModel.postMessage(it) }
                      )
                    },
                    onCancelBooking = { viewModel.cancelBooking(it) },
                    onApplyProviderStatus = { bookingId, status, note ->
                      viewModel.applyProviderResponse(bookingId, status, note)
                    },
                    onParseWhatsAppReply = { bookingId, raw ->
                      viewModel.parseAndApplyWhatsAppReply(bookingId, raw)
                    }
                  )

                  else -> CustomerProfileScreen(
                    profile = profile,
                    userEmail = userEmail,
                    isSubmitting = isSubmitting,
                    onSaveProfile = { name, mobile, address, location, mapsLink, onDone ->
                      viewModel.saveCustomerProfile(name, mobile, address, location, mapsLink, onDone)
                    },
                    onOpenAdminPortal = { showAdminPromptDialog = true },
                    onSignOut = signOutHandler,
                    startInEditMode = startProfileInEdit
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAdminPromptDialog) {
    AdminCredentialsDialog(
      onDismiss = { showAdminPromptDialog = false },
      onVerified = {
        showAdminPromptDialog = false
        onOpenAdminPortal()
      }
    )
  }

  if (deepLinkPayload != null) {
    ProviderDeepLinkResponseDialog(
      payload = deepLinkPayload,
      defaultNotifyCustomer = adminSettings.autoFollowUpEnabled,
      onDismiss = onConsumeDeepLink,
      onSubmitResponse = { status, note, sendFollowUp ->
        viewModel.applyProviderResponse(
          bookingId = deepLinkPayload.bookingId,
          status = status,
          note = note,
          responderLabel = "WhatsApp Link Response"
        ) {
          val matching = (bookingsState as? UiState.Success)?.data
            ?.find { it.id == deepLinkPayload.bookingId }
          if (sendFollowUp && matching != null) {
            WhatsAppLauncher.launchCustomerFollowUp(
              context = context,
              booking = matching.copy(status = status.wireValue, providerResponseNote = note),
              businessName = adminSettings.businessName.ifBlank { "Ads Pro" }
            )
          }
          onConsumeDeepLink()
        }
      }
    )
  }
}

@Composable
private fun ProviderDeepLinkResponseDialog(
  payload: ProviderDeepLinkPayload,
  defaultNotifyCustomer: Boolean = true,
  onDismiss: () -> Unit,
  onSubmitResponse: (BookingStatus, String?, Boolean) -> Unit
) {
  var note by rememberSaveable { mutableStateOf("") }
  var notifyCustomerOnWhatsApp by rememberSaveable(defaultNotifyCustomer) {
    mutableStateOf(defaultNotifyCustomer)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("WhatsApp Service Provider Response") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Booking Ref: ${payload.bookingCode.ifBlank { payload.bookingId.take(8) }}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = "Confirm or reject this WhatsApp service booking. The customer's app status updates immediately.",
          style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Provider Note (Optional)") },
          placeholder = { Text("e.g., Confirmed! Arriving shortly") },
          modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(
            checked = notifyCustomerOnWhatsApp,
            onCheckedChange = { notifyCustomerOnWhatsApp = it }
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Send follow-up WhatsApp confirmation to customer",
            style = MaterialTheme.typography.bodySmall
          )
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { onSubmitResponse(BookingStatus.REJECTED, note, notifyCustomerOnWhatsApp) },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text("Reject", color = MaterialTheme.colorScheme.error)
        }
        Button(
          onClick = { onSubmitResponse(BookingStatus.CONFIRMED, note, notifyCustomerOnWhatsApp) },
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text("Confirm")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text("Cancel")
      }
    }
  )
}

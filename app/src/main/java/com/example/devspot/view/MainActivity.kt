package com.example.devspot.view

import android.Manifest
import android.animation.ArgbEvaluator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RatingBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.example.devspot.BuildConfig
import com.example.devspot.R
import com.example.devspot.data.CreatorDto
import com.example.devspot.data.CreateInterviewRequest
import com.example.devspot.data.CreateProjectCommentRequest
import com.example.devspot.data.CreateProjectRequest
import com.example.devspot.data.CreateProjectReviewRequest
import com.example.devspot.data.DevSpotApiClient
import com.example.devspot.data.ForgotPasswordRequest
import com.example.devspot.data.InterviewDto
import com.example.devspot.data.LoginRequest
import com.example.devspot.data.RegisterRequest
import com.example.devspot.data.ResetPasswordRequest
import com.example.devspot.data.SendMessageRequest
import com.example.devspot.data.UpdateInterviewStatusRequest
import com.example.devspot.data.UpdateProjectRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.MapEventsOverlay
import java.util.ArrayDeque
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val navigationHistory = ArrayDeque<Int>()
    private var currentLayout = 0
    private var recruiterMode = false
    private var registrationRecruiterMode: Boolean? = null
    private var isAuthenticated = false
    private var currentUserEmail: String? = null
    private var currentUserId: Int? = null
    private var chatPartnerName = "Nexus AI Labs"
    private var chatPreviewMessage = "Bạn có thể tham gia phỏng vấn vào thứ 5 không?"
    private var chatPartnerId: Int? = null
    private var selectedInterviewId: Int? = null
    private var selectedInterviewCreatorId: Int? = null
    private var selectedInterviewCreatorName: String? = null
    private var selectedInterviewCreatorDescription: String? = null
    private var selectedInterviewRecruiterId: Int? = null
    private var selectedInterviewRecruiterName: String? = null
    private var selectedInterviewProjectTitle: String? = null
    private var unreadNotificationCount = 0
    private var latestLoadedNotificationKeys: Set<String> = emptySet()
    private var locationVerificationPending = false
    private var projectPinLocationPending = false
    private var lastVerifiedLocation: Location? = null
    private var lastVerifiedAtElapsedMs = 0L
    private var isManualLocation = false
    private var locationRequestId = 0
    private val activeLocationCancellations = mutableListOf<CancellationSignal>()
    private var activeLocationListener: LocationListener? = null
    private var liveLocationListener: LocationListener? = null
    private var currentLocationMarker: Marker? = null
    private var miniMapView: MapView? = null
    private var currentMapCenter: GeoPoint = GeoPoint(16.0759, 108.1534)
    private var chatPollingJob: Job? = null
    private var selectedPrivacyRadioId: Int? = null
    private var selectedApiProject: com.example.devspot.data.ProjectDto? = null
    private var mapSearchQuery = ""
    private var selectedRadarTechFilter = ""
    private var inboxFilter = InboxFilter.ALL
    private var inboxSearchQuery = ""
    private var inboxEntries: List<InboxEntry> = emptyList()
    private var mapLoadGeneration = 0
    private var pendingMapFocusProjectId: Int? = null
    private var selectedRadarRadius = 5
    private var isRadarRadiusFilterActive = false
    private var pendingShowRadarScanResults = false
    private var cachedApiProjects: List<com.example.devspot.data.ProjectDto> = emptyList()
    private var cachedApiCreators: List<CreatorDto> = emptyList()
    private var selectedApiCreatorId: Int? = null
    private var selectedApiCreator: CreatorDto? = null
    private val mapMarkers = mutableListOf<Marker>()
    private val demoCreators = listOf(
        DemoCreator(
            "nguyen-tuan-kiet",
            "Nguyễn Tuấn Kiệt",
            "Sinh viên CNTT",
            "ĐH Sư phạm Kỹ thuật Đà Nẵng",
            "Quan tâm đến AI/ML, hệ thống nhúng và các sản phẩm có tác động thực tế. Đang tìm cơ hội thực tập.",
            "Kotlin • Python • TensorFlow • IoT • Git"
        ),
        DemoCreator(
            "le-anh-quoc",
            "Lê Anh Quốc",
            "Android Developer",
            "Đại học Bách khoa Đà Nẵng",
            "Phát triển ứng dụng Android và dịch vụ bản đồ; yêu thích sản phẩm cộng đồng.",
            "Kotlin • Android • ASP.NET Core • OSMDroid"
        ),
        DemoCreator(
            "tran-gia-han",
            "Trần Gia Hân",
            "Sinh viên Software Engineering",
            "Đại học Duy Tân",
            "Xây dựng giải pháp IoT cho khuôn viên thông minh và hệ thống cảm biến.",
            "Python • MQTT • IoT • TensorFlow Lite"
        ),
        DemoCreator(
            "pham-minh-an",
            "Phạm Minh An",
            "AI/ML Developer",
            "Đại học Bách khoa Đà Nẵng",
            "Quan tâm đến machine learning, xử lý ngôn ngữ và sản phẩm AI hữu ích.",
            "Python • AI/ML • FastAPI • PyTorch"
        ),
        DemoCreator(
            "hoang-duc-nam",
            "Hoàng Đức Nam",
            "Embedded Systems Engineer",
            "Đại học Bách khoa Đà Nẵng",
            "Chuyên về vi điều khiển, mạng cảm biến không dây LoRaWAN và hệ thống năng lượng xanh.",
            "C++ • LoRaWAN • NodeMCU • FreeRTOS"
        ),
        DemoCreator(
            "vu-phuong-thao",
            "Vũ Phương Thảo",
            "Full-Stack Web Developer",
            "ĐH Sư phạm Kỹ thuật Đà Nẵng",
            "Yêu thích xây dựng Web App hiện đại, giao diện mượt mà và kết nối API nhanh chóng.",
            "React • TypeScript • Python • FastAPI"
        ),
        DemoCreator(
            "dang-quoc-bao",
            "Đặng Quốc Bảo",
            "Game & AR/VR Developer",
            "Đại học FPT Đà Nẵng",
            "Phát triển các trải nghiệm tương tác thực tế ảo tăng cường (AR) trên di động.",
            "Unity • C# • ARCore • 3D Design"
        ),
        DemoCreator(
            "bui-khanh-linh",
            "Bùi Khánh Linh",
            "Mobile & Cloud Developer",
            "ĐH CNTT & TT Việt - Hàn (VKU)",
            "Xây dựng ứng dụng đa nền tảng kết hợp hệ thống điện toán đám mây cho sinh viên.",
            "Flutter • Dart • Java • Spring Boot"
        )
    )
    private val demoProjects = listOf(
        DemoProject(
            "DevSpot Location-Based Hub",
            "le-anh-quoc",
            "Nền tảng bản đồ kết nối Creator, dự án công nghệ và nhà tuyển dụng theo vị trí.",
            "Kotlin • Android • ASP.NET Core • SQL Server • OSMDroid"
        ),
        DemoProject(
            "Cybersafe IoT / Edge AI",
            "nguyen-tuan-kiet",
            "Thiết bị IoT phát hiện bất thường tại biên, gửi cảnh báo theo thời gian thực.",
            "Kotlin • Python • TensorFlow • IoT • MQTT"
        ),
        DemoProject(
            "Smart Campus Monitor",
            "tran-gia-han",
            "Theo dõi môi trường khuôn viên bằng cảm biến và dashboard trực quan.",
            "Python • MQTT • IoT • TensorFlow Lite"
        ),
        DemoProject(
            "AI Mentor Mini",
            "pham-minh-an",
            "Trợ lý AI mẫu giúp sinh viên tìm lộ trình học và tài liệu phù hợp.",
            "Python • PyTorch • FastAPI"
        ),
        DemoProject(
            "EcoWaste Sensor System",
            "hoang-duc-nam",
            "Hệ thống cảm biến phân loại và giám sát thùng rác thông minh qua mạng LoRaWAN.",
            "C++ • LoRaWAN • NodeMCU • FreeRTOS"
        ),
        DemoProject(
            "Student Career Matching AI",
            "vu-phuong-thao",
            "Web App phân tích kỹ năng sinh viên và đề xuất công việc thực tập phù hợp.",
            "React • TypeScript • Python • FastAPI"
        ),
        DemoProject(
            "Augmented Campus Tour (AR)",
            "dang-quoc-bao",
            "Ứng dụng tham quan khuôn viên đại học bằng công nghệ thực tế ảo ARCore.",
            "Unity • C# • ARCore • 3D Design"
        ),
        DemoProject(
            "Automated Lab Booking System",
            "bui-khanh-linh",
            "Hệ thống đăng ký và quản lý phòng thí nghiệm thông minh cho giảng viên và sinh viên.",
            "Flutter • Dart • Java • Spring Boot"
        )
    )
    private var selectedDemoCreator = demoCreators.first()
    private var selectedDemoProject = demoProjects.first()
    private var mapView: MapView? = null
    private var locationPermissionRequested = false
    private var activityResumed = false
    private var selectedScreenshotUri: Uri? = null

    private val screenshotPicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            selectedScreenshotUri = uri
            val label = findViewById<TextView>(R.id.tvScreenshotSelection)
            label?.text = when {
                uri == null -> "Chạm để chọn ảnh screenshot dự án"
                else -> "Đã chọn ảnh screenshot"
            }
        }

    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                setupMap()
                if (locationVerificationPending || currentLayout in mapLayouts()) {
                    locationVerificationPending = false
                    verifyCurrentLocation()
                }
            } else {
                locationPermissionRequested = true
                if (locationVerificationPending) {
                    locationVerificationPending = false
                    updateLocationVerificationStatus(null, "Chưa được cấp quyền truy cập vị trí.")
                }
                finishProjectPinLocationSelection(
                    null,
                    "Chưa được cấp quyền truy cập vị trí."
                )
                setupMap()
                Toast.makeText(
                    this,
                    "Bạn vẫn có thể xem Radar; vị trí hiện tại chưa được bật.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.bg_dark)
        val osmConfig = Configuration.getInstance()
        osmConfig.load(applicationContext, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
        val tileCacheDir = java.io.File(cacheDir, "osmdroid_tiles").apply { mkdirs() }
        osmConfig.osmdroidBasePath = cacheDir
        osmConfig.osmdroidTileCache = tileCacheDir
        osmConfig.userAgentValue = "DevSpot/${BuildConfig.VERSION_NAME} ($packageName)"
        if (savedInstanceState != null) {
            restoreAuthSession(savedInstanceState)
        }
        val restoredLayout = savedInstanceState?.getInt(STATE_CURRENT_LAYOUT, 0) ?: 0
        if (restoredLayout != 0 && (isAuthenticated || restoredLayout == R.layout.activity_login)) {
            showScreen(restoredLayout, addToHistory = false)
        } else {
            showScreen(R.layout.activity_splash, addToHistory = false)
            mainHandler.postDelayed({
                if (!isFinishing && currentLayout == R.layout.activity_splash) {
                    showScreen(R.layout.activity_login, addToHistory = false)
                }
            }, SPLASH_DURATION_MS)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    navigationHistory.isNotEmpty() ->
                        showScreen(navigationHistory.removeLast(), addToHistory = false)
                    isAuthenticated || currentLayout == R.layout.activity_login ->
                        showExitConfirmDialog()
                    else -> showScreen(R.layout.activity_login, addToHistory = false)
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
        mapView?.onResume()
        miniMapView?.onResume()
        if (currentLayout == R.layout.fragment_creator_home || currentLayout == R.layout.fragment_recruiter_home) {
            setupMap()
            refreshNotificationBadge()
            if (hasLocationPermission() && !isManualLocation) {
                startLiveLocationUpdates()
                val lastFixAge = if (lastVerifiedAtElapsedMs > 0L) {
                    SystemClock.elapsedRealtime() - lastVerifiedAtElapsedMs
                } else {
                    null
                }
                if ((lastVerifiedLocation == null || lastFixAge == null || lastFixAge > 60_000L) &&
                    !isLocationRequestActive()
                ) {
                    verifyCurrentLocation()
                }
            }
        } else if (currentLayout == R.layout.activity_chat_detail) {
            startChatPolling()
        }
    }

    override fun onPause() {
        activityResumed = false
        stopLiveLocationUpdates()
        stopChatPolling()
        mapView?.onPause()
        miniMapView?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        stopLiveLocationUpdates()
        stopChatPolling()
        cancelPendingLocationRequest()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun showScreen(layout: Int, addToHistory: Boolean = true) {
        if (addToHistory && currentLayout != 0 && currentLayout != layout) {
            navigationHistory.addLast(currentLayout)
        }
        stopLiveLocationUpdates()
        stopChatPolling()
        mapView?.onPause()
        miniMapView?.onPause()
        currentLayout = layout
        mapView = null
        miniMapView = null
        currentLocationMarker = null
        setContentView(layout)
        applyWindowInsets()
        bindCommonActions()
        bindScreenActions(layout)
        populateLists(layout)
        updateNavigationSelection(layout)

        // Smooth entry animation for premium feel
        val content = findViewById<ViewGroup>(android.R.id.content)
        content.getChildAt(0)?.let { root ->
            root.alpha = 0f
            root.translationY = 35f
            root.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(320)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        }

        if (layout == R.layout.fragment_creator_home || layout == R.layout.fragment_recruiter_home) {
            setupMap()
            updateNotificationBadgeUi()
            refreshNotificationBadge()
            requestLocationPermissionIfNeeded()
            if (hasLocationPermission() && !isManualLocation) {
                startLiveLocationUpdates()
                if (lastVerifiedLocation == null) {
                    verifyCurrentLocation()
                }
            }
        } else if (layout == R.layout.activity_chat_detail) {
            startChatPolling()
        }
    }

    private fun shakeView(view: View) {
        val animator = ObjectAnimator.ofFloat(view, "translationX", 0f, 25f, -25f, 20f, -20f, 10f, -10f, 0f)
        animator.duration = 400
        animator.start()
    }

    private fun applyWindowInsets() {
        val content = findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0) ?: return
        val initialLeft = root.paddingLeft
        val initialTop = root.paddingTop
        val initialRight = root.paddingRight
        val initialBottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                initialLeft + bars.left,
                initialTop + bars.top,
                initialRight + bars.right,
                initialBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun bindCommonActions() {
        bind(R.id.btnBack) { goBack() }
        bind(R.id.btnBackFromChat) { goBack() }

        bind(R.id.navMap) { openTab(homeLayout()) }
        bind(R.id.navClusters) { openTab(R.layout.fragment_cluster_nodes) }
        bind(R.id.navSignal) { openTab(R.layout.fragment_signal_stream) }
        bind(R.id.navSaved) { openTab(R.layout.fragment_saved_bookmarks) }
        bind(R.id.navMessages) { openTab(R.layout.fragment_inbox) }
        bind(R.id.navProfile) {
            openTab(if (recruiterMode) R.layout.activity_company_profile else R.layout.fragment_creator_profile)
        }
        bind(R.id.btnHomeMessages) { openTab(R.layout.fragment_inbox) }
        bind(R.id.btnHomeNotifications) { openTab(R.layout.fragment_signal_stream) }
        bind(R.id.btnHomeSettings) { showScreen(R.layout.fragment_system_settings) }
        bind(R.id.btnZoomIn) {
            mapView?.controller?.zoomIn()
        }
        bind(R.id.btnZoomOut) {
            mapView?.controller?.zoomOut()
        }
        bind(R.id.btnMyLocation) {
            if (!hasLocationPermission()) {
                locationPermissionRequested = false
                locationVerificationPending = true
                requestLocationPermissionIfNeeded()
            } else {
                isManualLocation = false
                getSharedPreferences(LOCATION_PREFERENCES, MODE_PRIVATE).edit()
                    .remove(manualLocationKey())
                    .apply()
                startLiveLocationUpdates()
                verifyCurrentLocation()
                mapView?.let { map ->
                    val raw = lastVerifiedLocation ?: lastKnownLocation()
                    if (raw != null) {
                        val target = GeoPoint(raw.latitude, raw.longitude)
                        currentMapCenter = target
                        map.controller.animateTo(target)
                        Toast.makeText(this, "Đã căn giữa bản đồ vào vị trí GPS hiện tại", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Đang lấy vị trí hiện tại của thiết bị…", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun bindScreenActions(layout: Int) {
        when (layout) {
            R.layout.activity_splash -> {
                bind(R.id.ivLogo) {
                    showScreen(R.layout.activity_login, addToHistory = false)
                }
                bind(R.id.main) {
                    showScreen(R.layout.activity_login, addToHistory = false)
                }
            }

            R.layout.activity_role_selection -> {
                bind(R.id.btnOpenLogin) { showScreen(R.layout.activity_login) }
                registrationRecruiterMode = null
                updateRoleSelection()
                bind(R.id.cardCreator) {
                    registrationRecruiterMode = false
                    updateRoleSelection()
                    Toast.makeText(this, "Đã chọn vai trò Creator", Toast.LENGTH_SHORT).show()
                }
                bind(R.id.cardRecruiter) {
                    registrationRecruiterMode = true
                    updateRoleSelection()
                    Toast.makeText(this, "Đã chọn vai trò Recruiter", Toast.LENGTH_SHORT).show()
                }
                bind(R.id.btnContinue) {
                    when (registrationRecruiterMode) {
                        true -> showScreen(R.layout.activity_register_recruiter)
                        false -> showScreen(R.layout.activity_register_creator)
                        null -> {
                            findViewById<TextView>(R.id.tvRoleSelectionFeedback)?.apply {
                                text = "Vui lòng chọn Creator hoặc Recruiter trước khi tiếp tục."
                                visibility = View.VISIBLE
                            }
                        }
                    }
                }
            }

            R.layout.activity_login -> {
                bind(R.id.btnForgotPassword) { showScreen(R.layout.activity_password_reset) }
                bind(R.id.btnOpenRegistration) { openRegistrationRoleSelection() }
                bind(R.id.btnLogin) {
                    val email = findViewById<EditText>(R.id.etEmail)
                    val password = findViewById<EditText>(R.id.etPassword)
                    if (email.text.isNullOrBlank()) {
                        email.error = "Vui lòng nhập email"
                        return@bind
                    }
                    if (password.text.isNullOrBlank()) {
                        password.error = "Vui lòng nhập mật khẩu"
                        return@bind
                    }
                    val loginButton = findViewById<Button>(R.id.btnLogin)
                    val loginFeedback = findViewById<TextView>(R.id.tvLoginFeedback)
                    val progressLogin = findViewById<View>(R.id.progressLogin)
                    loginFeedback.visibility = View.GONE
                    progressLogin?.visibility = View.VISIBLE
                    loginButton.isEnabled = false
                    lifecycleScope.launch {
                        try {
                            val response = DevSpotApiClient.service.login(
                                LoginRequest(email.text.toString().trim(), password.text.toString())
                            )
                            if (response.isSuccessful) {
                                val account = response.body()
                                if (account == null) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Máy chủ trả về dữ liệu đăng nhập không hợp lệ.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@launch
                                }
                                if (account.role != "Creator" && account.role != "Recruiter") {
                                    loginFeedback.text = "Máy chủ trả về vai trò tài khoản không hợp lệ."
                                    loginFeedback.visibility = View.VISIBLE
                                    return@launch
                                }
                                recruiterMode = account.role.equals("Recruiter", ignoreCase = true)
                                val accountEmail = account.email.trim().lowercase()
                                currentUserEmail = accountEmail
                                currentUserId = account.userId
                                isAuthenticated = true
                                saveAuthSession()

                                val existingProfile = loadUserProfile(accountEmail)
                                saveUserProfile(
                                    existingProfile.copy(
                                        fullName = account.fullName.ifEmpty { existingProfile.fullName },
                                        role = account.role
                                    )
                                )
                                restoreManualLocation()

                                Toast.makeText(
                                    this@MainActivity,
                                    "Xin chào ${account.fullName}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                openHome()
                            } else {
                                val message = when (response.code()) {
                                    401 -> "Email hoặc mật khẩu không đúng."
                                    503 -> "API không kết nối được SQL Server. Hãy kiểm tra backend."
                                    else -> "Đăng nhập thất bại (HTTP ${response.code()})."
                                }
                                loginFeedback.text = message
                                loginFeedback.visibility = View.VISIBLE
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("DevSpotAuth", "Login request failed (${DevSpotApiClient.resolvedBaseUrl})", e)
                            loginFeedback.text =
                                "Không thể kết nối máy chủ (${DevSpotApiClient.resolvedBaseUrl}). " +
                                    "Kiểm tra mạng và cấu hình API rồi thử lại."
                            loginFeedback.visibility = View.VISIBLE
                        } finally {
                            loginButton.isEnabled = true
                            findViewById<View>(R.id.progressLogin)?.visibility = View.GONE
                        }
                    }
                }
            }

            R.layout.activity_password_reset -> bind(R.id.btnSendResetLink) {
                val email = findViewById<EditText>(R.id.etResetEmail)
                val resetCode = findViewById<EditText>(R.id.etResetCode)
                val newPassword = findViewById<EditText>(R.id.etNewPassword)
                val resetCodeLayout = findViewById<View>(R.id.layoutResetCode)
                val newPasswordLayout = findViewById<View>(R.id.layoutNewPassword)
                val feedback = findViewById<TextView>(R.id.tvResetFeedback)
                val submit = findViewById<Button>(R.id.btnSendResetLink)
                if (email.text.isNullOrBlank() && currentUserEmail != null) {
                    email.setText(currentUserEmail)
                }
                val accountEmail = email.text.toString().trim()
                if (!Patterns.EMAIL_ADDRESS.matcher(accountEmail).matches()) {
                    email.error = "Vui lòng nhập email hợp lệ"
                } else if (resetCodeLayout.visibility != View.VISIBLE) {
                    submit.isEnabled = false
                    lifecycleScope.launch {
                        try {
                            val response = DevSpotApiClient.service.forgotPassword(
                                ForgotPasswordRequest(accountEmail)
                            )
                            if (response.isSuccessful) {
                                feedback.text =
                                    "Nếu email đã đăng ký, mã khôi phục sẽ được gửi đến hộp thư. Mã có hiệu lực 30 phút."
                                resetCodeLayout.visibility = View.VISIBLE
                                newPasswordLayout.visibility = View.VISIBLE
                                submit.text = "ĐẶT LẠI MẬT KHẨU"
                            } else {
                                feedback.text = "Không gửi được hướng dẫn (HTTP ${response.code()}). Kiểm tra cấu hình email của máy chủ."
                            }
                            feedback.visibility = View.VISIBLE
                        } catch (_: Exception) {
                            feedback.text = "Không thể kết nối API để gửi hướng dẫn đặt lại mật khẩu."
                            feedback.visibility = View.VISIBLE
                        } finally {
                            submit.isEnabled = true
                        }
                    }
                } else {
                    val code = resetCode.text.toString().trim()
                    val passwordText = newPassword.text.toString()
                    when {
                        code.isEmpty() -> resetCode.error = "Nhập mã đã nhận qua email"
                        passwordText.length < 8 -> newPassword.error = "Mật khẩu cần có ít nhất 8 ký tự"
                        passwordText.length > 128 -> newPassword.error = "Mật khẩu không được vượt quá 128 ký tự"
                        else -> {
                            submit.isEnabled = false
                            lifecycleScope.launch {
                                try {
                                    val response = DevSpotApiClient.service.resetPassword(
                                        ResetPasswordRequest(accountEmail, code, passwordText)
                                    )
                                    if (response.isSuccessful) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Đã đổi mật khẩu. Hãy đăng nhập bằng mật khẩu mới.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        showScreen(R.layout.activity_login, addToHistory = false)
                                    } else {
                                        feedback.text =
                                            if (response.code() == 400) "Mã khôi phục không đúng hoặc đã hết hạn."
                                            else "Không thể đặt lại mật khẩu (HTTP ${response.code()})."
                                        feedback.visibility = View.VISIBLE
                                    }
                                } catch (_: Exception) {
                                    feedback.text = "Không thể kết nối API để đặt lại mật khẩu."
                                    feedback.visibility = View.VISIBLE
                                } finally {
                                    submit.isEnabled = true
                                }
                            }
                        }
                    }
                }
            }

            R.layout.fragment_inbox -> {
                bind(R.id.btnSearchMessage) {
                    val search = findViewById<EditText>(R.id.etSearchMessages)
                    search.visibility = if (search.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    if (search.visibility == View.VISIBLE) search.requestFocus()
                    else {
                        search.text.clear()
                        inboxSearchQuery = ""
                        renderInbox()
                    }
                }
                bind(R.id.btnNewChat) { showNewChatPrompt() }
                bind(R.id.tvFilterAll) { setInboxFilter(InboxFilter.ALL) }
                bind(R.id.tvFilterUnread) { setInboxFilter(InboxFilter.UNREAD) }
                bind(R.id.tvFilterInterview) { setInboxFilter(InboxFilter.INTERVIEW) }
                bind(R.id.tvFilterOffer) { setInboxFilter(InboxFilter.OFFER) }
                updateInboxFilterTabs(animate = false)
                findViewById<EditText>(R.id.etSearchMessages)?.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        inboxSearchQuery = s?.toString().orEmpty()
                        renderInbox()
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                })
            }

            R.layout.activity_register_creator -> {
                bind(R.id.btnChangeRole) { openRegistrationRoleSelection() }
                bind(R.id.btnOpenLogin) { showScreen(R.layout.activity_login) }
                bind(R.id.btnRegister) {
                    val name = findViewById<EditText>(R.id.etName)
                    val email = findViewById<EditText>(R.id.etEmail)
                    val password = findViewById<EditText>(R.id.etPassword)
                    val github = findViewById<EditText>(R.id.etGithub)
                    when {
                        name.text.isNullOrBlank() -> name.error = "Vui lòng nhập họ tên"
                        name.text.length > 120 -> name.error = "Họ tên không được vượt quá 120 ký tự"
                        !Patterns.EMAIL_ADDRESS.matcher(email.text.toString().trim()).matches() ->
                            email.error = "Vui lòng nhập email hợp lệ"
                        password.text.length < 8 -> password.error = "Mật khẩu cần có ít nhất 8 ký tự"
                        password.text.length > 128 -> password.error = "Mật khẩu không được vượt quá 128 ký tự"
                        github.text.length > 500 -> github.error = "Liên kết không được vượt quá 500 ký tự"
                        !findViewById<CheckBox>(R.id.cbTerms).isChecked ->
                            Toast.makeText(this, "Vui lòng đồng ý điều khoản để tiếp tục.", Toast.LENGTH_SHORT).show()
                        else -> {
                            registerAccount(
                                RegisterRequest(
                                    email = email.text.toString().trim(),
                                    password = password.text.toString(),
                                    fullName = name.text.toString().trim(),
                                    role = "Creator",
                                    githubUrl = github.text.toString().trim().ifEmpty { null }
                                ),
                                findViewById(R.id.btnRegister),
                                findViewById(R.id.tvRegisterFeedback)
                            )
                        }
                    }
                }
            }

            R.layout.activity_register_recruiter -> {
                bind(R.id.btnChangeRole) { openRegistrationRoleSelection() }
                bind(R.id.btnOpenLogin) { showScreen(R.layout.activity_login) }
                bind(R.id.btnRegisterRecruiter) {
                    val name = findViewById<EditText>(R.id.etRepresentativeName)
                    val company = findViewById<EditText>(R.id.etCompanyName)
                    val email = findViewById<EditText>(R.id.etCompanyEmail)
                    val password = findViewById<EditText>(R.id.etPassword)
                    when {
                        name.text.isNullOrBlank() -> name.error = "Vui lòng nhập họ tên"
                        name.text.length > 120 -> name.error = "Họ tên không được vượt quá 120 ký tự"
                        company.text.isNullOrBlank() -> company.error = "Vui lòng nhập tên công ty"
                        company.text.length > 150 -> company.error = "Tên công ty không được vượt quá 150 ký tự"
                        !Patterns.EMAIL_ADDRESS.matcher(email.text.toString().trim()).matches() ->
                            email.error = "Vui lòng nhập email hợp lệ"
                        password.text.length < 8 -> password.error = "Mật khẩu cần có ít nhất 8 ký tự"
                        password.text.length > 128 -> password.error = "Mật khẩu không được vượt quá 128 ký tự"
                        !findViewById<CheckBox>(R.id.cbTerms).isChecked ->
                            Toast.makeText(this, "Vui lòng đồng ý điều khoản để tiếp tục.", Toast.LENGTH_SHORT).show()
                        else -> {
                            registerAccount(
                                RegisterRequest(
                                    email = email.text.toString().trim(),
                                    password = password.text.toString(),
                                    fullName = name.text.toString().trim(),
                                    role = "Recruiter",
                                    companyName = company.text.toString().trim()
                                ),
                                findViewById(R.id.btnRegisterRecruiter),
                                findViewById(R.id.tvRegisterFeedback)
                            )
                        }
                    }
                }
            }

            R.layout.fragment_creator_home -> {
                bind(R.id.btnDropNewPin) { showScreen(R.layout.fragment_drop_project_pin) }
                bind(R.id.tvActiveProjectTitle) { showScreen(R.layout.activity_project_detail) }
                bind(R.id.tvLocationStatus) { showLocationOptions() }
                bindMapSearch(R.id.etSearchMap)
                findViewById<EditText>(R.id.etSearchMap)?.setOnEditorActionListener { view, _, _ ->
                    mapSearchQuery = (view as EditText).text.toString()
                    applyMapSearch()
                    true
                }
            }

            R.layout.fragment_recruiter_home -> {
                bind(R.id.btnFilterRadar) { showScreen(R.layout.bottom_sheet_filter_radar) }
                bind(R.id.btnOpenCandidate) { openNearbyCandidatesDialog() }
                bind(R.id.tvLocationStatus) { showLocationOptions() }
                bindMapSearch(R.id.etSearchTalent)
                findViewById<EditText>(R.id.etSearchTalent)?.setOnEditorActionListener { _, _, _ ->
                    mapSearchQuery = findViewById<EditText>(R.id.etSearchTalent)?.text?.toString().orEmpty()
                    applyMapSearch()
                    true
                }
            }

            R.layout.bottom_sheet_filter_radar -> {
                val radiusBar = findViewById<SeekBar>(R.id.sbRadius)
                val radiusLabel = findViewById<TextView>(R.id.tvRadiusValue)
                val coverageInfo = findViewById<TextView>(R.id.tvRadiusCoverageInfo)
                val techInput = findViewById<EditText>(R.id.etFilterTech)

                fun updateRadiusLabels(km: Int) {
                    radiusLabel?.text = "🎯 BÁN KÍNH RADAR: $km KM"
                    coverageInfo?.text = when {
                        km <= 3 -> "Phạm vi: Rất gần vị trí hiện tại của bạn"
                        km <= 10 -> "Phạm vi: Khu vực quận & các trường đại học lân cận"
                        else -> "Phạm vi: Mở rộng toàn thành phố"
                    }
                }

                radiusBar?.progress = selectedRadarRadius.coerceIn(1, 20)
                updateRadiusLabels(selectedRadarRadius.coerceIn(1, 20))
                techInput?.setText(selectedRadarTechFilter)
                radiusBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        updateRadiusLabels(progress.coerceAtLeast(1))
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })

                bind(R.id.btnApplyFilter) {
                    selectedRadarRadius = (radiusBar?.progress ?: selectedRadarRadius).coerceAtLeast(1)
                    selectedRadarTechFilter = techInput?.text?.toString()?.trim().orEmpty()
                    isRadarRadiusFilterActive = true
                    pendingShowRadarScanResults = true
                    val filterSummary = if (selectedRadarTechFilter.isNotBlank()) {
                        "Đã lọc Radar: ${selectedRadarRadius}km • $selectedRadarTechFilter"
                    } else {
                        "Đã lọc Radar trong bán kính ${selectedRadarRadius}km"
                    }
                    Toast.makeText(this, filterSummary, Toast.LENGTH_SHORT).show()
                    goBack()
                }
            }

            R.layout.fragment_creator_profile -> {
                updateProfileUI(R.layout.fragment_creator_profile)
                bind(R.id.btnSettings) { showScreen(R.layout.fragment_system_settings) }
                bind(R.id.btnEditProfile) { showScreen(R.layout.fragment_edit_profile) }
                bind(R.id.btnAddNewProject) { showScreen(R.layout.fragment_drop_project_pin) }
            }

            R.layout.fragment_edit_profile -> {
                updateProfileUI(R.layout.fragment_edit_profile)
            }

            R.layout.fragment_drop_project_pin -> {
                setupProjectLocationPicker()
                bind(R.id.btnUseCurrentLocationForProject) {
                    useCurrentLocationForProjectPin()
                }
                bind(R.id.btnSelectScreenshot) {
                    screenshotPicker.launch("image/*")
                }
                bind(R.id.btnSubmitPin) {
                    val projectName = findViewById<EditText>(R.id.etProjectName)
                    val tagline = findViewById<EditText>(R.id.etTagline)
                    val github = findViewById<EditText>(R.id.etGithubRepo)
                    val demo = findViewById<EditText>(R.id.etDemoUrl)
                    val techStack = findViewById<EditText>(R.id.etTechStack)
                    val latitudeInput = findViewById<EditText>(R.id.etProjectLatitude)
                    val longitudeInput = findViewById<EditText>(R.id.etProjectLongitude)
                    val creatorId = currentUserId
                    val latitude = latitudeInput.text.toString().trim().toDoubleOrNull()
                    val longitude = longitudeInput.text.toString().trim().toDoubleOrNull()
                    val submit = findViewById<Button>(R.id.btnSubmitPin)
                    when {
                        projectName.text.isNullOrBlank() -> projectName.error = "Vui lòng nhập tên dự án"
                        tagline.text.isNullOrBlank() -> tagline.error = "Vui lòng nhập mô tả ngắn"
                        creatorId == null -> Toast.makeText(this, "Phiên đăng nhập không hợp lệ. Hãy đăng nhập lại.", Toast.LENGTH_LONG).show()
                        latitude == null || longitude == null ||
                            latitude !in -90.0..90.0 || longitude !in -180.0..180.0 -> {
                            latitudeInput.error = "Chọn điểm trên bản đồ hoặc nhập vĩ độ hợp lệ"
                            longitudeInput.error = "Chọn điểm trên bản đồ hoặc nhập kinh độ hợp lệ"
                        }
                        else -> {
                            submit.isEnabled = false
                            submit.text = "ĐANG LƯU DỰ ÁN..."
                            lifecycleScope.launch {
                                try {
                                    val response = DevSpotApiClient.service.createProject(
                                        CreateProjectRequest(
                                            creatorId = creatorId,
                                            title = projectName.text.toString().trim(),
                                            tagline = tagline.text.toString().trim(),
                                            description = techStack.text.toString().trim().ifEmpty { null },
                                            repositoryUrl = github.text.toString().trim().ifEmpty { null },
                                            demoUrl = demo.text.toString().trim().ifEmpty { null },
                                            location = String.format(Locale.US, "%.6f, %.6f", latitude, longitude),
                                            latitude = latitude,
                                            longitude = longitude,
                                            locationPrivacy = selectedLocationPrivacy(),
                                            status = "Published"
                                        )
                                    )
                                    if (response.isSuccessful) {
                                        val createdProject = response.body()
                                        if (createdProject == null) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Máy chủ đã nhận dự án nhưng không trả về thông tin ghim.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            selectedApiProject = createdProject
                                            pendingMapFocusProjectId =
                                                createdProject.projectId.takeUnless {
                                                    createdProject.locationPrivacy.equals("Hidden", ignoreCase = true)
                                                }
                                            mapSearchQuery = ""
                                            val confirmation = if (pendingMapFocusProjectId != null) {
                                                "Đã ghim dự án. Radar sẽ mở tại vị trí bạn chọn."
                                            } else {
                                                "Đã lưu dự án. Vị trí đang ẩn nên ghim không hiển thị trên Radar."
                                            }
                                            Toast.makeText(this@MainActivity, confirmation, Toast.LENGTH_LONG).show()
                                            openHome()
                                        }
                                    } else {
                                        Toast.makeText(this@MainActivity, "Không thể tạo dự án (HTTP ${response.code()}).", Toast.LENGTH_LONG).show()
                                    }
                                } catch (_: Exception) {
                                    Toast.makeText(this@MainActivity, "Không thể kết nối API. Dự án chưa được lưu.", Toast.LENGTH_LONG).show()
                                } finally {
                                    submit.isEnabled = true
                                    submit.text = "📡 XÁC NHẬN & PHÁT TÍN HIỆU DỰ ÁN"
                                }
                            }
                        }
                    }
                }
            }

            R.layout.fragment_geo_privacy -> {
                bindLocationPrivacySettings()
                bind(R.id.btnVerifyCurrentLocation) { verifyCurrentLocation() }
                bind(R.id.btnClearPrivacyChoice) {
                    selectedPrivacyRadioId = null
                    updatePrivacyRadioSelection()
                }
                bind(R.id.btnUpdatePrivacy) {
                    val privacy = when (selectedPrivacyRadioId) {
                        R.id.rbPrecise -> "Exact"
                        R.id.rbStealth -> "Hidden"
                        R.id.rbCampus -> "Area"
                        else -> "Hidden"
                    }
                    getSharedPreferences("devspot_location_privacy", MODE_PRIVATE)
                        .edit()
                        .putString("privacy:${currentUserEmail ?: "guest"}", privacy)
                        .apply()
                    findViewById<TextView>(R.id.tvLocationPrivacyFeedback)?.apply {
                        text = if (selectedPrivacyRadioId == null) {
                            "Không có lựa chọn được đánh dấu; vị trí được đặt thành ẩn."
                        } else {
                            "Đã lưu chế độ ${privacyLabel(privacy)} trên thiết bị này."
                        }
                        visibility = View.VISIBLE
                    }
                }
            }

            R.layout.fragment_system_settings -> {
                bind(R.id.btnNavPrivacy) { showScreen(R.layout.fragment_geo_privacy) }
                bind(R.id.btnNavLogout) { showScreen(R.layout.activity_logout_confirm) }
                bind(R.id.btnChangePassword) { showScreen(R.layout.activity_password_reset) }
                bind(R.id.btnDeleteAccount) {
                    AlertDialog.Builder(this)
                        .setTitle("Xóa tài khoản")
                        .setMessage("Chức năng xóa tài khoản chưa kết nối máy chủ.")
                        .setNegativeButton("Đóng", null)
                        .show()
                }
            }

            R.layout.activity_logout_confirm -> {
                bind(R.id.btnCancelLogout) { goBack() }
                bind(R.id.btnConfirmLogout) {
                    Toast.makeText(this, "Đã đăng xuất.", Toast.LENGTH_SHORT).show()
                    isAuthenticated = false
                    currentUserEmail = null
                    currentUserId = null
                    clearAuthSession()
                    cancelPendingLocationRequest()
                    lastVerifiedLocation = null
                    lastVerifiedAtElapsedMs = 0L
                    isManualLocation = false
                    selectedApiProject = null
                    selectedInterviewId = null
                    selectedInterviewCreatorId = null
                    recruiterMode = false
                    navigationHistory.clear()
                    showScreen(R.layout.activity_login, addToHistory = false)
                }
            }

            R.layout.fragment_signal_stream -> {
                bind(R.id.btnMarkAllRead) {
                    markNotificationsAsSeen(latestLoadedNotificationKeys)
                    findViewById<TextView>(R.id.btnMarkAllRead).text = "✓ ĐÃ ĐỌC TẤT CẢ"
                }
                bind(R.id.btnSearchSignal) { showScreen(R.layout.fragment_inbox) }
                bind(R.id.btnSignalStatus) { showUiState("Radar đang hoạt động", "Bạn đang xem dữ liệu mẫu trong giao diện xem trước.", "QUAY LẠI") }
            }

            R.layout.activity_project_detail -> {
                bind(R.id.tvAuthorName) { openCurrentProjectAuthorCv() }
                bind(R.id.btnViewAuthorCv) { openCurrentProjectAuthorCv() }
                bind(R.id.btnBookmark) { toggleBookmark() }
                bind(R.id.btnLikeProject) { toggleProjectLike() }
                bind(R.id.btnFollowCreator) { toggleProjectAuthorFollow() }
                bind(R.id.btnOpenGithub) {
                    val url = selectedApiProject?.repositoryUrl?.takeIf { it.isNotBlank() }
                        ?: "https://github.com/NeoNewBie/DevSpot_Location-based-Creator-Hub_LTDD_Group10"
                    openExternalUrl(url, "Dự án chưa có liên kết GitHub.")
                }
                bind(R.id.btnOpenDemo) {
                    val url = selectedApiProject?.demoUrl?.takeIf { it.isNotBlank() }
                    openExternalUrl(url, "Dự án chưa có liên kết Live Demo.")
                }
                bind(R.id.btnEditMyProject) {
                    selectedApiProject?.let(::showEditProjectDialog)
                }
                bind(R.id.btnDeleteMyProject) {
                    selectedApiProject?.let(::confirmDeleteProject)
                }
                bind(R.id.btnOpenComments) {
                    findViewById<EditText>(R.id.etProjectComment)?.apply {
                        requestFocus()
                    }
                }
                bind(R.id.btnPostComment) {
                    val comment = findViewById<EditText>(R.id.etProjectComment)
                    val content = comment.text?.toString()?.trim().orEmpty()
                    if (content.isBlank()) {
                        comment.error = "Nhập nội dung bình luận"
                    } else {
                        comment.error = null
                        addProjectComment(content)
                        comment.text.clear()
                        findViewById<TextView>(R.id.tvCommentFeedback)?.apply {
                            text = "Đã đăng bình luận."
                            visibility = View.VISIBLE
                        }
                        renderProjectComments()
                    }
                }
                bind(R.id.btnWriteReview) {
                    showScreen(R.layout.activity_project_review)
                }
                bind(R.id.btnActionInvite) {
                    if (recruiterMode && selectedApiProject != null) {
                        loadCreatorForInterview(selectedApiProject!!.creatorId)
                    } else if (recruiterMode) showInterviewInvite(findDemoCreator(selectedDemoProject.creatorId))
                    else showScreen(R.layout.activity_project_review)
                }
            }

            R.layout.activity_project_review -> bind(R.id.btnSubmitReview) {
                val comment = findViewById<EditText>(R.id.etReviewComment)
                val rating = findViewById<RatingBar>(R.id.ratingBar)
                if (rating.rating == 0f) {
                    Toast.makeText(this, "Hãy chọn mức đánh giá trước.", Toast.LENGTH_SHORT).show()
                } else if (comment.text.isNullOrBlank()) {
                    comment.error = "Vui lòng nhập nhận xét"
                } else {
                    addProjectReview(rating.rating, comment.text.toString().trim())
                    Toast.makeText(
                        this,
                        String.format(Locale.US, "Đã gửi đánh giá %.1f★ thành công!", rating.rating),
                        Toast.LENGTH_SHORT
                    ).show()
                    goBack()
                }
            }

            R.layout.activity_interview_dispatch -> {
                findViewById<TextView>(R.id.tvCandidateName)?.text =
                    selectedInterviewCreatorName ?: selectedDemoCreator.name
                findViewById<TextView>(R.id.tvCandidateUniversity)?.text =
                    selectedInterviewCreatorDescription
                        ?: "${selectedDemoCreator.headline} • ${selectedDemoCreator.school}"
                val targetProject = selectedApiProject
                    ?.takeIf { it.creatorId == selectedInterviewCreatorId }
                    ?.title
                    ?: demoProjects.firstOrNull { it.creatorId == selectedDemoCreator.id }?.title
                findViewById<TextView>(R.id.tvTargetProject)?.text =
                    "🎯 Target: ${targetProject ?: "Cơ hội phù hợp"}"
                setupInterviewSchedulePickers()
                bind(R.id.btnSendInterview) {
                    sendInterviewInvitation()
                }
            }

            R.layout.activity_interview_success -> bind(R.id.btnGoToChat) {
                val creatorId = selectedInterviewCreatorId
                if (creatorId != null) {
                    openChatWith(
                        creatorId,
                        selectedInterviewCreatorName ?: "Creator #$creatorId",
                        "Mình muốn trao đổi thêm về lịch phỏng vấn và cơ hội tuyển dụng."
                    )
                } else {
                    openChatWith(
                        selectedDemoCreator,
                        "Mình muốn trao đổi thêm về lịch phỏng vấn và cơ hội tuyển dụng."
                    )
                }
            }

            R.layout.activity_interview_response -> {
                bind(R.id.btnAcceptInterview) { updateInterviewResponse("Accepted", "Bạn đã chấp nhận lời mời.") }
                bind(R.id.btnProposeInterview) {
                    val alternative = findViewById<EditText>(R.id.etAlternativeTime)
                    if (alternative.text.isNullOrBlank()) {
                        alternative.error = "Nhập thời gian bạn đề xuất"
                    } else {
                        updateInterviewResponse("Proposed", "Đã gửi đề xuất lịch phỏng vấn.")
                    }
                }
                bind(R.id.btnDeclineInterview) { updateInterviewResponse("Declined", "Bạn đã từ chối lời mời.") }
            }

            R.layout.activity_chat_detail -> {
                findViewById<TextView>(R.id.tvChatPartnerName)?.text = chatPartnerName
                findViewById<TextView>(R.id.tvChatStatus)?.text = "Đang tải tin nhắn từ máy chủ..."
                bind(R.id.btnSendMessage) {
                    val input = findViewById<EditText>(R.id.etChatMessage)
                    if (input.text.isNullOrBlank()) {
                        input.error = "Nhập nội dung tin nhắn"
                    } else if (currentUserId == null || chatPartnerId == null) {
                        Toast.makeText(this, "Không có ID tài khoản người nhận từ máy chủ.", Toast.LENGTH_LONG).show()
                    } else {
                        val senderId = currentUserId ?: return@bind
                        val receiverId = chatPartnerId ?: return@bind
                        val content = input.text.toString().trim()
                        val sendButton = findViewById<View>(R.id.btnSendMessage)
                        sendButton.isEnabled = false
                        lifecycleScope.launch {
                            try {
                                val response = DevSpotApiClient.service.sendMessage(
                                    SendMessageRequest(
                                        senderId = senderId,
                                        receiverId = receiverId,
                                        content = content
                                    )
                                )
                                if (response.isSuccessful) {
                                    response.body()?.let { message ->
                                        val rv = findViewById<RecyclerView>(R.id.rvChatMessages)
                                        val adapter = rv?.adapter as? ChatMessagesAdapter
                                        val bubble = ChatBubbleItem("Bạn", message.content, isMine = true)
                                        if (adapter != null) {
                                            adapter.addMessage(bubble)
                                            rv.scrollToPosition(adapter.itemCount - 1)
                                        } else if (rv != null) {
                                            rv.adapter = ChatMessagesAdapter(this@MainActivity, listOf(bubble))
                                        }
                                        findViewById<TextView>(R.id.tvChatEmpty)?.visibility = View.GONE
                                    }
                                    input.text.clear()
                                    findViewById<TextView>(R.id.tvChatFeedback)?.apply {
                                        text = "Tin nhắn đã được gửi."
                                        visibility = View.VISIBLE
                                    }
                                } else {
                                    findViewById<TextView>(R.id.tvChatFeedback)?.apply {
                                        text = "Không gửi được tin nhắn (HTTP ${response.code()})."
                                        visibility = View.VISIBLE
                                    }
                                }
                            } catch (_: Exception) {
                                findViewById<TextView>(R.id.tvChatFeedback)?.apply {
                                    text = "Không kết nối được máy chủ. Tin nhắn chưa được gửi."
                                    visibility = View.VISIBLE
                                }
                            } finally {
                                sendButton.isEnabled = true
                            }
                        }
                    }
                }
                bind(R.id.btnAttachFile) {
                    Toast.makeText(this, "Đính kèm tệp chưa được hỗ trợ trong bản xem trước.", Toast.LENGTH_SHORT).show()
                }
            }

            R.layout.activity_company_profile -> {
                updateProfileUI(R.layout.activity_company_profile)
                bind(R.id.btnCompanyMessages) { showScreen(R.layout.fragment_inbox) }
                bind(R.id.btnCompanySettings) { showScreen(R.layout.fragment_system_settings) }
                bind(R.id.btnBack) { showScreen(homeLayout(), addToHistory = false) }
            }

            R.layout.activity_creator_public_profile -> {
                updatePublicCreatorProfile()
                val isSelfProfile = selectedApiCreatorId != null && selectedApiCreatorId == currentUserId
                findViewById<Button>(R.id.btnSavePublicCreator)?.visibility =
                    if (!isSelfProfile && recruiterMode) View.VISIBLE else View.GONE
                findViewById<Button>(R.id.btnFollowPublicCreator)?.visibility =
                    if (!isSelfProfile && !recruiterMode) View.VISIBLE else View.GONE
                findViewById<Button>(R.id.btnMessagePublicCreator)?.visibility =
                    if (isSelfProfile) View.GONE else View.VISIBLE
                findViewById<Button>(R.id.btnInvitePublicCreator)?.visibility =
                    if (!isSelfProfile && recruiterMode) View.VISIBLE else View.GONE
                updatePublicCreatorSaveButton()
                updateCreatorConnectionButton()
                bind(R.id.btnFollowPublicCreator) { toggleCreatorConnection() }
                bind(R.id.btnMessagePublicCreator) {
                    openChatWith(selectedDemoCreator, "Chào ${selectedDemoCreator.name}, mình muốn kết nối trên DevSpot.")
                }
                bind(R.id.btnInvitePublicCreator) { showInterviewInvite(selectedDemoCreator) }
                bind(R.id.btnSavePublicCreator) { toggleSavedCreator() }
                bind(R.id.btnPublicCreatorGithub) {
                    openExternalUrl(selectedApiCreator?.githubUrl, "Creator chưa cập nhật liên kết GitHub.")
                }
                bind(R.id.btnPublicCreatorPortfolio) {
                    openExternalUrl(selectedApiCreator?.portfolioUrl, "Creator chưa cập nhật liên kết CV / Portfolio.")
                }
            }

            R.layout.activity_ui_state -> {
                bind(R.id.btnStateBack) { goBack() }
                bind(R.id.btnStateAction) { goBack() }
            }
        }
    }

    private fun populateLists(layout: Int) {
        when (layout) {
            R.layout.fragment_inbox -> loadInbox()

            R.layout.fragment_signal_stream -> {
                findViewById<TextView>(R.id.tvSignalSummary)?.text =
                    if (recruiterMode) "● THÔNG BÁO RECRUITER" else "● THÔNG BÁO CREATOR"
                loadSignalStream()
            }

            R.layout.fragment_saved_bookmarks -> {
                val savedIds: Set<String>
                val rows: List<UiRow>
                if (recruiterMode) {
                    savedIds = getSavedIds(SAVED_CREATORS_KEY)
                    findViewById<TextView>(R.id.tvSavedTitle)?.text = "CREATOR ĐÃ LƯU"
                    findViewById<TextView>(R.id.tvSavedCount)?.text =
                        "${savedIds.size} Creator"
                    findViewById<TextView>(R.id.tvSavedDescription)?.text =
                        "Hồ sơ Creator bạn đã đánh dấu khi xem Radar."
                    findViewById<TextView>(R.id.tvSavedEmptyTitle)?.text =
                        "Chưa có Creator nào được lưu"
                    findViewById<TextView>(R.id.tvSavedEmptyDescription)?.text =
                        "Mở hồ sơ Creator từ Radar rồi chọn “Lưu hồ sơ Creator”."
                    rows = demoCreators
                        .filter { it.id in savedIds }
                        .map { creator ->
                            UiRow(creator.name, "${creator.headline} • ${creator.school}", creator.id)
                        }
                } else {
                    savedIds = getSavedIds(SAVED_PROJECTS_KEY)
                    findViewById<TextView>(R.id.tvSavedTitle)?.text = "DỰ ÁN ĐÃ LƯU"
                    findViewById<TextView>(R.id.tvSavedCount)?.text =
                        "${savedIds.size} dự án"
                    findViewById<TextView>(R.id.tvSavedDescription)?.text =
                        "Các dự án bạn đã đánh dấu từ trang chi tiết."
                    findViewById<TextView>(R.id.tvSavedEmptyTitle)?.text =
                        "Chưa có dự án nào được lưu"
                    findViewById<TextView>(R.id.tvSavedEmptyDescription)?.text =
                        "Mở chi tiết dự án rồi chạm biểu tượng lưu để thêm vào đây."
                    rows = savedIds.map { projectTitle ->
                        UiRow(projectTitle, "Dự án đã lưu trên thiết bị")
                    }
                }
                findViewById<View>(R.id.layoutEmpty)?.visibility =
                    if (rows.isEmpty()) View.VISIBLE else View.GONE
                setRows(R.id.rvSavedProjects, rows) { row ->
                    if (recruiterMode) {
                        findDemoCreator(row.key ?: row.title)?.let(::showCreatorProfile)
                    } else {
                        demoProjects.firstOrNull { it.title == row.title }?.let {
                            selectedDemoProject = it
                            showScreen(R.layout.activity_project_detail)
                        }
                    }
                }
            }

            R.layout.activity_project_detail -> {
                updateProjectDetailFromSelection()
                updateProjectBookmarkButton()
                updateProjectSocialButtons()
                updateOwnerProjectActionsVisibility()
                renderProjectReviews()
                renderProjectComments()
            }

            R.layout.fragment_cluster_nodes -> setRows(
                R.id.rvClusters,
                listOf(
                    UiRow("UTE Đà Nẵng", "12 Creator • Android, Kotlin, IoT"),
                    UiRow("Đại học Bách khoa Đà Nẵng", "18 Creator • AI/ML, Backend"),
                    UiRow("Khu Công Nghệ Cao", "7 doanh nghiệp • 14 cơ hội thực tập")
                )
            ) { openHome() }

            R.layout.fragment_creator_profile -> {
                loadPersonalProjects()
            }

            R.layout.activity_creator_public_profile -> {
                updatePublicCreatorProfile()
                loadPublicCreatorProjects()
            }

            R.layout.activity_chat_detail -> {
                loadChatMessages()
            }
        }
    }

    private fun updateProfilePinnedProjectCount(count: Int) {
        if (currentLayout != R.layout.fragment_creator_profile) return
        val safeCount = count.coerceAtLeast(0)
        findViewById<TextView>(R.id.tvPinnedCount)?.text = String.format(Locale.US, "%02d", safeCount)
        findViewById<TextView>(R.id.tvPinnedProjectsHeader)?.text = "📌 DỰ ÁN ĐÃ GHIM ($safeCount)"
    }

    private fun loadPersonalProjects() {
        val creatorId = currentUserId
        if (creatorId == null) {
            updateProfilePinnedProjectCount(0)
            setRows(R.id.rvPinnedProjects, listOf(UiRow("Không có phiên đăng nhập", "Đăng nhập lại để tải dự án.")))
            return
        }

        setRows(R.id.rvPinnedProjects, listOf(UiRow("Đang tải dự án...", "Đang đồng bộ với máy chủ.")))
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getCreatorProjects(creatorId)
                if (currentLayout != R.layout.fragment_creator_profile) return@launch
                if (!response.isSuccessful) {
                    updateProfilePinnedProjectCount(0)
                    setRows(
                        R.id.rvPinnedProjects,
                        listOf(UiRow("Không tải được dự án", "Máy chủ trả về HTTP ${response.code()}."))
                    )
                    return@launch
                }

                val responseProjects = response.body().orEmpty()
                val projects = responseProjects.filter(::isCleanProject)
                updateProfilePinnedProjectCount(projects.size)
                if (responseProjects.isEmpty()) {
                    setRows(
                        R.id.rvPinnedProjects,
                        listOf(UiRow("Chưa có dự án cá nhân", "Chạm để tạo dự án đầu tiên và ghim lên Radar."))
                    ) {
                        showScreen(R.layout.fragment_drop_project_pin)
                    }
                } else if (projects.isEmpty()) {
                    setRows(
                        R.id.rvPinnedProjects,
                        listOf(UiRow("Không có dự án hiển thị", "Các dự án có tiêu đề lỗi đã được ẩn khỏi danh sách."))
                    )
                } else {
                    setRows(
                        R.id.rvPinnedProjects,
                        projects.map { project ->
                            UiRow(project.title, project.tagline ?: project.description.orEmpty(), project.projectId.toString())
                        }
                    ) { row ->
                        selectedApiProject = projects.firstOrNull { it.projectId.toString() == row.key }
                        if (selectedApiProject != null) showScreen(R.layout.activity_project_detail)
                    }
                }
            } catch (_: Exception) {
                if (currentLayout == R.layout.fragment_creator_profile) {
                    setRows(
                        R.id.rvPinnedProjects,
                        listOf(UiRow("Không kết nối được máy chủ", "Dự án chưa được tải. Kiểm tra API và thử lại."))
                    )
                }
            }
        }
    }

    private fun loadInbox() {
        val userId = currentUserId
        if (userId == null) {
            inboxEntries = emptyList()
            setRows(R.id.rvInboxList, listOf(UiRow("Không có phiên đăng nhập", "Hãy đăng nhập lại để mở hộp thư.")))
            return
        }

        setRows(R.id.rvInboxList, listOf(UiRow("Đang tải hộp thư...", "Đang đồng bộ tin nhắn và lời mời.")))
        lifecycleScope.launch {
            try {
                val messageResponse = DevSpotApiClient.service.getUserMessages(userId)
                val interviewResponse = DevSpotApiClient.service.getUserInterviews(userId)
                if (currentLayout != R.layout.fragment_inbox) return@launch
                if (!messageResponse.isSuccessful || !interviewResponse.isSuccessful) {
                    inboxEntries = emptyList()
                    setRows(
                        R.id.rvInboxList,
                        listOf(
                            UiRow(
                                "Không tải được hộp thư",
                                "Máy chủ trả về HTTP ${if (!messageResponse.isSuccessful) messageResponse.code() else interviewResponse.code()}."
                            )
                        )
                    )
                    return@launch
                }

                val messages = messageResponse.body().orEmpty()
                val entries = mutableListOf<InboxEntry>()
                messages.groupBy { message ->
                    if (message.senderId == userId) message.receiverId else message.senderId
                }.forEach { (partnerId, conversation) ->
                    val latest = conversation.maxByOrNull { it.sentAt.orEmpty() } ?: return@forEach
                    val unreadCount = conversation.count { it.receiverId == userId && !it.isRead }
                    val partnerName = if (latest.senderId == userId) {
                        latest.receiverName
                    } else {
                        latest.senderName
                    } ?: "Tài khoản #$partnerId"
                    entries.add(
                        InboxEntry(
                            key = "message:$partnerId",
                            title = partnerName,
                            subtitle = latest.content,
                            kind = InboxKind.MESSAGE,
                            partnerId = partnerId,
                            unreadCount = unreadCount
                        )
                    )
                }

                interviewResponse.body().orEmpty().forEach { interview ->
                    val isOffer = !interview.salaryOffer.isNullOrBlank()
                    val partnerId = if (recruiterMode) interview.creatorId else interview.recruiterId
                    val partnerName = if (recruiterMode) {
                        interview.creatorName ?: "Tài khoản #$partnerId"
                    } else {
                        interview.recruiterName ?: "Tài khoản #$partnerId"
                    }
                    val type = if (isOffer) "OFFER" else "PHỎNG VẤN"
                    entries.add(
                        InboxEntry(
                            key = "interview:${interview.invitationId}",
                            title = "$type • $partnerName",
                            subtitle = listOfNotNull(
                                interviewStatusLabel(interview.status),
                                interview.projectTitle?.let { "Dự án: $it" },
                                interview.salaryOffer,
                                interview.note
                            ).joinToString(" • "),
                            kind = if (isOffer) InboxKind.OFFER else InboxKind.INTERVIEW,
                            partnerId = partnerId,
                            interview = interview
                        )
                    )
                }
                inboxEntries = entries.sortedByDescending { it.interview?.createdAt ?: it.subtitle }
                renderInbox()
            } catch (_: Exception) {
                if (currentLayout == R.layout.fragment_inbox) {
                    inboxEntries = emptyList()
                    setRows(
                        R.id.rvInboxList,
                        listOf(UiRow("Không kết nối được máy chủ", "Tin nhắn và lời mời chưa được tải."))
                    )
                }
            }
        }
    }

    private fun setInboxFilter(filter: InboxFilter) {
        val changed = inboxFilter != filter
        inboxFilter = filter
        updateInboxFilterTabs(animate = changed)
        renderInbox()
    }

    private fun updateInboxFilterTabs(animate: Boolean) {
        if (currentLayout != R.layout.fragment_inbox) return
        val tabs = listOf(
            InboxFilter.ALL to R.id.tvFilterAll,
            InboxFilter.UNREAD to R.id.tvFilterUnread,
            InboxFilter.INTERVIEW to R.id.tvFilterInterview,
            InboxFilter.OFFER to R.id.tvFilterOffer
        )
        val activeBg = android.graphics.Color.parseColor("#00FF66")
        val inactiveBg = android.graphics.Color.parseColor("#1A1A24")
        val activeText = android.graphics.Color.parseColor("#000000")
        val inactiveText = android.graphics.Color.parseColor("#A0A0B0")

        var selectedView: TextView? = null
        tabs.forEach { (tabFilter, viewId) ->
            val chip = findViewById<TextView>(viewId) ?: return@forEach
            val isSelected = tabFilter == inboxFilter
            chip.setBackgroundColor(if (isSelected) activeBg else inactiveBg)
            chip.setTextColor(if (isSelected) activeText else inactiveText)
            chip.setTypeface(null, if (isSelected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            if (isSelected) {
                selectedView = chip
                if (animate) {
                    chip.animate().cancel()
                    chip.scaleX = 0.92f
                    chip.scaleY = 0.92f
                    chip.alpha = 0.75f
                    chip.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .alpha(1.0f)
                        .setDuration(180L)
                        .start()
                } else {
                    chip.scaleX = 1.0f
                    chip.scaleY = 1.0f
                    chip.alpha = 1.0f
                }
            } else {
                chip.animate().cancel()
                chip.scaleX = 1.0f
                chip.scaleY = 1.0f
                chip.alpha = 1.0f
            }
        }

        selectedView?.let { activeChip ->
            val scrollView = activeChip.parent?.parent as? android.widget.HorizontalScrollView
            scrollView?.post {
                val targetX = (activeChip.left - (scrollView.width - activeChip.width) / 2).coerceAtLeast(0)
                if (animate) {
                    scrollView.smoothScrollTo(targetX, 0)
                } else {
                    scrollView.scrollTo(targetX, 0)
                }
            }
        }
    }

    private fun showExitConfirmDialog() {
        AlertDialog.Builder(this)
            .setTitle("Thoát DEVSPOT")
            .setMessage("Bạn có muốn thoát DEVSPOT?")
            .setPositiveButton("Có") { _, _ -> finish() }
            .setNegativeButton("Không", null)
            .show()
    }

    private fun renderInbox() {
        if (currentLayout != R.layout.fragment_inbox) return
        updateInboxFilterTabs(animate = false)
        val unreadCount = inboxEntries.sumOf { it.unreadCount }
        findViewById<TextView>(R.id.tvFilterUnread)?.text = "Chưa đọc ($unreadCount)"
        val filtered = inboxEntries.filter { entry ->
            val matchesFilter = when (inboxFilter) {
                InboxFilter.ALL -> true
                InboxFilter.UNREAD -> entry.unreadCount > 0
                InboxFilter.INTERVIEW -> entry.kind == InboxKind.INTERVIEW
                InboxFilter.OFFER -> entry.kind == InboxKind.OFFER
            }
            matchesFilter && (
                inboxSearchQuery.isBlank() ||
                    entry.title.contains(inboxSearchQuery, ignoreCase = true) ||
                    entry.subtitle.contains(inboxSearchQuery, ignoreCase = true)
                )
        }
        val rows = if (filtered.isEmpty()) {
            listOf(
                UiRow(
                    if (inboxEntries.isEmpty()) "Hộp thư đang trống" else "Không tìm thấy kết quả",
                    if (inboxEntries.isEmpty()) "Tin nhắn và lời mời mới sẽ xuất hiện tại đây."
                    else "Thử từ khóa hoặc bộ lọc khác."
                )
            )
        } else filtered.map { entry ->
            val unread = if (entry.unreadCount > 0) " • ${entry.unreadCount} chưa đọc" else ""
            UiRow(entry.title, "${entry.subtitle}$unread", entry.key)
        }
        setRows(R.id.rvInboxList, rows) { row ->
            val entry = inboxEntries.firstOrNull { it.key == row.key } ?: return@setRows
            when (entry.kind) {
                InboxKind.MESSAGE -> {
                    chatPartnerId = entry.partnerId
                    chatPartnerName = entry.title
                    chatPreviewMessage = entry.subtitle
                    val currentId = currentUserId
                    val partnerId = entry.partnerId
                    if (currentId != null && partnerId != null) {
                        lifecycleScope.launch {
                            try {
                                DevSpotApiClient.service.markMessagesRead(currentId, partnerId)
                            } catch (_: Exception) {
                                Toast.makeText(this@MainActivity, "Không cập nhật được trạng thái đã đọc.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    showScreen(R.layout.activity_chat_detail)
                }
                InboxKind.INTERVIEW, InboxKind.OFFER -> {
                    val interview = entry.interview ?: return@setRows
                    openInterviewResponse(interview)
                }
            }
        }
    }

    private fun loadSignalStream() {
        val userId = currentUserId
        if (userId == null) {
            setRows(R.id.rvSignalStream, listOf(UiRow("Chưa đăng nhập", "Đăng nhập để xem lời mời phỏng vấn.")))
            return
        }

        setRows(R.id.rvSignalStream, listOf(UiRow("Đang tải tín hiệu...", "Đang đồng bộ lời mời phỏng vấn.")))
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getUserInterviews(userId)
                if (currentLayout != R.layout.fragment_signal_stream) return@launch
                if (!response.isSuccessful) {
                    setRows(
                        R.id.rvSignalStream,
                        listOf(UiRow("Không tải được tín hiệu", "Máy chủ trả về HTTP ${response.code()}."))
                    )
                    return@launch
                }

                val interviews = response.body().orEmpty()
                latestLoadedNotificationKeys = interviews.map { "${it.invitationId}:${it.status}" }.toSet()
                val seenKeys = getSeenNotificationKeys()
                unreadNotificationCount = latestLoadedNotificationKeys.count { it !in seenKeys }
                updateNotificationBadgeUi()
                findViewById<TextView>(R.id.tvSignalSummary)?.text =
                    if (recruiterMode) {
                        "● THÔNG BÁO RECRUITER • ${interviews.size}"
                    } else {
                        "● THÔNG BÁO CREATOR • ${interviews.size}"
                    }
                if (interviews.isEmpty()) {
                    setRows(
                        R.id.rvSignalStream,
                        listOf(UiRow("Chưa có lời mời phỏng vấn", "Lời mời liên quan đến dự án sẽ xuất hiện tại đây."))
                    )
                    return@launch
                }

                val interviewsByKey = interviews.associateBy { "interview:${it.invitationId}" }
                val rows = interviews.map { interview ->
                    val partnerId = if (recruiterMode) interview.creatorId else interview.recruiterId
                    val partnerName = if (recruiterMode) {
                        interview.creatorName ?: "Tài khoản #$partnerId"
                    } else {
                        interview.recruiterName ?: "Tài khoản #$partnerId"
                    }
                    val projectTitle = interview.projectTitle?.let { "Dự án: $it" }
                        ?: "Không gắn với dự án cụ thể"
                    val author = interview.creatorName ?: "Creator #${interview.creatorId}"
                    val subtitle = if (recruiterMode) {
                        "Tác giả dự án: $author • $projectTitle • ${interviewStatusLabel(interview.status)}"
                    } else {
                        "$partnerName mời bạn phỏng vấn • Tác giả dự án: $author • $projectTitle • ${interviewStatusLabel(interview.status)}"
                    }
                    val title = if (recruiterMode) {
                        "CẬP NHẬT PHỎNG VẤN • $partnerName"
                    } else {
                        "LỜI MỜI PHỎNG VẤN • $partnerName"
                    }
                    UiRow(title, subtitle, "interview:${interview.invitationId}")
                }
                setRows(R.id.rvSignalStream, rows) { row ->
                    row.key?.let(interviewsByKey::get)?.let(::openInterviewResponse)
                }
            } catch (exception: java.io.IOException) {
                if (currentLayout == R.layout.fragment_signal_stream) {
                    setRows(
                        R.id.rvSignalStream,
                        listOf(
                            UiRow(
                                "Không kết nối được máy chủ",
                                exception.localizedMessage ?: "Lời mời phỏng vấn chưa được tải."
                            )
                        )
                    )
                }
            }
        }
    }

    private fun interviewStatusLabel(status: String): String = when (status) {
        "Pending" -> "Đang chờ phản hồi"
        "Accepted" -> "Đã chấp nhận"
        "Declined" -> "Đã từ chối"
        "Proposed" -> "Đã đề xuất lịch khác"
        "Cancelled" -> "Đã hủy"
        else -> status
    }

    private fun openInterviewResponse(interview: InterviewDto) {
        markNotificationsAsSeen(setOf("${interview.invitationId}:${interview.status}"))
        selectedInterviewId = interview.invitationId
        selectedInterviewCreatorId = interview.creatorId
        selectedInterviewCreatorName = interview.creatorName ?: "Creator #${interview.creatorId}"
        selectedInterviewRecruiterId = interview.recruiterId
        selectedInterviewRecruiterName = interview.recruiterName ?: "Recruiter #${interview.recruiterId}"
        selectedInterviewProjectTitle = interview.projectTitle
        selectedInterviewCreatorDescription = listOfNotNull(
            interview.projectTitle,
            interview.location,
            interview.scheduledAt?.toString(),
            interview.salaryOffer,
            interview.note
        ).joinToString(" • ")
        showScreen(R.layout.activity_interview_response)

        val inviter = interview.recruiterName ?: "Recruiter #${interview.recruiterId}"
        val author = interview.creatorName ?: "Creator #${interview.creatorId}"
        val invitationText = if (recruiterMode) {
            "Bạn đã gửi lời mời đến tác giả: $author."
        } else {
            "$inviter mời bạn tham gia phỏng vấn."
        }
        findViewById<TextView>(R.id.tvInterviewDetails)?.text = listOfNotNull(
            invitationText,
            interview.projectTitle?.let { "Dự án: $it" },
            "Tác giả dự án: $author",
            interviewStatusLabel(interview.status),
            interview.scheduledAt?.let { "Thời gian: $it" },
            interview.location?.let { "Địa điểm: $it" },
            interview.salaryOffer?.let { "Đề xuất: $it" },
            interview.note?.let { "Ghi chú: $it" }
        ).joinToString("\n")

        updateInterviewActionButtons(interview.status)
    }

    private fun showNewChatPrompt() {
        val recipientIdInput = EditText(this).apply {
            hint = "ID tài khoản người nhận"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        AlertDialog.Builder(this)
            .setTitle("Mở cuộc trò chuyện")
            .setMessage("Nhập ID tài khoản người dùng DevSpot.")
            .setView(recipientIdInput)
            .setPositiveButton("Tiếp tục") { _, _ ->
                val recipientId = recipientIdInput.text.toString().toIntOrNull()
                if (recipientId == null || recipientId <= 0 || recipientId == currentUserId) {
                    Toast.makeText(this, "ID người nhận không hợp lệ.", Toast.LENGTH_LONG).show()
                } else {
                    openChatWith(recipientId, "Tài khoản #$recipientId", "")
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun startChatPolling() {
        stopChatPolling()
        if (currentUserId == null || chatPartnerId == null) return
        chatPollingJob = lifecycleScope.launch {
            while (isActive && currentLayout == R.layout.activity_chat_detail) {
                delay(3_000L)
                if (currentLayout == R.layout.activity_chat_detail) {
                    loadChatMessages(silent = true)
                }
            }
        }
    }

    private fun stopChatPolling() {
        chatPollingJob?.cancel()
        chatPollingJob = null
    }

    private fun loadChatMessages(silent: Boolean = false) {
        val userId = currentUserId
        val partnerId = chatPartnerId
        if (userId == null || partnerId == null) {
            if (!silent) {
                findViewById<RecyclerView>(R.id.rvChatMessages)?.adapter =
                    ChatMessagesAdapter(this, emptyList())
                findViewById<TextView>(R.id.tvChatStatus)?.text = "Chọn một cuộc trò chuyện đã đồng bộ với máy chủ."
            }
            return
        }

        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getUserMessages(userId)
                if (currentLayout != R.layout.activity_chat_detail) return@launch
                if (!response.isSuccessful) {
                    if (!silent) {
                        findViewById<TextView>(R.id.tvChatStatus)?.text =
                            "Không tải được tin nhắn (HTTP ${response.code()})."
                    }
                    return@launch
                }
                val bubbles = response.body().orEmpty()
                    .filter { (it.senderId == userId && it.receiverId == partnerId) ||
                        (it.senderId == partnerId && it.receiverId == userId) }
                    .sortedBy { it.sentAt.orEmpty() }
                    .map { message ->
                        val mine = message.senderId == userId
                        ChatBubbleItem(
                            senderName = if (mine) "Bạn" else chatPartnerName,
                            content = message.content,
                            isMine = mine
                        )
                    }
                val rv = findViewById<RecyclerView>(R.id.rvChatMessages)
                val existingAdapter = rv?.adapter as? ChatMessagesAdapter
                if (existingAdapter == null) {
                    rv?.adapter = ChatMessagesAdapter(this@MainActivity, bubbles)
                    if (bubbles.isNotEmpty()) {
                        rv?.scrollToPosition(bubbles.lastIndex)
                    }
                } else if (existingAdapter.replaceMessagesIfChanged(bubbles) && bubbles.isNotEmpty()) {
                    rv.scrollToPosition(bubbles.lastIndex)
                }
                findViewById<TextView>(R.id.tvChatEmpty)?.visibility =
                    if (bubbles.isEmpty()) View.VISIBLE else View.GONE
                findViewById<TextView>(R.id.tvChatStatus)?.text = "Tin nhắn đã đồng bộ với máy chủ."
            } catch (_: Exception) {
                if (!silent && currentLayout == R.layout.activity_chat_detail) {
                    findViewById<TextView>(R.id.tvChatStatus)?.text =
                        "Không kết nối được máy chủ. Tin nhắn chưa được tải."
                }
            }
        }
    }

    private fun setRows(
        recyclerId: Int,
        rows: List<UiRow>,
        onClick: (UiRow) -> Unit = {}
    ) {
        findViewById<RecyclerView>(recyclerId)?.adapter = UiRowsAdapter(this, rows, onClick)
    }

    private fun setupProjectLocationPicker() {
        val view = findViewById<MapView>(R.id.projectLocationMap) ?: return
        val latitudeInput = findViewById<EditText>(R.id.etProjectLatitude) ?: return
        val longitudeInput = findViewById<EditText>(R.id.etProjectLongitude) ?: return
        val status = findViewById<TextView>(R.id.tvProjectLocationHint)
        val lockStatus = findViewById<TextView>(R.id.tvLockStatus)

        mapView = view
        if (activityResumed) view.onResume()
        view.setUseDataConnection(true)
        view.setTileSource(devSpotTileSource())
        view.setMultiTouchControls(true)
        val deviceLoc = if (hasLocationPermission()) lastVerifiedLocation ?: lastKnownLocation() else null
        val initialCenter = deviceLoc?.let { GeoPoint(it.latitude, it.longitude) } ?: GeoPoint(16.0759, 108.1534)
        view.controller.setZoom(15.0)
        view.controller.setCenter(initialCenter)
        view.post {
            if (mapView === view) {
                view.controller.setCenter(initialCenter)
                view.invalidate()
            }
        }
        if (deviceLoc != null && latitudeInput.text.isNullOrBlank() && longitudeInput.text.isNullOrBlank()) {
            latitudeInput.setText(String.format(Locale.US, "%.6f", deviceLoc.latitude))
            longitudeInput.setText(String.format(Locale.US, "%.6f", deviceLoc.longitude))
        }

        val selectionMarker = Marker(view).apply {
            title = "Vị trí dự án đã chọn"
            snippet = "Ghim dự án"
            icon = projectPinIcon(view, isNew = false, isOwnedByCurrentUser = true)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }

        fun refreshSelection() {
            val latitude = latitudeInput.text.toString().trim().toDoubleOrNull()
            val longitude = longitudeInput.text.toString().trim().toDoubleOrNull()
            val isValid = latitude != null && longitude != null &&
                latitude in -90.0..90.0 && longitude in -180.0..180.0
            if (isValid) {
                selectionMarker.position = GeoPoint(latitude!!, longitude!!)
                if (selectionMarker !in view.overlays) view.overlays.add(selectionMarker)
                status?.text = String.format(
                    Locale.US,
                    "Đã chọn vị trí dự án: %.6f, %.6f. Chạm bản đồ hoặc sửa số để điều chỉnh.",
                    latitude!!,
                    longitude!!
                )
                status?.setTextColor(android.graphics.Color.WHITE)
                lockStatus?.text = "ĐÃ CHỌN"
                lockStatus?.setTextColor(android.graphics.Color.parseColor("#00FF66"))
            } else {
                view.overlays.remove(selectionMarker)
                status?.text =
                    "Chạm vào bản đồ để đặt ghim hoặc nhập tọa độ. Điểm xem bản đồ mặc định không phải vị trí GPS của bạn."
                status?.setTextColor(android.graphics.Color.parseColor("#A0A0B0"))
                lockStatus?.text = "CHƯA CHỌN"
                lockStatus?.setTextColor(android.graphics.Color.parseColor("#FFD166"))
            }
            view.invalidate()
        }

        val coordinateWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refreshSelection()
            override fun afterTextChanged(s: Editable?) = Unit
        }
        latitudeInput.addTextChangedListener(coordinateWatcher)
        longitudeInput.addTextChangedListener(coordinateWatcher)

        val recenterOnFocusLoss = View.OnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val latitude = latitudeInput.text.toString().trim().toDoubleOrNull()
                val longitude = longitudeInput.text.toString().trim().toDoubleOrNull()
                if (latitude != null && longitude != null &&
                    latitude in -90.0..90.0 && longitude in -180.0..180.0
                ) {
                    view.controller.setZoom(16.5)
                    view.controller.setCenter(GeoPoint(latitude, longitude))
                }
            }
        }
        latitudeInput.onFocusChangeListener = recenterOnFocusLoss
        longitudeInput.onFocusChangeListener = recenterOnFocusLoss

        fun selectPoint(point: GeoPoint) {
            latitudeInput.setText(String.format(Locale.US, "%.6f", point.latitude))
            longitudeInput.setText(String.format(Locale.US, "%.6f", point.longitude))
        }

        view.overlays.add(MapEventsOverlay(this, object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                selectPoint(point)
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean {
                selectPoint(point)
                return true
            }
        }))
        view.setOnTouchListener { map, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_MOVE ->
                    map.parent?.requestDisallowInterceptTouchEvent(true)
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL ->
                    map.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        refreshSelection()
    }

    private fun useCurrentLocationForProjectPin() {
        projectPinLocationPending = true
        findViewById<Button>(R.id.btnUseCurrentLocationForProject)?.apply {
            isEnabled = false
            text = "ĐANG LẤY VỊ TRÍ..."
        }
        verifyCurrentLocation()
    }

    private fun finishProjectPinLocationSelection(location: Location?, message: String? = null) {
        if (!projectPinLocationPending) return
        if (location == null && message == null) return

        projectPinLocationPending = false
        findViewById<Button>(R.id.btnUseCurrentLocationForProject)?.apply {
            isEnabled = true
            text = "SỬ DỤNG VỊ TRÍ HIỆN TẠI"
        }
        if (currentLayout != R.layout.fragment_drop_project_pin) return

        if (location == null) {
            findViewById<TextView>(R.id.tvProjectLocationHint)?.text = message
            return
        }

        findViewById<EditText>(R.id.etProjectLatitude)?.setText(
            String.format(Locale.US, "%.6f", location.latitude)
        )
        findViewById<EditText>(R.id.etProjectLongitude)?.setText(
            String.format(Locale.US, "%.6f", location.longitude)
        )
        mapView?.apply {
            controller.setZoom(16.5)
            controller.setCenter(GeoPoint(location.latitude, location.longitude))
            invalidate()
        }
        Toast.makeText(this, "Đã chọn vị trí hiện tại cho dự án.", Toast.LENGTH_SHORT).show()
    }

    private fun projectPinIcon(
        view: MapView,
        isNew: Boolean,
        isOwnedByCurrentUser: Boolean = false
    ): GradientDrawable {
        val density = view.resources.displayMetrics.density
        val color = when {
            isNew -> "#FFD166"
            isOwnedByCurrentUser -> "#B388FF"
            else -> "#00F3FF"
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(android.graphics.Color.parseColor(color))
            setStroke((2 * density).toInt(), android.graphics.Color.WHITE)
            setSize((24 * density).toInt(), (24 * density).toInt())
        }
    }

    private fun currentLocationPinIcon(view: MapView): GradientDrawable {
        val density = view.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(android.graphics.Color.parseColor("#00FF66"))
            setStroke((3 * density).toInt(), android.graphics.Color.WHITE)
            setSize((28 * density).toInt(), (28 * density).toInt())
        }
    }

    private fun isReadableText(value: String?): Boolean {
        if (value.isNullOrBlank()) return true
        val clean = repairMojibake(value)
        val badMarkers = arrayOf("Ã", "Â", "áº", "á»", "Ä", "Æ", "Å", "ï¿½")
        return '\uFFFD' !in clean && badMarkers.none { clean.contains(it) }
    }

    private fun isCleanProject(project: com.example.devspot.data.ProjectDto): Boolean =
        project.title.isNotBlank() &&
            isReadableText(project.title) &&
            isReadableText(project.tagline) &&
            isReadableText(project.description)

    private fun setupMap() {
        val view = findViewById<MapView>(R.id.mapView) ?: return
        val isNewMap = mapView !== view
        mapView = view
        if (activityResumed && isNewMap) view.onResume()
        view.setUseDataConnection(true)
        view.setTileSource(devSpotTileSource())
        view.setMultiTouchControls(true)
        val hasPermission = hasLocationPermission()
        val rawLocation = if (hasPermission) lastVerifiedLocation ?: lastKnownLocation() else null
        val isOutsideVietnam = rawLocation != null && (rawLocation.latitude !in 8.0..24.0 || rawLocation.longitude !in 102.0..110.0)

        val locationStatus = findViewById<TextView>(R.id.tvLocationStatus)
        locationStatus?.text = when {
            !hasPermission -> "Chưa cấp quyền GPS • bản đồ đang xem khu vực Đà Nẵng mặc định"
            isManualLocation -> "Vị trí tùy chỉnh • nhấn giữ bản đồ để chọn điểm khác"
            rawLocation == null -> "Chưa lấy được GPS • bản đồ đang xem khu vực Đà Nẵng mặc định"
            isOutsideVietnam -> "GPS ở ngoài Việt Nam • đang hiển thị vị trí thực tế của thiết bị"
            lastVerifiedLocation != null -> "Đã định vị • chạm để cập nhật vị trí GPS mới"
            else -> "Vị trí hiện tại ở Việt Nam • chạm để cập nhật"
        }

        val center = when {
            isManualLocation -> rawLocation?.let { GeoPoint(it.latitude, it.longitude) } ?: GeoPoint(16.0759, 108.1534)
            rawLocation != null -> GeoPoint(rawLocation.latitude, rawLocation.longitude)
            else -> GeoPoint(16.0759, 108.1534)
        }
        currentMapCenter = center

        view.controller.setZoom(14.5)
        view.controller.setCenter(center)
        view.post {
            if (mapView === view && pendingMapFocusProjectId == null) {
                view.controller.setCenter(currentMapCenter)
                view.invalidate()
            }
        }
        mapMarkers.clear()
        view.overlays.removeAll { it is Marker || it is MapEventsOverlay }
        currentLocationMarker = null

        if (rawLocation != null) {
            val locMarker = Marker(view).apply {
                position = center
                title = if (isManualLocation) "Vị trí tùy chỉnh" else "📍 VỊ TRÍ HIỆN TẠI CỦA BẠN"
                snippet = if (isManualLocation) {
                    "Được người dùng chọn thủ công"
                } else {
                    String.format(
                        Locale.US,
                        "GPS %.6f, %.6f • ±%.0f m",
                        rawLocation.latitude,
                        rawLocation.longitude,
                        rawLocation.accuracy
                    )
                }
                icon = currentLocationPinIcon(view)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            currentLocationMarker = locMarker
            view.overlays.add(locMarker)
        }
        val demoPins = demoMapPins()
        demoPins.forEach { pin ->
            val pinPos = GeoPoint(
                DEFAULT_DANANG_LAT + pin.latitudeOffset,
                DEFAULT_DANANG_LON + pin.longitudeOffset
            )
            val marker = Marker(view).apply {
                position = pinPos
                title = repairMojibake(pin.item.title)
                snippet = repairMojibake(pin.item.description)
                icon = projectPinIcon(view, false)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ ->
                    showMapPinActions(pin.item)
                    true
                }
            }
            mapMarkers.add(marker)
            view.overlays.add(marker)
        }
        applyMapSearch()
        setupMiniMap(view, center)
        findViewById<TextView>(R.id.tvTalentCount)?.text =
            "${demoProjects.size} Đồ án & ${demoCreators.size} ứng viên sẵn sàng"

        val generation = ++mapLoadGeneration
        view.overlays.add(MapEventsOverlay(this, object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean = false

            override fun longPressHelper(point: GeoPoint): Boolean {
                if (!isFinishing && mapView === view) {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Điều chỉnh vị trí")
                        .setMessage(String.format(Locale.US, "Đặt vị trí tại %.5f, %.5f?", point.latitude, point.longitude))
                        .setPositiveButton("Đặt vị trí này") { _, _ ->
                            setManualLocation(point.latitude, point.longitude)
                        }
                        .setNegativeButton("Hủy", null)
                        .show()
                }
                return true
            }
        }))
        lifecycleScope.launch {
            try {
                val projectResponse = DevSpotApiClient.service.getAllProjects()
                val creatorResponse = DevSpotApiClient.service.getCreators()
                if (mapLoadGeneration != generation || mapView !== view || currentLayout !in mapLayouts()) {
                    return@launch
                }
                if (!projectResponse.isSuccessful) return@launch

                val projects = projectResponse.body().orEmpty().toMutableList()
                val pendingProject = selectedApiProject?.takeIf {
                    it.projectId == pendingMapFocusProjectId &&
                        !it.locationPrivacy.equals("Hidden", ignoreCase = true)
                }
                if (pendingProject != null && projects.none { it.projectId == pendingProject.projectId }) {
                    projects.add(pendingProject)
                }
                val creators = if (creatorResponse.isSuccessful) creatorResponse.body().orEmpty() else emptyList()
                val visibleProjects = projects.filter {
                    it.latitude != null && it.longitude != null && isCleanProject(it)
                }
                cachedApiProjects = visibleProjects
                if (creators.isNotEmpty()) {
                    cachedApiCreators = creators
                }
                val totalProjectsCount = (visibleProjects.size + demoProjects.size).coerceAtLeast(visibleProjects.size)
                val totalCreatorsCount = if (creators.isNotEmpty()) creators.size else demoCreators.size
                findViewById<TextView>(R.id.tvTalentCount)?.text =
                    "$totalProjectsCount Đồ án & $totalCreatorsCount ứng viên sẵn sàng"
                val focusedProject = visibleProjects.firstOrNull { it.projectId == pendingMapFocusProjectId }

                if (focusedProject != null) {
                    view.controller.setZoom(16.5)
                    view.controller.setCenter(GeoPoint(focusedProject.latitude!!, focusedProject.longitude!!))
                    findViewById<TextView>(R.id.tvLocationStatus)?.text =
                        "Đang xem ghim mới màu vàng: ${focusedProject.title}"
                    pendingMapFocusProjectId = null
                }
                val apiTitleSet = visibleProjects.map { repairMojibake(it.title).trim().lowercase() }.toSet()
                val duplicateDemoMarkers = mapMarkers.filter { marker ->
                    marker.title.orEmpty().trim().lowercase() in apiTitleSet
                }
                if (duplicateDemoMarkers.isNotEmpty()) {
                    mapMarkers.removeAll(duplicateDemoMarkers.toSet())
                    view.overlays.removeAll(duplicateDemoMarkers.toSet())
                }
                visibleProjects.forEach { project ->
                    val marker = Marker(view).apply {
                        position = GeoPoint(project.latitude!!, project.longitude!!)
                        title = repairMojibake(project.title)
                        snippet = "DỰ ÁN • ${repairMojibake(project.tagline ?: project.description ?: "Creator")}"
                        icon = projectPinIcon(
                            view,
                            isNew = project.projectId == focusedProject?.projectId,
                            isOwnedByCurrentUser = project.creatorId == currentUserId
                        )
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ ->
                            showApiProjectPinActions(project)
                            true
                        }
                    }
                    mapMarkers.add(marker)
                    view.overlays.add(marker)
                }
                applyMapSearch()
                syncMiniMapMarkers()
                view.invalidate()
                if (pendingShowRadarScanResults) {
                    pendingShowRadarScanResults = false
                    showRadarScanResultsDialog()
                }
            } catch (_: Exception) {
                if (pendingShowRadarScanResults && currentLayout in mapLayouts()) {
                    pendingShowRadarScanResults = false
                    showRadarScanResultsDialog()
                }
            }
        }
    }

    private fun mapLayouts(): Set<Int> =
        setOf(R.layout.fragment_creator_home, R.layout.fragment_recruiter_home)

    private fun devSpotTileSource(): OnlineTileSourceBase = object : OnlineTileSourceBase(
        "ArcGISWorldStreetMap",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    private fun miniMapDotIcon(mini: MapView, colorHex: String, sizeDp: Int): GradientDrawable {
        val density = mini.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(android.graphics.Color.parseColor(colorHex))
            setStroke((1 * density).toInt(), android.graphics.Color.WHITE)
            setSize((sizeDp * density).toInt(), (sizeDp * density).toInt())
        }
    }

    private fun setupMiniMap(mainMap: MapView, center: GeoPoint) {
        val mini = findViewById<MapView>(R.id.miniMapView) ?: return
        val isNewMini = miniMapView !== mini
        miniMapView = mini
        if (activityResumed && isNewMini) mini.onResume()
        mini.setUseDataConnection(true)
        mini.setTileSource(devSpotTileSource())
        mini.setMultiTouchControls(false)
        mini.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        mini.setOnTouchListener { _, _ -> true }

        val overviewZoom = (mainMap.zoomLevelDouble - 4.0).coerceIn(5.0, 11.0)
        mini.controller.setZoom(overviewZoom)
        mini.controller.setCenter(center)
        mini.post {
            if (miniMapView === mini) {
                mini.controller.setZoom(overviewZoom)
                mini.controller.setCenter(center)
                mini.invalidate()
            }
        }
        syncMiniMapMarkers()

        if (isNewMini) {
            mainMap.addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val m = miniMapView ?: return false
                    val mainCenter = mainMap.mapCenter
                    m.controller.setCenter(GeoPoint(mainCenter.latitude, mainCenter.longitude))
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    val m = miniMapView ?: return false
                    val targetZoom = (mainMap.zoomLevelDouble - 4.0).coerceIn(5.0, 11.0)
                    m.controller.setZoom(targetZoom)
                    return false
                }
            })
        }

        findViewById<View>(R.id.cardMiniMap)?.setOnClickListener {
            val currentZoom = mainMap.zoomLevelDouble
            if (currentZoom > 12.0) {
                mainMap.controller.animateTo(currentMapCenter, 11.0, 400L)
            } else {
                mainMap.controller.animateTo(currentMapCenter, 14.5, 400L)
            }
        }
    }

    private fun syncMiniMapMarkers() {
        val mini = miniMapView ?: return
        mini.overlays.removeAll { it is Marker }
        mapMarkers.filter { it.isEnabled }.forEach { marker ->
            mini.overlays.add(Marker(mini).apply {
                position = marker.position
                icon = miniMapDotIcon(mini, "#00F3FF", 8)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        currentLocationMarker?.let { loc ->
            mini.overlays.add(Marker(mini).apply {
                position = loc.position
                icon = miniMapDotIcon(mini, "#00FF66", 11)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        mini.invalidate()
    }

    private fun applyMapSearch() {
        val query = mapSearchQuery.trim()
        val techFilter = selectedRadarTechFilter.trim()
        val maxDistanceMeters = selectedRadarRadius * 1000f
        val results = FloatArray(1)
        var visibleCount = 0
        mapMarkers.forEach { marker ->
            val withinRadius = if (!isRadarRadiusFilterActive) {
                true
            } else {
                val pos = marker.position
                Location.distanceBetween(
                    currentMapCenter.latitude,
                    currentMapCenter.longitude,
                    pos.latitude,
                    pos.longitude,
                    results
                )
                results[0] <= maxDistanceMeters
            }
            val matchesSearch = query.isEmpty() ||
                marker.title.contains(query, ignoreCase = true) ||
                marker.snippet.orEmpty().contains(query, ignoreCase = true)
            val matchesTech = techFilter.isEmpty() ||
                marker.title.contains(techFilter, ignoreCase = true) ||
                marker.snippet.orEmpty().contains(techFilter, ignoreCase = true)
            val show = withinRadius && matchesSearch && matchesTech
            marker.isEnabled = show
            if (show) visibleCount++
        }
        val radiusLabel = if (isRadarRadiusFilterActive) "Bán kính ${selectedRadarRadius}km" else "Toàn khu vực"
        val techSuffix = if (techFilter.isNotBlank()) " • $techFilter" else ""
        findViewById<TextView>(R.id.tvMapDemoBadge)?.text =
            "$visibleCount ghim đồ án & Creator • $radiusLabel$techSuffix"
        findViewById<TextView>(R.id.tvRadarRadiusBadge)?.text = radiusLabel
        syncMiniMapMarkers()
        mapView?.invalidate()
    }

    private fun showRadarScanResultsDialog() {
        if (isFinishing || currentLayout !in mapLayouts()) return
        val maxDistanceMeters = selectedRadarRadius * 1000f
        val techFilter = selectedRadarTechFilter.trim()
        val distanceBuf = FloatArray(1)

        data class ScannedProjectItem(
            val title: String,
            val subtitle: String,
            val distanceMeters: Float,
            val apiProject: com.example.devspot.data.ProjectDto? = null,
            val demoProject: DemoProject? = null
        )

        val scanned = mutableListOf<ScannedProjectItem>()
        val seenTitles = mutableSetOf<String>()

        cachedApiProjects.forEach { project ->
            val lat = project.latitude ?: return@forEach
            val lon = project.longitude ?: return@forEach
            Location.distanceBetween(currentMapCenter.latitude, currentMapCenter.longitude, lat, lon, distanceBuf)
            val dist = distanceBuf[0]
            val title = repairMojibake(project.title)
            val desc = repairMojibake(project.tagline ?: project.description.orEmpty())
            val matchesTech = techFilter.isEmpty() ||
                title.contains(techFilter, ignoreCase = true) ||
                desc.contains(techFilter, ignoreCase = true)
            if (dist <= maxDistanceMeters && matchesTech) {
                seenTitles.add(title.trim().lowercase())
                scanned.add(
                    ScannedProjectItem(
                        title = title,
                        subtitle = desc.ifBlank { "Dự án từ máy chủ" },
                        distanceMeters = dist,
                        apiProject = project
                    )
                )
            }
        }

        demoMapPins().forEach { pin ->
            val lat = DEFAULT_DANANG_LAT + pin.latitudeOffset
            val lon = DEFAULT_DANANG_LON + pin.longitudeOffset
            Location.distanceBetween(currentMapCenter.latitude, currentMapCenter.longitude, lat, lon, distanceBuf)
            val dist = distanceBuf[0]
            val title = repairMojibake(pin.item.title)
            if (title.trim().lowercase() in seenTitles) return@forEach
            val desc = repairMojibake(pin.item.description)
            val matchesTech = techFilter.isEmpty() ||
                title.contains(techFilter, ignoreCase = true) ||
                desc.contains(techFilter, ignoreCase = true)
            if (dist <= maxDistanceMeters && matchesTech) {
                val matchedDemo = demoProjects.firstOrNull {
                    it.title.equals(pin.item.title, ignoreCase = true)
                }
                scanned.add(
                    ScannedProjectItem(
                        title = title,
                        subtitle = desc,
                        distanceMeters = dist,
                        demoProject = matchedDemo
                    )
                )
            }
        }

        val sorted = scanned.sortedBy { it.distanceMeters }
        val techNote = if (techFilter.isNotBlank()) " • $techFilter" else ""
        if (sorted.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Kết quả quét Radar (${selectedRadarRadius} km$techNote)")
                .setMessage("Không tìm thấy dự án nào trong bán kính ${selectedRadarRadius} km quanh vị trí hiện tại.")
                .setPositiveButton("Điều chỉnh bộ lọc") { _, _ ->
                    showScreen(R.layout.bottom_sheet_filter_radar)
                }
                .setNegativeButton("Đóng", null)
                .show()
            return
        }

        val labels = sorted.map { item ->
            val km = item.distanceMeters / 1000f
            String.format(Locale.US, "%s (%.1f km)\n%s", item.title, km, item.subtitle)
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Đã quét ${sorted.size} dự án (${selectedRadarRadius} km$techNote)")
            .setItems(labels) { _, which ->
                val chosen = sorted[which]
                if (chosen.apiProject != null) {
                    selectedApiProject = chosen.apiProject
                    showScreen(R.layout.activity_project_detail)
                } else if (chosen.demoProject != null) {
                    selectedApiProject = null
                    selectedDemoProject = chosen.demoProject
                    findDemoCreator(chosen.demoProject.creatorId)?.let { selectedDemoCreator = it }
                    showScreen(R.layout.activity_project_detail)
                } else {
                    showScreen(R.layout.activity_project_detail)
                }
            }
            .setNeutralButton("Đổi bán kính") { _, _ ->
                showScreen(R.layout.bottom_sheet_filter_radar)
            }
            .setNegativeButton("Xem bản đồ", null)
            .show()
    }

    private fun openNearbyCandidatesDialog() {
        fun showCandidatePicker(apiCreators: List<CreatorDto>) {
            if (isFinishing) return
            val distanceBuf = FloatArray(1)

            data class NearbyCandidate(
                val demoCreator: DemoCreator,
                val apiUserId: Int?,
                val distanceMeters: Float?
            )

            val candidates = mutableListOf<NearbyCandidate>()
            val seenNames = mutableSetOf<String>()

            apiCreators.forEach { api ->
                val cleanName = repairMojibake(api.fullName).trim()
                if (cleanName.isEmpty()) return@forEach
                seenNames.add(cleanName.lowercase())
                val dist = if (api.latitude != null && api.longitude != null) {
                    Location.distanceBetween(
                        currentMapCenter.latitude,
                        currentMapCenter.longitude,
                        api.latitude,
                        api.longitude,
                        distanceBuf
                    )
                    distanceBuf[0]
                } else null
                val existingDemo = demoCreators.firstOrNull {
                    it.name.trim().equals(cleanName, ignoreCase = true)
                }
                val demoModel = DemoCreator(
                    id = existingDemo?.id ?: "api-creator-${api.userId}",
                    name = cleanName,
                    headline = repairMojibake(api.headline ?: existingDemo?.headline ?: "Creator DevSpot"),
                    school = repairMojibake(api.school ?: existingDemo?.school ?: api.location ?: "Đà Nẵng"),
                    bio = existingDemo?.bio ?: "Creator đang hoạt động trên DevSpot Radar.",
                    skills = repairMojibake(api.skills ?: existingDemo?.skills ?: "Kotlin • Android • Backend")
                )
                candidates.add(NearbyCandidate(demoModel, api.userId, dist))
            }

            if (candidates.isEmpty()) {
                val pins = demoMapPins()
                demoCreators.forEachIndexed { index, creator ->
                    if (creator.name.trim().lowercase() in seenNames) return@forEachIndexed
                    val pin = pins.getOrNull(index)
                    val dist = if (pin != null) {
                        Location.distanceBetween(
                            currentMapCenter.latitude,
                            currentMapCenter.longitude,
                            DEFAULT_DANANG_LAT + pin.latitudeOffset,
                            DEFAULT_DANANG_LON + pin.longitudeOffset,
                            distanceBuf
                        )
                        distanceBuf[0]
                    } else null
                    candidates.add(NearbyCandidate(creator, null, dist))
                }
            }

            val sorted = candidates.sortedBy { it.distanceMeters ?: Float.MAX_VALUE }
            if (sorted.isEmpty()) {
                Toast.makeText(this, "Chưa có ứng viên nào gần khu vực của bạn.", Toast.LENGTH_SHORT).show()
                return
            }

            val labels = sorted.map { item ->
                val distText = item.distanceMeters?.let {
                    String.format(Locale.US, " • %.1f km", it / 1000f)
                } ?: ""
                "${item.demoCreator.name}$distText\n${item.demoCreator.headline} • ${item.demoCreator.school}"
            }.toTypedArray()

            AlertDialog.Builder(this)
                .setTitle("Ứng viên gần bạn (${sorted.size})")
                .setItems(labels) { _, which ->
                    val chosen = sorted[which]
                    showCreatorProfile(chosen.demoCreator, chosen.apiUserId)
                }
                .setNegativeButton("Đóng", null)
                .show()
        }

        if (cachedApiCreators.isNotEmpty()) {
            showCandidatePicker(cachedApiCreators)
            return
        }

        lifecycleScope.launch {
            val loaded = try {
                val response = DevSpotApiClient.service.getCreators()
                if (response.isSuccessful) {
                    response.body().orEmpty().also { cachedApiCreators = it }
                } else emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            showCandidatePicker(loaded)
        }
    }

    private fun startLiveLocationUpdates() {
        if (!hasLocationPermission() || isManualLocation) return
        if (liveLocationListener != null) return
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val enabledProviders = try {
            manager.getProviders(true)
        } catch (_: SecurityException) {
            emptyList()
        }
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                LocationManager.FUSED_PROVIDER in enabledProviders
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (hasFine && LocationManager.GPS_PROVIDER in enabledProviders) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (LocationManager.NETWORK_PROVIDER in enabledProviders) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }.distinct()
        if (providers.isEmpty()) return

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (isManualLocation || !isValidLocationCoordinate(location)) return
                lastVerifiedLocation = location
                lastVerifiedAtElapsedMs = SystemClock.elapsedRealtime()
                val newCenter = GeoPoint(location.latitude, location.longitude)
                currentMapCenter = newCenter
                if (currentLayout !in mapLayouts()) return
                val view = mapView
                val marker = currentLocationMarker
                if (view != null && marker != null) {
                    marker.position = newCenter
                    marker.snippet = String.format(
                        Locale.US,
                        "GPS %.6f, %.6f • ±%.0f m",
                        location.latitude,
                        location.longitude,
                        location.accuracy
                    )
                    view.controller.animateTo(newCenter)
                    miniMapView?.controller?.setCenter(newCenter)
                    findViewById<TextView>(R.id.tvLocationStatus)?.text =
                        "Đã định vị • đang theo dõi vị trí thiết bị"
                    applyMapSearch()
                    syncMiniMapMarkers()
                } else {
                    setupMap()
                }
            }
        }
        var registered = false
        for (provider in providers) {
            try {
                manager.requestLocationUpdates(provider, 4_000L, 5f, listener, Looper.getMainLooper())
                registered = true
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        if (registered) {
            liveLocationListener = listener
        }
    }

    private fun stopLiveLocationUpdates() {
        liveLocationListener?.let { listener ->
            removeLegacyLocationUpdates(listener)
            liveLocationListener = null
        }
    }

    private fun bindMapSearch(id: Int) {
        val search = findViewById<EditText>(id) ?: return
        if (search.text.toString() != mapSearchQuery) search.setText(mapSearchQuery)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                mapSearchQuery = s?.toString().orEmpty()
                applyMapSearch()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun showMapCreatorActions(creator: CreatorDto) {
        selectedApiProject = null
        val fullName = repairMojibake(creator.fullName)
        val headline = creator.headline?.let(::repairMojibake)
        val school = creator.school?.let(::repairMojibake)
        val skills = creator.skills?.let(::repairMojibake)
        val location = creator.location?.let(::repairMojibake)
        val description = listOfNotNull(
            headline,
            school,
            skills?.takeIf { it.isNotBlank() },
            location
        ).joinToString("\n")
        val dialog = AlertDialog.Builder(this)
            .setTitle(fullName)
            .setMessage(description.ifBlank { "Creator trên DevSpot" })
            .setPositiveButton(if (recruiterMode) "Mời phỏng vấn" else "Nhắn tin") { _, _ ->
                if (recruiterMode) {
                    selectedInterviewCreatorId = creator.userId
                    selectedInterviewCreatorName = fullName
                    selectedInterviewCreatorDescription = listOfNotNull(headline, school)
                        .joinToString(" • ")
                    showScreen(R.layout.activity_interview_dispatch)
                } else {
                    openChatWith(creator.userId, fullName, "Bắt đầu cuộc trò chuyện trên DevSpot.")
                }
            }
            .setNegativeButton("Đóng", null)
        dialog.show()
    }

    private fun demoMapPins(): List<MapDemoPin> {
        val projects = demoProjects.associateBy { it.title }
        val creators = demoCreators.associateBy { it.id }
        return if (recruiterMode) {
            listOf(
                MapDemoPin(DemoMapItem.Creator(creators.getValue("nguyen-tuan-kiet")), 0.006, -0.005),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("le-anh-quoc")), -0.006, 0.004),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("tran-gia-han")), 0.002, 0.009),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("pham-minh-an")), -0.009, -0.008),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("hoang-duc-nam")), 0.012, 0.006),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("vu-phuong-thao")), -0.011, -0.004),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("dang-quoc-bao")), 0.015, -0.012),
                MapDemoPin(DemoMapItem.Creator(creators.getValue("bui-khanh-linh")), -0.014, 0.011)
            )
        } else {
            listOf(
                MapDemoPin(DemoMapItem.Project(projects.getValue("DevSpot Location-Based Hub")), 0.006, -0.005),
                MapDemoPin(DemoMapItem.Project(projects.getValue("Cybersafe IoT / Edge AI")), -0.006, 0.004),
                MapDemoPin(DemoMapItem.Project(projects.getValue("Smart Campus Monitor")), 0.002, 0.009),
                MapDemoPin(DemoMapItem.Project(projects.getValue("AI Mentor Mini")), -0.009, -0.008),
                MapDemoPin(DemoMapItem.Project(projects.getValue("EcoWaste Sensor System")), 0.012, 0.006),
                MapDemoPin(DemoMapItem.Project(projects.getValue("Student Career Matching AI")), -0.011, -0.004),
                MapDemoPin(DemoMapItem.Project(projects.getValue("Augmented Campus Tour (AR)")), 0.015, -0.012),
                MapDemoPin(DemoMapItem.Project(projects.getValue("Automated Lab Booking System")), -0.014, 0.011)
            )
        }
    }

    private fun showMapPinActions(item: DemoMapItem) {
        when (item) {
            is DemoMapItem.Project -> {
                val project = item.project
                val creator = findDemoCreator(project.creatorId) ?: return
                AlertDialog.Builder(this)
                    .setTitle(project.title)
                    .setMessage("${project.description}\n\nTác giả: ${creator.name}\n${project.techStack}")
                    .setPositiveButton("Chi tiết dự án") { _, _ ->
                        selectedApiProject = null
                        selectedDemoProject = project
                        showScreen(R.layout.activity_project_detail)
                    }
                    .setNeutralButton("Xem CV tác giả") { _, _ -> showCreatorProfile(creator) }
                    .setNegativeButton("Đóng", null)
                    .show()
            }

            is DemoMapItem.Creator -> {
                val creator = item.creator
                val dialog = AlertDialog.Builder(this)
                    .setTitle(creator.name)
                    .setMessage("${creator.headline} • ${creator.school}\n\n${creator.skills}\n\n${creator.bio}")
                    .setPositiveButton("Xem CV") { _, _ -> showCreatorProfile(creator) }
                if (recruiterMode) {
                    dialog.setNeutralButton("Mời tuyển dụng") { _, _ -> showInterviewInvite(creator) }
                    dialog.setNegativeButton("Đóng", null)
                } else {
                    dialog.setNeutralButton("Kết bạn") { _, _ ->
                        selectedDemoCreator = creator
                        toggleCreatorConnection()
                    }
                    dialog.setNegativeButton("Nhắn tin") { _, _ ->
                        openChatWith(creator, "Chào ${creator.name}, mình muốn kết nối trên DevSpot.")
                    }
                }
                dialog.show()
            }
        }
    }

    private fun showApiProjectPinActions(project: com.example.devspot.data.ProjectDto) {
        val title = repairMojibake(project.title)
        val summary = listOfNotNull(
            project.tagline?.takeIf { it.isNotBlank() },
            project.description?.takeIf { it.isNotBlank() }
        ).joinToString("\n", transform = ::repairMojibake).ifBlank { "Dự án trên DevSpot Radar" }

        val author = cachedApiCreators.firstOrNull { it.userId == project.creatorId }
        val authorLabel = author?.let {
            listOfNotNull(
                repairMojibake(it.fullName).takeIf { name -> name.isNotBlank() },
                it.school?.let(::repairMojibake)?.takeIf { s -> s.isNotBlank() }
            ).joinToString(" • ")
        } ?: "Creator #${project.creatorId}"

        val extraInfo = listOfNotNull(
            author?.skills?.let(::repairMojibake)?.takeIf { it.isNotBlank() },
            project.location?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
        ).joinToString("\n")

        val message = buildString {
            append(summary)
            append("\n\nTác giả: ")
            append(authorLabel)
            if (extraInfo.isNotBlank()) {
                append("\n")
                append(extraInfo)
            }
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Chi tiết dự án") { _, _ ->
                selectedApiProject = project
                showScreen(R.layout.activity_project_detail)
            }
            .setNeutralButton("Xem CV tác giả") { _, _ ->
                openCreatorProfileByUserId(project.creatorId)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun creatorDtoToDemoCreator(api: CreatorDto): DemoCreator {
        val cleanName = repairMojibake(api.fullName).trim().ifEmpty { "Creator #${api.userId}" }
        val existingDemo = demoCreators.firstOrNull {
            it.name.trim().equals(cleanName, ignoreCase = true)
        }
        val headlineParts = listOfNotNull(
            api.headline?.let(::repairMojibake)?.takeIf { it.isNotBlank() },
            api.major?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
        ).distinct()
        val headline = headlineParts.joinToString(" • ").ifBlank {
            existingDemo?.headline ?: "Creator DevSpot"
        }
        val school = api.school?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
            ?: existingDemo?.school
            ?: api.location?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
            ?: "Đà Nẵng"
        val bio = api.bio?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
            ?: existingDemo?.bio
            ?: "Creator đang hoạt động trên DevSpot Radar."
        val skills = api.skills?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
            ?: existingDemo?.skills
            ?: "Kotlin • Android • Backend"
        return DemoCreator(
            id = existingDemo?.id ?: "api-creator-${api.userId}",
            name = cleanName,
            headline = headline,
            school = school,
            bio = bio,
            skills = skills
        )
    }

    private fun openCreatorProfileByUserId(userId: Int) {
        val cached = cachedApiCreators.firstOrNull { it.userId == userId }
        if (cached != null) {
            selectedApiCreator = cached
            showCreatorProfile(creatorDtoToDemoCreator(cached), cached.userId)
            // Refresh in background to ensure full CV fields (bio, major, githubUrl, portfolioUrl)
            lifecycleScope.launch {
                try {
                    val response = DevSpotApiClient.service.getCreatorById(userId)
                    if (response.isSuccessful) {
                        val fresh = response.body() ?: return@launch
                        cachedApiCreators = cachedApiCreators.filterNot { it.userId == userId } + fresh
                        if (currentLayout == R.layout.activity_creator_public_profile && selectedApiCreatorId == userId) {
                            selectedApiCreator = fresh
                            selectedDemoCreator = creatorDtoToDemoCreator(fresh)
                            updatePublicCreatorProfile()
                        }
                    }
                } catch (_: Exception) {
                }
            }
            return
        }

        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getCreatorById(userId)
                if (response.isSuccessful) {
                    val creator = response.body()
                    if (creator != null) {
                        cachedApiCreators = cachedApiCreators.filterNot { it.userId == userId } + creator
                        selectedApiCreator = creator
                        showCreatorProfile(creatorDtoToDemoCreator(creator), creator.userId)
                        return@launch
                    }
                }
                Toast.makeText(
                    this@MainActivity,
                    "Không tìm thấy hồ sơ CV của Creator #$userId.",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Không thể tải hồ sơ CV của tác giả.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun openCurrentProjectAuthorCv() {
        val apiProject = selectedApiProject
        if (apiProject != null) {
            openCreatorProfileByUserId(apiProject.creatorId)
            return
        }
        val demoCreator = findDemoCreator(selectedDemoProject.creatorId) ?: return
        val matchedApi = cachedApiCreators.firstOrNull {
            it.fullName.trim().equals(demoCreator.name.trim(), ignoreCase = true)
        }
        if (matchedApi != null) {
            openCreatorProfileByUserId(matchedApi.userId)
        } else {
            selectedApiCreator = null
            showCreatorProfile(demoCreator)
        }
    }

    private fun showCreatorProfile(creator: DemoCreator) {
        selectedApiCreator = cachedApiCreators.firstOrNull {
            it.fullName.trim().equals(creator.name.trim(), ignoreCase = true)
        }
        showCreatorProfile(creator, selectedApiCreator?.userId)
    }

    private fun showCreatorProfile(creator: DemoCreator, apiUserId: Int?) {
        selectedApiProject = null
        selectedInterviewCreatorId = null
        selectedApiCreatorId = apiUserId
        if (apiUserId == null) {
            selectedApiCreator = null
        } else if (selectedApiCreator?.userId != apiUserId) {
            selectedApiCreator = cachedApiCreators.firstOrNull { it.userId == apiUserId }
        }
        selectedDemoCreator = creator
        showScreen(R.layout.activity_creator_public_profile)
    }

    private fun showInterviewInvite(creator: DemoCreator?) {
        selectedApiProject = null
        selectedInterviewCreatorId = null
        selectedInterviewCreatorName = null
        selectedInterviewCreatorDescription = null
        selectedInterviewId = null
        selectedDemoCreator = creator ?: selectedDemoCreator
        selectedDemoProject = demoProjects.firstOrNull { it.creatorId == selectedDemoCreator.id }
            ?: selectedDemoProject
        if (!recruiterMode || currentUserId == null) {
            Toast.makeText(this, "Hãy đăng nhập bằng tài khoản Recruiter để mời phỏng vấn.", Toast.LENGTH_LONG).show()
            return
        }

        val targetCreator = selectedDemoCreator
        val targetProject = selectedDemoProject
        lifecycleScope.launch {
            try {
                val creatorResponse = DevSpotApiClient.service.getCreators()
                if (!creatorResponse.isSuccessful) {
                    Toast.makeText(
                        this@MainActivity,
                        "Không tải được hồ sơ Creator (HTTP ${creatorResponse.code()}).",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                val apiCreator = creatorResponse.body().orEmpty().firstOrNull {
                    it.fullName.trim().equals(targetCreator.name.trim(), ignoreCase = true)
                }
                if (apiCreator == null) {
                    Toast.makeText(
                        this@MainActivity,
                        "Hồ sơ ${targetCreator.name} chưa liên kết tài khoản Creator trên máy chủ.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                val projectResponse = DevSpotApiClient.service.getCreatorProjects(apiCreator.userId)
                if (!projectResponse.isSuccessful) {
                    Toast.makeText(
                        this@MainActivity,
                        "Không tải được dự án của ${apiCreator.fullName} (HTTP ${projectResponse.code()}).",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                val apiProject = projectResponse.body().orEmpty().firstOrNull {
                    it.title.trim().equals(targetProject.title.trim(), ignoreCase = true)
                }
                if (apiProject == null || apiProject.creatorId != apiCreator.userId) {
                    Toast.makeText(
                        this@MainActivity,
                        "Không tìm thấy dự án thật của ${apiCreator.fullName}; chưa thể gửi lời mời.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                selectedApiProject = apiProject
                selectedInterviewCreatorId = apiCreator.userId
                selectedInterviewCreatorName = apiCreator.fullName
                selectedInterviewCreatorDescription = listOfNotNull(apiCreator.headline, apiCreator.school)
                    .joinToString(" • ")
                showScreen(R.layout.activity_interview_dispatch)
            } catch (exception: java.io.IOException) {
                Toast.makeText(
                    this@MainActivity,
                    exception.localizedMessage ?: "Không kết nối được máy chủ để tải Creator và dự án.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openChatWith(creator: DemoCreator, preview: String) {
        val knownId = selectedApiCreatorId?.takeIf {
            selectedDemoCreator.name.equals(creator.name, ignoreCase = true)
        } ?: cachedApiCreators.firstOrNull {
            it.fullName.trim().equals(creator.name.trim(), ignoreCase = true)
        }?.userId

        if (knownId != null) {
            if (knownId == currentUserId) {
                Toast.makeText(this, "Bạn không thể tự nhắn tin cho chính mình.", Toast.LENGTH_SHORT).show()
                return
            }
            openChatWith(knownId, creator.name, preview)
            return
        }

        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getCreators()
                if (!response.isSuccessful) {
                    Toast.makeText(
                        this@MainActivity,
                        "Không tải được ID tài khoản người nhận (HTTP ${response.code()}).",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                val creators = response.body().orEmpty()
                cachedApiCreators = creators
                val matched = creators.firstOrNull {
                    it.fullName.trim().equals(creator.name.trim(), ignoreCase = true)
                }
                if (matched == null) {
                    Toast.makeText(
                        this@MainActivity,
                        "Tài khoản ${creator.name} chưa có trên máy chủ.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                if (matched.userId == currentUserId) {
                    Toast.makeText(
                        this@MainActivity,
                        "Bạn không thể tự nhắn tin cho chính mình.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                openChatWith(matched.userId, matched.fullName, preview)
            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Không kết nối được máy chủ để lấy ID tài khoản người nhận.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openChatWith(userId: Int, name: String, preview: String) {
        chatPartnerId = userId
        chatPartnerName = name
        chatPreviewMessage = preview
        showScreen(R.layout.activity_chat_detail)
    }

    private fun findDemoCreator(idOrName: String): DemoCreator? =
        demoCreators.firstOrNull { it.id == idOrName || it.name == idOrName }

    private fun updateProjectDetailFromSelection() {
        selectedApiProject?.let { project ->
            findViewById<TextView>(R.id.tvProjectTitle)?.text = repairMojibake(project.title)
            val cachedAuthor = cachedApiCreators.firstOrNull { it.userId == project.creatorId }
            val authorTextView = findViewById<TextView>(R.id.tvAuthorName)
            if (cachedAuthor != null) {
                val authorLine = listOfNotNull(
                    repairMojibake(cachedAuthor.fullName).takeIf { it.isNotBlank() },
                    cachedAuthor.school?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                authorTextView?.text = "Tác giả: $authorLine"
            } else {
                authorTextView?.text = "Tác giả: Creator #${project.creatorId}"
                lifecycleScope.launch {
                    try {
                        val response = DevSpotApiClient.service.getCreatorById(project.creatorId)
                        if (response.isSuccessful) {
                            val author = response.body() ?: return@launch
                            cachedApiCreators = cachedApiCreators.filterNot { it.userId == author.userId } + author
                            if (currentLayout == R.layout.activity_project_detail &&
                                selectedApiProject?.projectId == project.projectId
                            ) {
                                val authorLine = listOfNotNull(
                                    repairMojibake(author.fullName).takeIf { it.isNotBlank() },
                                    author.school?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                findViewById<TextView>(R.id.tvAuthorName)?.text = "Tác giả: $authorLine"
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
            findViewById<TextView>(R.id.tvDescription)?.text =
                listOfNotNull(project.tagline, project.description)
                    .joinToString("\n\n", transform = ::repairMojibake)
                    .ifBlank { "Chưa có mô tả chi tiết cho dự án này." }
            val techAndLinks = listOfNotNull(
                cachedAuthor?.skills?.let(::repairMojibake)?.takeIf { it.isNotBlank() },
                project.repositoryUrl?.let(::repairMojibake)?.takeIf { it.isNotBlank() },
                project.demoUrl?.let(::repairMojibake)?.takeIf { it.isNotBlank() },
                project.location?.let(::repairMojibake)?.takeIf { it.isNotBlank() }
            ).joinToString("\n")
            findViewById<TextView>(R.id.tvTechStack)?.text =
                techAndLinks.ifBlank { "Chưa cập nhật công nghệ / liên kết." }
            findViewById<Button>(R.id.btnActionInvite)?.text =
                if (recruiterMode) "⚡ GỬI LỜI MỜI PHỎNG VẤN TRỰC TIẾP" else "✦ ĐÁNH GIÁ DỰ ÁN"
            return
        }
        val creator = findDemoCreator(selectedDemoProject.creatorId) ?: return
        selectedDemoCreator = creator
        findViewById<TextView>(R.id.tvProjectTitle)?.text = selectedDemoProject.title
        findViewById<TextView>(R.id.tvAuthorName)?.text =
            "Tác giả: ${creator.name} • ${creator.school}"
        findViewById<TextView>(R.id.tvDescription)?.text = selectedDemoProject.description
        findViewById<TextView>(R.id.tvTechStack)?.text = selectedDemoProject.techStack
        findViewById<Button>(R.id.btnActionInvite)?.text =
            if (recruiterMode) "⚡ GỬI LỜI MỜI PHỎNG VẤN TRỰC TIẾP" else "✦ ĐÁNH GIÁ DỰ ÁN"
    }

    private fun updatePublicCreatorProfile() {
        findViewById<TextView>(R.id.tvPublicCreatorName)?.text = selectedDemoCreator.name
        findViewById<TextView>(R.id.tvPublicCreatorHeadline)?.text =
            "${selectedDemoCreator.headline} • ${selectedDemoCreator.school}"
        findViewById<TextView>(R.id.tvPublicCreatorBio)?.text = selectedDemoCreator.bio
        findViewById<TextView>(R.id.tvPublicCreatorSkills)?.text = selectedDemoCreator.skills

        val githubUrl = selectedApiCreator?.githubUrl?.trim().orEmpty()
        val portfolioUrl = selectedApiCreator?.portfolioUrl?.trim().orEmpty()
        val linksContainer = findViewById<View>(R.id.layoutPublicCreatorLinks)
        val githubButton = findViewById<Button>(R.id.btnPublicCreatorGithub)
        val portfolioButton = findViewById<Button>(R.id.btnPublicCreatorPortfolio)
        if (githubUrl.isNotEmpty() || portfolioUrl.isNotEmpty()) {
            linksContainer?.visibility = View.VISIBLE
            githubButton?.visibility = if (githubUrl.isNotEmpty()) View.VISIBLE else View.GONE
            portfolioButton?.visibility = if (portfolioUrl.isNotEmpty()) View.VISIBLE else View.GONE
        } else {
            linksContainer?.visibility = View.GONE
        }
    }

    private fun loadPublicCreatorProjects() {
        val apiUserId = selectedApiCreatorId
        val fallbackDemoProjects = demoProjects.filter { it.creatorId == selectedDemoCreator.id }
        if (apiUserId == null) {
            setRows(
                R.id.rvPublicCreatorProjects,
                fallbackDemoProjects.map { UiRow(it.title, it.techStack) }
            ) { row ->
                fallbackDemoProjects.firstOrNull { it.title == row.title }?.let {
                    selectedApiProject = null
                    selectedDemoProject = it
                    showScreen(R.layout.activity_project_detail)
                }
            }
            return
        }

        val cached = cachedApiProjects.filter { it.creatorId == apiUserId }
        if (cached.isNotEmpty()) {
            bindPublicCreatorApiProjects(cached)
        } else if (fallbackDemoProjects.isNotEmpty()) {
            setRows(
                R.id.rvPublicCreatorProjects,
                fallbackDemoProjects.map { UiRow(it.title, it.techStack) }
            ) { row ->
                fallbackDemoProjects.firstOrNull { it.title == row.title }?.let {
                    selectedApiProject = null
                    selectedDemoProject = it
                    showScreen(R.layout.activity_project_detail)
                }
            }
        }

        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getCreatorProjects(apiUserId)
                if (!response.isSuccessful) return@launch
                if (currentLayout != R.layout.activity_creator_public_profile || selectedApiCreatorId != apiUserId) {
                    return@launch
                }
                val serverProjects = response.body().orEmpty().filter(::isCleanProject)
                if (serverProjects.isNotEmpty()) {
                    bindPublicCreatorApiProjects(serverProjects)
                } else if (fallbackDemoProjects.isEmpty()) {
                    setRows(
                        R.id.rvPublicCreatorProjects,
                        listOf(UiRow("Chưa có dự án công khai", "Creator chưa ghim dự án nào trên DevSpot."))
                    ) {}
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun bindPublicCreatorApiProjects(projects: List<com.example.devspot.data.ProjectDto>) {
        setRows(
            R.id.rvPublicCreatorProjects,
            projects.map { project ->
                UiRow(
                    repairMojibake(project.title),
                    repairMojibake(project.tagline ?: project.description ?: project.location ?: "Dự án DevSpot")
                )
            }
        ) { row ->
            projects.firstOrNull { repairMojibake(it.title) == row.title }?.let { project ->
                selectedApiProject = project
                showScreen(R.layout.activity_project_detail)
            }
        }
    }

    private fun lastKnownLocation(maxAgeMs: Long? = null): android.location.Location? {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null
        return try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = buildList {
                addAll(manager.getProviders(true))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (hasFine) {
                    add(LocationManager.GPS_PROVIDER)
                }
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.PASSIVE_PROVIDER)
            }.distinct()
            var bestLocation: Location? = null
            for (p in providers) {
                if (!hasFine && p == LocationManager.GPS_PROVIDER) continue
                try {
                    val loc = manager.getLastKnownLocation(p) ?: continue
                    if (!isValidLocationCoordinate(loc)) continue
                    if (maxAgeMs != null && !isLocationWithinAge(loc, maxAgeMs)) continue
                    if (isBetterLocation(loc, bestLocation)) {
                        bestLocation = loc
                    }
                } catch (_: SecurityException) {
                } catch (_: IllegalArgumentException) {
                }
            }
            bestLocation
        } catch (_: Exception) {
            null
        }
    }

    private fun isValidLocationCoordinate(location: Location): Boolean {
        val lat = location.latitude
        val lon = location.longitude
        return !lat.isNaN() && !lon.isNaN() &&
            lat in -90.0..90.0 && lon in -180.0..180.0 &&
            !(lat == 0.0 && lon == 0.0)
    }

    private fun isLocationWithinAge(location: Location, maxAgeMs: Long): Boolean {
        val elapsedNanos = location.elapsedRealtimeNanos
        if (elapsedNanos > 0L) {
            val ageMs = (SystemClock.elapsedRealtimeNanos() - elapsedNanos) / 1_000_000L
            return ageMs in -5_000L..maxAgeMs
        }
        val wallAgeMs = kotlin.math.abs(System.currentTimeMillis() - location.time)
        return wallAgeMs <= maxAgeMs
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
        if (currentBest == null) return true
        val timeDelta = candidate.time - currentBest.time
        val isSignificantlyNewer = timeDelta > 60_000L
        val isSignificantlyOlder = timeDelta < -60_000L
        if (isSignificantlyNewer) return true
        if (isSignificantlyOlder) return false

        val accuracyDelta = candidate.accuracy - currentBest.accuracy
        val isMoreAccurate = accuracyDelta < 0f
        val isSignificantlyLessAccurate = accuracyDelta > 200f
        return when {
            isMoreAccurate -> true
            timeDelta > 0L && !isSignificantlyLessAccurate -> true
            else -> false
        }
    }

    private fun requestLocationPermissionIfNeeded() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse && !locationPermissionRequested) {
            locationPermissionRequested = true
            locationPermissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun updateInterviewResponse(message: String) {
        findViewById<TextView>(R.id.tvInterviewResponseStatus)?.apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    private fun updateInterviewActionButtons(status: String) {
        val acceptBtn = findViewById<Button>(R.id.btnAcceptInterview)
        val proposeBtn = findViewById<Button>(R.id.btnProposeInterview)
        val declineBtn = findViewById<Button>(R.id.btnDeclineInterview)
        val canRespond = !recruiterMode && status == "Pending"
        when (status) {
            "Accepted" -> {
                acceptBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                    text = "✓ ĐÃ CHẤP NHẬN LỊCH"
                }
                proposeBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                }
                declineBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                }
            }
            "Declined" -> {
                acceptBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                }
                proposeBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                }
                declineBtn?.apply {
                    isEnabled = false
                    alpha = 0.55f
                    text = "ĐÃ TỪ CHỐI LỜI MỜI"
                }
            }
            else -> {
                acceptBtn?.apply {
                    isEnabled = canRespond
                    alpha = if (canRespond) 1f else 0.55f
                    text = "CHẤP NHẬN LỊCH"
                }
                proposeBtn?.apply {
                    isEnabled = canRespond
                    alpha = if (canRespond) 1f else 0.55f
                }
                declineBtn?.apply {
                    isEnabled = canRespond
                    alpha = if (canRespond) 1f else 0.55f
                    text = "TỪ CHỐI LỜI MỜI"
                }
            }
        }
    }

    private fun updateInterviewResponse(status: String, message: String) {
        val invitationId = selectedInterviewId
        if (invitationId == null) {
            updateInterviewResponse("Lời mời này chưa được tải từ máy chủ.")
            return
        }
        val acceptBtn = findViewById<Button>(R.id.btnAcceptInterview)
        val proposeBtn = findViewById<Button>(R.id.btnProposeInterview)
        val declineBtn = findViewById<Button>(R.id.btnDeclineInterview)
        acceptBtn?.isEnabled = false
        proposeBtn?.isEnabled = false
        declineBtn?.isEnabled = false

        val alternativeTime = findViewById<EditText>(R.id.etAlternativeTime)?.text?.toString()?.trim().orEmpty()
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.updateInterviewStatus(
                    invitationId,
                    UpdateInterviewStatusRequest(status)
                )
                if (response.isSuccessful) {
                    updateInterviewResponse(message)
                    updateInterviewActionButtons(status)
                    val senderId = currentUserId
                    val receiverId = if (recruiterMode) selectedInterviewCreatorId else selectedInterviewRecruiterId
                    val partnerLabel = if (recruiterMode) {
                        selectedInterviewCreatorName ?: "bạn"
                    } else {
                        selectedInterviewRecruiterName ?: "anh/chị"
                    }
                    var autoMessage = ""
                    if (senderId != null && receiverId != null && senderId != receiverId) {
                        val projectPart = selectedInterviewProjectTitle?.takeIf { it.isNotBlank() }
                            ?.let { " cho dự án \"$it\"" } ?: ""
                        val profile = currentUserEmail?.let(::loadUserProfile)
                        val cvPart = profile?.portfolioUrl?.takeIf { it.isNotBlank() }
                            ?.let { " (CV: $it)" } ?: ""
                        autoMessage = when (status) {
                            "Accepted" ->
                                "Xin chào $partnerLabel, tôi đã chấp nhận lời mời phỏng vấn$projectPart và nộp CV/hồ sơ ứng tuyển$cvPart. Rất mong nhận được phản hồi sớm từ bạn!"
                            "Proposed" ->
                                "Xin chào $partnerLabel, tôi đã gửi đề xuất lịch phỏng vấn khác ($alternativeTime)$projectPart. Mong bạn xem xét và trả lời sớm nhé!"
                            "Declined" ->
                                "Xin chào $partnerLabel, cảm ơn lời mời phỏng vấn$projectPart nhưng hiện tại tôi chưa thể sắp xếp tham gia."
                            else ->
                                "Xin chào $partnerLabel, tôi vừa cập nhật phản hồi lời mời phỏng vấn$projectPart."
                        }
                        try {
                            DevSpotApiClient.service.sendMessage(
                                SendMessageRequest(
                                    senderId = senderId,
                                    receiverId = receiverId,
                                    content = autoMessage
                                )
                            )
                        } catch (_: Exception) {
                        }
                    }
                    refreshNotificationBadge()
                    if (status == "Accepted" && receiverId != null && senderId != receiverId) {
                        Toast.makeText(
                            this@MainActivity,
                            "Đã chấp nhận lời mời phỏng vấn!",
                            Toast.LENGTH_SHORT
                        ).show()
                        openChatWith(receiverId, partnerLabel, autoMessage)
                    }
                } else {
                    updateInterviewActionButtons("Pending")
                    updateInterviewResponse("Không cập nhật được trạng thái (HTTP ${response.code()}).")
                }
            } catch (_: Exception) {
                updateInterviewActionButtons("Pending")
                updateInterviewResponse("Không kết nối được máy chủ. Trạng thái chưa được cập nhật.")
            }
        }
    }

    private fun loadCreatorForInterview(userId: Int) {
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getCreators()
                if (!response.isSuccessful) {
                    Toast.makeText(this@MainActivity, "Không tải được hồ sơ Creator (HTTP ${response.code()}).", Toast.LENGTH_LONG).show()
                    return@launch
                }
                val creator = response.body().orEmpty().firstOrNull { it.userId == userId }
                if (creator == null) {
                    Toast.makeText(this@MainActivity, "Không tìm thấy Creator trên máy chủ.", Toast.LENGTH_LONG).show()
                    return@launch
                }
                selectedInterviewCreatorId = creator.userId
                selectedInterviewCreatorName = creator.fullName
                selectedInterviewCreatorDescription = listOfNotNull(creator.headline, creator.school)
                    .joinToString(" • ")
                showScreen(R.layout.activity_interview_dispatch)
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "Không thể kết nối máy chủ để tải Creator.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupInterviewSchedulePickers() {
        val dateField = findViewById<EditText>(R.id.etInterviewDate) ?: return
        val timeField = findViewById<EditText>(R.id.etInterviewTime) ?: return
        val dateFormatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())
        val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

        val today = java.time.LocalDate.now()
        val nowTime = java.time.LocalTime.now()
        val defaultTime = if (nowTime.hour < 23) {
            java.time.LocalTime.of(nowTime.hour + 1, 0)
        } else {
            java.time.LocalTime.of(23, 59)
        }

        if (dateField.text.isNullOrBlank()) {
            dateField.setText(today.format(dateFormatter))
        }
        if (timeField.text.isNullOrBlank()) {
            timeField.setText(defaultTime.format(timeFormatter))
        }
        validateInterviewScheduleWarning()

        dateField.setOnClickListener {
            val current = try {
                java.time.LocalDate.parse(dateField.text.toString().trim(), dateFormatter)
            } catch (_: Exception) {
                java.time.LocalDate.now()
            }
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    val picked = java.time.LocalDate.of(year, month + 1, dayOfMonth)
                    dateField.setText(picked.format(dateFormatter))
                    validateInterviewScheduleWarning()
                },
                current.year,
                current.monthValue - 1,
                current.dayOfMonth
            ).apply {
                datePicker.minDate = System.currentTimeMillis() - 1_000L
            }.show()
        }

        timeField.setOnClickListener {
            val current = try {
                java.time.LocalTime.parse(timeField.text.toString().trim(), timeFormatter)
            } catch (_: Exception) {
                defaultTime
            }
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    val picked = java.time.LocalTime.of(hourOfDay, minute)
                    timeField.setText(picked.format(timeFormatter))
                    validateInterviewScheduleWarning()
                },
                current.hour,
                current.minute,
                true
            ).show()
        }
    }

    private fun validateInterviewScheduleWarning(): java.time.LocalDateTime? {
        val dateField = findViewById<EditText>(R.id.etInterviewDate)
        val timeField = findViewById<EditText>(R.id.etInterviewTime)
        val warningView = findViewById<TextView>(R.id.tvScheduleWarning)
        val dateText = dateField?.text?.toString()?.trim().orEmpty()
        val timeText = timeField?.text?.toString()?.trim().orEmpty()

        fun showWarning(msg: String) {
            warningView?.apply {
                text = msg
                visibility = View.VISIBLE
            }
        }

        if (dateText.isEmpty() || timeText.isEmpty()) {
            showWarning("⚠ Vui lòng chọn đầy đủ ngày và giờ phỏng vấn.")
            return null
        }

        val dateFormatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())
        val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val scheduledDateTime = try {
            val date = java.time.LocalDate.parse(dateText, dateFormatter)
            val time = java.time.LocalTime.parse(timeText, timeFormatter)
            java.time.LocalDateTime.of(date, time)
        } catch (_: Exception) {
            showWarning("⚠ Định dạng ngày (dd/MM/yyyy) hoặc giờ (HH:mm) chưa hợp lệ.")
            return null
        }

        if (scheduledDateTime.isBefore(java.time.LocalDateTime.now())) {
            showWarning("⚠ Thời gian phỏng vấn không thể ở trong quá khứ. Vui lòng chọn lại!")
            return null
        }

        warningView?.visibility = View.GONE
        return scheduledDateTime
    }

    private fun sendInterviewInvitation() {
        val recruiterId = currentUserId
        val creatorId = selectedInterviewCreatorId
        if (recruiterId == null || creatorId == null) {
            Toast.makeText(this, "Không xác định được tài khoản Recruiter hoặc Creator.", Toast.LENGTH_LONG).show()
            return
        }
        val selectedProject = selectedApiProject
        if (selectedProject != null && selectedProject.creatorId != creatorId) {
            Toast.makeText(this, "Người nhận lời mời phải là tác giả của dự án đã chọn.", Toast.LENGTH_LONG).show()
            return
        }
        val dateText = findViewById<EditText>(R.id.etInterviewDate).text.toString().trim()
        val timeText = findViewById<EditText>(R.id.etInterviewTime).text.toString().trim()
        val scheduledDateTime = validateInterviewScheduleWarning()
        if (scheduledDateTime == null) {
            Toast.makeText(this, "Vui lòng chọn ngày và giờ phỏng vấn hợp lệ (từ hiện tại trở đi).", Toast.LENGTH_LONG).show()
            return
        }
        val scheduledAt = scheduledDateTime.toString()
        val sendButton = findViewById<Button>(R.id.btnSendInterview)
        sendButton.isEnabled = false
        lifecycleScope.launch {
            try {
                val request = CreateInterviewRequest(
                    recruiterId = recruiterId,
                    creatorId = creatorId,
                    projectId = selectedProject?.projectId,
                    scheduledAt = scheduledAt,
                    location = findViewById<EditText>(R.id.etLocation).text.toString().trim().ifEmpty { null },
                    salaryOffer = findViewById<EditText>(R.id.etSalaryOffer).text.toString().trim().ifEmpty { null },
                    note = findViewById<EditText>(R.id.etInviteNote).text.toString().trim().ifEmpty { null }
                )
                val response = DevSpotApiClient.service.createInterview(
                    request
                )
                if (response.isSuccessful) {
                    selectedInterviewId = response.body()?.invitationId
                    val creatorName = selectedInterviewCreatorName ?: selectedDemoCreator.name
                    val projectTitle = selectedApiProject
                        ?.takeIf { it.creatorId == creatorId }
                        ?.title
                        ?: demoProjects.firstOrNull { it.creatorId == selectedDemoCreator.id }?.title
                        ?: "Cơ hội phù hợp"
                    val autoMessage = buildString {
                        append("Xin chào $creatorName, chúng tôi đã gửi lời mời phỏng vấn cho bạn về dự án \"$projectTitle\"")
                        append(" vào lúc $timeText ngày $dateText")
                        if (!request.location.isNullOrBlank()) {
                            append(" tại ${request.location}")
                        }
                        append(". Mong bạn kiểm tra và trả lời sớm nhé!")
                    }
                    try {
                        DevSpotApiClient.service.sendMessage(
                            SendMessageRequest(
                                senderId = recruiterId,
                                receiverId = creatorId,
                                content = autoMessage
                            )
                        )
                    } catch (_: Exception) {
                    }
                    refreshNotificationBadge()
                    Toast.makeText(this@MainActivity, "Đã gửi lời mời phỏng vấn.", Toast.LENGTH_LONG).show()
                    showScreen(R.layout.activity_interview_success)
                    val creatorDetails = selectedInterviewCreatorDescription
                        ?: "${selectedDemoCreator.headline} • ${selectedDemoCreator.school}"
                    findViewById<TextView>(R.id.tvCandidateInfo)?.text =
                        listOf(creatorName, creatorDetails).filter { it.isNotBlank() }.joinToString(" • ")
                    findViewById<TextView>(R.id.tvRole)?.text = "Dự án: $projectTitle"
                    findViewById<TextView>(R.id.tvInterviewTime)?.text =
                        "🕒 Thời gian: $timeText • $dateText"
                    findViewById<TextView>(R.id.tvLocation)?.text =
                        "📍 Địa điểm: ${request.location ?: "Chưa cung cấp"}"
                    findViewById<TextView>(R.id.tvSalary)?.text =
                        "💰 Đề xuất: ${request.salaryOffer ?: "Chưa có"}"
                } else {
                    Toast.makeText(this@MainActivity, "Không gửi được lời mời (HTTP ${response.code()}).", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "Không kết nối được máy chủ. Lời mời chưa được gửi.", Toast.LENGTH_LONG).show()
            } finally {
                sendButton.isEnabled = true
            }
        }
    }

    private fun updateRoleSelection() {
        val selectedRole = registrationRecruiterMode
        val creatorSelected = selectedRole == false
        val recruiterSelected = selectedRole == true
        styleRoleCard(R.id.cardCreator, creatorSelected)
        styleRoleCard(R.id.cardRecruiter, recruiterSelected)
        findViewById<ImageView>(R.id.ivRoleCreator)?.imageTintList =
            ContextCompat.getColorStateList(this, if (creatorSelected) R.color.neon_green else R.color.text_sub)
        findViewById<ImageView>(R.id.ivRoleRecruiter)?.imageTintList =
            ContextCompat.getColorStateList(this, if (recruiterSelected) R.color.neon_green else R.color.text_sub)
        findViewById<ImageView>(R.id.ivRoleCreatorCheck)?.visibility =
            if (creatorSelected) View.VISIBLE else View.INVISIBLE
        findViewById<ImageView>(R.id.ivRoleRecruiterCheck)?.visibility =
            if (recruiterSelected) View.VISIBLE else View.INVISIBLE
        findViewById<ImageView>(R.id.ivRoleCreatorCheck)?.imageTintList =
            ContextCompat.getColorStateList(this, R.color.neon_green)
        findViewById<ImageView>(R.id.ivRoleRecruiterCheck)?.imageTintList =
            ContextCompat.getColorStateList(this, R.color.neon_green)
        findViewById<TextView>(R.id.tvRoleCreatorTitle)?.setTextColor(
            ContextCompat.getColor(this, if (creatorSelected) R.color.neon_green else R.color.text_main)
        )
        findViewById<TextView>(R.id.tvRoleRecruiterTitle)?.setTextColor(
            ContextCompat.getColor(this, if (recruiterSelected) R.color.neon_green else R.color.text_main)
        )
        findViewById<TextView>(R.id.tvRoleCreatorSubtitle)?.setTextColor(
            ContextCompat.getColor(this, if (creatorSelected) R.color.neon_green else R.color.text_sub)
        )
        findViewById<TextView>(R.id.tvRoleRecruiterSubtitle)?.setTextColor(
            ContextCompat.getColor(this, if (recruiterSelected) R.color.neon_green else R.color.text_sub)
        )
        findViewById<TextView>(R.id.tvRoleCreatorFeatures)?.setTextColor(
            ContextCompat.getColor(this, if (creatorSelected) R.color.neon_green else R.color.text_sub)
        )
        findViewById<TextView>(R.id.tvRoleRecruiterFeatures)?.setTextColor(
            ContextCompat.getColor(this, if (recruiterSelected) R.color.neon_green else R.color.text_sub)
        )
        findViewById<Button>(R.id.btnContinue)?.apply {
            isEnabled = selectedRole != null
            text = when (selectedRole) {
                true -> "Tiếp tục với Recruiter →"
                false -> "Tiếp tục với Creator →"
                null -> "Chọn một vai trò để tiếp tục"
            }
            backgroundTintList = ContextCompat.getColorStateList(
                this@MainActivity,
                if (selectedRole == null) R.color.text_sub else R.color.neon_green
            )
            setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (selectedRole == null) R.color.text_main else R.color.bg_dark
                )
            )
        }
        findViewById<TextView>(R.id.tvRoleSelectionFeedback)?.apply {
            if (selectedRole == null) {
                text = "Chọn một vai trò để bật nút tiếp tục."
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun styleRoleCard(cardId: Int, selected: Boolean) {
        val density = resources.displayMetrics.density
        findViewById<View>(cardId)?.apply {
            isSelected = selected
            background = GradientDrawable().apply {
                setColor(
                    if (selected) android.graphics.Color.parseColor("#1C2A20")
                    else ContextCompat.getColor(this@MainActivity, R.color.bg_panel)
                )
                cornerRadius = 12f * density
                setStroke(
                    ((if (selected) 2 else 1) * density).toInt(),
                    ContextCompat.getColor(
                        this@MainActivity,
                        if (selected) R.color.neon_green else R.color.text_sub
                    )
                )
            }
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
    }

    private fun openRegistrationRoleSelection() {
        registrationRecruiterMode = null
        showScreen(R.layout.activity_role_selection)
    }

    private fun registerAccount(request: RegisterRequest, button: Button, feedback: TextView) {
        feedback.visibility = View.GONE
        button.isEnabled = false
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.register(request)
                if (response.isSuccessful) {
                    val account = response.body()
                    if (account == null) {
                        feedback.text = "Máy chủ trả về dữ liệu tài khoản không hợp lệ."
                        feedback.visibility = View.VISIBLE
                        return@launch
                    }
                    val role = account.role
                    val email = account.email.trim().lowercase()
                    if (role != request.role) {
                        feedback.text = "Vai trò máy chủ trả về không khớp với vai trò đã đăng ký."
                        feedback.visibility = View.VISIBLE
                        return@launch
                    }
                    recruiterMode = role.equals("Recruiter", ignoreCase = true)
                    currentUserEmail = email
                    currentUserId = account.userId
                    isAuthenticated = true
                    saveAuthSession()

                    val newProfile = UserProfile(
                        email = email,
                        fullName = account.fullName.ifEmpty { request.fullName.ifEmpty { "Người dùng mới" } },
                        role = role,
                        universityOrCompany = if (recruiterMode) (request.companyName ?: "Doanh nghiệp mới") else "Chưa cập nhật trường học",
                        majorOrIndustry = if (recruiterMode) "Doanh nghiệp công nghệ" else "Sinh viên / Developer",
                        bio = "Hồ sơ mới tạo. Mời bạn nhập và cập nhật thông tin cá nhân!",
                        githubUrl = request.githubUrl ?: "",
                        portfolioUrl = "",
                        sysId = "DEV-${(1000..9999).random()}"
                    )
                    saveUserProfile(newProfile)
                    restoreManualLocation()

                    Toast.makeText(this@MainActivity, "Tạo tài khoản thành công! Mời bạn nhập thông tin hồ sơ mới.", Toast.LENGTH_LONG).show()
                    showScreen(R.layout.fragment_edit_profile)
                } else {
                    feedback.text = when (response.code()) {
                        400 -> "Thông tin đăng ký chưa hợp lệ. Hãy kiểm tra lại các trường."
                        404 -> "Không tìm thấy API (HTTP 404). Vui lòng kiểm tra Backend (dotnet run) đã khởi chạy chưa."
                        409 -> "Email đã được sử dụng hoặc thông tin công ty bị trùng."
                        503 -> "API không kết nối được SQL Server. Hãy kiểm tra kết nối CSDL."
                        else -> "Đăng ký thất bại (HTTP ${response.code()})."
                    }
                    feedback.visibility = View.VISIBLE
                }
            } catch (_: Exception) {
                feedback.text = "Không thể kết nối API. Tài khoản chưa được tạo; hãy kiểm tra mạng và thử lại."
                feedback.visibility = View.VISIBLE
            } finally {
                button.isEnabled = true
            }
        }
    }

    private fun bindLocationPrivacySettings() {
        val preferences = getSharedPreferences("devspot_location_privacy", MODE_PRIVATE)
        val savedMode = preferences.getString("privacy:${currentUserEmail ?: "guest"}", "Area")
        selectedPrivacyRadioId = when (savedMode) {
            "Exact" -> R.id.rbPrecise
            "Hidden" -> R.id.rbStealth
            else -> R.id.rbCampus
        }
        updatePrivacyRadioSelection()

        listOf(
            R.id.rbPrecise to R.id.optionPrecise,
            R.id.rbCampus to R.id.optionCampus,
            R.id.rbStealth to R.id.optionStealth
        ).forEach { (radioId, optionId) ->
            findViewById<RadioButton>(radioId)?.setOnClickListener {
                togglePrivacyRadioSelection(radioId)
            }
            findViewById<View>(optionId)?.setOnClickListener {
                togglePrivacyRadioSelection(radioId)
            }
        }
        updateLocationVerificationStatus(
            lastVerifiedLocation,
            if (lastVerifiedLocation == null) "Chưa xác minh vị trí hiện tại." else null
        )
    }

    private fun togglePrivacyRadioSelection(radioId: Int) {
        selectedPrivacyRadioId = if (selectedPrivacyRadioId == radioId) null else radioId
        updatePrivacyRadioSelection()
    }

    private fun updatePrivacyRadioSelection() {
        findViewById<RadioButton>(R.id.rbPrecise)?.isChecked = selectedPrivacyRadioId == R.id.rbPrecise
        findViewById<RadioButton>(R.id.rbCampus)?.isChecked = selectedPrivacyRadioId == R.id.rbCampus
        findViewById<RadioButton>(R.id.rbStealth)?.isChecked = selectedPrivacyRadioId == R.id.rbStealth
        findViewById<TextView>(R.id.tvLocationPrivacyFeedback)?.apply {
            text = if (selectedPrivacyRadioId == null) {
                "Không có lựa chọn được đánh dấu; khi áp dụng, vị trí sẽ được ẩn."
            } else {
                val mode = when (selectedPrivacyRadioId) {
                    R.id.rbPrecise -> "Exact"
                    R.id.rbStealth -> "Hidden"
                    else -> "Area"
                }
                "Đang chọn chế độ ${privacyLabel(mode)}."
            }
            visibility = View.VISIBLE
        }
    }

    private fun privacyLabel(mode: String): String = when (mode) {
        "Exact" -> "chính xác"
        "Hidden" -> "ẩn vị trí"
        else -> "khu vực"
    }

    private fun selectedLocationPrivacy(): String =
        getSharedPreferences("devspot_location_privacy", MODE_PRIVATE)
            .getString("privacy:${currentUserEmail ?: "guest"}", "Area")
            ?: "Area"

    private fun updateLocationVerificationStatus(location: Location?, message: String? = null) {
        val currentRegion = findViewById<TextView>(R.id.tvCurrentRegion)
        val verificationStatus = findViewById<TextView>(R.id.tvLocationVerificationStatus)
        val homeStatus = findViewById<TextView>(R.id.tvLocationStatus)
        if (location != null) {
            val source = if (isManualLocation) "Vị trí tùy chỉnh" else "Đã xác minh vị trí mới"
            currentRegion?.text = String.format(
                Locale.US,
                "%.5f, %.5f",
                location.latitude,
                location.longitude
            )
            verificationStatus?.text = String.format(
                Locale.US,
                "$source (độ chính xác khoảng %.0f m). Nhấn giữ bản đồ để điều chỉnh.",
                location.accuracy
            )
            homeStatus?.text = String.format(
                Locale.US,
                if (isManualLocation) "Vị trí tùy chỉnh • chạm để thay đổi"
                else "Vị trí hiện tại • ±%.0f m • chạm để cập nhật",
                location.accuracy
            )
        } else {
            currentRegion?.text = "Chưa xác minh vị trí hiện tại"
            verificationStatus?.text = message ?: "Chạm nút bên dưới để lấy vị trí mới từ thiết bị."
            homeStatus?.text = message ?: "Chạm để xác minh vị trí hiện tại"
        }
    }

    private fun showLocationOptions() {
        AlertDialog.Builder(this)
            .setTitle("Vị trí trên Radar")
            .setItems(arrayOf("Dùng GPS hiện tại", "Nhập tọa độ thủ công", "Mở cài đặt vị trí")) { _, choice ->
                when (choice) {
                    0 -> verifyCurrentLocation()
                    1 -> adjustLocationManually()
                    2 -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
            }
            .show()
    }

    private fun adjustLocationManually() {
        val density = resources.displayMetrics.density
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), 0)
        }
        val latitude = EditText(this).apply {
            hint = "Vĩ độ (-90 đến 90)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                InputType.TYPE_NUMBER_FLAG_SIGNED
            lastVerifiedLocation?.let { setText(it.latitude.toString()) }
        }
        val longitude = EditText(this).apply {
            hint = "Kinh độ (-180 đến 180)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                InputType.TYPE_NUMBER_FLAG_SIGNED
            lastVerifiedLocation?.let { setText(it.longitude.toString()) }
        }
        fields.addView(latitude)
        fields.addView(longitude)
        AlertDialog.Builder(this)
            .setTitle("Nhập vị trí tùy chỉnh")
            .setView(fields)
            .setPositiveButton("Lưu vị trí") { _, _ ->
                val lat = latitude.text.toString().toDoubleOrNull()
                val lon = longitude.text.toString().toDoubleOrNull()
                if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    Toast.makeText(this, "Tọa độ không hợp lệ.", Toast.LENGTH_LONG).show()
                } else {
                    setManualLocation(lat, lon)
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun setManualLocation(latitude: Double, longitude: Double) {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        cancelPendingLocationRequest()
        isManualLocation = true
        lastVerifiedLocation = Location(LocationManager.GPS_PROVIDER).apply {
            this.latitude = latitude
            this.longitude = longitude
            accuracy = 0f
            time = System.currentTimeMillis()
        }
        lastVerifiedAtElapsedMs = SystemClock.elapsedRealtime()
        getSharedPreferences(LOCATION_PREFERENCES, MODE_PRIVATE).edit()
            .putString(manualLocationKey(), "$latitude,$longitude")
            .apply()
        updateLocationVerificationStatus(lastVerifiedLocation)
        setupMap()
    }

    private fun restoreManualLocation() {
        if (hasLocationPermission()) {
            isManualLocation = false
            return
        }
        val saved = getSharedPreferences(LOCATION_PREFERENCES, MODE_PRIVATE)
            .getString(manualLocationKey(), null)
            ?: return
        val coordinates = saved.split(',')
        val latitude = coordinates.getOrNull(0)?.toDoubleOrNull() ?: return
        val longitude = coordinates.getOrNull(1)?.toDoubleOrNull() ?: return
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        isManualLocation = true
        lastVerifiedLocation = Location(LocationManager.GPS_PROVIDER).apply {
            this.latitude = latitude
            this.longitude = longitude
            accuracy = 0f
        }
        lastVerifiedAtElapsedMs = SystemClock.elapsedRealtime()
    }

    private fun manualLocationKey(): String = "manual:${currentUserId ?: "guest"}"

    private fun isLocationRequestActive(): Boolean =
        activeLocationCancellations.isNotEmpty() || activeLocationListener != null

    private fun cancelPendingLocationRequest() {
        locationRequestId++
        mainHandler.removeCallbacksAndMessages(LOCATION_TIMEOUT_TOKEN)
        if (activeLocationCancellations.isNotEmpty()) {
            activeLocationCancellations.forEach { signal ->
                try {
                    signal.cancel()
                } catch (_: Exception) {
                }
            }
            activeLocationCancellations.clear()
        }
        activeLocationListener?.let { listener ->
            removeLegacyLocationUpdates(listener)
            activeLocationListener = null
        }
    }

    private fun applyVerifiedLocation(location: Location, fromCache: Boolean = false) {
        isManualLocation = false
        lastVerifiedLocation = location
        lastVerifiedAtElapsedMs = SystemClock.elapsedRealtime()
        getSharedPreferences(LOCATION_PREFERENCES, MODE_PRIVATE).edit()
            .remove(manualLocationKey())
            .apply()
        updateLocationVerificationStatus(location)
        finishProjectPinLocationSelection(location)
        setupMap()
        if (fromCache) {
            Toast.makeText(this, "Đã cập nhật vị trí gần nhất của thiết bị", Toast.LENGTH_SHORT).show()
        }
    }

    private fun verifyCurrentLocation() {
        cancelPendingLocationRequest()
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            locationVerificationPending = true
            locationPermissionRequested = false
            requestLocationPermissionIfNeeded()
            return
        }

        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val locationEnabled = try {
            LocationManagerCompat.isLocationEnabled(manager)
        } catch (_: Exception) {
            true
        }
        val candidateProviders = try {
            val enabledProviders = manager.getProviders(true)
            buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    LocationManager.FUSED_PROVIDER in enabledProviders
                ) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (hasFine && LocationManager.GPS_PROVIDER in enabledProviders) {
                    add(LocationManager.GPS_PROVIDER)
                }
                if (LocationManager.NETWORK_PROVIDER in enabledProviders) {
                    add(LocationManager.NETWORK_PROVIDER)
                }
            }.distinct()
        } catch (_: SecurityException) {
            emptyList()
        }
        if (!locationEnabled || candidateProviders.isEmpty()) {
            updateLocationVerificationStatus(null, "Không thể xác định vị trí GPS. Nhập tọa độ hoặc bật dịch vụ vị trí.")
            finishProjectPinLocationSelection(
                null,
                "Không thể xác định vị trí GPS. Bật dịch vụ vị trí hoặc chọn điểm trên bản đồ."
            )
            AlertDialog.Builder(this)
                .setTitle("Vị trí đang tắt / Không khả dụng")
                .setMessage("Bật dịch vụ vị trí hoặc tự chọn vị trí. Ứng dụng không tự thay bằng tọa độ Đà Nẵng.")
                .setPositiveButton("Thử lại") { _, _ -> verifyCurrentLocation() }
                .setNeutralButton("Nhập tọa độ") { _, _ -> adjustLocationManually() }
                .setNegativeButton("Cài đặt GPS") { _, _ ->
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
                .show()
            return
        }

        updateLocationVerificationStatus(null, "Đang lấy vị trí mới từ thiết bị…")
        val requestId = ++locationRequestId
        val fallbackCached = lastKnownLocation()
        val timeoutMs = if (fallbackCached != null) 8_000L else 15_000L

        fun handleResolved(location: Location) {
            if (requestId != locationRequestId) return
            cancelPendingLocationRequest()
            applyVerifiedLocation(location)
        }

        fun handleFailure(isTimeout: Boolean) {
            if (requestId != locationRequestId) return
            cancelPendingLocationRequest()
            val cached = lastKnownLocation() ?: fallbackCached
            if (cached != null) {
                applyVerifiedLocation(cached, fromCache = true)
                return
            }
            val message = if (isTimeout) {
                "Lấy vị trí quá thời gian. Hãy thử lại hoặc nhập tọa độ."
            } else {
                "Không nhận được vị trí GPS. Hãy thử lại hoặc chọn tọa độ thủ công."
            }
            val pinMessage = if (isTimeout) {
                "Lấy vị trí quá thời gian. Hãy thử lại hoặc chọn điểm trên bản đồ."
            } else {
                "Không nhận được GPS. Hãy thử lại hoặc chọn điểm trên bản đồ."
            }
            updateLocationVerificationStatus(null, message)
            finishProjectPinLocationSelection(null, pinMessage)
            if (!isTimeout && !isFinishing) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Không tìm thấy vị trí GPS")
                    .setMessage("Thử lấy vị trí lần nữa hoặc tự nhập tọa độ; không dùng vị trí giả định.")
                    .setPositiveButton("Nhập tọa độ") { _, _ -> adjustLocationManually() }
                    .setNegativeButton("Thử lại") { _, _ -> verifyCurrentLocation() }
                    .show()
            }
        }

        mainHandler.postAtTime(
            { handleFailure(isTimeout = true) },
            LOCATION_TIMEOUT_TOKEN,
            SystemClock.uptimeMillis() + timeoutMs
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var remainingProviders = 0
            for (provider in candidateProviders) {
                val cancellation = CancellationSignal()
                try {
                    activeLocationCancellations.add(cancellation)
                    remainingProviders++
                    manager.getCurrentLocation(provider, cancellation, mainExecutor) { location ->
                        if (requestId != locationRequestId) return@getCurrentLocation
                        if (location != null && isValidLocationCoordinate(location)) {
                            handleResolved(location)
                        } else {
                            remainingProviders--
                            if (remainingProviders <= 0) {
                                handleFailure(isTimeout = false)
                            }
                        }
                    }
                } catch (_: SecurityException) {
                    activeLocationCancellations.remove(cancellation)
                    remainingProviders--
                } catch (_: IllegalArgumentException) {
                    activeLocationCancellations.remove(cancellation)
                    remainingProviders--
                }
            }
            if (remainingProviders <= 0) {
                handleFailure(isTimeout = false)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (isValidLocationCoordinate(location)) {
                        handleResolved(location)
                    }
                }
            }
            activeLocationListener = listener
            var registeredAny = false
            for (provider in candidateProviders) {
                try {
                    manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    registeredAny = true
                } catch (_: SecurityException) {
                } catch (_: IllegalArgumentException) {
                }
            }
            if (!registeredAny) {
                handleFailure(isTimeout = false)
            }
        }
    }

    private fun removeLegacyLocationUpdates(listener: LocationListener) {
        try {
            (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(listener)
        } catch (_: SecurityException) {
            updateLocationVerificationStatus(null, "Quyền vị trí đã bị thu hồi.")
        }
    }

    private fun showUiState(title: String, message: String, action: String) {
        showScreen(R.layout.activity_ui_state)
        findViewById<TextView>(R.id.tvStateTitle).text = title
        findViewById<TextView>(R.id.tvStateMessage).text = message
        findViewById<Button>(R.id.btnStateAction).text = action
    }

    private fun toggleButton(id: Int, initialText: String, selectedText: String) {
        val button = findViewById<Button>(id) ?: return
        val selected = button.tag == true
        button.tag = !selected
        button.text = if (selected) initialText else selectedText
    }

    private fun toggleBookmark() {
        val bookmark = findViewById<ImageView>(R.id.btnBookmark) ?: return
        val projectTitle = findViewById<TextView>(R.id.tvProjectTitle)?.text?.toString()
            ?.takeIf { it.isNotBlank() } ?: return
        val savedIds = getSavedIds(SAVED_PROJECTS_KEY).toMutableSet()
        val wasSaved = projectTitle in savedIds
        if (wasSaved) savedIds.remove(projectTitle) else savedIds.add(projectTitle)
        if (!saveIds(SAVED_PROJECTS_KEY, savedIds)) return
        bookmark.tag = !wasSaved
        bookmark.imageTintList = ContextCompat.getColorStateList(
            this,
            if (wasSaved) R.color.text_sub else R.color.neon_green
        )
        Toast.makeText(
            this,
            if (wasSaved) "Đã bỏ lưu dự án trên thiết bị." else "Đã lưu dự án trên thiết bị.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateProjectBookmarkButton() {
        val projectTitle = findViewById<TextView>(R.id.tvProjectTitle)?.text?.toString() ?: return
        val isSaved = projectTitle in getSavedIds(SAVED_PROJECTS_KEY)
        findViewById<ImageView>(R.id.btnBookmark)?.apply {
            tag = isSaved
            imageTintList = ContextCompat.getColorStateList(
                this@MainActivity,
                if (isSaved) R.color.neon_green else R.color.text_sub
            )
        }
    }

    private fun toggleSavedCreator() {
        val savedIds = getSavedIds(SAVED_CREATORS_KEY).toMutableSet()
        val creatorId = selectedDemoCreator.id
        val wasSaved = creatorId in savedIds
        if (wasSaved) savedIds.remove(creatorId) else savedIds.add(creatorId)
        if (!saveIds(SAVED_CREATORS_KEY, savedIds)) return
        updatePublicCreatorSaveButton()
        Toast.makeText(
            this,
            if (wasSaved) "Đã bỏ lưu hồ sơ ${selectedDemoCreator.name} trên thiết bị."
            else "Đã lưu hồ sơ ${selectedDemoCreator.name} trên thiết bị.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updatePublicCreatorSaveButton() {
        val isSaved = selectedDemoCreator.id in getSavedIds(SAVED_CREATORS_KEY)
        findViewById<Button>(R.id.btnSavePublicCreator)?.apply {
            text = if (isSaved) "✓ ĐÃ LƯU HỒ SƠ CREATOR" else "☆ LƯU HỒ SƠ CREATOR"
            backgroundTintList = ContextCompat.getColorStateList(
                this@MainActivity,
                if (isSaved) R.color.neon_green else R.color.bg_panel
            )
            setTextColor(
                ContextCompat.getColor(this@MainActivity, if (isSaved) R.color.bg_dark else R.color.text_main)
            )
        }
    }

    private fun toggleCreatorConnection() {
        val connectedIds = getSavedIds(SAVED_CONNECTIONS_KEY).toMutableSet()
        val creatorId = selectedDemoCreator.id
        val wasConnected = creatorId in connectedIds
        if (wasConnected) connectedIds.remove(creatorId) else connectedIds.add(creatorId)
        if (!saveIds(SAVED_CONNECTIONS_KEY, connectedIds)) return
        updateCreatorConnectionButton()
        Toast.makeText(
            this,
            if (wasConnected) "Đã hủy kết nối với ${selectedDemoCreator.name}."
            else "Đã gửi lời mời kết bạn tới ${selectedDemoCreator.name}.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateCreatorConnectionButton() {
        val isConnected = selectedDemoCreator.id in getSavedIds(SAVED_CONNECTIONS_KEY)
        findViewById<Button>(R.id.btnFollowPublicCreator)?.apply {
            tag = isConnected
            text = if (isConnected) "✓ ĐÃ KẾT BẠN" else "＋ KẾT BẠN"
        }
    }

    private fun getSavedIds(key: String): Set<String> {
        val email = currentUserEmail ?: return emptySet()
        return getSharedPreferences(SAVED_ITEMS_PREFERENCES, MODE_PRIVATE)
            .getStringSet("$key:$email", emptySet())
            .orEmpty()
            .toSet()
    }

    private fun saveIds(key: String, ids: Set<String>): Boolean {
        val email = currentUserEmail
        if (email == null) {
            Toast.makeText(this, "Vui lòng đăng nhập để lưu mục này.", Toast.LENGTH_SHORT).show()
            return false
        }
        getSharedPreferences(SAVED_ITEMS_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putStringSet("$key:$email", ids.toSet())
            .apply()
        return true
    }

    private fun openHome() {
        navigationHistory.clear()
        showScreen(homeLayout(), addToHistory = false)
    }

    private fun openTab(layout: Int) {
        navigationHistory.clear()
        showScreen(layout, addToHistory = false)
    }

    private fun homeLayout(): Int =
        if (recruiterMode) R.layout.fragment_recruiter_home else R.layout.fragment_creator_home

    private fun updateNavigationSelection(layout: Int) {
        findViewById<TextView>(R.id.tvNavMap)?.text = "RADAR"
        findViewById<TextView>(R.id.tvNavClusters)?.text =
            if (recruiterMode) "CREATOR" else "KHÁM PHÁ"
        findViewById<TextView>(R.id.tvNavSignal)?.text = "TIN BÁO"
        findViewById<TextView>(R.id.tvNavProfile)?.text =
            if (recruiterMode) "CÔNG TY" else "HỒ SƠ"
        val selected = when (layout) {
            R.layout.fragment_creator_home,
            R.layout.fragment_recruiter_home,
            R.layout.fragment_drop_project_pin -> R.id.navMap
            R.layout.fragment_cluster_nodes -> R.id.navClusters
            R.layout.fragment_signal_stream -> R.id.navSignal
            R.layout.fragment_saved_bookmarks -> R.id.navSaved
            R.layout.fragment_inbox, R.layout.activity_chat_detail -> R.id.navMessages
            R.layout.fragment_creator_profile,
            R.layout.activity_company_profile,
            R.layout.fragment_system_settings,
            R.layout.fragment_geo_privacy -> R.id.navProfile
            else -> null
        }
        listOf(
            R.id.navMap,
            R.id.navClusters,
            R.id.navSignal,
            R.id.navSaved,
            R.id.navMessages,
            R.id.navProfile
        ).forEach { tabId ->
            setTabSelected(tabId, tabId == selected)
        }
    }

    private fun setTabSelected(tabId: Int, selected: Boolean) {
        val color = tabColor(selected)
        val tab = findViewById<ViewGroup>(tabId) ?: return
        tab.animate().alpha(if (selected) 1f else 0.62f).setDuration(200).start()
        for (index in 0 until tab.childCount) {
            when (val child = tab.getChildAt(index)) {
                is ImageView -> animateIconTint(child, tabColor(!selected), color, 220)
                is TextView -> child.setTextColor(color)
            }
        }
    }

    private fun tabColor(selected: Boolean): Int =
        ContextCompat.getColor(this, if (selected) R.color.neon_green else R.color.text_sub)

    private fun goBack() {
        if (navigationHistory.isNotEmpty()) {
            showScreen(navigationHistory.removeLast(), addToHistory = false)
        } else if (isAuthenticated) {
            showScreen(homeLayout(), addToHistory = false)
        } else {
            showScreen(R.layout.activity_login, addToHistory = false)
        }
    }

    private var lastClickTime = 0L

    private fun bind(id: Int, action: () -> Unit) {
        findViewById<View>(id)?.let { view ->
            view.setOnClickListener {
                val currentTime = android.os.SystemClock.elapsedRealtime()
                if (currentTime - lastClickTime < 350) return@setOnClickListener
                lastClickTime = currentTime

                view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).withEndAction {
                    view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start()
                }.start()
                action()
            }
        }
    }

    private fun animateIconTint(imageView: ImageView, fromColor: Int, toColor: Int, duration: Long = 200) {
        val animator = ValueAnimator.ofObject(ArgbEvaluator(), fromColor, toColor)
        animator.duration = duration
        animator.addUpdateListener { anim ->
            imageView.setColorFilter(anim.animatedValue as Int)
        }
        animator.start()
    }

    private fun animateIconPress(view: View) {
        view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).withEndAction {
            view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start()
        }.start()
    }

    private data class UserProfile(
        val email: String,
        val fullName: String,
        val role: String,
        val universityOrCompany: String,
        val majorOrIndustry: String,
        val bio: String,
        val githubUrl: String = "",
        val portfolioUrl: String = "",
        val sysId: String = ""
    )

    private fun loadUserProfile(email: String): UserProfile {
        val key = email.trim().lowercase()
        val prefs = getSharedPreferences("devspot_user_profiles", MODE_PRIVATE)
        if (prefs.contains("fullName_$key")) {
            return UserProfile(
                email = key,
                fullName = repairMojibake(prefs.getString("fullName_$key", "") ?: ""),
                role = prefs.getString("role_$key", if (recruiterMode) "Recruiter" else "Creator") ?: "",
                universityOrCompany = repairMojibake(prefs.getString("university_$key", "") ?: ""),
                majorOrIndustry = repairMojibake(prefs.getString("major_$key", "") ?: ""),
                bio = repairMojibake(prefs.getString("bio_$key", "") ?: ""),
                githubUrl = prefs.getString("github_$key", "") ?: "",
                portfolioUrl = prefs.getString("portfolio_$key", "") ?: "",
                sysId = prefs.getString("sysId_$key", "SYS-${Math.abs(key.hashCode()).toString().takeLast(4)}") ?: ""
            )
        }

        if (key == "quoc.le@devspot.demo" || key == "quoc@gmail.com" || key == "quocdev") {
            return UserProfile(
                email = key,
                fullName = "Lê Anh Quốc",
                role = "Creator",
                universityOrCompany = "ĐH Sư phạm Kỹ thuật Đà Nẵng (UD-UTE)",
                majorOrIndustry = "Công nghệ Thông tin • Khóa 2024-2028",
                bio = "Xây dựng hệ sinh thái ứng dụng vị trí cho sinh viên. Đang phát triển hệ thống Radar DevSpot...",
                githubUrl = "https://github.com/quocdev",
                portfolioUrl = "https://myportfolio.space/cv.pdf",
                sysId = "UTE-2026-DEV"
            )
        }

        if (key == "minh.tran@nexusai.demo") {
            return UserProfile(
                email = key,
                fullName = "Trần Minh",
                role = "Recruiter",
                universityOrCompany = "Nexus AI Labs Vietnam",
                majorOrIndustry = "🏢 Doanh nghiệp Công nghệ • Đà Nẵng",
                bio = "Phòng nghiên cứu và phát triển AI, IoT tại Đà Nẵng. Kết nối và phát triển nhân tài công nghệ trẻ. Khám phá các dự án nổi bật, cơ hội thực tập và vị trí đang tuyển quanh khu vực.",
                githubUrl = "",
                portfolioUrl = "",
                sysId = "NEXUS-RECRUITER"
            )
        }

        return UserProfile(
            email = key,
            fullName = if (key.isNotEmpty() && key.contains("@")) repairMojibake(key.substringBefore("@").replaceFirstChar { it.uppercase() }) else "Người dùng mới",
            role = if (recruiterMode) "Recruiter" else "Creator",
            universityOrCompany = if (recruiterMode) "Nexus AI Labs Vietnam" else "Chưa cập nhật trường học",
            majorOrIndustry = if (recruiterMode) "🏢 Doanh nghiệp Công nghệ • Đà Nẵng" else "Sinh viên / Developer",
            bio = if (recruiterMode) "Kết nối và phát triển nhân tài công nghệ trẻ." else "Hồ sơ mới tạo. Mời bạn bấm 'Chỉnh sửa hồ sơ' để hoàn thiện thông tin cá nhân!",
            githubUrl = "",
            portfolioUrl = "",
            sysId = "DEV-${(1000..9999).random()}"
        )
    }

    private fun repairMojibake(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val mojibakeMarkers = arrayOf("Ã", "Â", "áº", "á»", "Ä", "Æ", "Å", "ï¿½")
        if (mojibakeMarkers.none { value.contains(it) }) {
            return value
        }
        return try {
            val bytes = value.toByteArray(Charsets.ISO_8859_1)
            val decoded = String(bytes, Charsets.UTF_8)
            if (decoded.contains("\uFFFD") || decoded.length >= value.length) {
                try {
                    val bytes1252 = value.toByteArray(charset("Windows-1252"))
                    val decoded1252 = String(bytes1252, Charsets.UTF_8)
                    if (!decoded1252.contains("\uFFFD") && decoded1252.length < value.length) {
                        decoded1252
                    } else {
                        decoded
                    }
                } catch (_: Exception) {
                    decoded
                }
            } else {
                decoded
            }
        } catch (_: Exception) {
            value
        }
    }

    private fun saveUserProfile(profile: UserProfile) {
        val key = profile.email.trim().lowercase()
        if (key.isEmpty()) return
        getSharedPreferences("devspot_user_profiles", MODE_PRIVATE).edit().apply {
            putString("fullName_$key", profile.fullName)
            putString("role_$key", profile.role)
            putString("university_$key", profile.universityOrCompany)
            putString("major_$key", profile.majorOrIndustry)
            putString("bio_$key", profile.bio)
            putString("github_$key", profile.githubUrl)
            putString("portfolio_$key", profile.portfolioUrl)
            putString("sysId_$key", profile.sysId)
            apply()
        }
    }

    private fun updateProfileUI(layout: Int) {
        val email = currentUserEmail ?: "guest"
        val profile = loadUserProfile(email)

        when (layout) {
            R.layout.fragment_creator_profile -> {
                val cleanName = repairMojibake(profile.fullName)
                val cleanUniv = repairMojibake(profile.universityOrCompany)
                val cleanMajor = repairMojibake(profile.majorOrIndustry)
                val cleanBio = repairMojibake(profile.bio)

                findViewById<TextView>(R.id.tvProfileName)?.text = "$cleanName ✔"
                val emailHandle = if (email.contains("@")) email.substringBefore("@") else email
                findViewById<TextView>(R.id.tvRoleMajor)?.text = "@$emailHandle • $cleanMajor"
                findViewById<TextView>(R.id.tvUniversityTag)?.text = "🎓 $cleanUniv"
                findViewById<TextView>(R.id.tvBio)?.text = "\"$cleanBio\""
            }

            R.layout.fragment_edit_profile -> {
                val cleanName = repairMojibake(profile.fullName)
                val cleanUniv = repairMojibake(profile.universityOrCompany)
                val cleanMajor = repairMojibake(profile.majorOrIndustry)
                val cleanBio = repairMojibake(profile.bio)

                findViewById<TextView>(R.id.tvProfileName)?.text = cleanName
                findViewById<TextView>(R.id.tvSysId)?.text = "● SYS_ID: ${profile.sysId}"

                val etName = findViewById<EditText>(R.id.etFullName)
                val etUniv = findViewById<EditText>(R.id.etUniversity)
                val etMajor = findViewById<EditText>(R.id.etMajor)
                val etBio = findViewById<EditText>(R.id.etBio)
                val etGithub = findViewById<EditText>(R.id.etGithubUrl)
                val etPort = findViewById<EditText>(R.id.etPortfolioUrl)

                etName?.setText(cleanName)
                etUniv?.setText(cleanUniv)
                etMajor?.setText(cleanMajor)
                etBio?.setText(cleanBio)
                etGithub?.setText(profile.githubUrl)
                etPort?.setText(profile.portfolioUrl)

                bind(R.id.btnSaveProfile) {
                    val newName = etName?.text?.toString()?.trim() ?: ""
                    val newUniv = etUniv?.text?.toString()?.trim() ?: ""
                    val newMajor = etMajor?.text?.toString()?.trim() ?: ""
                    val newBio = etBio?.text?.toString()?.trim() ?: ""
                    val newGithub = etGithub?.text?.toString()?.trim() ?: ""
                    val newPortfolio = etPort?.text?.toString()?.trim() ?: ""

                    if (newName.isEmpty()) {
                        etName?.error = "Vui lòng nhập họ tên"
                        return@bind
                    }

                    val updated = profile.copy(
                        fullName = newName,
                        universityOrCompany = newUniv,
                        majorOrIndustry = newMajor,
                        bio = newBio,
                        githubUrl = newGithub,
                        portfolioUrl = newPortfolio
                    )
                    saveUserProfile(updated)
                    Toast.makeText(this, "Đã lưu thông tin hồ sơ mới thành công!", Toast.LENGTH_SHORT).show()
                    openHome()
                }
            }

            R.layout.activity_company_profile -> {
                val isRecruiter = recruiterMode || profile.role.equals("Recruiter", ignoreCase = true)
                val compName = if (isRecruiter && profile.universityOrCompany.isNotBlank() && !profile.universityOrCompany.contains("trường học")) {
                    profile.universityOrCompany
                } else {
                    "Nexus AI Labs Vietnam"
                }
                val compIndustry = if (isRecruiter && profile.majorOrIndustry.isNotBlank() && !profile.majorOrIndustry.contains("Sinh viên")) {
                    profile.majorOrIndustry
                } else {
                    "🏢 Doanh nghiệp Công nghệ • Đà Nẵng"
                }
                val compBio = if (isRecruiter && profile.bio.isNotBlank() && !profile.bio.contains("Hồ sơ mới")) {
                    profile.bio
                } else {
                    "Phòng nghiên cứu và phát triển AI, IoT tại Đà Nẵng. Kết nối và phát triển nhân tài công nghệ trẻ. Khám phá các dự án nổi bật, cơ hội thực tập và vị trí đang tuyển quanh khu vực."
                }
                val repName = if (profile.fullName.isNotBlank() && !profile.fullName.contains("Người dùng")) {
                    profile.fullName
                } else {
                    "Trần Minh"
                }

                findViewById<TextView>(R.id.tvCompanyName)?.text = repairMojibake(compName)
                findViewById<TextView>(R.id.tvCompanyIndustry)?.text = repairMojibake(compIndustry)
                findViewById<TextView>(R.id.tvCompanyRep)?.text = "👤 Đại diện tuyển dụng: ${repairMojibake(repName)} • Talent Partner"
                findViewById<TextView>(R.id.tvCompanyAddress)?.text = "📍 Địa chỉ: Khu Công Nghệ Cao, Đà Nẵng • Quy mô: 50-100 nhân sự"
                findViewById<TextView>(R.id.tvCompanyBio)?.text = repairMojibake(compBio)
                findViewById<TextView>(R.id.tvCompanyJobs)?.text = "• Android Developer Intern (Kotlin / Jetpack)\n• AI Research Engineer Intern (Python / PyTorch)\n• Backend Developer Fresher (ASP.NET Core / C#)"

                bind(R.id.btnEditCompany) {
                    showScreen(R.layout.fragment_edit_profile)
                }
                bind(R.id.btnCompanySettings) {
                    showScreen(R.layout.fragment_system_settings)
                }
            }
        }
    }

    private data class UiRow(val title: String, val subtitle: String, val key: String? = null)
    private data class InboxEntry(
        val key: String,
        val title: String,
        val subtitle: String,
        val kind: InboxKind,
        val partnerId: Int? = null,
        val unreadCount: Int = 0,
        val interview: InterviewDto? = null
    )
    private enum class InboxKind { MESSAGE, INTERVIEW, OFFER }
    private enum class InboxFilter { ALL, UNREAD, INTERVIEW, OFFER }
    private data class DemoCreator(
        val id: String,
        val name: String,
        val headline: String,
        val school: String,
        val bio: String,
        val skills: String
    )
    private data class DemoProject(
        val title: String,
        val creatorId: String,
        val description: String,
        val techStack: String
    )
    private sealed class DemoMapItem {
        abstract val title: String
        abstract val description: String

        data class Project(val project: DemoProject) : DemoMapItem() {
            override val title: String get() = project.title
            override val description: String get() = project.description
        }

        data class Creator(val creator: DemoCreator) : DemoMapItem() {
            override val title: String get() = creator.name
            override val description: String get() = "${creator.headline} • ${creator.skills}"
        }
    }
    private data class MapDemoPin(
        val item: DemoMapItem,
        val latitudeOffset: Double,
        val longitudeOffset: Double
    )

    private class UiRowsAdapter(
        private val context: Context,
        rows: List<UiRow>,
        private val onClick: (UiRow) -> Unit
    ) : RecyclerView.Adapter<UiRowsAdapter.RowHolder>() {
        private val rows = rows.toMutableList()

        class RowHolder(val label: TextView) : RecyclerView.ViewHolder(label)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowHolder {
            val density = parent.resources.displayMetrics.density
            val label = TextView(context).apply {
                setTextColor(ContextCompat.getColor(context, R.color.text_main))
                textSize = 14f
                setPadding((14 * density).toInt(), (14 * density).toInt(), (14 * density).toInt(), (14 * density).toInt())
                setBackgroundColor(ContextCompat.getColor(context, R.color.bg_panel))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * density).toInt()
                }
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
            }
            return RowHolder(label)
        }

        override fun onBindViewHolder(holder: RowHolder, position: Int) {
            val row = rows[position]
            val cleanTitle = (context as? MainActivity)?.repairMojibake(row.title) ?: row.title
            val cleanSubtitle = (context as? MainActivity)?.repairMojibake(row.subtitle) ?: row.subtitle
            holder.label.text = "$cleanTitle\n$cleanSubtitle"
            holder.label.setOnClickListener { onClick(row) }
        }

        override fun getItemCount(): Int = rows.size

        fun addRow(row: UiRow) {
            rows.add(row)
            notifyItemInserted(rows.lastIndex)
        }
    }

    private data class ChatBubbleItem(
        val senderName: String,
        val content: String,
        val isMine: Boolean
    )

    private class ChatMessagesAdapter(
        private val context: Context,
        initialMessages: List<ChatBubbleItem>
    ) : RecyclerView.Adapter<ChatMessagesAdapter.BubbleHolder>() {
        private val messages = initialMessages.toMutableList()

        class BubbleHolder(
            val rowContainer: LinearLayout,
            val bubbleContainer: LinearLayout,
            val senderLabel: TextView,
            val contentLabel: TextView
        ) : RecyclerView.ViewHolder(rowContainer)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BubbleHolder {
            val density = parent.resources.displayMetrics.density
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * density).toInt()
                }
            }
            val bubble = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    (14 * density).toInt(),
                    (10 * density).toInt(),
                    (14 * density).toInt(),
                    (10 * density).toInt()
                )
            }
            val sender = TextView(context).apply {
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val content = TextView(context).apply {
                textSize = 14f
                setTextColor(android.graphics.Color.WHITE)
                setPadding(0, (3 * density).toInt(), 0, 0)
            }
            bubble.addView(sender)
            bubble.addView(content)
            row.addView(bubble)
            return BubbleHolder(row, bubble, sender, content)
        }

        override fun onBindViewHolder(holder: BubbleHolder, position: Int) {
            val item = messages[position]
            val density = holder.rowContainer.resources.displayMetrics.density
            val sideInset = (64 * density).toInt()
            val cleanSender = (context as? MainActivity)?.repairMojibake(item.senderName) ?: item.senderName
            val cleanContent = (context as? MainActivity)?.repairMojibake(item.content) ?: item.content

            holder.rowContainer.gravity = if (item.isMine) Gravity.END else Gravity.START
            holder.bubbleContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (item.isMine) {
                    marginStart = sideInset
                    marginEnd = 0
                } else {
                    marginStart = 0
                    marginEnd = sideInset
                }
            }
            holder.bubbleContainer.background = GradientDrawable().apply {
                cornerRadius = 16f * density
                if (item.isMine) {
                    setColor(android.graphics.Color.parseColor("#123B26"))
                    setStroke((1 * density).toInt(), android.graphics.Color.parseColor("#00FF66"))
                } else {
                    setColor(android.graphics.Color.parseColor("#222230"))
                    setStroke((1 * density).toInt(), android.graphics.Color.parseColor("#3A3A4D"))
                }
            }
            holder.senderLabel.text = cleanSender
            holder.senderLabel.gravity = if (item.isMine) Gravity.END else Gravity.START
            holder.senderLabel.setTextColor(
                android.graphics.Color.parseColor(if (item.isMine) "#00FF66" else "#00F3FF")
            )
            holder.contentLabel.text = cleanContent
        }

        override fun getItemCount(): Int = messages.size

        fun addMessage(item: ChatBubbleItem) {
            messages.add(item)
            notifyItemInserted(messages.lastIndex)
        }

        fun replaceMessagesIfChanged(newMessages: List<ChatBubbleItem>): Boolean {
            if (messages == newMessages) return false
            messages.clear()
            messages.addAll(newMessages)
            notifyDataSetChanged()
            return true
        }
    }

    private fun openExternalUrl(rawUrl: String?, emptyMessage: String) {
        val cleaned = rawUrl?.trim().orEmpty()
        if (cleaned.isBlank()) {
            Toast.makeText(this, emptyMessage, Toast.LENGTH_SHORT).show()
            return
        }
        val normalized = if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned
        } else {
            "https://$cleaned"
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
        } catch (_: Exception) {
            Toast.makeText(this, "Không thể mở liên kết: $normalized", Toast.LENGTH_LONG).show()
        }
    }

    private fun currentProjectAuthorFollowKey(): String =
        selectedApiProject?.let { "creator:${it.creatorId}" } ?: "demo:${selectedDemoProject.creatorId}"

    private fun toggleProjectLike() {
        val key = currentProjectCommentKey()
        val liked = getSavedIds(LIKED_PROJECTS_KEY).toMutableSet()
        val wasLiked = key in liked
        if (wasLiked) liked.remove(key) else liked.add(key)
        if (!saveIds(LIKED_PROJECTS_KEY, liked)) return
        updateProjectSocialButtons()
        Toast.makeText(
            this,
            if (wasLiked) "Đã bỏ thích dự án." else "Đã thích dự án!",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun toggleProjectAuthorFollow() {
        val key = currentProjectAuthorFollowKey()
        val followed = getSavedIds(FOLLOWED_CREATORS_KEY).toMutableSet()
        val wasFollowed = key in followed
        if (wasFollowed) followed.remove(key) else followed.add(key)
        if (!saveIds(FOLLOWED_CREATORS_KEY, followed)) return
        updateProjectSocialButtons()
        Toast.makeText(
            this,
            if (wasFollowed) "Đã bỏ theo dõi tác giả." else "Đang theo dõi tác giả!",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateProjectSocialButtons() {
        val liked = currentProjectCommentKey() in getSavedIds(LIKED_PROJECTS_KEY)
        findViewById<Button>(R.id.btnLikeProject)?.apply {
            text = if (liked) "♥ Đã thích" else "♡ Thích"
            setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (liked) R.color.neon_green else R.color.text_main
                )
            )
        }
        val followed = currentProjectAuthorFollowKey() in getSavedIds(FOLLOWED_CREATORS_KEY)
        findViewById<Button>(R.id.btnFollowCreator)?.apply {
            text = if (followed) "✓ Đang theo dõi" else "＋ Theo dõi"
            setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (followed) R.color.neon_blue else R.color.text_main
                )
            )
        }
    }

    private fun updateOwnerProjectActionsVisibility() {
        val isOwner = selectedApiProject != null &&
            currentUserId != null &&
            selectedApiProject?.creatorId == currentUserId
        findViewById<View>(R.id.layoutOwnerProjectActions)?.visibility =
            if (isOwner) View.VISIBLE else View.GONE
    }

    private fun showEditProjectDialog(project: com.example.devspot.data.ProjectDto) {
        val creatorId = currentUserId ?: return
        val density = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (10 * density).toInt(), (20 * density).toInt(), 0)
        }
        val titleInput = EditText(this).apply {
            hint = "Tên dự án"
            setText(repairMojibake(project.title))
        }
        val taglineInput = EditText(this).apply {
            hint = "Mô tả ngắn"
            setText(project.tagline?.let(::repairMojibake).orEmpty())
        }
        val descInput = EditText(this).apply {
            hint = "Công nghệ / mô tả chi tiết"
            setText(project.description?.let(::repairMojibake).orEmpty())
        }
        val repoInput = EditText(this).apply {
            hint = "GitHub Repo URL"
            setText(project.repositoryUrl.orEmpty())
        }
        val demoInput = EditText(this).apply {
            hint = "Live Demo URL"
            setText(project.demoUrl.orEmpty())
        }
        container.addView(titleInput)
        container.addView(taglineInput)
        container.addView(descInput)
        container.addView(repoInput)
        container.addView(demoInput)

        AlertDialog.Builder(this)
            .setTitle("Chỉnh sửa dự án")
            .setView(container)
            .setPositiveButton("Lưu thay đổi") { _, _ ->
                val newTitle = titleInput.text.toString().trim()
                val newTagline = taglineInput.text.toString().trim().ifEmpty { null }
                val newDesc = descInput.text.toString().trim().ifEmpty { null }
                val newRepo = repoInput.text.toString().trim().ifEmpty { null }
                val newDemo = demoInput.text.toString().trim().ifEmpty { null }
                if (newTitle.isBlank()) {
                    Toast.makeText(this, "Tên dự án không được để trống.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    try {
                        val response = DevSpotApiClient.service.updateProject(
                            project.projectId,
                            UpdateProjectRequest(
                                creatorId = creatorId,
                                title = newTitle,
                                tagline = newTagline,
                                description = newDesc,
                                repositoryUrl = newRepo,
                                demoUrl = newDemo,
                                coverImageUrl = project.coverImageUrl,
                                location = project.location,
                                latitude = project.latitude,
                                longitude = project.longitude,
                                locationPrivacy = project.locationPrivacy,
                                status = project.status
                            )
                        )
                        if (response.isSuccessful) {
                            selectedApiProject = project.copy(
                                title = newTitle,
                                tagline = newTagline,
                                description = newDesc,
                                repositoryUrl = newRepo,
                                demoUrl = newDemo
                            )
                            updateProjectDetailFromSelection()
                            Toast.makeText(this@MainActivity, "Đã cập nhật dự án thành công!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                "Không cập nhật được dự án (HTTP ${response.code()}).",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Không kết nối được máy chủ.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun confirmDeleteProject(project: com.example.devspot.data.ProjectDto) {
        val creatorId = currentUserId ?: return
        AlertDialog.Builder(this)
            .setTitle("Xóa dự án")
            .setMessage("Bạn có chắc muốn xóa dự án \"${repairMojibake(project.title)}\" khỏi Radar không?")
            .setPositiveButton("Xóa") { _, _ ->
                lifecycleScope.launch {
                    try {
                        val response = DevSpotApiClient.service.deleteProject(project.projectId, creatorId)
                        if (response.isSuccessful) {
                            selectedApiProject = null
                            Toast.makeText(this@MainActivity, "Đã xóa dự án.", Toast.LENGTH_SHORT).show()
                            goBack()
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                "Không xóa được dự án (HTTP ${response.code()}).",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Không kết nối được máy chủ.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun currentProjectCommentKey(): String =
        selectedApiProject?.let { "api-${it.projectId}" }
            ?: "demo-${selectedDemoProject.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-')}"

    private fun formatServerTimestamp(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return try {
            val cleaned = iso.substringBefore('.').removeSuffix("Z")
            val dt = java.time.LocalDateTime.parse(cleaned)
            dt.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault()))
        } catch (_: Exception) {
            iso.take(16).replace('T', ' ')
        }
    }

    private fun addProjectReview(rating: Float, comment: String) {
        val prefs = getSharedPreferences(PROJECT_REVIEWS_PREFERENCES, MODE_PRIVATE)
        val key = currentProjectCommentKey()
        val existing = try {
            JSONArray(prefs.getString(key, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val author = currentUserEmail?.let { loadUserProfile(it).fullName }
            ?.takeIf { it.isNotBlank() }
            ?: "Bạn"
        val role = if (recruiterMode) "Recruiter" else "Creator"
        val time = java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault())
        )
        val entry = JSONObject().apply {
            put("author", author)
            put("role", role)
            put("rating", rating.toDouble())
            put("time", time)
            put("comment", comment)
        }
        existing.put(entry)
        prefs.edit().putString(key, existing.toString()).apply()

        val userId = currentUserId
        lifecycleScope.launch {
            try {
                DevSpotApiClient.service.createProjectReview(
                    key,
                    CreateProjectReviewRequest(
                        userId = userId,
                        authorName = author,
                        authorRole = role,
                        rating = rating.toDouble(),
                        comment = comment
                    )
                )
                if (currentLayout == R.layout.activity_project_detail && currentProjectCommentKey() == key) {
                    renderProjectReviews(fetchFromServer = true)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun formatStarIcons(rating: Double): String {
        val rounded = kotlin.math.round(rating).toInt().coerceIn(0, 5)
        return "★".repeat(rounded) + "☆".repeat(5 - rounded)
    }

    private fun renderProjectReviews(fetchFromServer: Boolean = true) {
        val key = currentProjectCommentKey()
        val prefs = getSharedPreferences(PROJECT_REVIEWS_PREFERENCES, MODE_PRIVATE)
        val localArray = try {
            JSONArray(prefs.getString(key, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        displayProjectReviewsArray(localArray)

        if (!fetchFromServer) return
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getProjectReviews(key)
                if (!response.isSuccessful) return@launch
                val remote = response.body().orEmpty()
                if (remote.isNotEmpty()) {
                    val synced = JSONArray()
                    for (item in remote.reversed()) {
                        synced.put(JSONObject().apply {
                            put("author", item.authorName)
                            put("role", item.authorRole)
                            put("rating", item.rating)
                            put("time", formatServerTimestamp(item.createdAt))
                            put("comment", item.comment)
                        })
                    }
                    prefs.edit().putString(key, synced.toString()).apply()
                    if (currentLayout == R.layout.activity_project_detail && currentProjectCommentKey() == key) {
                        displayProjectReviewsArray(synced)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun displayProjectReviewsArray(array: JSONArray) {
        val headerSummary = findViewById<TextView>(R.id.tvProjectRatingSummary)
        val averageSummary = findViewById<TextView>(R.id.tvReviewAverageSummary)
        val container = findViewById<LinearLayout>(R.id.llReviewsList) ?: return
        container.removeAllViews()

        val count = array.length()
        if (count == 0) {
            headerSummary?.text = "☆ Chưa có đánh giá"
            averageSummary?.text = "☆ Chưa có đánh giá nào cho dự án này."
            return
        }

        var sum = 0.0
        for (i in 0 until count) {
            sum += array.optJSONObject(i)?.optDouble("rating", 0.0) ?: 0.0
        }
        val avg = sum / count
        val stars = formatStarIcons(avg)
        val summaryText = String.format(Locale.US, "%s  %.1f / 5.0 (%d đánh giá)", stars, avg, count)
        headerSummary?.text = summaryText
        averageSummary?.text = String.format(
            Locale.US,
            "Điểm trung bình: %.1f / 5.0 ★  (%d lượt đánh giá)",
            avg,
            count
        )

        val density = resources.displayMetrics.density
        for (i in count - 1 downTo 0) {
            val obj = array.optJSONObject(i) ?: continue
            val author = obj.optString("author", "Người dùng")
            val role = obj.optString("role", "")
            val itemRating = obj.optDouble("rating", 0.0)
            val time = obj.optString("time", "")
            val comment = obj.optString("comment", "")

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(android.graphics.Color.parseColor("#1A1A24"))
                    cornerRadius = 10f * density
                    setStroke((1 * density).toInt(), android.graphics.Color.parseColor("#2A2A35"))
                }
                setPadding(
                    (12 * density).toInt(),
                    (10 * density).toInt(),
                    (12 * density).toInt(),
                    (10 * density).toInt()
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
            }
            val header = TextView(this).apply {
                text = listOfNotNull(
                    author,
                    role.takeIf { it.isNotBlank() },
                    time.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                setTextColor(android.graphics.Color.parseColor("#00F3FF"))
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val ratingLine = TextView(this).apply {
                text = String.format(Locale.US, "%s  %.1f★", formatStarIcons(itemRating), itemRating)
                setTextColor(android.graphics.Color.parseColor("#FFD166"))
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, (3 * density).toInt(), 0, 0)
            }
            val body = TextView(this).apply {
                text = comment
                setTextColor(android.graphics.Color.WHITE)
                textSize = 13f
                setPadding(0, (4 * density).toInt(), 0, 0)
            }
            card.addView(header)
            card.addView(ratingLine)
            card.addView(body)
            container.addView(card)
        }
    }

    private fun addProjectComment(content: String) {
        val prefs = getSharedPreferences(PROJECT_COMMENTS_PREFERENCES, MODE_PRIVATE)
        val key = currentProjectCommentKey()
        val existing = try {
            JSONArray(prefs.getString(key, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val author = currentUserEmail?.let { loadUserProfile(it).fullName }
            ?.takeIf { it.isNotBlank() }
            ?: "Bạn"
        val role = if (recruiterMode) "Recruiter" else "Creator"
        val time = java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault())
        )
        val entry = JSONObject().apply {
            put("author", author)
            put("role", role)
            put("time", time)
            put("content", content)
        }
        existing.put(entry)
        prefs.edit().putString(key, existing.toString()).apply()

        val userId = currentUserId
        lifecycleScope.launch {
            try {
                DevSpotApiClient.service.createProjectComment(
                    key,
                    CreateProjectCommentRequest(
                        userId = userId,
                        authorName = author,
                        authorRole = role,
                        content = content
                    )
                )
                if (currentLayout == R.layout.activity_project_detail && currentProjectCommentKey() == key) {
                    renderProjectComments(fetchFromServer = true)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun renderProjectComments(fetchFromServer: Boolean = true) {
        val key = currentProjectCommentKey()
        val prefs = getSharedPreferences(PROJECT_COMMENTS_PREFERENCES, MODE_PRIVATE)
        val localArray = try {
            JSONArray(prefs.getString(key, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        displayProjectCommentsArray(localArray)

        if (!fetchFromServer) return
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getProjectComments(key)
                if (!response.isSuccessful) return@launch
                val remote = response.body().orEmpty()
                if (remote.isNotEmpty()) {
                    val synced = JSONArray()
                    for (item in remote.reversed()) {
                        synced.put(JSONObject().apply {
                            put("author", item.authorName)
                            put("role", item.authorRole)
                            put("time", formatServerTimestamp(item.createdAt))
                            put("content", item.content)
                        })
                    }
                    prefs.edit().putString(key, synced.toString()).apply()
                    if (currentLayout == R.layout.activity_project_detail && currentProjectCommentKey() == key) {
                        displayProjectCommentsArray(synced)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun displayProjectCommentsArray(array: JSONArray) {
        val container = findViewById<LinearLayout>(R.id.llCommentsList) ?: return
        container.removeAllViews()
        val density = resources.displayMetrics.density
        if (array.length() == 0) {
            val empty = TextView(this).apply {
                text = "Chưa có bình luận nào. Hãy chia sẻ nhận xét đầu tiên!"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_sub))
                textSize = 12f
                setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
            }
            container.addView(empty)
            return
        }
        for (i in array.length() - 1 downTo 0) {
            val obj = array.optJSONObject(i) ?: continue
            val author = obj.optString("author", "Người dùng")
            val role = obj.optString("role", "")
            val time = obj.optString("time", "")
            val content = obj.optString("content", "")
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(android.graphics.Color.parseColor("#1A1A24"))
                    cornerRadius = 10f * density
                    setStroke((1 * density).toInt(), android.graphics.Color.parseColor("#2A2A35"))
                }
                setPadding(
                    (12 * density).toInt(),
                    (10 * density).toInt(),
                    (12 * density).toInt(),
                    (10 * density).toInt()
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
            }
            val header = TextView(this).apply {
                text = listOfNotNull(
                    author,
                    role.takeIf { it.isNotBlank() },
                    time.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                setTextColor(android.graphics.Color.parseColor("#00F3FF"))
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val body = TextView(this).apply {
                text = content
                setTextColor(android.graphics.Color.WHITE)
                textSize = 13f
                setPadding(0, (4 * density).toInt(), 0, 0)
            }
            card.addView(header)
            card.addView(body)
            container.addView(card)
        }
    }

    private fun getSeenNotificationKeys(): Set<String> {
        val userId = currentUserId ?: return emptySet()
        return getSharedPreferences(NOTIFICATION_PREFERENCES, MODE_PRIVATE)
            .getStringSet("seen:$userId", emptySet())
            ?.toSet()
            ?: emptySet()
    }

    private fun markNotificationsAsSeen(keys: Set<String>) {
        val userId = currentUserId ?: return
        if (keys.isEmpty()) return
        val prefs = getSharedPreferences(NOTIFICATION_PREFERENCES, MODE_PRIVATE)
        val merged = getSeenNotificationKeys() + keys
        prefs.edit().putStringSet("seen:$userId", merged).apply()
        unreadNotificationCount = latestLoadedNotificationKeys.count { it !in merged }
        updateNotificationBadgeUi()
    }

    private fun refreshNotificationBadge() {
        val userId = currentUserId
        if (userId == null) {
            unreadNotificationCount = 0
            updateNotificationBadgeUi()
            return
        }
        lifecycleScope.launch {
            try {
                val response = DevSpotApiClient.service.getUserInterviews(userId)
                if (!response.isSuccessful) return@launch
                val interviews = response.body().orEmpty()
                latestLoadedNotificationKeys = interviews.map { "${it.invitationId}:${it.status}" }.toSet()
                val seen = getSeenNotificationKeys()
                unreadNotificationCount = latestLoadedNotificationKeys.count { it !in seen }
                updateNotificationBadgeUi()
            } catch (_: Exception) {
            }
        }
    }

    private fun updateNotificationBadgeUi() {
        val badge = findViewById<TextView>(R.id.tvNotificationBadge) ?: return
        if (unreadNotificationCount > 0) {
            val density = resources.displayMetrics.density
            badge.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * density
                setColor(android.graphics.Color.parseColor("#FF3B30"))
            }
            badge.text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString()
            badge.visibility = View.VISIBLE
        } else {
            badge.visibility = View.GONE
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CURRENT_LAYOUT, currentLayout)
        outState.putBoolean(STATE_IS_AUTHENTICATED, isAuthenticated)
        outState.putBoolean(STATE_RECRUITER_MODE, recruiterMode)
        currentUserId?.let { outState.putInt(STATE_USER_ID, it) }
        currentUserEmail?.let { outState.putString(STATE_USER_EMAIL, it) }
    }

    private fun saveAuthSession() {
        getSharedPreferences(AUTH_SESSION_PREFERENCES, MODE_PRIVATE).edit().apply {
            putBoolean(STATE_IS_AUTHENTICATED, isAuthenticated)
            putBoolean(STATE_RECRUITER_MODE, recruiterMode)
            val uid = currentUserId
            if (uid != null) putInt(STATE_USER_ID, uid) else remove(STATE_USER_ID)
            putString(STATE_USER_EMAIL, currentUserEmail)
            apply()
        }
    }

    private fun restoreAuthSession(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences(AUTH_SESSION_PREFERENCES, MODE_PRIVATE)
        val restoredAuth = savedInstanceState?.getBoolean(STATE_IS_AUTHENTICATED, false)
            ?: prefs.getBoolean(STATE_IS_AUTHENTICATED, false)
        if (!restoredAuth) return
        val uid = when {
            savedInstanceState?.containsKey(STATE_USER_ID) == true -> savedInstanceState.getInt(STATE_USER_ID, -1)
            prefs.contains(STATE_USER_ID) -> prefs.getInt(STATE_USER_ID, -1)
            else -> -1
        }
        if (uid <= 0) return
        isAuthenticated = true
        currentUserId = uid
        recruiterMode = savedInstanceState?.getBoolean(STATE_RECRUITER_MODE, false)
            ?: prefs.getBoolean(STATE_RECRUITER_MODE, false)
        currentUserEmail = savedInstanceState?.getString(STATE_USER_EMAIL)
            ?: prefs.getString(STATE_USER_EMAIL, null)
    }

    private fun clearAuthSession() {
        getSharedPreferences(AUTH_SESSION_PREFERENCES, MODE_PRIVATE).edit().clear().apply()
    }

    private companion object {
        const val AUTH_SESSION_PREFERENCES = "devspot_auth_session"
        const val STATE_CURRENT_LAYOUT = "state_current_layout"
        const val STATE_IS_AUTHENTICATED = "state_is_authenticated"
        const val STATE_RECRUITER_MODE = "state_recruiter_mode"
        const val STATE_USER_ID = "state_user_id"
        const val STATE_USER_EMAIL = "state_user_email"
        const val SPLASH_DURATION_MS = 1_500L
        const val SAVED_ITEMS_PREFERENCES = "devspot_saved_items"
        const val SAVED_CREATORS_KEY = "saved_creators"
        const val SAVED_PROJECTS_KEY = "saved_projects"
        const val SAVED_CONNECTIONS_KEY = "saved_creator_connections"
        const val LIKED_PROJECTS_KEY = "liked_projects"
        const val FOLLOWED_CREATORS_KEY = "followed_creators"
        const val LOCATION_PREFERENCES = "devspot_location_state"
        const val PROJECT_COMMENTS_PREFERENCES = "devspot_project_comments"
        const val PROJECT_REVIEWS_PREFERENCES = "devspot_project_reviews"
        const val NOTIFICATION_PREFERENCES = "devspot_notifications"
        const val DEFAULT_DANANG_LAT = 16.0759
        const val DEFAULT_DANANG_LON = 108.1534
        val LOCATION_TIMEOUT_TOKEN = Any()
    }
}

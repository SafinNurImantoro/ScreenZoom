package com.safin.screenzoom.ui

import android.Manifest
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.safin.screenzoom.R
import com.safin.screenzoom.databinding.ActivityMainBinding
import com.safin.screenzoom.service.KeepAliveService
import com.safin.screenzoom.service.ServiceBus
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private var userToggledRestrictedGuide = false
    private var isRestrictedGuideExpanded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    private var hasRequestedNotificationOnce = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        hasRequestedNotificationOnce = true
        refreshUiState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()
        setupListeners()
        observeServiceState()
        refreshUiState()
    }

    override fun onResume() {
        super.onResume()
        refreshUiState()
    }

    private fun setupEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNightMode
            isAppearanceLightNavigationBars = !isNightMode
        }
    }

    private fun applySystemBarInsets() {
        val scrollInitialTop = binding.scrollContainer.paddingTop
        val scrollInitialLeft = binding.scrollContainer.paddingLeft
        val scrollInitialRight = binding.scrollContainer.paddingRight

        val bottomInitialBottom = binding.bottomActionBar.paddingBottom
        val bottomInitialLeft = binding.bottomActionBar.paddingLeft
        val bottomInitialRight = binding.bottomActionBar.paddingRight

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.scrollContainer.setPadding(
                scrollInitialLeft + insets.left,
                scrollInitialTop + insets.top,
                scrollInitialRight + insets.right,
                binding.scrollContainer.paddingBottom
            )
            binding.bottomActionBar.setPadding(
                bottomInitialLeft + insets.left,
                binding.bottomActionBar.paddingTop,
                bottomInitialRight + insets.right,
                bottomInitialBottom + insets.bottom
            )
            windowInsets
        }
    }

    private fun setupListeners() {
        binding.btnOpenA11y.setOnClickListener {
            PermissionHelper.openAccessibilitySettings(this)
        }

        binding.layoutRestrictedHeader.setOnClickListener {
            userToggledRestrictedGuide = true
            isRestrictedGuideExpanded = !isRestrictedGuideExpanded
            renderRestrictedGuideVisibility()
        }

        binding.btnOpenAppInfo.setOnClickListener {
            PermissionHelper.openAppInfoSettings(this)
        }

        binding.btnAllowNotif.setOnClickListener {
            requestNotificationPermission()
        }

        binding.btnOpenBattery.setOnClickListener {
            PermissionHelper.openBatteryOptimizationSettings(this)
        }

        binding.btnPrimaryAction.setOnClickListener {
            if (ServiceBus.isOverlayRunning.value) {
                KeepAliveService.stop(this)
            } else if (PermissionHelper.isAccessibilityServiceEnabled(this)) {
                KeepAliveService.start(this)
            } else {
                refreshUiState()
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            refreshUiState()
            return
        }
        if (PermissionHelper.isNotificationPermissionGranted(this)) {
            refreshUiState()
            return
        }
        val shouldShowRationale = shouldShowRequestPermissionRationale(
            Manifest.permission.POST_NOTIFICATIONS
        )
        if (hasRequestedNotificationOnce && !shouldShowRationale) {
            PermissionHelper.openAppInfoSettings(this)
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun observeServiceState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    ServiceBus.isOverlayRunning.collect {
                        refreshUiState()
                    }
                }
                launch {
                    ServiceBus.isAccessibilityConnected.collect {
                        refreshUiState()
                    }
                }
            }
        }
    }

    private fun refreshUiState() {
        val isA11yEnabled = PermissionHelper.isAccessibilityServiceEnabled(this)
        val isNotifGranted = PermissionHelper.isNotificationPermissionGranted(this)
        val isBatteryIgnored = PermissionHelper.isIgnoringBatteryOptimizations(this)
        val isOverlayRunning = ServiceBus.isOverlayRunning.value

        // Top live status pill
        when {
            isOverlayRunning -> {
                renderLiveStatusPill(
                    text = getString(R.string.status_running),
                    iconRes = R.drawable.ic_visibility,
                    bgColorRes = R.color.status_active_bg,
                    fgColorRes = R.color.status_active_fg
                )
            }
            isA11yEnabled -> {
                renderLiveStatusPill(
                    text = getString(R.string.status_ready),
                    iconRes = R.drawable.ic_check_circle,
                    bgColorRes = R.color.status_ok_bg,
                    fgColorRes = R.color.status_ok_fg
                )
            }
            else -> {
                renderLiveStatusPill(
                    text = getString(R.string.status_needs_permission),
                    iconRes = R.drawable.ic_warning,
                    bgColorRes = R.color.status_warn_bg,
                    fgColorRes = R.color.status_warn_fg
                )
            }
        }

        // Card 1: Accessibility
        renderStatusChip(
            view = binding.tvA11yStatus,
            text = getString(if (isA11yEnabled) R.string.chip_active else R.string.chip_inactive),
            isPositive = isA11yEnabled
        )

        if (!userToggledRestrictedGuide) {
            isRestrictedGuideExpanded =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isA11yEnabled
        }
        renderRestrictedGuideVisibility()

        // Card 2: Notification (Android 13+)
        val requiresNotifRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        binding.cardNotification.isVisible = requiresNotifRuntime
        if (requiresNotifRuntime) {
            renderStatusChip(
                view = binding.tvNotifStatus,
                text = getString(
                    if (isNotifGranted) R.string.chip_granted else R.string.chip_not_granted
                ),
                isPositive = isNotifGranted
            )
            binding.btnAllowNotif.isVisible = !isNotifGranted
        }

        // Card 3: Battery Optimization
        renderStatusChip(
            view = binding.tvBatteryStatus,
            text = getString(
                if (isBatteryIgnored) R.string.chip_unrestricted else R.string.chip_restricted
            ),
            isPositive = isBatteryIgnored
        )
        binding.btnOpenBattery.isVisible = !isBatteryIgnored

        // Bottom primary CTA
        if (isOverlayRunning) {
            binding.btnPrimaryAction.isEnabled = true
            binding.btnPrimaryAction.alpha = 1f
            binding.btnPrimaryAction.text = getString(R.string.btn_stop_screenzoom)
            binding.btnPrimaryAction.setIconResource(R.drawable.ic_stop)
            binding.btnPrimaryAction.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.danger_primary))
            binding.btnPrimaryAction.setTextColor(
                ContextCompat.getColor(this, R.color.danger_on_primary)
            )
            binding.btnPrimaryAction.iconTint =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.danger_on_primary))
            binding.tvCtaHint.text = getString(R.string.cta_hint_running)
        } else {
            binding.btnPrimaryAction.isEnabled = isA11yEnabled
            binding.btnPrimaryAction.alpha = if (isA11yEnabled) 1f else 0.45f
            binding.btnPrimaryAction.text = getString(R.string.btn_start_screenzoom)
            binding.btnPrimaryAction.setIconResource(R.drawable.ic_zoom_lens)
            binding.btnPrimaryAction.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_primary))
            binding.btnPrimaryAction.setTextColor(
                ContextCompat.getColor(this, R.color.brand_on_primary)
            )
            binding.btnPrimaryAction.iconTint =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_on_primary))
            binding.tvCtaHint.text = getString(
                if (isA11yEnabled) R.string.cta_hint_ready else R.string.cta_hint_need_a11y
            )
        }
    }

    private fun renderRestrictedGuideVisibility() {
        binding.layoutRestrictedBody.visibility =
            if (isRestrictedGuideExpanded) View.VISIBLE else View.GONE
        binding.tvRestrictedToggle.text = getString(
            if (isRestrictedGuideExpanded) {
                R.string.restricted_guide_toggle_hide
            } else {
                R.string.restricted_guide_toggle_show
            }
        )
    }

    private fun renderLiveStatusPill(
        text: String,
        @DrawableRes iconRes: Int,
        @ColorRes bgColorRes: Int,
        @ColorRes fgColorRes: Int
    ) {
        val bgColor = ContextCompat.getColor(this, bgColorRes)
        val fgColor = ContextCompat.getColor(this, fgColorRes)
        binding.layoutLiveStatus.backgroundTintList = ColorStateList.valueOf(bgColor)
        binding.ivLiveStatusIcon.setImageResource(iconRes)
        binding.ivLiveStatusIcon.imageTintList = ColorStateList.valueOf(fgColor)
        binding.tvLiveStatus.text = text
        binding.tvLiveStatus.setTextColor(fgColor)
    }

    private fun renderStatusChip(view: TextView, text: String, isPositive: Boolean) {
        val bgColor = ContextCompat.getColor(
            this,
            if (isPositive) R.color.status_ok_bg else R.color.status_warn_bg
        )
        val fgColor = ContextCompat.getColor(
            this,
            if (isPositive) R.color.status_ok_fg else R.color.status_warn_fg
        )
        view.text = text
        view.backgroundTintList = ColorStateList.valueOf(bgColor)
        view.setTextColor(fgColor)
    }
}

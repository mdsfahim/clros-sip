package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import android.content.res.Configuration
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.clros.BuildConfig
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.ContactItem
import com.clros.data.DevicePerformanceProfile
import com.clros.data.DevicePerformanceTier
import com.clros.data.DialerRepository
import com.clros.data.NavigationBarStyle
import com.clros.data.RecentCallsInfoStyle
import com.clros.data.T9ContactMatch
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.sip.AppCallingMode
import com.clros.sip.MAX_SIP_ACCOUNTS
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipAccountStatus
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipConnectionState
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.CallHistoryFilter
import com.clros.ui.DialerTab
import com.clros.ui.DialerUiState
import com.clros.ui.T9SearchSnapshot
import com.clros.ui.components.CallerAvatarResolver
import com.clros.ui.components.CallerAvatarSpec
import com.clros.ui.components.CallerBurstStats
import com.clros.ui.components.CallerWaveAvatar
import com.clros.ui.components.DialerHeightConfig
import com.clros.ui.components.DialpadSheet
import com.clros.ui.components.SipBalanceBadgePill
import com.clros.ui.components.SipBalanceErrorTopBanner
import com.clros.ui.components.SipBalanceOptInDialog
import com.clros.sip.MizuBalanceUiState
import com.clros.simbalance.PendingSimChangePrompt
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.ui.components.MizuBalanceBadgePill
import com.clros.ui.components.SimBalanceBadgePill
import com.clros.ui.components.SimChangeDetectorTopBanner
import com.clros.ui.components.SipBalanceOptInTopBanner
import com.clros.ui.components.SipBalanceUnavailableDialog
import com.clros.ui.components.SipBillingPasswordDialog
import com.clros.ui.components.SipCdrImportBanner
import com.clros.ui.components.T9DialpadSuggestionsContent
import com.clros.ui.components.openTelegramSupportLink
import com.clros.ui.theme.AppColorPalette
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.AppSurfaceTheme
import com.clros.ui.theme.LandscapeTwoPaneMinWidth
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.LocalSurfaceEffectPolicy
import com.clros.ui.theme.LocalSurfaceThemeRadii
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.PhysicalBottomEdge
import com.clros.ui.theme.activeNavPillBackground
import com.clros.ui.theme.clayInteractiveSurface
import com.clros.ui.theme.pressScale
import com.clros.ui.theme.rememberPhysicalBottomEdge
import com.clros.ui.theme.resolveActiveNavIconTint
import com.clros.ui.theme.surfaceAmbientBackground
import com.clros.ui.theme.surfaceCardContainer
import com.clros.ui.theme.surfaceChromeBackground
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal data class RecentsTopLogSnapshot(
    val id: Long,
    val timestampMillis: Long
)

internal data class RecentsScrollAnchorDecision(
    val shouldScrollToTop: Boolean,
    val nextUserScrolledAway: Boolean,
    val nextObservedTop: RecentsTopLogSnapshot?,
    val nextFilter: CallHistoryFilter
)

internal object RecentsScrollAnchorPolicy {
    fun evaluate(
        previousObservedTop: RecentsTopLogSnapshot?,
        currentTop: RecentsTopLogSnapshot?,
        previousFilter: CallHistoryFilter,
        currentFilter: CallHistoryFilter,
        userScrolledAway: Boolean,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int
    ): RecentsScrollAnchorDecision {
        val filterChanged = previousFilter != currentFilter
        val newCallArrived = currentTop != null &&
            previousObservedTop != null &&
            currentTop.timestampMillis > previousObservedTop.timestampMillis
        val needsUnscrolledSnap = !userScrolledAway &&
            currentTop != null &&
            (firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0)
        val shouldScrollToTop = filterChanged || newCallArrived || needsUnscrolledSnap
        val nextScrolledAway = if (shouldScrollToTop || filterChanged || currentTop == null) {
            false
        } else {
            userScrolledAway
        }
        return RecentsScrollAnchorDecision(
            shouldScrollToTop = shouldScrollToTop,
            nextUserScrolledAway = nextScrolledAway,
            nextObservedTop = currentTop,
            nextFilter = currentFilter
        )
    }

    fun currentCalendarDayKey(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return (cal.get(Calendar.YEAR) * 1000) + cal.get(Calendar.DAY_OF_YEAR)
    }
}

@Composable
fun DialerMainScreen(
    uiState: DialerUiState,
    accountStatus: SipAccountStatus,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState> = emptyMap(),
    universalSipBalanceEnabled: Boolean = false,
    mizuBalanceStates: Map<String, MizuBalanceUiState> = emptyMap(),
    onOpenMizuBalanceDialog: (String) -> Unit = {},
    simBalanceEnabled: Boolean = false,
    simBalanceStates: List<SimBalanceUiState> = emptyList(),
    onRefreshSimBalance: (String) -> Unit = {},
    onOpenSimBalanceDetail: (String) -> Unit = {},
    pendingSimChangePrompt: PendingSimChangePrompt? = null,
    onAcceptSimChangePrompt: () -> Unit = {},
    onDeclineSimChangePrompt: () -> Unit = {},
    activeSims: List<TelecomSimInfo>,
    callLogs: List<CallLogEntity>,
    filteredCallLogs: List<CallLogEntity> = callLogs,
    hasLoadedCallLogs: Boolean = true,
    hasMoreCallLogs: Boolean = false,
    isLoadingOlderCallLogs: Boolean = false,
    onLoadOlderCallLogs: () -> Unit = {},
    contacts: List<ContactItem>,
    t9Matches: List<T9ContactMatch> = emptyList(),
    t9SearchSnapshot: T9SearchSnapshot? = null,
    onSelectTab: (DialerTab) -> Unit,
    onSelectCallHistoryFilter: (CallHistoryFilter) -> Unit,
    onToggleEditMode: () -> Unit,
    onToggleLogGroupSelection: (Set<Long>) -> Unit,
    onToggleSelectAllLogs: (Set<Long>) -> Unit,
    onDeleteSelectedLogs: () -> Unit,
    onCallClick: (String, String?) -> Unit,
    onOpenCallDetails: (String) -> Unit,
    onOpenContactDetails: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onOpenAddContact: (String) -> Unit,
    onEditContact: (ContactItem) -> Unit,
    onDeleteContact: (ContactItem) -> Unit,
    onOpenDialpad: () -> Unit,
    onCloseDialpad: () -> Unit,
    onDialDigit: (Char) -> Unit,
    onDialBackspace: () -> Unit,
    onUpdateDialedNumber: ((String, Char?) -> Unit)? = null,
    onDialClear: () -> Unit,
    onFillDialpadNumber: (String) -> Unit,
    onPasteClipboardNumber: () -> Unit = {},
    onDismissClipboardNumber: () -> Unit = {},
    onCallSimFromDialpad: (TelecomSimInfo?) -> Unit,
    onCallFromDialpad: (Int) -> Unit,
    onOpenUnifiedAccountPicker: () -> Unit = {},
    onAddSipAccountFromDialpad: () -> Unit,
    onDismissSipSwipeHint: () -> Unit,
    onToggleAccountPaused: (String) -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenBalance: () -> Unit = {},
    onOpenBalanceSettings: () -> Unit = {},
    balanceRefreshCooldowns: Map<String, Long> = emptyMap(),
    onCooldownsExpired: () -> Unit = {},
    onOpenSettings: () -> Unit,
    callerIdCacheIndex: Map<String, com.clros.callerid.CallerIdEntry> = emptyMap(),
    callerIdCountryIso: String = "BD",
    onPrefetchUnknownRecents: (List<String>) -> Unit = {},
    hasAppUpdate: Boolean = false,
    upcomingScheduledCallsCount: Int = 0,
    onOpenScheduledCalls: () -> Unit = {},
    onRequestSetDefaultDialer: () -> Unit,
    onEditBeforeCalling: (String) -> Unit,
    onAddToExistingContact: (String) -> Unit,
    onToggleContactFavorite: (ContactItem) -> Unit,
    onAddToBlocklist: (String, String?) -> Unit,
    onToggleSpam: (String, String?) -> Unit = { _, _ -> },
    onRetryAccountBalance: (String) -> Unit = {},
    onRespondToBalanceOptIn: (String, Boolean) -> Unit = { _, _ -> },
    onOpenBalanceOptInPrompt: (String) -> Unit = {},
    onDismissBalanceOptInPrompt: () -> Unit = {},
    onOpenBalanceUnavailableDialog: (String) -> Unit = {},
    onDismissBalanceUnavailableDialog: () -> Unit = {},
    onOpenBillingPasswordPrompt: (String) -> Unit = {},
    onDismissBillingPasswordPrompt: () -> Unit = {},
    onSubmitBillingPassword: (String, String) -> Unit = { _, _ -> },
    onDismissBalanceErrorBanner: (String) -> Unit = {},
    onDismissUnsupportedBalanceNotice: (String) -> Unit = {},
    onImportPendingCdrLogs: () -> Unit = {},
    onDismissCdrImportBanner: () -> Unit = {},
    onDeleteCallLogGroup: (Set<Long>) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var accountPopupExpanded by remember { mutableStateOf(false) }
    var activeSpotlightHold by remember { mutableStateOf<RecentSpotlightHoldState?>(null) }
    var displayedSpotlightHold by remember { mutableStateOf<RecentSpotlightHoldState?>(null) }
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var rootSizePx by remember { mutableStateOf(IntSize.Zero) }

    val hasSimBalanceSection = uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP &&
        simBalanceEnabled &&
        simBalanceStates.isNotEmpty()
    val showSipSectionInPopup = uiState.effectiveSipEnabled && accounts.isNotEmpty()

    LaunchedEffect(uiState.effectiveSipEnabled, hasSimBalanceSection) {
        if (!uiState.effectiveSipEnabled && !hasSimBalanceSection) {
            accountPopupExpanded = false
        }
    }
    LaunchedEffect(uiState.isEditMode, uiState.activeTab) {
        if (uiState.isEditMode || uiState.activeTab != DialerTab.PHONE) {
            activeSpotlightHold = null
        }
    }

    val isBottomNavMode = uiState.navigationBarStyle == NavigationBarStyle.BOTTOM
    val pagerScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = when (uiState.activeTab) {
            DialerTab.PHONE -> 0
            DialerTab.CONTACTS -> 1
            DialerTab.BALANCE -> if (isBottomNavMode) 2 else 0
        },
        pageCount = { if (isBottomNavMode) 3 else 2 }
    )
    val recentsListState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentDayKey by remember { mutableIntStateOf(RecentsScrollAnchorPolicy.currentCalendarDayKey()) }
    var userScrolledRecentsAway by rememberSaveable { mutableStateOf(false) }
    var lastObservedTopTimestamp by rememberSaveable { mutableLongStateOf(0L) }
    var lastObservedTopId by rememberSaveable { mutableLongStateOf(0L) }
    var lastObservedRecentsFilter by remember { mutableStateOf(uiState.callHistoryFilter) }
    var isProgrammaticRecentsTopScroll by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val refreshedDayKey = RecentsScrollAnchorPolicy.currentCalendarDayKey()
                if (refreshedDayKey != currentDayKey) {
                    currentDayKey = refreshedDayKey
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Track user-initiated scroll vs Compose key-anchoring drift when Today logs load after Yesterday.
    LaunchedEffect(recentsListState) {
        snapshotFlow {
            Triple(
                recentsListState.isScrollInProgress,
                recentsListState.firstVisibleItemIndex,
                recentsListState.firstVisibleItemScrollOffset
            )
        }
            .distinctUntilChanged()
            .collect { (inProgress, index, offset) ->
                if (isProgrammaticRecentsTopScroll) return@collect
                if (inProgress) {
                    if (index > 0 || offset > 0) {
                        userScrolledRecentsAway = true
                    }
                } else if (index == 0 && offset == 0) {
                    userScrolledRecentsAway = false
                } else if (!userScrolledRecentsAway && (index > 0 || offset > 0)) {
                    isProgrammaticRecentsTopScroll = true
                    try {
                        recentsListState.scrollToItem(0)
                    } finally {
                        isProgrammaticRecentsTopScroll = false
                    }
                }
            }
    }

    // Anchor Recent calls to index 0 (Today) on launch, filter switch, or new call arrival,
    // while preserving scroll position across warm resumes when no new call has arrived.
    val latestFilteredTop = remember(filteredCallLogs) {
        filteredCallLogs.firstOrNull()?.let { RecentsTopLogSnapshot(id = it.id, timestampMillis = it.timestampMillis) }
    }
    LaunchedEffect(latestFilteredTop, uiState.callHistoryFilter) {
        val previousTop = if (lastObservedTopTimestamp > 0L) {
            RecentsTopLogSnapshot(id = lastObservedTopId, timestampMillis = lastObservedTopTimestamp)
        } else {
            null
        }
        val decision = RecentsScrollAnchorPolicy.evaluate(
            previousObservedTop = previousTop,
            currentTop = latestFilteredTop,
            previousFilter = lastObservedRecentsFilter,
            currentFilter = uiState.callHistoryFilter,
            userScrolledAway = userScrolledRecentsAway,
            firstVisibleItemIndex = recentsListState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = recentsListState.firstVisibleItemScrollOffset
        )
        lastObservedTopTimestamp = decision.nextObservedTop?.timestampMillis ?: 0L
        lastObservedTopId = decision.nextObservedTop?.id ?: 0L
        lastObservedRecentsFilter = decision.nextFilter
        userScrolledRecentsAway = decision.nextUserScrolledAway
        if (decision.shouldScrollToTop) {
            isProgrammaticRecentsTopScroll = true
            try {
                recentsListState.scrollToItem(0)
            } finally {
                isProgrammaticRecentsTopScroll = false
            }
        }
    }

    LaunchedEffect(uiState.activeTab, isBottomNavMode) {
        val targetPage = when (uiState.activeTab) {
            DialerTab.PHONE -> 0
            DialerTab.CONTACTS -> 1
            DialerTab.BALANCE -> if (isBottomNavMode) 2 else 0
        }
        if (!isBottomNavMode && uiState.activeTab == DialerTab.BALANCE) {
            onSelectTab(DialerTab.PHONE)
        }
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState.settledPage, isBottomNavMode) {
        val settledTab = when (pagerState.settledPage) {
            0 -> DialerTab.PHONE
            1 -> DialerTab.CONTACTS
            else -> if (isBottomNavMode) DialerTab.BALANCE else DialerTab.CONTACTS
        }
        if (settledTab != uiState.activeTab) {
            onSelectTab(settledTab)
        }
    }

    val effectiveT9Matches = t9SearchSnapshot?.contactMatches ?: t9Matches
    val effectiveT9Logs = t9SearchSnapshot?.matchingLogs ?: filteredCallLogs

    val missedCount = remember(callLogs) {
        callLogs.count { it.callDirection == CallDirection.MISSED }
    }

    val burstStats = remember(callLogs) {
        CallerAvatarResolver.computeRecentBurstStats(callLogs)
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val physicalBottomEdge = rememberPhysicalBottomEdge()
    val useVerticalBottomNavRail = isBottomNavMode && isLandscape &&
        (physicalBottomEdge == PhysicalBottomEdge.LEFT || physicalBottomEdge == PhysicalBottomEdge.RIGHT)
    val showBottomNavBar = isBottomNavMode && !uiState.isEditMode && !uiState.isDialpadOpen
    val showVerticalNavRail = useVerticalBottomNavRail && showBottomNavBar
    val railClearance = 78.dp
    val contentStartPadding = when {
        showVerticalNavRail && physicalBottomEdge == PhysicalBottomEdge.LEFT -> railClearance
        isLandscape -> AppSpacing.s100
        else -> 0.dp
    }
    val contentEndPadding = when {
        showVerticalNavRail && physicalBottomEdge == PhysicalBottomEdge.RIGHT -> railClearance
        isLandscape -> AppSpacing.s100
        else -> 0.dp
    }
    val showInlineLandscapeTabs = isLandscape && !isBottomNavMode
    val isCompactLandscapeWidth = isLandscape && configuration.screenWidthDp < 700

    Box(
        modifier = modifier
            .fillMaxSize()
            .surfaceAmbientBackground()
            .onGloballyPositioned { coords ->
                rootOriginInRoot = coords.positionInRoot()
                rootSizePx = coords.size
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(
                    if (isLandscape) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.displayCutout
                                .union(WindowInsets.navigationBars)
                                .only(WindowInsetsSides.Horizontal)
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isLandscape) Modifier else Modifier.widthIn(max = 600.dp))
            ) {
            val useSidePaneDialpad = isLandscape && maxWidth >= LandscapeTwoPaneMinWidth
            val isSidePaneDialpadOpen = useSidePaneDialpad && uiState.isDialpadOpen
            val sidePaneWidth = maxWidth * 0.45f
            val showHeaderInlineTabs = showInlineLandscapeTabs && !isSidePaneDialpadOpen

            LaunchedEffect(isSidePaneDialpadOpen) {
                if (isSidePaneDialpadOpen && pagerState.currentPage != 0) {
                    pagerState.scrollToPage(0)
                }
            }

            val density = LocalDensity.current
            var dialpadSheetHeightPx by remember { mutableIntStateOf(0) }
            LaunchedEffect(uiState.isDialpadOpen, useSidePaneDialpad) {
                if (!uiState.isDialpadOpen || useSidePaneDialpad) {
                    dialpadSheetHeightPx = 0
                }
            }
            val measuredDialpadClearanceDp = if (!uiState.isDialpadOpen || useSidePaneDialpad) {
                0f
            } else if (dialpadSheetHeightPx > 0) {
                with(density) { dialpadSheetHeightPx.toDp().value }
            } else {
                DialerHeightConfig.resolveRecentsBottomPaddingDp(uiState.dialpadHeightScale)
            }

            val renderDialpadSheet: @Composable (Boolean) -> Unit = { isSidePane ->
                DialpadSheet(
                    callingMode = uiState.callingMode,
                    dialedNumber = uiState.dialedNumber,
                    activeSims = activeSims,
                    accounts = if (uiState.effectiveSipEnabled) accounts else emptyList(),
                    showSipSwipeHint = uiState.effectiveSipEnabled && uiState.showSipSwipeHint,
                    onDismissSipSwipeHint = onDismissSipSwipeHint,
                    onDigitPress = onDialDigit,
                    onBackspace = onDialBackspace,
                    onClearAll = onDialClear,
                    onCallWithSim = onCallSimFromDialpad,
                    onCallWithAccount = onCallFromDialpad,
                    onOpenUnifiedAccountPicker = onOpenUnifiedAccountPicker,
                    onAddSipAccountClick = onAddSipAccountFromDialpad,
                    onCollapseClick = onCloseDialpad,
                    onSaveNumberClick = onOpenAddContact,
                    onUpdateDialedNumber = onUpdateDialedNumber,
                    clipboardSuggestedNumber = uiState.clipboardSuggestedNumber,
                    onPasteClipboardNumber = onPasteClipboardNumber,
                    onDismissClipboardNumber = onDismissClipboardNumber,
                    dialpadHeightScale = uiState.dialpadHeightScale,
                    dualSimCallButtonStyle = uiState.dualSimCallButtonStyle,
                    sipFeatureEnabled = uiState.effectiveSipEnabled,
                    isLandscapeSidePane = isSidePane,
                    modifier = if (isSidePane) {
                        Modifier.testTag("dialpad_sheet")
                    } else {
                        Modifier
                            .onSizeChanged { size ->
                                dialpadSheetHeightPx = size.height
                            }
                            .testTag("dialpad_sheet")
                    }
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        start = contentStartPadding,
                        end = if (isSidePaneDialpadOpen) AppSpacing.s75 else contentEndPadding
                    )
            ) {
                val headerSurfacePolicy = LocalSurfaceEffectPolicy.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (headerSurfacePolicy.theme == AppSurfaceTheme.DEFAULT) Modifier.background(c.background) else Modifier)
                        .zIndex(1f)
                        .testTag("dialer_top_chrome")
                ) {
                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isCompactLandscapeWidth) AppSpacing.s100 else AppSpacing.s200,
                            vertical = if (isLandscape) AppSpacing.s25 else AppSpacing.s75
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (uiState.activeTab == DialerTab.PHONE && callLogs.isNotEmpty()) {
                        TextButton(
                            onClick = onToggleEditMode,
                            modifier = Modifier
                                .heightIn(min = AppSpacing.s600)
                                .pressScale()
                                .testTag("edit_recents_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.isEditMode) R.string.action_done else R.string.action_edit
                                ),
                                style = t.buttonMd,
                                color = if (uiState.isEditMode) c.mint else c.inkPrimary
                            )
                        }
                    } else if (!showHeaderInlineTabs) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = t.heading6,
                            color = c.inkPrimary,
                            modifier = Modifier.padding(start = AppSpacing.s50)
                        )
                    } else {
                        Spacer(modifier = Modifier.width(if (isCompactLandscapeWidth) 48.dp else 64.dp))
                    }

                    if (showHeaderInlineTabs) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = if (isCompactLandscapeWidth) AppSpacing.s50 else AppSpacing.s100)
                                .testTag("tabs_row"),
                            horizontalArrangement = Arrangement.spacedBy(
                                if (isCompactLandscapeWidth) AppSpacing.s100 else AppSpacing.s300,
                                Alignment.CenterHorizontally
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ColorOsTabButton(
                                title = stringResource(R.string.tab_phone),
                                selected = pagerState.currentPage == 0,
                                onClick = {
                                    val alreadyOnPhoneTab = pagerState.currentPage == 0 && uiState.activeTab == DialerTab.PHONE
                                    onSelectTab(DialerTab.PHONE)
                                    pagerScope.launch {
                                        if (pagerState.currentPage != 0) {
                                            pagerState.animateScrollToPage(0)
                                        } else if (alreadyOnPhoneTab &&
                                            (recentsListState.firstVisibleItemIndex > 0 || recentsListState.firstVisibleItemScrollOffset > 0)
                                        ) {
                                            userScrolledRecentsAway = false
                                            isProgrammaticRecentsTopScroll = true
                                            try {
                                                recentsListState.animateScrollToItem(0)
                                            } finally {
                                                isProgrammaticRecentsTopScroll = false
                                            }
                                        }
                                    }
                                },
                                testTag = "tab_phone",
                                compactInline = true,
                                tightHorizontalPadding = isCompactLandscapeWidth
                            )
                            ColorOsTabButton(
                                title = stringResource(R.string.tab_contacts),
                                selected = pagerState.currentPage == 1,
                                onClick = {
                                    onSelectTab(DialerTab.CONTACTS)
                                    pagerScope.launch { pagerState.animateScrollToPage(1) }
                                },
                                testTag = "tab_contacts",
                                compactInline = true,
                                tightHorizontalPadding = isCompactLandscapeWidth
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        if (uiState.effectiveSipEnabled) {
                            if (accounts.isEmpty() && uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                                Surface(
                                    modifier = Modifier
                                        .pressScale()
                                        .clip(CircleShape)
                                        .clickable(onClick = onOpenCallingAccounts)
                                        .testTag("header_add_sip_pill"),
                                    shape = CircleShape,
                                    color = c.mintSoft,
                                    border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Plus,
                                            contentDescription = null,
                                            tint = c.mintOnSoft,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.status_add_sip),
                                            style = t.caption3,
                                            color = c.mintOnSoft
                                        )
                                    }
                                }
                            } else {
                                SipStatusPill(
                                    accountStatus = accountStatus,
                                    accountStates = accountStates,
                                    onClick = { accountPopupExpanded = true }
                                )
                            }
                        }

                        if (hasSimBalanceSection && (!uiState.effectiveSipEnabled || accounts.isEmpty())) {
                            SimQuickStatusPill(
                                simStates = simBalanceStates,
                                onClick = { accountPopupExpanded = true }
                            )
                        }

                        if (accountPopupExpanded && (showSipSectionInPopup || hasSimBalanceSection)) {
                            val runtimeById = remember(accountStates) {
                                accountStates.associateBy { it.id }
                            }
                            Dialog(
                                onDismissRequest = { accountPopupExpanded = false },
                                properties = DialogProperties(usePlatformDefaultWidth = false)
                            ) {
                                val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                                SideEffect {
                                    dialogWindow?.apply {
                                        setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                                        setDimAmount(0.24f)
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            top = 56.dp,
                                            start = AppSpacing.s200,
                                            end = AppSpacing.s200
                                        )
                                        .widthIn(max = 368.dp)
                                        .testTag("sip_status_dialog"),
                                    shape = RoundedCornerShape(AppRadius.xxl),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = AppSpacing.s200,
                                                    end = AppSpacing.s75,
                                                    top = AppSpacing.s100,
                                                    bottom = AppSpacing.s100
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                        ) {
                                            Text(
                                                text = if (showSipSectionInPopup) {
                                                    "SIP accounts"
                                                } else {
                                                    stringResource(R.string.sim_balance_section_title)
                                                },
                                                style = t.heading6,
                                                color = c.inkPrimary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = c.surfaceMuted,
                                                border = BorderStroke(1.dp, c.outline)
                                            ) {
                                                Text(
                                                    text = if (showSipSectionInPopup) {
                                                        "${accountStatus.registeredCount}/${accounts.size} online"
                                                    } else {
                                                        "${simBalanceStates.size} SIM"
                                                    },
                                                    style = t.monoCaption,
                                                    color = c.inkSecondary,
                                                    modifier = Modifier.padding(
                                                        horizontal = AppSpacing.s75,
                                                        vertical = AppSpacing.s25
                                                    )
                                                )
                                            }
                                            IconButton(
                                                onClick = { accountPopupExpanded = false },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .pressScale()
                                                    .testTag("sip_status_dialog_close")
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.X,
                                                    contentDescription = stringResource(R.string.action_close),
                                                    tint = c.inkSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        HorizontalDivider(color = c.outline)

                                        if (showSipSectionInPopup) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = AppSpacing.s50)
                                            ) {
                                                accounts.forEachIndexed { idx, acc ->
                                                    val runtime = runtimeById[acc.id]
                                                    val isPaused = runtime?.isPaused == true
                                                    val accState = runtime?.state ?: SipConnectionState.OFFLINE
                                                    val isOnline = !isPaused && accState == SipConnectionState.REGISTERED
                                                    val billing = billingStates[acc.id]
                                                    val dotColor = when {
                                                        isPaused -> c.warning
                                                        !accountStatus.isNetworkAvailable -> c.destructive
                                                        accState == SipConnectionState.REGISTERED -> c.mint
                                                        accState == SipConnectionState.CONNECTING -> c.warning
                                                        else -> c.destructive
                                                    }
                                                    val lineTitle = acc.callLineLabel(idx + 1)
                                                    val lineSubtitle = when {
                                                        isPaused -> "${acc.username} · Paused"
                                                        !acc.receiveIncomingCalls && accState == SipConnectionState.REGISTERED -> "${acc.username} · Outbound only"
                                                        accState == SipConnectionState.REGISTERED -> "${acc.username} · Online"
                                                        accState == SipConnectionState.CONNECTING -> "${acc.username} · Connecting…"
                                                        accState == SipConnectionState.ERROR -> "${acc.username} · Failed"
                                                        else -> "${acc.username} · Offline"
                                                    }

                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(
                                                                start = AppSpacing.s200,
                                                                end = AppSpacing.s75,
                                                                top = AppSpacing.s25,
                                                                bottom = AppSpacing.s25
                                                            )
                                                            .testTag("popup_sip_account_${idx + 1}"),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(9.dp)
                                                                    .clip(CircleShape)
                                                                    .background(dotColor)
                                                            )
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = lineTitle,
                                                                    style = t.body3,
                                                                    color = if (isPaused) c.inkSecondary else c.inkPrimary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Text(
                                                                    text = lineSubtitle,
                                                                    style = t.monoCaption,
                                                                    color = c.inkSecondary,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            val mizuState = if (universalSipBalanceEnabled && billing?.isSupported != true) {
                                                                mizuBalanceStates[acc.id]
                                                            } else {
                                                                null
                                                            }
                                                            if (mizuState != null) {
                                                                MizuBalanceBadgePill(
                                                                    state = mizuState,
                                                                    isAccountOnline = isOnline,
                                                                    compactForTightChip = true,
                                                                    onClick = {
                                                                        accountPopupExpanded = false
                                                                        onOpenMizuBalanceDialog(acc.id)
                                                                    },
                                                                    testTag = "popup_mizu_balance_${idx + 1}"
                                                                )
                                                            } else if (billing != null) {
                                                                SipBalanceBadgePill(
                                                                    billing = billing,
                                                                    isAccountOnline = isOnline,
                                                                    compactForTightChip = true,
                                                                    onClick = {
                                                                        accountPopupExpanded = false
                                                                        when {
                                                                            billing.balanceConsent != SipBalanceConsent.ENABLED -> {
                                                                                onOpenBalanceOptInPrompt(acc.id)
                                                                            }
                                                                            !billing.isSupported -> {
                                                                                onOpenBalanceUnavailableDialog(acc.id)
                                                                            }
                                                                            else -> {
                                                                                onOpenBillingPasswordPrompt(acc.id)
                                                                            }
                                                                        }
                                                                    },
                                                                    testTag = "popup_sip_balance_${idx + 1}"
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = { onToggleAccountPaused(acc.id) },
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .pressScale()
                                                                    .testTag("popup_toggle_pause_${idx + 1}")
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(36.dp)
                                                                        .clip(CircleShape)
                                                                        .background(if (isPaused) c.mintSoft else c.surfaceMuted)
                                                                        .border(
                                                                            width = 1.dp,
                                                                            color = if (isPaused) c.mint.copy(alpha = 0.45f) else c.outline,
                                                                            shape = CircleShape
                                                                        ),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Icon(
                                                                        imageVector = if (isPaused) PhosphorIcons.Play else PhosphorIcons.Pause,
                                                                        contentDescription = if (isPaused) "Resume $lineTitle" else "Pause $lineTitle",
                                                                        tint = if (isPaused) c.mintOnSoft else c.inkPrimary,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (hasSimBalanceSection) {
                                            if (showSipSectionInPopup) {
                                                HorizontalDivider(color = c.outline)
                                                Text(
                                                    text = stringResource(R.string.sim_balance_section_title),
                                                    style = t.caption3,
                                                    color = c.inkSecondary,
                                                    modifier = Modifier.padding(
                                                        start = AppSpacing.s200,
                                                        end = AppSpacing.s200,
                                                        top = AppSpacing.s75
                                                    )
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = AppSpacing.s50)
                                                    .testTag("popup_sim_balance_section")
                                            ) {
                                                simBalanceStates.forEach { simState ->
                                                    val simDotColor = when {
                                                        simState.operator.isUnderDevelopment -> c.warning
                                                        simState.status == SimBalanceStatus.ERROR ||
                                                            simState.status == SimBalanceStatus.PERMISSION_REQUIRED -> c.destructive
                                                        else -> c.mint
                                                    }
                                                    val resolvedSimExp = simState.compactExpiryDate
                                                    val simSubtitle = when {
                                                        simState.operator.isUnderDevelopment -> stringResource(R.string.sim_balance_airtel_badge)
                                                        !resolvedSimExp.isNullOrBlank() -> stringResource(R.string.sim_balance_expiry_format, resolvedSimExp)
                                                        !simState.errorMessage.isNullOrBlank() -> simState.errorMessage
                                                        else -> simState.carrierLabel
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable {
                                                                accountPopupExpanded = false
                                                                onOpenSimBalanceDetail(simState.storageKey)
                                                            }
                                                            .padding(
                                                                start = AppSpacing.s200,
                                                                end = AppSpacing.s75,
                                                                top = AppSpacing.s25,
                                                                bottom = AppSpacing.s25
                                                            )
                                                            .testTag("popup_sim_balance_row_${simState.slotIndex}"),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(9.dp)
                                                                .clip(CircleShape)
                                                                .background(simDotColor)
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = "SIM ${simState.slotIndex} · ${simState.operator.shortLabel}",
                                                                style = t.body3,
                                                                color = c.inkPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = simSubtitle,
                                                                style = t.monoCaption,
                                                                color = c.inkSecondary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        SimBalanceBadgePill(
                                                            state = simState,
                                                            onClick = {
                                                                accountPopupExpanded = false
                                                                onOpenSimBalanceDetail(simState.storageKey)
                                                            },
                                                            testTag = "popup_sim_balance_pill_${simState.slotIndex}"
                                                        )
                                                        if (simState.operator.isSupportedForCheck && !simState.operator.isUnderDevelopment) {
                                                            IconButton(
                                                                onClick = { onRefreshSimBalance(simState.storageKey) },
                                                                enabled = simState.status != SimBalanceStatus.CHECKING,
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .pressScale()
                                                                    .testTag("popup_sim_refresh_${simState.slotIndex}")
                                                            ) {
                                                                Icon(
                                                                    imageVector = PhosphorIcons.ArrowsClockwise,
                                                                    contentDescription = stringResource(R.string.sim_balance_refresh),
                                                                    tint = c.mintOnSoft,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = c.outline)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .pressScale()
                                                .clickable {
                                                    accountPopupExpanded = false
                                                    onOpenCallingAccounts()
                                                }
                                                .padding(
                                                    horizontal = AppSpacing.s200,
                                                    vertical = AppSpacing.s100
                                                )
                                                .testTag("popup_account_settings"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.UserGear,
                                                contentDescription = null,
                                                tint = c.inkPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.popup_account_settings),
                                                style = t.body5,
                                                color = c.inkPrimary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = c.mintSoft
                                            ) {
                                                Text(
                                                    text = "${accounts.size}/$MAX_SIP_ACCOUNTS",
                                                    style = t.monoCaption,
                                                    color = c.mintOnSoft,
                                                    modifier = Modifier.padding(
                                                        horizontal = AppSpacing.s75,
                                                        vertical = AppSpacing.s25
                                                    )
                                                )
                                            }
                                            Icon(
                                                imageVector = PhosphorIcons.CaretRight,
                                                contentDescription = null,
                                                tint = c.inkTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        HorizontalDivider(color = c.outline)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .pressScale()
                                                .clickable {
                                                    accountPopupExpanded = false
                                                    onOpenBalance()
                                                }
                                                .padding(
                                                    horizontal = AppSpacing.s200,
                                                    vertical = AppSpacing.s100
                                                )
                                                .testTag("popup_balance_button"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Wallet,
                                                contentDescription = null,
                                                tint = c.mintOnSoft,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.popup_balance_action),
                                                style = t.body5,
                                                color = c.inkPrimary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = PhosphorIcons.CaretRight,
                                                contentDescription = null,
                                                tint = c.inkTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        TopSettingsOrUpdateIconButton(
                            hasUpdate = hasAppUpdate,
                            onClick = onOpenSettings
                        )
                    }
                }

                // Top Navigation Tabs: Recents | Contacts (hidden in Bottom navigation mode & inline landscape mode)
                val metrics = LocalAppDisplayMetrics.current
                if (!isBottomNavMode && !showInlineLandscapeTabs) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter)
                            .testTag("tabs_row"),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ColorOsTabButton(
                            title = stringResource(R.string.tab_phone),
                            selected = pagerState.currentPage == 0,
                            onClick = {
                                val alreadyOnPhoneTab = pagerState.currentPage == 0 && uiState.activeTab == DialerTab.PHONE
                                onSelectTab(DialerTab.PHONE)
                                pagerScope.launch {
                                    if (pagerState.currentPage != 0) {
                                        pagerState.animateScrollToPage(0)
                                    } else if (alreadyOnPhoneTab &&
                                        (recentsListState.firstVisibleItemIndex > 0 || recentsListState.firstVisibleItemScrollOffset > 0)
                                    ) {
                                        userScrolledRecentsAway = false
                                        isProgrammaticRecentsTopScroll = true
                                        try {
                                            recentsListState.animateScrollToItem(0)
                                        } finally {
                                            isProgrammaticRecentsTopScroll = false
                                        }
                                    }
                                }
                            },
                            testTag = "tab_phone",
                            modifier = Modifier.weight(1f)
                        )
                        ColorOsTabButton(
                            title = stringResource(R.string.tab_contacts),
                            selected = pagerState.currentPage == 1,
                            onClick = {
                                onSelectTab(DialerTab.CONTACTS)
                                pagerScope.launch { pagerState.animateScrollToPage(1) }
                            },
                            testTag = "tab_contacts",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Default Phone App change detector banner (shown only when Default mode lost role)
                AnimatedVisibility(
                    visible = uiState.showSetDefaultDialerBanner,
                    enter = AppMotion.gentleExpandEnter(reducedMotion),
                    exit = AppMotion.gentleExpandExit(reducedMotion)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AppSpacing.s200,
                                end = AppSpacing.s200,
                                top = AppSpacing.s75
                            )
                            .testTag("default_dialer_restore_banner"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppSpacing.s100,
                                    end = AppSpacing.s75,
                                    top = AppSpacing.s50,
                                    bottom = AppSpacing.s50
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Phone,
                                contentDescription = null,
                                tint = c.warning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.default_dialer_restore_banner_message),
                                style = t.body4,
                                color = c.inkPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .pressScale()
                                    .clickable(onClick = onRequestSetDefaultDialer)
                                    .testTag("default_dialer_banner_ok"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = c.mint
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_ok),
                                        style = t.buttonSm,
                                        color = c.onAccent,
                                        modifier = Modifier.padding(
                                            horizontal = AppSpacing.s100,
                                            vertical = 6.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // SIM change detector banner (shown in Default + SIP mode when a new/swapped SIM is detected)
                val showSimChangeBanner = pendingSimChangePrompt != null &&
                    uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
                AnimatedVisibility(
                    visible = showSimChangeBanner,
                    enter = AppMotion.gentleExpandEnter(reducedMotion),
                    exit = AppMotion.gentleExpandExit(reducedMotion)
                ) {
                    pendingSimChangePrompt?.let { simPrompt ->
                        SimChangeDetectorTopBanner(
                            prompt = simPrompt,
                            onAcceptYes = onAcceptSimChangePrompt,
                            onDeclineNo = onDeclineSimChangePrompt
                        )
                    }
                }

                // Top SIP Balance Opt-In banner (BanglaCall/Weblink always; other providers only when Universal SIP Balance is off)
                val pendingBalanceOptIn = remember(billingStates, uiState.effectiveSipEnabled, universalSipBalanceEnabled) {
                    if (!uiState.effectiveSipEnabled) null
                    else billingStates.values.firstOrNull {
                        it.balanceConsent == SipBalanceConsent.UNASKED &&
                            (it.isSupported || !universalSipBalanceEnabled)
                    }
                }
                AnimatedVisibility(
                    visible = pendingBalanceOptIn != null,
                    enter = AppMotion.gentleExpandEnter(reducedMotion),
                    exit = AppMotion.gentleExpandExit(reducedMotion)
                ) {
                    pendingBalanceOptIn?.let { optInState ->
                        SipBalanceOptInTopBanner(
                            billing = optInState,
                            onConfirmYes = { onRespondToBalanceOptIn(optInState.accountId, true) },
                            onDeclineNo = { onRespondToBalanceOptIn(optInState.accountId, false) }
                        )
                    }
                }

                // Top Balance Error banner (AmarIP & Weblink only, after user opted in)
                val activeBalanceError = remember(billingStates, uiState.effectiveSipEnabled) {
                    if (!uiState.effectiveSipEnabled) null
                    else billingStates.values.firstOrNull {
                        it.isSupported &&
                            it.balanceConsent == SipBalanceConsent.ENABLED &&
                            it.hasError &&
                            !it.errorBannerDismissed
                    }
                }
                AnimatedVisibility(
                    visible = activeBalanceError != null,
                    enter = AppMotion.gentleExpandEnter(reducedMotion),
                    exit = AppMotion.gentleExpandExit(reducedMotion)
                ) {
                    activeBalanceError?.let { errState ->
                        SipBalanceErrorTopBanner(
                            billing = errState,
                            onEnterDifferentPassword = {
                                onOpenBillingPasswordPrompt(errState.accountId)
                            },
                            onRetry = { onRetryAccountBalance(errState.accountId) },
                            onDismiss = { onDismissBalanceErrorBanner(errState.accountId) }
                        )
                    }
                }

                val hasVisibleTopBanner = uiState.showSetDefaultDialerBanner ||
                    showSimChangeBanner ||
                    pendingBalanceOptIn != null ||
                    activeBalanceError != null
                if (hasVisibleTopBanner) {
                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .testTag("main_sections_pager"),
                    verticalAlignment = Alignment.Top,
                    userScrollEnabled = !uiState.isEditMode && !isSidePaneDialpadOpen
                ) { page ->
                    when (page) {
                        0 -> {
                            val showT9Suggestions = uiState.dialedNumber.isNotEmpty()
                            AnimatedContent(
                                targetState = showT9Suggestions,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds(),
                                contentAlignment = Alignment.TopStart,
                                transitionSpec = {
                                    if (DevicePerformanceProfile.tier == DevicePerformanceTier.LOW) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else {
                                        fadeIn(animationSpec = AppMotion.stateSpec()) togetherWith
                                            fadeOut(animationSpec = AppMotion.stateSpec())
                                    }
                                },
                                label = "recents_or_t9_content"
                            ) { showingT9 ->
                                if (showingT9) {
                                    T9DialpadSuggestionsContent(
                                        dialedNumber = uiState.dialedNumber,
                                        matches = effectiveT9Matches,
                                        matchingLogs = effectiveT9Logs,
                                        isDialpadOpen = uiState.isDialpadOpen,
                                        dialpadBottomPaddingDp = measuredDialpadClearanceDp,
                                        onClearDial = onDialClear,
                                        onCallSuggestion = { number, name ->
                                            onCallClick(number, name)
                                        },
                                        onFillNumber = onFillDialpadNumber,
                                        onAddNewContact = onOpenAddContact,
                                        onScrollToCollapseDialpad = onCloseDialpad,
                                        onOpenDialpad = onOpenDialpad,
                                        collapseOnScroll = !useSidePaneDialpad
                                    )
                                } else {
                                    val pendingCdrCount = remember(billingStates, uiState.callingMode, uiState.effectiveSipEnabled) {
                                        if (uiState.callingMode != AppCallingMode.ONLY_SIP || !uiState.effectiveSipEnabled) {
                                            0
                                        } else {
                                            billingStates.values
                                                .filter { it.isSupported && it.lastCheckSucceeded && !it.cdrBannerDismissed }
                                                .sumOf { it.pendingCdrEntries.size }
                                        }
                                    }
                                    PhoneRecentsTabContent(
                                        logs = filteredCallLogs,
                                        listState = recentsListState,
                                        currentDayKey = currentDayKey,
                                        contacts = contacts,
                                        spamNumbers = uiState.spamNumbers,
                                        callerIdCacheIndex = callerIdCacheIndex,
                                        callerIdCountryIso = callerIdCountryIso,
                                        onPrefetchUnknownRecents = onPrefetchUnknownRecents,
                                        burstStats = burstStats,
                                        missedCount = missedCount,
                                        activeFilter = uiState.callHistoryFilter,
                                        dialFilterActive = uiState.dialedNumber.isNotEmpty(),
                                        hasLoadedCallLogs = hasLoadedCallLogs,
                                        hasMoreCallLogs = hasMoreCallLogs,
                                        isLoadingOlderCallLogs = isLoadingOlderCallLogs,
                                        onLoadOlderCallLogs = onLoadOlderCallLogs,
                                        isEditMode = uiState.isEditMode,
                                        selectedIds = uiState.selectedLogIds,
                                        isDialpadOpen = uiState.isDialpadOpen,
                                        dialpadHeightScale = uiState.dialpadHeightScale,
                                        isCompactInfo = uiState.recentCallsInfoStyle == RecentCallsInfoStyle.COMPACT,
                                        isBottomNavMode = uiState.navigationBarStyle == NavigationBarStyle.BOTTOM,
                                        isVerticalRailMode = showVerticalNavRail,
                                        isSidePaneDialpadOpen = isSidePaneDialpadOpen,
                                        pendingCdrImportCount = pendingCdrCount,
                                        isImportingCdrLogs = uiState.isBannerCdrImporting,
                                        recentlyImportedCdrUuids = uiState.recentlyImportedCdrUuids,
                                        upcomingScheduledCallsCount = upcomingScheduledCallsCount,
                                        onOpenScheduledCalls = onOpenScheduledCalls,
                                        onImportPendingCdrLogs = onImportPendingCdrLogs,
                                        onDismissCdrImportBanner = onDismissCdrImportBanner,
                                        onCloseDialpad = onCloseDialpad,
                                        onSelectFilter = onSelectCallHistoryFilter,
                                        onClearDialFilter = onDialClear,
                                        onToggleSelectAll = {
                                            onToggleSelectAllLogs(filteredCallLogs.map { it.id }.toSet())
                                        },
                                        onDeleteSelected = onDeleteSelectedLogs,
                                        onToggleSelectLogGroup = onToggleLogGroupSelection,
                                        onCallLogClick = onCallClick,
                                        onCallLogInfoClick = onOpenCallDetails,
                                        onOpenSpotlightHold = { state ->
                                            displayedSpotlightHold = state
                                            activeSpotlightHold = state
                                        }
                                    )
                                }
                            }
                        }

                        1 -> {
                            ContactsTabContent(
                                contacts = contacts,
                                searchQuery = uiState.contactSearchQuery,
                                hasContactsPermission = uiState.hasContactsPermission,
                                isBottomNavMode = isBottomNavMode,
                                isVerticalRailMode = showVerticalNavRail,
                                onSearchChange = onSearchQueryChange,
                                onRequestSyncContacts = onRequestSyncContacts,
                                onContactClick = onOpenContactDetails,
                                onCallContactClick = onCallClick,
                                onEditContact = onEditContact,
                                onDeleteContact = onDeleteContact
                            )
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("inline_balance_tab_page")
                            ) {
                                BalanceOverviewContent(
                                    callingMode = uiState.callingMode,
                                    sipFeatureEnabled = uiState.effectiveSipEnabled,
                                    accounts = accounts,
                                    accountStates = accountStates,
                                    billingStates = billingStates,
                                    universalSipBalanceEnabled = universalSipBalanceEnabled,
                                    mizuBalanceStates = mizuBalanceStates,
                                    simBalanceEnabled = simBalanceEnabled,
                                    simBalanceStates = simBalanceStates,
                                    onOpenBalanceSettings = onOpenBalanceSettings,
                                    onRefreshSimBalance = onRefreshSimBalance,
                                    onOpenSimBalanceDetail = onOpenSimBalanceDetail,
                                    onRetrySipBalance = onRetryAccountBalance,
                                    onOpenSipBalanceOptIn = onOpenBalanceOptInPrompt,
                                    onOpenSipBalanceUnavailable = onOpenBalanceUnavailableDialog,
                                    onOpenMizuBalanceDialog = onOpenMizuBalanceDialog,
                                    refreshCooldownUntilByKey = balanceRefreshCooldowns,
                                    onCooldownsExpired = onCooldownsExpired,
                                    showInlineSettingsAction = true,
                                    bottomContentPadding = 120.dp
                                )
                            }
                        }
                    }
                }
            }

            // Docked right-hand Dialpad panel in wide landscape (45% right, 55% left Recents/T9)
            AnimatedVisibility(
                visible = isSidePaneDialpadOpen,
                enter = slideInHorizontally(
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
                    initialOffsetX = { it }
                ) + expandHorizontally(
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
                    expandFrom = Alignment.End
                ) + fadeIn(animationSpec = AppMotion.stateSpec()),
                exit = slideOutHorizontally(
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                    targetOffsetX = { it }
                ) + shrinkHorizontally(
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                    shrinkTowards = Alignment.End
                ) + fadeOut(animationSpec = AppMotion.stateSpec()),
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = if (isLandscape) AppSpacing.s50 else 0.dp, top = AppSpacing.s25, bottom = AppSpacing.s25)
            ) {
                Box(
                    modifier = Modifier
                        .width(sidePaneWidth)
                        .fillMaxHeight()
                ) {
                    renderDialpadSheet(true)
                }
            }
            }

            // Bottom-Right Mint Floating Dialpad Button on Recents Tab (Standard mode only)
            val showDialpadFab = !isBottomNavMode && pagerState.currentPage == 0 && !uiState.isEditMode && !uiState.isDialpadOpen
            AnimatedVisibility(
                visible = showDialpadFab,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = if (isLandscape) contentEndPadding + AppSpacing.s100 else AppSpacing.s300,
                        bottom = if (isLandscape) AppSpacing.s200 else AppSpacing.s300
                    )
            ) {
                val fabPolicy = LocalSurfaceEffectPolicy.current
                val isFabDefault = fabPolicy.theme == AppSurfaceTheme.DEFAULT
                FloatingActionButton(
                    onClick = onOpenDialpad,
                    shape = CircleShape,
                    containerColor = if (isFabDefault || fabPolicy.theme == AppSurfaceTheme.FROSTED_GLASS) c.mint else Color.Transparent,
                    contentColor = c.onAccent,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = if (isFabDefault) 2.dp else 0.dp,
                        pressedElevation = if (isFabDefault) 1.dp else 0.dp
                    ),
                    modifier = Modifier
                        .size(AppSpacing.s700)
                        .clayInteractiveSurface(
                            shape = CircleShape,
                            baseColor = c.mint,
                            isDark = c.isDark,
                            policy = fabPolicy
                        )
                        .pressScale()
                        .testTag("open_dialpad_fab")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Keypad,
                        contentDescription = "Open dialpad",
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Bottom-Right Adaptive Circular '+' FAB on Contacts Tab (elevated above bottom pill in Bottom mode)
            AnimatedVisibility(
                visible = pagerState.currentPage == 1 && !uiState.isDialpadOpen,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = when {
                            showVerticalNavRail && physicalBottomEdge == PhysicalBottomEdge.RIGHT ->
                                railClearance + AppSpacing.s100
                            isLandscape -> contentEndPadding + AppSpacing.s100
                            else -> AppSpacing.s300
                        },
                        bottom = when {
                            isBottomNavMode && !useVerticalBottomNavRail -> AppSpacing.s200 + 70.dp
                            isLandscape -> AppSpacing.s200
                            else -> AppSpacing.s300
                        }
                    )
            ) {
                Surface(
                    onClick = { onOpenAddContact("") },
                    shape = CircleShape,
                    color = c.surface,
                    contentColor = c.inkPrimary,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .size(AppSpacing.s700)
                        .pressScale()
                        .testTag("add_contact_fab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = PhosphorIcons.Plus,
                            contentDescription = stringResource(R.string.add_contact),
                            tint = c.inkPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Floating Bottom Navigation Bar (Bottom mode): horizontal in portrait, vertical rail on physical bottom edge in landscape
            val openDialpadAction: () -> Unit = {
                onSelectTab(DialerTab.PHONE)
                pagerScope.launch {
                    if (pagerState.currentPage != 0) {
                        pagerState.animateScrollToPage(0)
                    }
                }
                onOpenDialpad()
            }
            val selectRecentsAction: () -> Unit = {
                val alreadyOnPhoneTab = pagerState.currentPage == 0 && uiState.activeTab == DialerTab.PHONE
                onSelectTab(DialerTab.PHONE)
                pagerScope.launch {
                    if (pagerState.currentPage != 0) {
                        pagerState.animateScrollToPage(0)
                    } else if (alreadyOnPhoneTab &&
                        (recentsListState.firstVisibleItemIndex > 0 || recentsListState.firstVisibleItemScrollOffset > 0)
                    ) {
                        userScrolledRecentsAway = false
                        isProgrammaticRecentsTopScroll = true
                        try {
                            recentsListState.animateScrollToItem(0)
                        } finally {
                            isProgrammaticRecentsTopScroll = false
                        }
                    }
                }
            }
            val selectContactsAction: () -> Unit = {
                onSelectTab(DialerTab.CONTACTS)
                pagerScope.launch { pagerState.animateScrollToPage(1) }
            }
            val selectBalanceAction: () -> Unit = {
                onSelectTab(DialerTab.BALANCE)
                pagerScope.launch { pagerState.animateScrollToPage(2) }
            }

            AnimatedVisibility(
                visible = showBottomNavBar && !useVerticalBottomNavRail,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s200)
                    .testTag("bottom_nav_bar")
            ) {
                BottomNavigationPillBar(
                    selectedPage = pagerState.currentPage,
                    onOpenDialpad = openDialpadAction,
                    onSelectRecents = selectRecentsAction,
                    onSelectContacts = selectContactsAction,
                    onSelectBalance = selectBalanceAction
                )
            }

            AnimatedVisibility(
                visible = showVerticalNavRail,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(
                        if (physicalBottomEdge == PhysicalBottomEdge.LEFT) {
                            Alignment.CenterStart
                        } else {
                            Alignment.CenterEnd
                        }
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100)
                    .testTag("bottom_nav_vertical_rail")
            ) {
                VerticalNavigationPillRail(
                    selectedPage = pagerState.currentPage,
                    onOpenDialpad = openDialpadAction,
                    onSelectRecents = selectRecentsAction,
                    onSelectContacts = selectContactsAction,
                    onSelectBalance = selectBalanceAction
                )
            }

            // Smooth vertical slide + fade Dialpad Sheet (portrait / narrow screens only)
            AnimatedVisibility(
                visible = uiState.isDialpadOpen && !useSidePaneDialpad,
                enter = AppMotion.sheetEnter(reducedMotion),
                exit = AppMotion.sheetExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                renderDialpadSheet(false)
            }
        }
        }

        // Full-screen Recent Calls Spotlight Hold Overlay (dims background, keeps exact held row & anchored popup bright)
        RecentSpotlightHoldOverlay(
            visible = activeSpotlightHold != null,
            holdState = displayedSpotlightHold,
            rootOriginInRoot = rootOriginInRoot,
            rootSizePx = rootSizePx,
            reducedMotion = reducedMotion,
            onDismiss = { activeSpotlightHold = null },
            onCopyNumber = { number ->
                activeSpotlightHold = null
                copyTextToClipboard(context, number, "Phone number")
                onNotify("Number copied to clipboard")
            },
            onSendSms = { number ->
                activeSpotlightHold = null
                launchNativeSms(context, number, onNotify)
            },
            onEditBeforeCalling = { number ->
                activeSpotlightHold = null
                onEditBeforeCalling(number)
            },
            onNewContact = { number ->
                activeSpotlightHold = null
                onOpenAddContact(number)
            },
            onExistingContact = { number ->
                activeSpotlightHold = null
                onAddToExistingContact(number)
            },
            onToggleSpam = { number, name ->
                activeSpotlightHold = null
                onToggleSpam(number, name)
            },
            onToggleContactFavorite = { contact ->
                activeSpotlightHold = null
                onToggleContactFavorite(contact)
            },
            onAddToBlocklist = { number, name ->
                activeSpotlightHold = null
                onAddToBlocklist(number, name)
            },
            onDeleteCallLogGroup = { ids ->
                activeSpotlightHold = null
                onDeleteCallLogGroup(ids)
            }
        )

        // Re-ask Yes / No dialog opened when tapping a "Balance" pill
        uiState.balancePromptAccountId?.let { targetAccId ->
            billingStates[targetAccId]?.let { targetBilling ->
                SipBalanceOptInDialog(
                    billing = targetBilling,
                    onConfirmYes = { onRespondToBalanceOptIn(targetAccId, true) },
                    onDeclineNo = { onRespondToBalanceOptIn(targetAccId, false) },
                    onDismiss = onDismissBalanceOptInPrompt
                )
            }
        }

        // Balance unavailable popup dialog with Contact support button (for non-AmarIP/Weblink SIPs)
        uiState.balanceUnavailableAccountId?.let { targetAccId ->
            billingStates[targetAccId]?.let { targetBilling ->
                SipBalanceUnavailableDialog(
                    billing = targetBilling,
                    onContactSupport = { openTelegramSupportLink(context, onNotify) },
                    onDismiss = onDismissBalanceUnavailableDialog
                )
            }
        }

        // Billing portal password entry dialog (auto-opens if direct Yes check fails on AmarIP/Weblink,
        // or manually via Top Error Banner / tapping Balance pill)
        uiState.billingPasswordPromptAccountId?.let { targetAccId ->
            billingStates[targetAccId]?.takeIf { it.isSupported }?.let { targetBilling ->
                SipBillingPasswordDialog(
                    billing = targetBilling,
                    onSubmit = { enteredPassword ->
                        onSubmitBillingPassword(targetAccId, enteredPassword)
                    },
                    onDismiss = onDismissBillingPasswordPrompt
                )
            }
        }
    }
}

@Composable
private fun SimQuickStatusPill(
    simStates: List<SimBalanceUiState>,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val hasChecking = simStates.any { it.status == SimBalanceStatus.CHECKING }
    val hasAirtelOnly = simStates.isNotEmpty() && simStates.all { it.operator.isUnderDevelopment }
    val bgColor = if (hasAirtelOnly) c.warningSoft else c.mintSoft
    val fgColor = if (hasAirtelOnly) c.warning else c.mintOnSoft
    val borderAccent = if (hasAirtelOnly) c.warning else c.mint

    Surface(
        modifier = Modifier
            .pressScale()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("sim_status_pill"),
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderAccent.copy(alpha = 0.38f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = PhosphorIcons.SimCard,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (hasChecking) "SIM…" else "SIM",
                style = t.caption3,
                color = fgColor
            )
        }
    }
}

@Composable
private fun SipStatusPill(
    accountStatus: SipAccountStatus,
    accountStates: List<SipAccountRuntimeState>,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val effectiveStates = accountStates.ifEmpty { accountStatus.accounts }
    val totalCount = effectiveStates.size.coerceAtLeast(accountStatus.configuredCount)
    val networkAvailable = accountStatus.isNetworkAvailable

    val onlineCount = if (effectiveStates.isNotEmpty()) {
        effectiveStates.count { !it.isPaused && networkAvailable && it.state == SipConnectionState.REGISTERED }
    } else if (accountStatus.state == SipConnectionState.REGISTERED && networkAvailable) {
        accountStatus.registeredCount.coerceAtLeast(1)
    } else {
        0
    }
    val connectingCount = if (effectiveStates.isNotEmpty()) {
        effectiveStates.count { !it.isPaused && it.state == SipConnectionState.CONNECTING }
    } else if (accountStatus.state == SipConnectionState.CONNECTING) {
        1
    } else {
        0
    }

    val (bgColor, textColor, borderAccent) = when {
        totalCount > 0 && onlineCount == totalCount -> Triple(c.mintSoft, c.mintOnSoft, c.mint)
        onlineCount > 0 -> Triple(c.partialGreenSoft, c.partialGreenOnSoft, c.partialGreen)
        connectingCount > 0 -> Triple(c.warningSoft, c.warning, c.warning)
        else -> Triple(c.destructiveSoft, c.destructive, c.destructive)
    }

    val isFiveDotRing = totalCount >= 5
    Surface(
        modifier = Modifier
            .pressScale()
            .semantics {
                contentDescription = "$onlineCount of $totalCount SIP accounts online"
            }
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("sip_status_pill"),
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderAccent.copy(alpha = 0.38f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (isFiveDotRing) 10.dp else AppSpacing.s100,
                vertical = if (isFiveDotRing) 4.dp else AppSpacing.s75
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isFiveDotRing) 6.dp else AppSpacing.s75)
        ) {
            SipAccountIndicatorGlyph(
                accountStates = effectiveStates,
                totalCount = totalCount,
                fallbackState = accountStatus.state,
                isNetworkAvailable = networkAvailable,
                isConnecting = connectingCount > 0,
                highlightColor = textColor,
                pillBgColor = bgColor,
                c = c
            )
            Text(
                text = stringResource(R.string.status_sip_pill),
                style = t.caption3,
                color = textColor
            )
        }
    }
}

@Composable
private fun SipAccountIndicatorGlyph(
    accountStates: List<SipAccountRuntimeState>,
    totalCount: Int,
    fallbackState: SipConnectionState,
    isNetworkAvailable: Boolean,
    isConnecting: Boolean = false,
    highlightColor: Color = Color.Unspecified,
    pillBgColor: Color,
    c: AppColorPalette
) {
    fun colorForRuntime(acc: SipAccountRuntimeState?): Color = when {
        acc == null -> when {
            !isNetworkAvailable -> c.destructive
            fallbackState == SipConnectionState.REGISTERED -> c.mint
            fallbackState == SipConnectionState.CONNECTING -> c.warning
            else -> c.destructive
        }
        acc.isPaused -> c.warning
        !isNetworkAvailable -> c.destructive
        acc.state == SipConnectionState.REGISTERED -> c.mint
        acc.state == SipConnectionState.CONNECTING -> c.warning
        else -> c.destructive
    }

    when {
        totalCount >= 5 -> {
            val context = LocalContext.current
            val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
            val expandProgress by animateFloatAsState(
                targetValue = if (isConnecting) 1f else 0f,
                animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
                label = "sip_five_dot_expand_progress"
            )
            val arrowRotationDeg = if (isConnecting && !reducedMotion) {
                val transition = rememberInfiniteTransition(label = "sip_five_dot_arrow_spin")
                val angle by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1400, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "sip_five_dot_arrow_angle"
                )
                angle
            } else {
                0f
            }
            val dotColors = List(5) { idx -> colorForRuntime(accountStates.getOrNull(idx)) }
            val arrowColor = if (highlightColor != Color.Unspecified) highlightColor else c.inkPrimary
            val arrowHeadPath = remember { Path() }
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val numeralFontSize = with(density) { 5.2.dp.toSp() }
            val numeralBaseStyle = remember(numeralFontSize) {
                TextStyle(
                    fontSize = numeralFontSize,
                    lineHeight = numeralFontSize,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            }
            Canvas(
                modifier = Modifier
                    .size(width = 24.dp, height = 23.dp)
                    .testTag("sip_pill_indicator_dots_5")
            ) {
                val p = expandProgress
                val dotRadiusPx = (2.25f + (3.4f - 2.25f) * p).dp.toPx()
                val ringRadiusPx = (7.75f + (8.4f - 7.75f) * p).dp.toPx()
                val centerX = size.width / 2f
                // Offset downward slightly so the pentagon bounding box sits optically centered
                val bottomExtent = ringRadiusPx * kotlin.math.cos(Math.toRadians(36.0)).toFloat()
                val centerY = (size.height / 2f) + ((ringRadiusPx - bottomExtent) / 2f)

                // 5 status dots arranged clockwise from top (1 -> 2 -> 3 -> 4 -> 5)
                // Dots expand slightly and reveal numerals 1..5 while connecting
                for (i in 0 until 5) {
                    val angleRad = Math.toRadians((-90.0) + (i * 72.0))
                    val cx = centerX + ringRadiusPx * kotlin.math.cos(angleRad).toFloat()
                    val cy = centerY + ringRadiusPx * kotlin.math.sin(angleRad).toFloat()
                    val fillColor = dotColors[i]
                    drawCircle(
                        color = fillColor,
                        radius = dotRadiusPx,
                        center = Offset(cx, cy)
                    )
                    if (p > 0.02f) {
                        val baseLabelColor = if (fillColor.luminance() > 0.42f) Color.Black else Color.White
                        val measured = textMeasurer.measure(
                            text = (i + 1).toString(),
                            style = numeralBaseStyle.copy(color = baseLabelColor.copy(alpha = p))
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = cx - measured.size.width / 2f,
                                y = cy - measured.size.height / 2f
                            )
                        )
                    }
                }

                // Centered clockwise circular arrow showing alignment order; spins only while connecting
                val arrowRadiusPx = (3.2f + (3.0f - 3.2f) * p).dp.toPx()
                val arrowStrokePx = (1.2f + (1.12f - 1.2f) * p).dp.toPx()
                val startAngleDeg = -50f
                val sweepAngleDeg = 285f
                val endAngleRad = Math.toRadians((startAngleDeg + sweepAngleDeg).toDouble())
                val tipX = centerX + arrowRadiusPx * kotlin.math.cos(endAngleRad).toFloat()
                val tipY = centerY + arrowRadiusPx * kotlin.math.sin(endAngleRad).toFloat()
                // Clockwise tangent direction at arc end
                val tangentDeg = startAngleDeg + sweepAngleDeg + 90f
                val wingLenPx = (2.15f + (2.0f - 2.15f) * p).dp.toPx()
                val wingBackRad1 = Math.toRadians((tangentDeg + 145f).toDouble())
                val wingBackRad2 = Math.toRadians((tangentDeg - 145f).toDouble())
                arrowHeadPath.reset()
                arrowHeadPath.moveTo(
                    tipX + wingLenPx * kotlin.math.cos(wingBackRad1).toFloat(),
                    tipY + wingLenPx * kotlin.math.sin(wingBackRad1).toFloat()
                )
                arrowHeadPath.lineTo(tipX, tipY)
                arrowHeadPath.lineTo(
                    tipX + wingLenPx * kotlin.math.cos(wingBackRad2).toFloat(),
                    tipY + wingLenPx * kotlin.math.sin(wingBackRad2).toFloat()
                )

                rotate(degrees = arrowRotationDeg, pivot = Offset(centerX, centerY)) {
                    drawArc(
                        color = arrowColor,
                        startAngle = startAngleDeg,
                        sweepAngle = sweepAngleDeg,
                        useCenter = false,
                        topLeft = Offset(centerX - arrowRadiusPx, centerY - arrowRadiusPx),
                        size = androidx.compose.ui.geometry.Size(arrowRadiusPx * 2f, arrowRadiusPx * 2f),
                        style = Stroke(width = arrowStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = arrowHeadPath,
                        color = arrowColor,
                        style = Stroke(width = arrowStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
        totalCount == 4 -> {
            val barColors = List(4) { idx -> colorForRuntime(accountStates.getOrNull(idx)) }
            Canvas(
                modifier = Modifier
                    .size(width = 15.dp, height = 12.dp)
                    .testTag("sip_pill_indicator_tally_4")
            ) {
                val strokePx = 2.0.dp.toPx()
                val padX = strokePx * 0.85f
                val topY = strokePx * 0.65f
                val bottomY = size.height - strokePx * 0.65f
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val step = usableW / 3f

                // 4 vertical tally strokes (||||) for accounts 1..4
                for (i in 0 until 4) {
                    val x = padX + step * i
                    drawLine(
                        color = barColors[i],
                        start = Offset(x, topY),
                        end = Offset(x, bottomY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        totalCount == 3 -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.testTag("sip_pill_indicator_lines")
            ) {
                for (i in 0 until 3) {
                    Box(
                        modifier = Modifier
                            .width(11.dp)
                            .height(2.2.dp)
                            .clip(CircleShape)
                            .background(colorForRuntime(accountStates.getOrNull(i)))
                    )
                }
            }
        }
        totalCount == 2 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("sip_pill_indicator_two_dots")
            ) {
                for (i in 0 until 2) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colorForRuntime(accountStates.getOrNull(i)))
                    )
                }
            }
        }
        else -> {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colorForRuntime(accountStates.firstOrNull()))
                    .testTag("sip_pill_indicator_single_dot")
            )
        }
    }
}

@Composable
private fun BottomNavigationPillBar(
    selectedPage: Int,
    onOpenDialpad: () -> Unit,
    onSelectRecents: () -> Unit,
    onSelectContacts: () -> Unit,
    onSelectBalance: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Separate circular Dialpad button on the left
        FloatingActionButton(
            onClick = onOpenDialpad,
            shape = CircleShape,
            containerColor = if (isDefaultSurface || surfacePolicy.theme == AppSurfaceTheme.FROSTED_GLASS) c.mint else Color.Transparent,
            contentColor = c.onAccent,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = if (isDefaultSurface) 4.dp else 0.dp,
                pressedElevation = if (isDefaultSurface) 1.dp else 0.dp
            ),
            modifier = Modifier
                .size(58.dp)
                .clayInteractiveSurface(
                    shape = CircleShape,
                    baseColor = c.mint,
                    isDark = c.isDark,
                    policy = surfacePolicy
                )
                .pressScale()
                .testTag("bottom_nav_dialpad_button")
        ) {
            Icon(
                imageVector = PhosphorIcons.Keypad,
                contentDescription = "Open dialpad",
                modifier = Modifier.size(25.dp)
            )
        }

        // Icon-only pill on the right: Recent calls | Contacts | Balance
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(58.dp)
                .surfaceChromeBackground(
                    shape = CircleShape,
                    baseColor = c.surface,
                    colors = c,
                    policy = surfacePolicy
                )
                .testTag("bottom_nav_pill"),
            shape = CircleShape,
            color = if (isDefaultSurface) c.surface else Color.Transparent,
            border = if (isDefaultSurface) BorderStroke(1.dp, c.outline) else null,
            shadowElevation = if (isDefaultSurface) 4.dp else 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavPillIconButton(
                    icon = PhosphorIcons.ClockCounterClockwise,
                    contentDescription = stringResource(R.string.tab_phone),
                    selected = selectedPage == 0,
                    onClick = onSelectRecents,
                    testTag = "bottom_nav_recents_button",
                    modifier = Modifier.weight(1f)
                )
                BottomNavPillIconButton(
                    icon = PhosphorIcons.AddressBook,
                    contentDescription = stringResource(R.string.tab_contacts),
                    selected = selectedPage == 1,
                    onClick = onSelectContacts,
                    testTag = "bottom_nav_contacts_button",
                    modifier = Modifier.weight(1f)
                )
                BottomNavPillIconButton(
                    icon = PhosphorIcons.Wallet,
                    contentDescription = stringResource(R.string.nav_balance_action),
                    selected = selectedPage == 2,
                    onClick = onSelectBalance,
                    testTag = "bottom_nav_balance_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VerticalNavigationPillRail(
    selectedPage: Int,
    onOpenDialpad: () -> Unit,
    onSelectRecents: () -> Unit,
    onSelectContacts: () -> Unit,
    onSelectBalance: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(58.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upright vertical icon-only pill: Balance (top) | Contacts (middle) | Recents (bottom)
        Surface(
            modifier = Modifier
                .width(58.dp)
                .weight(1f, fill = false)
                .heightIn(min = 172.dp, max = 228.dp)
                .surfaceChromeBackground(
                    shape = CircleShape,
                    baseColor = c.surface,
                    colors = c,
                    policy = surfacePolicy
                )
                .testTag("bottom_nav_pill"),
            shape = CircleShape,
            color = if (isDefaultSurface) c.surface else Color.Transparent,
            border = if (isDefaultSurface) BorderStroke(1.dp, c.outline) else null,
            shadowElevation = if (isDefaultSurface) 4.dp else 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VerticalNavRailIconButton(
                    icon = PhosphorIcons.Wallet,
                    contentDescription = stringResource(R.string.nav_balance_action),
                    selected = selectedPage == 2,
                    onClick = onSelectBalance,
                    testTag = "bottom_nav_balance_button",
                    modifier = Modifier.weight(1f)
                )
                VerticalNavRailIconButton(
                    icon = PhosphorIcons.AddressBook,
                    contentDescription = stringResource(R.string.tab_contacts),
                    selected = selectedPage == 1,
                    onClick = onSelectContacts,
                    testTag = "bottom_nav_contacts_button",
                    modifier = Modifier.weight(1f)
                )
                VerticalNavRailIconButton(
                    icon = PhosphorIcons.ClockCounterClockwise,
                    contentDescription = stringResource(R.string.tab_phone),
                    selected = selectedPage == 0,
                    onClick = onSelectRecents,
                    testTag = "bottom_nav_recents_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Separate circular Dialpad button at the bottom of the physical-edge rail
        FloatingActionButton(
            onClick = onOpenDialpad,
            shape = CircleShape,
            containerColor = if (isDefaultSurface || surfacePolicy.theme == AppSurfaceTheme.FROSTED_GLASS) c.mint else Color.Transparent,
            contentColor = c.onAccent,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = if (isDefaultSurface) 4.dp else 0.dp,
                pressedElevation = if (isDefaultSurface) 1.dp else 0.dp
            ),
            modifier = Modifier
                .size(58.dp)
                .clayInteractiveSurface(
                    shape = CircleShape,
                    baseColor = c.mint,
                    isDark = c.isDark,
                    policy = surfacePolicy
                )
                .pressScale()
                .testTag("bottom_nav_dialpad_button")
        ) {
            Icon(
                imageVector = PhosphorIcons.Keypad,
                contentDescription = "Open dialpad",
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
private fun VerticalNavRailIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val bgColor by animateColorAsState(
        targetValue = if (selected && isDefaultSurface) c.mintSoft else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "vertical_nav_rail_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = resolveActiveNavIconTint(selected, c, surfacePolicy.theme),
        animationSpec = AppMotion.stateSpec(),
        label = "vertical_nav_rail_icon"
    )
    Box(
        modifier = modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .then(
                if (isDefaultSurface) {
                    Modifier.clip(CircleShape).background(bgColor)
                } else {
                    Modifier.activeNavPillBackground(
                        selected = selected,
                        shape = CircleShape,
                        colors = c,
                        policy = surfacePolicy
                    ).clip(CircleShape)
                }
            )
            .pressScale()
            .clickable(onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun BottomNavPillIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val bgColor by animateColorAsState(
        targetValue = if (selected && isDefaultSurface) c.mintSoft else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "bottom_nav_pill_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = resolveActiveNavIconTint(selected, c, surfacePolicy.theme),
        animationSpec = AppMotion.stateSpec(),
        label = "bottom_nav_pill_icon"
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .fillMaxHeight()
            .then(
                if (isDefaultSurface) {
                    Modifier.clip(CircleShape).background(bgColor)
                } else {
                    Modifier.activeNavPillBackground(
                        selected = selected,
                        shape = CircleShape,
                        colors = c,
                        policy = surfacePolicy
                    ).clip(CircleShape)
                }
            )
            .pressScale()
            .clickable(onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ColorOsTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    compactInline: Boolean = false,
    tightHorizontalPadding: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val surfacePolicy = LocalSurfaceEffectPolicy.current
    val isDefaultSurface = surfacePolicy.theme == AppSurfaceTheme.DEFAULT
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            if (isDefaultSurface) c.mint else c.onAccent
        } else {
            c.inkSecondary
        },
        animationSpec = AppMotion.stateSpec(),
        label = "tab_text_color"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected && isDefaultSurface) c.mint else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "tab_indicator_color"
    )
    val hPad = when {
        compactInline && tightHorizontalPadding -> AppSpacing.s75
        compactInline -> AppSpacing.s100
        else -> metrics.horizontalGutter
    }
    val vPad = if (compactInline) AppSpacing.s50 else AppSpacing.s75

    Column(
        modifier = modifier
            .then(if (compactInline) Modifier.width(IntrinsicSize.Max) else Modifier)
            .heightIn(min = AppSpacing.s600)
            .pressScale()
            .then(
                if (isDefaultSurface) {
                    Modifier.clip(RoundedCornerShape(AppRadius.lg))
                } else {
                    Modifier
                        .padding(vertical = 4.dp)
                        .activeNavPillBackground(
                            selected = selected,
                            shape = CircleShape,
                            colors = c,
                            policy = surfacePolicy
                        )
                        .clip(CircleShape)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = if (selected) t.heading6 else t.title2,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (isDefaultSurface) {
            Spacer(modifier = Modifier.height(if (compactInline) 2.dp else AppSpacing.s50))
            Box(
                modifier = Modifier
                    .then(
                        if (compactInline) {
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                        } else {
                            Modifier.width(AppSpacing.s400)
                        }
                    )
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(indicatorColor)
            )
        }
    }
}

private data class DailyCallGroup(
    val groupKey: String,
    val latestLog: CallLogEntity,
    val matchedContact: ContactItem?,
    val callCount: Int,
    val allLogIds: Set<Long>,
    val hasCdrImported: Boolean = false,
    val cdrUuids: Set<String> = emptySet()
)

private data class RecentSpotlightHoldState(
    val group: DailyCallGroup,
    val resolvedName: String?,
    val title: String,
    val hasDisplayName: Boolean,
    val isFromCallerId: Boolean = false,
    val secondaryCallerIdName: String = "",
    val isMarkedSpam: Boolean,
    val avatarSpec: CallerAvatarSpec,
    val carrierOrCountry: String?,
    val formattedTime: String,
    val rowBoundsInRoot: Rect
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneRecentsTabContent(
    logs: List<CallLogEntity>,
    listState: LazyListState = rememberLazyListState(),
    currentDayKey: Int = RecentsScrollAnchorPolicy.currentCalendarDayKey(),
    contacts: List<ContactItem>,
    spamNumbers: Set<String>,
    callerIdCacheIndex: Map<String, com.clros.callerid.CallerIdEntry> = emptyMap(),
    callerIdCountryIso: String = "BD",
    onPrefetchUnknownRecents: (List<String>) -> Unit = {},
    burstStats: Map<String, CallerBurstStats>,
    missedCount: Int,
    activeFilter: CallHistoryFilter,
    dialFilterActive: Boolean,
    hasLoadedCallLogs: Boolean = true,
    hasMoreCallLogs: Boolean = false,
    isLoadingOlderCallLogs: Boolean = false,
    onLoadOlderCallLogs: () -> Unit = {},
    isEditMode: Boolean,
    selectedIds: Set<Long>,
    isDialpadOpen: Boolean,
    dialpadHeightScale: Float,
    isCompactInfo: Boolean = false,
    isBottomNavMode: Boolean = false,
    isVerticalRailMode: Boolean = false,
    isSidePaneDialpadOpen: Boolean = false,
    pendingCdrImportCount: Int = 0,
    isImportingCdrLogs: Boolean = false,
    recentlyImportedCdrUuids: Set<String> = emptySet(),
    upcomingScheduledCallsCount: Int = 0,
    onOpenScheduledCalls: () -> Unit = {},
    onImportPendingCdrLogs: () -> Unit = {},
    onDismissCdrImportBanner: () -> Unit = {},
    onCloseDialpad: () -> Unit,
    onSelectFilter: (CallHistoryFilter) -> Unit,
    onClearDialFilter: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onToggleSelectLogGroup: (Set<Long>) -> Unit,
    onCallLogClick: (String, String?) -> Unit,
    onCallLogInfoClick: (String) -> Unit,
    onOpenSpotlightHold: (RecentSpotlightHoldState) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val metrics = LocalAppDisplayMetrics.current
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateHeaderFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }
    val collapseDialpadOnScroll = remember(isDialpadOpen, isSidePaneDialpadOpen, onCloseDialpad) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isDialpadOpen && !isSidePaneDialpadOpen && source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 0.5f) {
                    onCloseDialpad()
                }
                return Offset.Zero
            }
        }
    }

    val contactByCanonicalKey = remember(contacts) {
        val lookup = HashMap<String, ContactItem>(contacts.size * 2)
        contacts.forEach { contact ->
            contact.phoneNumbers.forEach { entry ->
                val key = BangladeshNumberUtils.canonicalKey(entry.number)
                if (key.isNotEmpty() && !lookup.containsKey(key)) {
                    lookup[key] = contact
                }
            }
        }
        lookup
    }

    val unknownHandlesForPrefetch = remember(logs, contactByCanonicalKey) {
        logs.asSequence()
            .filter { log ->
                val key = BangladeshNumberUtils.canonicalKey(log.number)
                val hasContact = key.isNotEmpty() && contactByCanonicalKey.containsKey(key)
                !hasContact && log.displayName.isNullOrBlank()
            }
            .map { it.number }
            .distinct()
            .take(25)
            .toList()
    }
    LaunchedEffect(unknownHandlesForPrefetch) {
        if (unknownHandlesForPrefetch.isNotEmpty()) {
            onPrefetchUnknownRecents(unknownHandlesForPrefetch)
        }
    }

    // Group by calendar day, then consolidate calls for the same saved contact (across all of
    // its phone numbers) or same canonical phone number into 1 single row per calendar day.
    val groupedByDate = remember(logs, contactByCanonicalKey, currentDayKey) {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayStart = todayStart - 86_400_000L

        val dayBuckets = LinkedHashMap<String, MutableList<CallLogEntity>>()
        logs.forEach { log ->
            val label = when {
                log.timestampMillis >= todayStart -> "Today"
                log.timestampMillis >= yesterdayStart -> "Yesterday"
                else -> dateHeaderFormatter.format(Date(log.timestampMillis))
            }
            dayBuckets.getOrPut(label) { mutableListOf() }.add(log)
        }

        val consolidated = LinkedHashMap<String, List<DailyCallGroup>>()
        dayBuckets.forEach { (dateLabel, dayLogs) ->
            val entityBuckets = LinkedHashMap<String, MutableList<CallLogEntity>>()
            val matchedContactsByBucket = HashMap<String, ContactItem?>()

            dayLogs.forEach { log ->
                val canonical = BangladeshNumberUtils.canonicalKey(log.number)
                val matchedContact = if (canonical.isNotEmpty()) contactByCanonicalKey[canonical] else null
                val bucketKey = when {
                    matchedContact != null -> "contact:${matchedContact.id}"
                    canonical.isNotEmpty() -> "num:$canonical"
                    else -> "raw:${log.number.trim()}"
                }
                entityBuckets.getOrPut(bucketKey) { mutableListOf() }.add(log)
                if (!matchedContactsByBucket.containsKey(bucketKey)) {
                    matchedContactsByBucket[bucketKey] = matchedContact
                }
            }

            consolidated[dateLabel] = entityBuckets.map { (bucketKey, items) ->
                val latest = items.maxByOrNull { it.timestampMillis } ?: items.first()
                DailyCallGroup(
                    groupKey = "$dateLabel|$bucketKey",
                    latestLog = latest,
                    matchedContact = matchedContactsByBucket[bucketKey],
                    callCount = items.size,
                    allLogIds = items.map { it.id }.toSet(),
                    hasCdrImported = latest.isCdrImported,
                    cdrUuids = items.mapNotNull { it.cdrUuid?.takeIf { uuid -> uuid.isNotBlank() } }.toSet()
                )
            }
        }
        consolidated
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Mini Pill Call History Filter Tabs + Fixed Right Schedule Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = metrics.horizontalGutter,
                    end = AppSpacing.s75
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(CallHistoryFilter.entries) { filter ->
                    val selected = filter == activeFilter
                    val label = when (filter) {
                        CallHistoryFilter.ALL -> stringResource(R.string.filter_all)
                        CallHistoryFilter.MISSED -> if (missedCount > 0) {
                            "${stringResource(R.string.filter_missed)} ($missedCount)"
                        } else {
                            stringResource(R.string.filter_missed)
                        }
                        CallHistoryFilter.INCOMING -> stringResource(R.string.filter_incoming)
                        CallHistoryFilter.OUTGOING -> stringResource(R.string.filter_outgoing)
                    }
                    val chipBg by animateColorAsState(
                        targetValue = when {
                            selected && filter == CallHistoryFilter.MISSED -> c.destructiveSoft
                            selected -> c.mintSoft
                            else -> c.surfaceMuted
                        },
                        animationSpec = AppMotion.stateSpec(),
                        label = "filter_chip_bg"
                    )
                    val chipBorder by animateColorAsState(
                        targetValue = when {
                            selected && filter == CallHistoryFilter.MISSED -> c.destructive.copy(alpha = 0.45f)
                            selected -> c.mint
                            else -> c.outline
                        },
                        animationSpec = AppMotion.stateSpec(),
                        label = "filter_chip_border"
                    )
                    val chipText by animateColorAsState(
                        targetValue = when {
                            selected && filter == CallHistoryFilter.MISSED -> c.destructive
                            selected -> c.mintOnSoft
                            else -> c.inkSecondary
                        },
                        animationSpec = AppMotion.stateSpec(),
                        label = "filter_chip_text"
                    )
                    Surface(
                        modifier = Modifier
                            .height(30.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .clickable { onSelectFilter(filter) }
                            .testTag("history_filter_${filter.name.lowercase()}"),
                        shape = CircleShape,
                        color = chipBg,
                        border = BorderStroke(width = 1.dp, color = chipBorder)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = if (selected) t.caption4 else t.caption5,
                                color = chipText,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            ScheduleFilterIconButton(
                upcomingCount = upcomingScheduledCallsCount,
                onClick = onOpenScheduledCalls,
                modifier = Modifier.padding(
                    start = AppSpacing.s25,
                    end = (metrics.horizontalGutter - 3.dp).coerceAtLeast(0.dp)
                )
            )
        }

        // Edit Mode Bulk Action Bar
        val reducedMotionLocal = remember(context) { AppMotion.isReducedMotion(context) }

        // CDR Call Log Import suggestion (shown ONLY in SIP Only mode after balance check succeeds)
        AnimatedVisibility(
            visible = (pendingCdrImportCount > 0 || isImportingCdrLogs) && !isEditMode && !dialFilterActive,
            enter = AppMotion.gentleExpandEnter(reducedMotionLocal),
            exit = AppMotion.gentleExpandExit(reducedMotionLocal)
        ) {
            SipCdrImportBanner(
                pendingCount = pendingCdrImportCount,
                isImporting = isImportingCdrLogs,
                onImport = onImportPendingCdrLogs,
                onDismiss = onDismissCdrImportBanner
            )
        }

        AnimatedVisibility(
            visible = isEditMode,
            enter = AppMotion.gentleExpandEnter(reducedMotionLocal),
            exit = AppMotion.gentleExpandExit(reducedMotionLocal)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = c.mintSoft
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            text = if (selectedIds.size == logs.size && logs.isNotEmpty()) "Deselect all" else "Select all",
                            style = t.buttonSm,
                            color = c.mintOnSoft
                        )
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = t.monoCaption,
                        color = c.inkSecondary
                    )
                    TextButton(
                        onClick = onDeleteSelected,
                        enabled = selectedIds.isNotEmpty()
                    ) {
                        Text(
                            text = "Delete",
                            style = t.buttonSm,
                            color = if (selectedIds.isNotEmpty()) c.destructive else c.inkTertiary
                        )
                    }
                }
            }
        }

        if (dialFilterActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Matching recent calls",
                    style = t.caption2,
                    color = c.inkSecondary
                )
                Text(
                    text = "Clear",
                    style = t.buttonXsm,
                    color = c.mintOnSoft,
                    modifier = Modifier.clickable(onClick = onClearDialFilter)
                )
            }
        }

        if (logs.isEmpty() && !hasLoadedCallLogs) {
            Box(modifier = Modifier.fillMaxSize())
        } else if (logs.isEmpty()) {
            val emptyTitle = when {
                dialFilterActive -> "No matching calls"
                activeFilter == CallHistoryFilter.MISSED -> "No missed calls"
                activeFilter == CallHistoryFilter.INCOMING -> "No incoming calls"
                activeFilter == CallHistoryFilter.OUTGOING -> "No outgoing calls"
                else -> stringResource(R.string.empty_recents_title)
            }
            val emptySubtitle = when {
                dialFilterActive -> "No recent call logs match the entered digits."
                activeFilter != CallHistoryFilter.ALL -> "Switch filters above to view other call history."
                else -> stringResource(R.string.empty_recents_subtitle)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.s400, vertical = AppSpacing.s600),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = AppSpacing.s600)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppSpacing.s700)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Keypad,
                            contentDescription = null,
                            tint = c.mint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                    Text(
                        text = emptyTitle,
                        style = t.title3,
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Text(
                        text = emptySubtitle,
                        style = t.body6,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(collapseDialpadOnScroll)
                    .testTag("recents_call_log_list"),
                contentPadding = PaddingValues(
                    top = AppSpacing.s25,
                    bottom = if (isDialpadOpen && !isSidePaneDialpadOpen) {
                        DialerHeightConfig.resolveRecentsBottomPaddingDp(dialpadHeightScale).dp
                    } else if (isSidePaneDialpadOpen || isVerticalRailMode) {
                        32.dp
                    } else if (isBottomNavMode) {
                        120.dp
                    } else {
                        112.dp
                    }
                )
            ) {
                groupedByDate.forEach { (dateHeader, dayGroups) ->
                    item(key = "date_header_$dateHeader", contentType = "call_log_header") {
                        Text(
                            text = dateHeader,
                            style = t.caption3,
                            color = c.inkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = metrics.horizontalGutter,
                                    end = metrics.horizontalGutter,
                                    top = 6.dp,
                                    bottom = 2.dp
                                )
                                .testTag("call_history_date_header_$dateHeader")
                        )
                    }
                    items(
                        items = dayGroups,
                        key = { it.groupKey },
                        contentType = { "call_log_row" }
                    ) { group ->
                        val log = group.latestLog
                        val isSelected = group.allLogIds.isNotEmpty() && group.allLogIds.all { selectedIds.contains(it) }
                        val savedContactName = group.matchedContact?.name?.takeIf { it.isNotBlank() }
                            ?: log.displayName?.takeIf { it.isNotBlank() }
                        val callerIdEntry = remember(log.number, callerIdCacheIndex, callerIdCountryIso) {
                            if (callerIdCacheIndex.isEmpty()) {
                                null
                            } else {
                                com.clros.callerid.CallerIdUtils
                                    .lookupCandidateKeys(log.number, callerIdCountryIso)
                                    .firstNotNullOfOrNull { callerIdCacheIndex[it] }
                            }
                        }
                        val resolvedName = savedContactName ?: callerIdEntry?.callerName?.takeIf { it.isNotBlank() }
                        val isFromCallerId = savedContactName.isNullOrBlank() && callerIdEntry != null
                        val secondaryCallerIdName = if (!savedContactName.isNullOrBlank()) {
                            callerIdEntry?.callerName?.trim().orEmpty()
                        } else {
                            ""
                        }
                        val hasDisplayName = !resolvedName.isNullOrBlank()
                        val title = resolvedName ?: log.number
                        val canonicalKey = remember(log.number) {
                            BangladeshNumberUtils.canonicalKey(log.number).ifBlank { log.number.trim() }
                        }
                        val isMarkedSpam = if (!savedContactName.isNullOrBlank()) {
                            spamNumbers.contains(canonicalKey)
                        } else {
                            spamNumbers.contains(canonicalKey) || (callerIdEntry?.isSpam == true)
                        }
                        val stats = burstStats[canonicalKey]
                        val avatarSpec = remember(savedContactName, resolvedName, isMarkedSpam, stats) {
                            CallerAvatarResolver.resolve(
                                isSavedContact = !savedContactName.isNullOrBlank(),
                                displayName = resolvedName,
                                isBlockedOrSpam = isMarkedSpam,
                                recentCallCount24h = stats?.totalCalls24h ?: 0,
                                recentMissedOrShortCount24h = stats?.missedOrShortCalls24h ?: 0
                            )
                        }
                        val carrierOrCountry = remember(log.number) {
                            BangladeshNumberUtils.detectOperatorBadge(log.number)
                        }
                        val formattedTime = remember(log.timestampMillis) {
                            timeFormatter.format(Date(log.timestampMillis))
                        }
                        var rowBoundsInRoot by remember(group.groupKey) { mutableStateOf(Rect.Zero) }

                        val rowSurfacePolicy = LocalSurfaceEffectPolicy.current
                        val rowRadii = LocalSurfaceThemeRadii.current
                        val isDefaultRowSurface = rowSurfacePolicy.theme == AppSurfaceTheme.DEFAULT
                        val rowShape = remember(rowRadii.row) { RoundedCornerShape(rowRadii.row) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (!isDefaultRowSurface) {
                                        Modifier
                                            .padding(horizontal = AppSpacing.s100, vertical = 3.dp)
                                            .surfaceCardContainer(
                                                shape = rowShape,
                                                baseColor = c.surface,
                                                colors = c,
                                                policy = rowSurfacePolicy,
                                                selected = isSelected,
                                                cornerRadiusDp = rowRadii.row
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                                .onGloballyPositioned { coords ->
                                    rowBoundsInRoot = coords.boundsInRoot()
                                }
                                .combinedClickable(
                                    onClick = {
                                        if (isEditMode) {
                                            onToggleSelectLogGroup(group.allLogIds)
                                        } else {
                                            onCallLogClick(log.number, resolvedName)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isEditMode && rowBoundsInRoot.width > 0f && rowBoundsInRoot.height > 0f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onOpenSpotlightHold(
                                                RecentSpotlightHoldState(
                                                    group = group,
                                                    resolvedName = resolvedName,
                                                    title = title,
                                                    hasDisplayName = hasDisplayName,
                                                    isFromCallerId = isFromCallerId,
                                                    secondaryCallerIdName = secondaryCallerIdName,
                                                    isMarkedSpam = isMarkedSpam,
                                                    avatarSpec = avatarSpec,
                                                    carrierOrCountry = carrierOrCountry,
                                                    formattedTime = formattedTime,
                                                    rowBoundsInRoot = rowBoundsInRoot
                                                )
                                            )
                                        }
                                    }
                                )
                                .testTag("call_log_row_${log.id}")
                        ) {
                            val isFreshCdrHighlight = recentlyImportedCdrUuids.isNotEmpty() &&
                                group.cdrUuids.any { it in recentlyImportedCdrUuids }
                            RecentCallLogRowContent(
                                group = group,
                                resolvedName = resolvedName,
                                title = title,
                                hasDisplayName = hasDisplayName,
                                isFromCallerId = isFromCallerId,
                                secondaryCallerIdName = secondaryCallerIdName,
                                isSpamCaller = isMarkedSpam,
                                avatarSpec = avatarSpec,
                                carrierOrCountry = carrierOrCountry,
                                formattedTime = formattedTime,
                                isEditMode = isEditMode,
                                isSelected = isSelected,
                                isCompactInfo = isCompactInfo,
                                isFreshCdrHighlight = isFreshCdrHighlight,
                                onInfoClick = { onCallLogInfoClick(log.number) }
                            )
                        }
                    }
                }
                if (hasMoreCallLogs && !dialFilterActive && activeFilter == CallHistoryFilter.ALL) {
                    item(key = "load_older_calls_footer", contentType = "load_more_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.horizontalGutter,
                                    vertical = 10.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(
                                onClick = onLoadOlderCallLogs,
                                enabled = !isLoadingOlderCallLogs,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("load_older_calls_button")
                            ) {
                                if (isLoadingOlderCallLogs) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = c.mintOnSoft
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Loading older calls...",
                                        style = t.buttonSm,
                                        color = c.inkSecondary
                                    )
                                } else {
                                    Text(
                                        text = "Load older calls",
                                        style = t.buttonSm,
                                        color = c.mintOnSoft
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCallLogRowContent(
    group: DailyCallGroup,
    resolvedName: String?,
    title: String,
    hasDisplayName: Boolean,
    isFromCallerId: Boolean = false,
    secondaryCallerIdName: String = "",
    isSpamCaller: Boolean = false,
    avatarSpec: CallerAvatarSpec,
    carrierOrCountry: String?,
    formattedTime: String,
    isEditMode: Boolean,
    isSelected: Boolean,
    isCompactInfo: Boolean = false,
    isFreshCdrHighlight: Boolean = false,
    onInfoClick: (() -> Unit)?
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val log = group.latestLog
    val isMissed = log.callDirection == CallDirection.MISSED
    val isIncoming = log.callDirection == CallDirection.INCOMING
    val showCdrBadge = group.hasCdrImported

    var trackHighlightFade by remember(group.groupKey) { mutableStateOf(isFreshCdrHighlight) }
    if (isFreshCdrHighlight && !trackHighlightFade) {
        trackHighlightFade = true
    }

    val rowHighlightModifier = if (trackHighlightFade) {
        val highlightAlpha by animateFloatAsState(
            targetValue = if (isFreshCdrHighlight) 1f else 0f,
            animationSpec = tween(durationMillis = 350),
            finishedListener = { finalValue ->
                if (finalValue <= 0.005f && !isFreshCdrHighlight) {
                    trackHighlightFade = false
                }
            },
            label = "cdrImportHighlightAlpha"
        )
        if (highlightAlpha > 0.005f) {
            val shape = RoundedCornerShape(AppRadius.lg)
            Modifier
                .clip(shape)
                .background(c.mintSoft.copy(alpha = 0.44f * highlightAlpha))
                .border(
                    width = 1.dp,
                    color = c.mint.copy(alpha = 0.24f * highlightAlpha),
                    shape = shape
                )
        } else {
            Modifier
        }
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s75, vertical = 1.dp)
            .then(rowHighlightModifier)
            .padding(
                start = (metrics.horizontalGutter - AppSpacing.s75).coerceAtLeast(8.dp),
                end = if (isEditMode) {
                    (metrics.horizontalGutter - AppSpacing.s75).coerceAtLeast(8.dp)
                } else {
                    (metrics.horizontalGutter - AppSpacing.s75 - 14.dp).coerceAtLeast(2.dp)
                },
                top = 5.dp,
                bottom = 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isEditMode) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) c.mint else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) c.mint else c.outline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = PhosphorIcons.Check,
                        contentDescription = "Selected",
                        tint = c.onAccent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
        }

        CallerWaveAvatar(
            spec = avatarSpec,
            seedKey = resolvedName ?: log.number,
            photoUri = group.matchedContact?.photoUri,
            size = 40.dp,
            modifier = Modifier.testTag("call_log_avatar_${log.id}")
        )

        Spacer(modifier = Modifier.width(12.dp))

        val callerIdBadgeLabel = stringResource(R.string.caller_id_badge_label)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                if (isFromCallerId && !isSpamCaller) {
                    val titleAnnotated = remember(title) {
                        buildAnnotatedString {
                            appendInlineContent("caller_id_shield", "[ID]")
                            append(" ")
                            append(title)
                        }
                    }
                    val titleInlineContent = remember(log.id, c.mintSoft, c.mintOnSoft, callerIdBadgeLabel) {
                        mapOf(
                            "caller_id_shield" to InlineTextContent(
                                Placeholder(
                                    width = 16.sp,
                                    height = 16.sp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(c.mintSoft)
                                        .testTag("call_log_caller_id_badge_${log.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ShieldCheck,
                                        contentDescription = callerIdBadgeLabel,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        )
                    }
                    Text(
                        text = titleAnnotated,
                        inlineContent = titleInlineContent,
                        style = t.body3.copy(lineHeight = 19.sp),
                        color = if (isMissed) c.destructive else c.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                } else {
                    Text(
                        text = title,
                        style = if (hasDisplayName) t.body3.copy(lineHeight = 19.sp) else t.monoBodySm,
                        color = if (isMissed || isSpamCaller) c.destructive else c.inkPrimary,
                        maxLines = if (isFromCallerId) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (group.callCount > 1) {
                    Text(
                        text = "(${group.callCount})",
                        style = t.monoCaption,
                        color = if (isMissed || isSpamCaller) c.destructive else c.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (isSpamCaller) {
                    Surface(
                        shape = CircleShape,
                        color = c.destructiveSoft,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .testTag("call_log_spam_badge_${log.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.caller_id_spam_badge),
                            style = t.caption3,
                            color = c.destructive,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            if (secondaryCallerIdName.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                val secondaryAnnotated = remember(secondaryCallerIdName) {
                    buildAnnotatedString {
                        appendInlineContent("secondary_caller_id_shield", "[ID]")
                        append(" ")
                        append(secondaryCallerIdName)
                    }
                }
                val secondaryInlineContent = remember(c.mintOnSoft, callerIdBadgeLabel) {
                    mapOf(
                        "secondary_caller_id_shield" to InlineTextContent(
                            Placeholder(
                                width = 13.sp,
                                height = 13.sp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                            )
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShieldCheck,
                                contentDescription = callerIdBadgeLabel,
                                tint = c.mintOnSoft,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    )
                }
                Text(
                    text = secondaryAnnotated,
                    inlineContent = secondaryInlineContent,
                    style = t.caption5.copy(lineHeight = 16.sp),
                    color = c.mintOnSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("call_log_truecaller_name_${log.id}")
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val dirIcon = when (log.callDirection) {
                    CallDirection.OUTGOING -> PhosphorIcons.PhoneOutgoing
                    CallDirection.INCOMING -> PhosphorIcons.PhoneIncoming
                    CallDirection.MISSED -> PhosphorIcons.PhoneMissed
                }
                val dirTint = when {
                    isMissed -> c.destructive
                    isIncoming -> c.mint
                    else -> c.inkTertiary
                }
                Icon(
                    imageVector = dirIcon,
                    contentDescription = log.callDirection.name,
                    tint = dirTint,
                    modifier = Modifier
                        .size(14.dp)
                        .testTag("call_log_direction_icon_${log.id}")
                )

                val isSimLog = log.id < 0L && !com.clros.telecom.TelecomHelper.isTaggedDeviceSipLog(log)
                CallLogAccountBadge(
                    isSimLog = isSimLog,
                    slot = log.accountSlot,
                    isCompact = isCompactInfo,
                    modifier = Modifier.testTag("call_log_account_badge_${log.id}")
                )

                if (showCdrBadge) {
                    Surface(
                        shape = CircleShape,
                        color = c.mint.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = stringResource(R.string.sip_cdr_imported_badge),
                            style = t.caption5,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                .testTag("call_log_cdr_badge_${log.id}")
                        )
                    }
                }

                // In Compact mode, hide phone numbers strictly for saved contacts (keep for Caller ID & unsaved)
                val isSavedContact = hasDisplayName && !isFromCallerId
                if (hasDisplayName && (!isCompactInfo || !isSavedContact)) {
                    Text(
                        text = log.number,
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("call_log_number_text_${log.id}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Right stack: Time on top, short BD carrier or international country directly below
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = formattedTime,
                style = t.monoCaption,
                color = c.inkTertiary,
                maxLines = 1,
                softWrap = false
            )
            if (carrierOrCountry != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = carrierOrCountry,
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (!isEditMode) {
            IconButton(
                onClick = { onInfoClick?.invoke() },
                enabled = onInfoClick != null,
                modifier = Modifier
                    .size(AppSpacing.s600)
                    .pressScale()
                    .testTag("call_log_info_${log.id}")
            ) {
                Icon(
                    imageVector = PhosphorIcons.Info,
                    contentDescription = "Call details for $title",
                    tint = c.inkPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
internal fun ScheduleFilterIconButton(
    upcomingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val hasSchedules = upcomingCount > 0
    val chipBg by animateColorAsState(
        targetValue = if (hasSchedules) c.mintSoft else c.surfaceMuted,
        animationSpec = AppMotion.stateSpec(),
        label = "schedule_filter_bg"
    )
    val chipBorder by animateColorAsState(
        targetValue = if (hasSchedules) c.mint else c.outline,
        animationSpec = AppMotion.stateSpec(),
        label = "schedule_filter_border"
    )
    val iconTint by animateColorAsState(
        targetValue = if (hasSchedules) c.mintOnSoft else c.inkSecondary,
        animationSpec = AppMotion.stateSpec(),
        label = "schedule_filter_icon_tint"
    )
    val contentDesc = if (hasSchedules) {
        stringResource(R.string.recents_schedule_button_cd_count, upcomingCount)
    } else {
        stringResource(R.string.recents_schedule_button_cd)
    }
    val badgeText = if (upcomingCount > 99) "99+" else "$upcomingCount"

    Box(
        modifier = modifier
            .pressScale()
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable(
                role = Role.Button,
                onClickLabel = contentDesc,
                onClick = onClick
            )
            .padding(horizontal = 3.dp, vertical = 2.dp)
            .testTag("recents_schedule_button"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(30.dp),
            shape = CircleShape,
            color = chipBg,
            border = BorderStroke(width = 1.dp, color = chipBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = PhosphorIcons.CalendarClock,
                    contentDescription = contentDesc,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (hasSchedules) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                    .testTag("recents_schedule_badge"),
                shape = CircleShape,
                color = c.mint,
                border = BorderStroke(width = 1.5.dp, color = c.background)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 3.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        style = t.monoCaption.copy(
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = c.onAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentSpotlightHoldOverlay(
    visible: Boolean,
    holdState: RecentSpotlightHoldState?,
    rootOriginInRoot: Offset,
    rootSizePx: IntSize,
    reducedMotion: Boolean,
    onDismiss: () -> Unit,
    onCopyNumber: (String) -> Unit,
    onSendSms: (String) -> Unit,
    onEditBeforeCalling: (String) -> Unit,
    onNewContact: (String) -> Unit,
    onExistingContact: (String) -> Unit,
    onToggleSpam: (String, String?) -> Unit,
    onToggleContactFavorite: (ContactItem) -> Unit,
    onAddToBlocklist: (String, String?) -> Unit,
    onDeleteCallLogGroup: (Set<Long>) -> Unit
) {
    BackHandler(enabled = visible, onBack = onDismiss)

    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val density = LocalDensity.current
    val metrics = LocalAppDisplayMetrics.current

    val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val gapPx = with(density) { 8.dp.toPx() }
    val horizontalMarginPx = with(density) { metrics.horizontalGutter.toPx() }
    val estimatedMenuHeightPx = with(density) { 320.dp.toPx() }

    var measuredMenuSize by remember(holdState?.group?.groupKey) { mutableStateOf(IntSize.Zero) }

    val scrimEnter = if (reducedMotion) fadeIn(tween(80)) else fadeIn(tween(180))
    val scrimExit = if (reducedMotion) fadeOut(tween(80)) else fadeOut(tween(150))

    AnimatedVisibility(
        visible = visible && holdState != null,
        enter = scrimEnter,
        exit = scrimExit
    ) {
        val state = holdState ?: return@AnimatedVisibility
        val log = state.group.latestLog
        val savedContact = state.group.matchedContact

        val rowLeftPx = (state.rowBoundsInRoot.left - rootOriginInRoot.x).coerceAtLeast(0f)
        val rowTopPx = (state.rowBoundsInRoot.top - rootOriginInRoot.y).coerceAtLeast(0f)
        val rowBottomPx = (state.rowBoundsInRoot.bottom - rootOriginInRoot.y).coerceAtLeast(rowTopPx)
        val rowWidthPx = state.rowBoundsInRoot.width.coerceAtLeast(1f)
        val rowHeightPx = state.rowBoundsInRoot.height.coerceAtLeast(1f)

        val containerWidthPx = rootSizePx.width.toFloat().coerceAtLeast(rowWidthPx)
        val containerHeightPx = rootSizePx.height.toFloat().coerceAtLeast(rowBottomPx + 1f)

        val effectiveMenuHeightPx = if (measuredMenuSize.height > 0) {
            measuredMenuSize.height.toFloat()
        } else {
            estimatedMenuHeightPx
        }
        val menuTopPx = computeSpotlightMenuTopPx(
            rowTopPx = rowTopPx,
            rowBottomPx = rowBottomPx,
            menuHeightPx = effectiveMenuHeightPx,
            containerHeightPx = containerHeightPx,
            gapPx = gapPx,
            topInsetPx = statusTopPx + with(density) { 12.dp.toPx() },
            bottomInsetPx = navBottomPx + with(density) { 16.dp.toPx() }
        )
        val opensAbove = menuTopPx + effectiveMenuHeightPx <= rowTopPx + 1f
        val menuWidthPx = if (measuredMenuSize.width > 0) {
            measuredMenuSize.width.toFloat()
        } else {
            with(density) { 192.dp.toPx() }
        }
        val maxMenuLeftPx = (containerWidthPx - horizontalMarginPx - menuWidthPx).coerceAtLeast(horizontalMarginPx)
        val menuLeftPx = (rowLeftPx + horizontalMarginPx).coerceIn(horizontalMarginPx, maxMenuLeftPx)

        val rowWidthDp = with(density) { rowWidthPx.toDp() }
        val rowHeightDp = with(density) { rowHeightPx.toDp() }
        val maxMenuHeightDp = with(density) {
            ((containerHeightPx - statusTopPx - navBottomPx) * 0.62f).coerceAtLeast(220f).toDp()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Gently dimmed scrim over everything except the held row and anchored popup
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("recent_spotlight_scrim")
            )

            val spotlightPolicy = LocalSurfaceEffectPolicy.current
            val spotlightRadii = LocalSurfaceThemeRadii.current
            val isDefaultSpotlight = spotlightPolicy.theme == AppSurfaceTheme.DEFAULT
            val spotlightRowShape = RoundedCornerShape(if (isDefaultSpotlight) AppRadius.xl else spotlightRadii.row)
            // 2. Bright spotlight copy of the EXACT held row at its exact screen coordinates
            Surface(
                modifier = Modifier
                    .offset { IntOffset(rowLeftPx.roundToInt(), rowTopPx.roundToInt()) }
                    .width(rowWidthDp)
                    .heightIn(min = rowHeightDp)
                    .surfaceChromeBackground(
                        shape = spotlightRowShape,
                        baseColor = c.surface,
                        colors = c,
                        policy = spotlightPolicy
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("recent_spotlight_row_${log.id}"),
                shape = spotlightRowShape,
                color = if (isDefaultSpotlight) c.surface else Color.Transparent,
                shadowElevation = if (isDefaultSpotlight) 10.dp else 0.dp,
                border = if (isDefaultSpotlight) BorderStroke(1.dp, c.outline) else null
            ) {
                RecentCallLogRowContent(
                    group = state.group,
                    resolvedName = state.resolvedName,
                    title = state.title,
                    hasDisplayName = state.hasDisplayName,
                    isFromCallerId = state.isFromCallerId,
                    secondaryCallerIdName = state.secondaryCallerIdName,
                    isSpamCaller = state.isMarkedSpam,
                    avatarSpec = state.avatarSpec,
                    carrierOrCountry = state.carrierOrCountry,
                    formattedTime = state.formattedTime,
                    isEditMode = false,
                    isSelected = false,
                    onInfoClick = null
                )
            }

            // 3. Smoothly animated popup card anchored directly below (or above) the held row
            AnimatedVisibility(
                visible = visible,
                enter = if (reducedMotion) {
                    fadeIn(tween(80))
                } else {
                    fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.35f, if (opensAbove) 1f else 0f),
                        animationSpec = tween(190)
                    )
                },
                exit = if (reducedMotion) {
                    fadeOut(tween(80))
                } else {
                    fadeOut(tween(140)) + scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.35f, if (opensAbove) 1f else 0f),
                        animationSpec = tween(140)
                    )
                },
                modifier = Modifier
                    .offset { IntOffset(menuLeftPx.roundToInt(), menuTopPx.roundToInt()) }
                    .onSizeChanged { measuredMenuSize = it }
            ) {
                val menuShape = RoundedCornerShape(if (isDefaultSpotlight) AppRadius.xl else spotlightRadii.card)
                Surface(
                    modifier = Modifier
                        .widthIn(min = 168.dp, max = 212.dp)
                        .heightIn(max = maxMenuHeightDp)
                        .surfaceChromeBackground(
                            shape = menuShape,
                            baseColor = c.surface,
                            colors = c,
                            policy = spotlightPolicy
                        )
                        .testTag("call_log_context_menu_${log.id}"),
                    shape = menuShape,
                    color = if (isDefaultSpotlight) c.surface else Color.Transparent,
                    shadowElevation = if (isDefaultSpotlight) 14.dp else 0.dp,
                    border = if (isDefaultSpotlight) BorderStroke(1.dp, c.outline) else null
                ) {
                    Column(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = AppSpacing.s50)
                    ) {
                        SpotlightMenuActionRow(
                            label = stringResource(R.string.action_copy_number),
                            icon = PhosphorIcons.Copy,
                            tint = c.inkPrimary,
                            testTag = "recent_menu_copy",
                            onClick = { onCopyNumber(log.number) }
                        )
                        SpotlightMenuActionRow(
                            label = stringResource(R.string.action_send_sms),
                            icon = PhosphorIcons.ChatCircleText,
                            tint = c.inkPrimary,
                            testTag = "recent_menu_sms",
                            onClick = { onSendSms(log.number) }
                        )
                        SpotlightMenuActionRow(
                            label = stringResource(R.string.action_edit_before_calling),
                            icon = PhosphorIcons.Keypad,
                            tint = c.inkPrimary,
                            testTag = "recent_menu_edit_before_call",
                            onClick = { onEditBeforeCalling(log.number) }
                        )
                        if (savedContact == null) {
                            SpotlightMenuActionRow(
                                label = stringResource(R.string.action_new_contact),
                                icon = PhosphorIcons.UserPlus,
                                tint = c.inkPrimary,
                                testTag = "recent_menu_new_contact",
                                onClick = { onNewContact(log.number) }
                            )
                            SpotlightMenuActionRow(
                                label = stringResource(R.string.action_existing_contact),
                                icon = PhosphorIcons.AddressBook,
                                tint = c.inkPrimary,
                                testTag = "recent_menu_existing_contact",
                                onClick = { onExistingContact(log.number) }
                            )
                            SpotlightMenuActionRow(
                                label = stringResource(
                                    if (state.isMarkedSpam) R.string.action_unmark_spam
                                    else R.string.action_mark_as_spam
                                ),
                                icon = PhosphorIcons.Prohibit,
                                tint = if (state.isMarkedSpam) c.inkPrimary else c.destructive,
                                textColor = if (state.isMarkedSpam) c.inkPrimary else c.destructive,
                                testTag = "recent_menu_toggle_spam",
                                onClick = { onToggleSpam(log.number, state.resolvedName) }
                            )
                        } else {
                            SpotlightMenuActionRow(
                                label = stringResource(
                                    if (savedContact.isFavorite) R.string.action_remove_from_star
                                    else R.string.action_add_to_star
                                ),
                                icon = if (savedContact.isFavorite) PhosphorIcons.StarFill else PhosphorIcons.Star,
                                tint = if (savedContact.isFavorite) c.favoriteGold else c.inkPrimary,
                                testTag = "recent_menu_star_contact",
                                onClick = { onToggleContactFavorite(savedContact) }
                            )
                        }
                        SpotlightMenuActionRow(
                            label = stringResource(R.string.action_add_to_blocklist),
                            icon = PhosphorIcons.Prohibit,
                            tint = c.inkPrimary,
                            testTag = "recent_menu_blocklist",
                            onClick = { onAddToBlocklist(log.number, state.resolvedName) }
                        )
                        SpotlightMenuActionRow(
                            label = stringResource(R.string.action_delete),
                            icon = PhosphorIcons.Trash,
                            tint = c.destructive,
                            textColor = c.destructive,
                            testTag = "recent_menu_delete_log",
                            onClick = { onDeleteCallLogGroup(state.group.allLogIds) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightMenuActionRow(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    textColor: Color = LocalAppColors.current.inkPrimary,
    onClick: () -> Unit
) {
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = AppSpacing.s75)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = t.body5,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactsTabContent(
    contacts: List<ContactItem>,
    searchQuery: String,
    hasContactsPermission: Boolean,
    isBottomNavMode: Boolean = false,
    isVerticalRailMode: Boolean = false,
    onSearchChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onContactClick: (String) -> Unit,
    onCallContactClick: (String, String?) -> Unit,
    onEditContact: (ContactItem) -> Unit,
    onDeleteContact: (ContactItem) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val metrics = LocalAppDisplayMetrics.current
    var multiNumberPickerContact by remember { mutableStateOf<ContactItem?>(null) }

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val qDigits = DialerRepository.normalizeDigits(q)
        val qCanonical = BangladeshNumberUtils.canonicalKey(q)
        if (q.isEmpty()) contacts
        else contacts.filter { item ->
            item.name.lowercase().contains(q) ||
                item.phoneNumbers.any { entry ->
                    entry.number.lowercase().contains(q) ||
                        (qDigits.isNotEmpty() && DialerRepository.normalizeDigits(entry.number).contains(qDigits)) ||
                        (qCanonical.isNotEmpty() && BangladeshNumberUtils.canonicalKey(entry.number).contains(qCanonical))
                }
        }
    }

    val grouped = remember(filtered) {
        buildContactSections(filtered)
    }

    val sectionPositions = remember(grouped) {
        val map = mutableMapOf<String, Int>()
        var idx = 0
        grouped.forEach { (letter, list) ->
            map[letter] = idx
            idx += 1 + list.size
        }
        map
    }

    val jumpRailEntries = remember(grouped) {
        buildContactsJumpRailEntries(grouped)
    }
    val showJumpRail = jumpRailEntries.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = metrics.horizontalGutter,
                    end = metrics.horizontalGutter,
                    top = AppSpacing.s75,
                    bottom = AppSpacing.s50
                )
                .testTag("contacts_search_input"),
            textStyle = t.body6,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_contacts_placeholder),
                    style = t.body6,
                    color = c.inkTertiary
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = PhosphorIcons.MagnifyingGlass,
                    contentDescription = "Search contacts",
                    tint = c.inkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = "Clear search",
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(AppRadius.xl),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surfaceMuted,
                focusedBorderColor = c.mint,
                unfocusedBorderColor = c.outline,
                focusedTextColor = c.inkPrimary,
                unfocusedTextColor = c.inkPrimary,
                cursorColor = c.mint
            )
        )

        if (!hasContactsPermission) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75)
                    .pressScale()
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .clickable(onClick = onRequestSyncContacts)
                    .testTag("sync_device_contacts_banner"),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.mintSoft,
                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.AddressBook,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Tap to sync Android device contacts",
                            style = t.caption1,
                            color = c.mintOnSoft
                        )
                    }
                    Text(
                        text = "Sync",
                        style = t.buttonSm,
                        color = c.mintOnSoft
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.s400),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = AppSpacing.s500)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppSpacing.s700)
                            .clip(CircleShape)
                            .background(c.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.AddressBook,
                            contentDescription = null,
                            tint = c.inkSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching contacts" else stringResource(R.string.empty_contacts_title),
                        style = t.title3,
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Try a different name or phone number." else stringResource(R.string.empty_contacts_subtitle),
                        style = t.body6,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = if (showJumpRail) 20.dp else 0.dp),
                    contentPadding = PaddingValues(
                        top = 2.dp,
                        bottom = when {
                            isVerticalRailMode -> 88.dp
                            isBottomNavMode -> 172.dp
                            else -> 104.dp
                        }
                    )
                ) {
                    grouped.forEach { (letter, sectionContacts) ->
                        item(key = "header_$letter", contentType = "contact_header") {
                            if (letter == CONTACTS_STAR_SECTION) {
                                Row(
                                    modifier = Modifier
                                        .padding(
                                            start = metrics.horizontalGutter,
                                            top = 6.dp,
                                            bottom = 2.dp
                                        )
                                        .testTag("contacts_section_header_star"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.StarFill,
                                        contentDescription = "Starred contacts",
                                        tint = c.favoriteGold,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Starred",
                                        style = t.caption3,
                                        color = c.inkSecondary
                                    )
                                }
                            } else {
                                Text(
                                    text = letter,
                                    style = t.caption3,
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(
                                        start = metrics.horizontalGutter,
                                        top = 6.dp,
                                        bottom = 2.dp
                                    )
                                )
                            }
                        }
                        items(
                            items = sectionContacts,
                            key = { "${letter}_${it.id}" },
                            contentType = { "contact_row" }
                        ) { contact ->
                            val contactAvatarSpec = remember(contact.name) {
                                CallerAvatarResolver.resolve(
                                    isSavedContact = true,
                                    displayName = contact.name
                                )
                            }
                            var cardMenuExpanded by remember(letter, contact.id) { mutableStateOf(false) }

                            val contactSurfacePolicy = LocalSurfaceEffectPolicy.current
                            val contactRadii = LocalSurfaceThemeRadii.current
                            val isDefaultContactSurface = contactSurfacePolicy.theme == AppSurfaceTheme.DEFAULT
                            val contactCardShape = remember(contactRadii.row) { RoundedCornerShape(contactRadii.row) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (!isDefaultContactSurface) {
                                            Modifier
                                                .padding(
                                                    start = AppSpacing.s100,
                                                    end = if (showJumpRail) 4.dp else AppSpacing.s100,
                                                    top = 3.dp,
                                                    bottom = 3.dp
                                                )
                                                .surfaceCardContainer(
                                                    shape = contactCardShape,
                                                    baseColor = c.surface,
                                                    colors = c,
                                                    policy = contactSurfacePolicy,
                                                    cornerRadiusDp = contactRadii.row
                                                )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onContactClick(contact.id) }
                                    .padding(
                                        start = if (isDefaultContactSurface) metrics.horizontalGutter else AppSpacing.s100,
                                        end = when {
                                            !isDefaultContactSurface -> AppSpacing.s50
                                            showJumpRail -> 2.dp
                                            !contact.isDeviceContact -> (metrics.horizontalGutter - 12.dp).coerceAtLeast(2.dp)
                                            else -> (metrics.horizontalGutter - 7.dp).coerceAtLeast(4.dp)
                                        },
                                        top = 4.dp,
                                        bottom = 4.dp
                                    )
                                    .testTag("contact_row_${contact.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CallerWaveAvatar(
                                    spec = contactAvatarSpec,
                                    seedKey = contact.name,
                                    photoUri = contact.photoUri,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = contact.name,
                                            style = t.body3,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!contact.isDeviceContact) {
                                            Surface(
                                                shape = RoundedCornerShape(AppRadius.sm),
                                                color = c.mintSoft
                                            ) {
                                                Text(
                                                    text = "SIP",
                                                    style = t.monoCaption,
                                                    color = c.mintOnSoft,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    val extraCount = (contact.phoneNumbers.size - 1).coerceAtLeast(0)
                                    Text(
                                        text = if (extraCount > 0) "${contact.phoneNumber}  +$extraCount" else contact.phoneNumber,
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (contact.isFavorite) {
                                    Icon(
                                        imageVector = PhosphorIcons.StarFill,
                                        contentDescription = "Favorite",
                                        tint = c.favoriteGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .pressScale()
                                        .clickable {
                                            if (contact.phoneNumbers.size > 1) {
                                                multiNumberPickerContact = contact
                                            } else {
                                                onCallContactClick(contact.phoneNumber, contact.name)
                                            }
                                        }
                                        .testTag("contact_call_${contact.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.mintSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.PhoneFilled,
                                            contentDescription = "Quick call ${contact.name}",
                                            tint = c.mintOnSoft,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                if (!contact.isDeviceContact) {
                                    Box {
                                        IconButton(
                                            onClick = { cardMenuExpanded = true },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .pressScale()
                                                .testTag("contact_menu_${contact.id}")
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.DotsThreeVertical,
                                                contentDescription = "More actions for ${contact.name}",
                                                tint = c.inkSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = cardMenuExpanded,
                                            onDismissRequest = { cardMenuExpanded = false },
                                            containerColor = c.surface,
                                            shape = RoundedCornerShape(AppRadius.xl),
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.edit_contact),
                                                        style = t.body5,
                                                        color = c.inkPrimary
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PencilSimple,
                                                        contentDescription = null,
                                                        tint = c.inkPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    cardMenuExpanded = false
                                                    onEditContact(contact)
                                                },
                                                modifier = Modifier.testTag("contact_menu_edit_${contact.id}")
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.action_delete),
                                                        style = t.body5,
                                                        color = c.destructive
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Trash,
                                                        contentDescription = null,
                                                        tint = c.destructive,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    cardMenuExpanded = false
                                                    onDeleteContact(contact)
                                                },
                                                modifier = Modifier.testTag("contact_menu_delete_${contact.id}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Smart Quick-Jump Rail: ★ (if present) -> English A–Z (>= 3) -> Bangla letters (>= 3) -> # (if present)
                if (showJumpRail) {
                    val hasEnglishInRail = remember(jumpRailEntries) {
                        jumpRailEntries.any { it.firstOrNull()?.let { ch -> ch in 'A'..'Z' } == true }
                    }
                    val firstBanglaInRail = remember(jumpRailEntries) {
                        jumpRailEntries.firstOrNull { it.firstOrNull()?.let(::isBanglaChar) == true }
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(end = 2.dp, top = 8.dp, bottom = 92.dp)
                            .testTag("contacts_alphabet_rail"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        jumpRailEntries.forEach { entry ->
                            val firstChar = entry.firstOrNull()
                            if (hasEnglishInRail && entry == firstBanglaInRail) {
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 3.dp)
                                        .width(10.dp)
                                        .height(1.dp)
                                        .background(c.outline)
                                )
                            }

                            if (entry == CONTACTS_STAR_SECTION) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            val targetIdx = sectionPositions[entry] ?: 0
                                            coroutineScope.launch {
                                                listState.animateScrollToItem(targetIdx)
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("contacts_rail_star"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.StarFill,
                                        contentDescription = "Jump to starred contacts",
                                        tint = c.favoriteGold,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            } else {
                                val isBanglaEntry = firstChar != null && isBanglaChar(firstChar)
                                Text(
                                    text = entry,
                                    style = t.caption5.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    color = if (isBanglaEntry) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            val targetIdx = sectionPositions[entry] ?: return@clickable
                                            coroutineScope.launch {
                                                listState.animateScrollToItem(targetIdx)
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .testTag("contacts_rail_$entry")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    multiNumberPickerContact?.let { targetContact ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { multiNumberPickerContact = null },
            sheetState = sheetState,
            containerColor = c.surface,
            contentColor = c.inkPrimary,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
            modifier = Modifier.testTag("contacts_choose_number_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s100),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Text(
                    text = stringResource(R.string.choose_number_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = targetContact.name,
                    style = t.caption5,
                    color = c.inkSecondary
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))

                targetContact.phoneNumbers.forEachIndexed { idx, entry ->
                    val subtitle = remember(entry) {
                        BangladeshNumberUtils.formatNumberSubtitle(entry.label, entry.number)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .pressScale()
                            .clickable {
                                multiNumberPickerContact = null
                                onCallContactClick(entry.number, targetContact.name)
                            }
                            .testTag("contacts_choose_number_option_$idx"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.number,
                                    style = t.monoBody,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = t.caption5,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(c.mintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.PhoneFilled,
                                    contentDescription = "Call ${entry.number}",
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

internal const val CONTACTS_STAR_SECTION = "★"
internal const val CONTACTS_HASH_SECTION = "#"
internal const val CONTACTS_RAIL_MIN_LETTER_COUNT = 3

internal fun isBanglaChar(ch: Char): Boolean = ch in '\u0980'..'\u09FF'

internal fun contactSectionKey(name: String): String {
    val first = name.trim().firstOrNull() ?: return CONTACTS_HASH_SECTION
    val upper = first.uppercaseChar()
    return when {
        upper in 'A'..'Z' -> upper.toString()
        isBanglaChar(first) -> first.toString()
        else -> CONTACTS_HASH_SECTION
    }
}

private val ContactSectionKeyComparator = Comparator<String> { a, b ->
    fun sectionRank(key: String): Int = when {
        key == CONTACTS_STAR_SECTION -> 0
        key.firstOrNull()?.let { it in 'A'..'Z' } == true -> 1
        key.firstOrNull()?.let(::isBanglaChar) == true -> 2
        else -> 3
    }
    val rankA = sectionRank(a)
    val rankB = sectionRank(b)
    if (rankA != rankB) {
        rankA.compareTo(rankB)
    } else {
        (a.firstOrNull() ?: '#').compareTo(b.firstOrNull() ?: '#')
    }
}

/**
 * Builds contact sections in strict visual order:
 * `★` (Starred contacts, if any) -> English `A–Z` -> Individual Bangla letters (`অ, আ, ক, খ, ...`) -> `#` (unnamed/numeric).
 */
internal fun buildContactSections(contacts: List<ContactItem>): LinkedHashMap<String, List<ContactItem>> {
    val result = LinkedHashMap<String, List<ContactItem>>()
    val starred = contacts.filter { it.isFavorite }
    if (starred.isNotEmpty()) {
        val sortedStarred = starred.sortedWith(
            compareBy<ContactItem, String>(ContactSectionKeyComparator) { contactSectionKey(it.name) }
                .thenBy { it.name.lowercase() }
        )
        result[CONTACTS_STAR_SECTION] = sortedStarred
    }

    val rawMap = contacts.groupBy { item -> contactSectionKey(item.name) }
    val sortedKeys = rawMap.keys.sortedWith(ContactSectionKeyComparator)
    sortedKeys.forEach { key ->
        val sortedItems = rawMap[key].orEmpty().sortedBy { it.name.lowercase() }
        result[key] = sortedItems
    }
    return result
}

/**
 * Builds the right-side quick-jump rail entries in strict order:
 * - Always include `★` first when at least 1 starred contact exists.
 * - Include each English `A–Z` letter and each individual Bangla letter only when at least
 *   [CONTACTS_RAIL_MIN_LETTER_COUNT] (3, i.e., more than 2) contacts exist under that letter.
 * - Always include `#` at the very end when at least 1 unnamed/symbol contact exists.
 */
internal fun buildContactsJumpRailEntries(sections: Map<String, List<ContactItem>>): List<String> {
    val entries = mutableListOf<String>()
    if (!sections[CONTACTS_STAR_SECTION].isNullOrEmpty()) {
        entries.add(CONTACTS_STAR_SECTION)
    }
    sections.forEach { (key, list) ->
        if (key == CONTACTS_STAR_SECTION || key == CONTACTS_HASH_SECTION) return@forEach
        if (list.size >= CONTACTS_RAIL_MIN_LETTER_COUNT) {
            entries.add(key)
        }
    }
    if (!sections[CONTACTS_HASH_SECTION].isNullOrEmpty()) {
        entries.add(CONTACTS_HASH_SECTION)
    }
    return entries
}

/**
 * Converts a row-local pointer-down position into a [DpOffset] relative to [DropdownMenu]'s
 * bottom-left anchor so the context popup opens directly at the user's touch-and-hold location.
 */
internal fun computeTouchMenuOffset(
    touchOffsetPx: Offset,
    rowSizePx: IntSize,
    density: Float
): DpOffset {
    if (density <= 0f || rowSizePx.width <= 0 || rowSizePx.height <= 0) {
        return DpOffset(16.dp, 0.dp)
    }
    val edgeMarginPx = 8f * density
    val maxX = (rowSizePx.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
    val rawX = if (touchOffsetPx == Offset.Unspecified) {
        rowSizePx.width * 0.25f
    } else {
        touchOffsetPx.x
    }
    val rawY = if (touchOffsetPx == Offset.Unspecified) {
        rowSizePx.height * 0.5f
    } else {
        touchOffsetPx.y
    }
    val clampedX = rawX.coerceIn(edgeMarginPx, maxX)
    val clampedY = rawY.coerceIn(0f, rowSizePx.height.toFloat())
    val anchorOffsetY = clampedY - rowSizePx.height.toFloat()
    return DpOffset(
        x = (clampedX / density).dp,
        y = (anchorOffsetY / density).dp
    )
}

/**
 * Computes the vertical Y coordinate (in container px) for the Recent Calls spotlight hold popup.
 * Anchors cleanly below the held row when room allows, flips cleanly above when near the bottom
 * edge, and clamps inside safe system-bar insets so it never clips off-screen.
 */
internal fun computeSpotlightMenuTopPx(
    rowTopPx: Float,
    rowBottomPx: Float,
    menuHeightPx: Float,
    containerHeightPx: Float,
    gapPx: Float,
    topInsetPx: Float,
    bottomInsetPx: Float
): Float {
    val safeTop = topInsetPx.coerceAtLeast(0f)
    val safeBottom = (containerHeightPx - bottomInsetPx).coerceAtLeast(safeTop)
    val belowTop = rowBottomPx + gapPx
    if (belowTop + menuHeightPx <= safeBottom) {
        return belowTop
    }
    val aboveTop = rowTopPx - gapPx - menuHeightPx
    if (aboveTop >= safeTop) {
        return aboveTop
    }
    val spaceBelow = safeBottom - belowTop
    val spaceAbove = rowTopPx - gapPx - safeTop
    val preferred = if (spaceBelow >= spaceAbove) belowTop else aboveTop
    val maxTop = (safeBottom - menuHeightPx).coerceAtLeast(safeTop)
    return preferred.coerceIn(safeTop, maxTop)
}



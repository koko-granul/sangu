package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.i18n.AppStrings
import com.example.ui.FinanceViewModel
import com.example.ui.screens.AccountsAndPotsScreen
import com.example.ui.screens.AddTransactionSheet
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DebtsAndMoreScreen
import com.example.ui.screens.FullTransactionHistoryScreen
import com.example.ui.screens.PasswordLockScreen
import com.example.ui.theme.LocalDynamicTheme
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: FinanceViewModel = viewModel()
            val themeConfig by viewModel.settingsManager.themeConfig.collectAsState()

            MyApplicationTheme(customization = themeConfig) {
                SanguApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun SanguApp(viewModel: FinanceViewModel = viewModel()) {
    val dynamicTheme = LocalDynamicTheme.current

    val isPasswordLockEnabled by viewModel.settingsManager.isPasswordLockEnabled.collectAsState()
    val isUnlocked by viewModel.settingsManager.isUnlocked.collectAsState()
    val language by viewModel.settingsManager.language.collectAsState()

    // 4 Tab Utama: 0: Beranda (Dashboard), 1: Dompet & Celengan, 2: Statistik/Analisis, 3: Pengaturan & Utang
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    val selectedTab = pagerState.currentPage

    var showFullTransactionHistory by remember { mutableStateOf(false) }
    var showAddTransactionSheet by remember { mutableStateOf(false) }
    var initialAddType by remember { mutableStateOf("EXPENSE") }

    val dashboardListState = rememberLazyListState()
    val accountsListState = rememberLazyListState()
    val analyticsListState = rememberLazyListState()
    val moreListState = rememberLazyListState()

    val scope = rememberCoroutineScope()

    // Handle tombol back Android untuk kembali ke Dashboard jika sedang di halaman lain
    if (!showFullTransactionHistory && pagerState.currentPage != 0) {
        BackHandler {
            scope.launch {
                pagerState.animateScrollToPage(0)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(dynamicTheme.background)
    ) {
        // Konten Layar Utama atau Lock Screen
        if (isPasswordLockEnabled && !isUnlocked) {
            PasswordLockScreen(viewModel = viewModel)
        } else if (showFullTransactionHistory) {
            // Halaman Riwayat Transaksi Lengkap Terisolasi: Layar lain unmounted untuk membebaskan memori
            FullTransactionHistoryScreen(
                viewModel = viewModel,
                onBack = { showFullTransactionHistory = false }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Perpindahan 4 halaman tab utama melalui gesture usap (swipe) horizontal natural & responsif
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapAnimationSpec = spring(
                            stiffness = Spring.StiffnessMediumLow,
                            dampingRatio = Spring.DampingRatioNoBouncy
                        )
                    )
                ) { page ->
                    when (page) {
                        0 -> DashboardScreen(
                            viewModel = viewModel,
                            listState = dashboardListState,
                            onOpenAddTransaction = { type ->
                                initialAddType = type
                                showAddTransactionSheet = true
                            },
                            onNavigateToTab = { targetTab ->
                                scope.launch {
                                    pagerState.animateScrollToPage(targetTab)
                                }
                            },
                            onOpenFullHistory = {
                                showFullTransactionHistory = true
                            }
                        )
                        1 -> AccountsAndPotsScreen(
                            viewModel = viewModel,
                            listState = accountsListState
                        )
                        2 -> AnalyticsScreen(
                            viewModel = viewModel,
                            listState = analyticsListState
                        )
                        3 -> DebtsAndMoreScreen(
                            viewModel = viewModel,
                            listState = moreListState
                        )
                    }
                }

                // Floating Bottom Navigation Dock & Round Action Button (+)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FloatingNavDock(
                        modifier = Modifier.weight(1f),
                        selectedTab = selectedTab,
                        language = language,
                        onTabSelected = { targetPage ->
                            scope.launch {
                                pagerState.animateScrollToPage(targetPage)
                            }
                        }
                    )

                    // Tombol Ijo Bulat (+) Bersatu dengan Menu Dock (Turun/Naik Bersama)
                    Surface(
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(
                                elevation = 6.dp,
                                shape = CircleShape,
                                spotColor = dynamicTheme.accent.copy(alpha = 0.45f)
                            )
                            .clip(CircleShape)
                            .clickable {
                                initialAddType = "EXPENSE"
                                showAddTransactionSheet = true
                            },
                        shape = CircleShape,
                        color = dynamicTheme.accent
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = AppStrings.record(language),
                                tint = dynamicTheme.onAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Bottom Sheet Tambah Transaksi
                if (showAddTransactionSheet) {
                    AddTransactionSheet(
                        viewModel = viewModel,
                        initialType = initialAddType,
                        onDismiss = { showAddTransactionSheet = false }
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingNavDock(
    modifier: Modifier = Modifier,
    selectedTab: Int,
    language: String,
    onTabSelected: (Int) -> Unit
) {
    val dynamicTheme = LocalDynamicTheme.current

    val navItems = listOf(
        NavItem(0, AppStrings.tabHome(language), Icons.Default.Dashboard),
        NavItem(1, AppStrings.tabWallets(language), Icons.Default.AccountBalanceWallet),
        NavItem(2, AppStrings.tabAnalytics(language), Icons.Default.BarChart),
        NavItem(3, AppStrings.tabMore(language), Icons.Default.MoreHoriz)
    )

    Surface(
        modifier = modifier
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(26.dp),
                spotColor = Color(0x18000000),
                ambientColor = Color(0x0C000000)
            ),
        shape = RoundedCornerShape(26.dp),
        color = dynamicTheme.surface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            navItems.forEach { item ->
                val isSelected = selectedTab == item.index

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onTabSelected(item.index) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) dynamicTheme.accentLight else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (isSelected) dynamicTheme.accent else dynamicTheme.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) dynamicTheme.accent else dynamicTheme.textSecondary,
                        fontSize = 9.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

data class NavItem(
    val index: Int,
    val label: String,
    val icon: ImageVector
)

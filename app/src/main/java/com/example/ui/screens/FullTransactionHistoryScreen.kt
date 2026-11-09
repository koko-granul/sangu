package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.AppStrings
import com.example.domain.model.TransactionDetail
import com.example.ui.FinanceViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SoftCard
import com.example.ui.components.formatRupiah
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LocalDynamicTheme
import kotlinx.coroutines.delay
import java.util.Calendar

enum class DateFilterPeriod {
    THIS_WEEK,
    THIS_MONTH,
    LAST_MONTH,
    PAST_MONTHS,
    PAST_YEARS,
    ALL
}

fun calculateDateRange(period: DateFilterPeriod): Pair<Long, Long> {
    return when (period) {
        DateFilterPeriod.THIS_WEEK -> {
            val cal = Calendar.getInstance()
            cal.firstDayOfWeek = Calendar.MONDAY
            cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            Pair(cal.timeInMillis, Long.MAX_VALUE)
        }
        DateFilterPeriod.THIS_MONTH -> {
            val cal = Calendar.getInstance()
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            Pair(cal.timeInMillis, Long.MAX_VALUE)
        }
        DateFilterPeriod.LAST_MONTH -> {
            val calStart = Calendar.getInstance()
            calStart.add(Calendar.MONTH, -1)
            calStart.set(Calendar.DAY_OF_MONTH, 1)
            calStart.set(Calendar.HOUR_OF_DAY, 0)
            calStart.set(Calendar.MINUTE, 0)
            calStart.set(Calendar.SECOND, 0)
            calStart.set(Calendar.MILLISECOND, 0)

            val calEnd = Calendar.getInstance()
            calEnd.set(Calendar.DAY_OF_MONTH, 1)
            calEnd.set(Calendar.HOUR_OF_DAY, 0)
            calEnd.set(Calendar.MINUTE, 0)
            calEnd.set(Calendar.SECOND, 0)
            calEnd.set(Calendar.MILLISECOND, 0)
            Pair(calStart.timeInMillis, calEnd.timeInMillis - 1)
        }
        DateFilterPeriod.PAST_MONTHS -> {
            // Beberapa bulan yang lalu: antara 1 tahun yang lalu hingga sebelum bulan lalu
            val calEnd = Calendar.getInstance()
            calEnd.add(Calendar.MONTH, -1)
            calEnd.set(Calendar.DAY_OF_MONTH, 1)
            calEnd.set(Calendar.HOUR_OF_DAY, 0)
            calEnd.set(Calendar.MINUTE, 0)
            calEnd.set(Calendar.SECOND, 0)
            calEnd.set(Calendar.MILLISECOND, 0)

            val calStart = Calendar.getInstance()
            calStart.add(Calendar.YEAR, -1)
            Pair(calStart.timeInMillis, calEnd.timeInMillis - 1)
        }
        DateFilterPeriod.PAST_YEARS -> {
            // Lebih dari 1 tahun yang lalu
            val calEnd = Calendar.getInstance()
            calEnd.add(Calendar.YEAR, -1)
            Pair(0L, calEnd.timeInMillis - 1)
        }
        DateFilterPeriod.ALL -> {
            Pair(0L, Long.MAX_VALUE)
        }
    }
}

@Composable
fun FullTransactionHistoryScreen(
    viewModel: FinanceViewModel,
    onBack: () -> Unit
) {
    val dynamicTheme = LocalDynamicTheme.current
    val language by viewModel.settingsManager.language.collectAsState()
    val allTransactions by viewModel.transactions.collectAsState()
    val isAmountHidden by viewModel.isAmountHidden.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableStateOf(DateFilterPeriod.THIS_MONTH) }
    var selectedTypeFilter by remember { mutableStateOf("ALL") } // ALL, EXPENSE, INCOME, TRANSFER
    var isLoading by remember { mutableStateOf(false) }

    var transactionToDelete by remember { mutableStateOf<TransactionDetail?>(null) }
    var selectedTransactionForDetail by remember { mutableStateOf<TransactionDetail?>(null) }

    val listState = rememberLazyListState()

    // Handle tombol back Android
    BackHandler {
        onBack()
    }

    // Tampilkan progress memuat saat filter tanggal atau tipe berganti
    LaunchedEffect(selectedPeriod, selectedTypeFilter) {
        isLoading = true
        delay(160) // Transisi halus tanpa blocking UI
        isLoading = false
    }

    // Hitung rentang tanggal filter terpilih
    val (startMillis, endMillis) = remember(selectedPeriod) {
        calculateDateRange(selectedPeriod)
    }

    // Filter transaksi secara efisien
    val filteredTransactions = remember(allTransactions, startMillis, endMillis, selectedTypeFilter, searchQuery) {
        val query = searchQuery.trim()
        allTransactions.filter { tx ->
            // Filter status
            if (tx.status == "CANCELLED") return@filter false

            // Filter rentang tanggal
            if (tx.dateMillis < startMillis || tx.dateMillis > endMillis) return@filter false

            // Filter jenis transaksi
            val matchesType = when (selectedTypeFilter) {
                "EXPENSE" -> tx.type == "EXPENSE"
                "INCOME" -> tx.type == "INCOME"
                "TRANSFER" -> tx.type == "TRANSFER"
                else -> true
            }
            if (!matchesType) return@filter false

            // Filter kata kunci pencarian
            if (query.isNotEmpty()) {
                val matchesDesc = tx.description.contains(query, ignoreCase = true)
                val matchesCategory = tx.category?.name?.contains(query, ignoreCase = true) == true
                val matchesNotes = tx.notes?.contains(query, ignoreCase = true) == true
                if (!matchesDesc && !matchesCategory && !matchesNotes) return@filter false
            }

            true
        }
    }

    // Ringkasan Periode (Total Pemasukan, Total Pengeluaran, Arus Kas Bersih)
    val periodSummary = remember(filteredTransactions) {
        var income = 0L
        var expense = 0L
        for (tx in filteredTransactions) {
            when (tx.type) {
                "INCOME" -> income += tx.amount
                "EXPENSE" -> expense += tx.amount
            }
        }
        Triple(income, expense, income - expense)
    }

    val dateFilterOptions = listOf(
        DateFilterPeriod.THIS_WEEK to AppStrings.filterThisWeek(language),
        DateFilterPeriod.THIS_MONTH to AppStrings.filterThisMonth(language),
        DateFilterPeriod.LAST_MONTH to AppStrings.filterLastMonth(language),
        DateFilterPeriod.PAST_MONTHS to AppStrings.filterPastMonths(language),
        DateFilterPeriod.PAST_YEARS to AppStrings.filterPastYears(language),
        DateFilterPeriod.ALL to AppStrings.filterAllTime(language)
    )

    val typeFilterOptions = listOf(
        "ALL" to AppStrings.all(language),
        "EXPENSE" to AppStrings.expense(language),
        "INCOME" to AppStrings.income(language),
        "TRANSFER" to AppStrings.transfer(language)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(dynamicTheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // 1. Top Bar dengan Tombol Kembali, Judul, dan Badge Jumlah
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(dynamicTheme.surfaceSecondary)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = AppStrings.close(language),
                        tint = dynamicTheme.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.historyButtonTitle(language),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = dynamicTheme.textPrimary
                    )
                    Text(
                        text = AppStrings.totalTransactionsCount(language, filteredTransactions.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = dynamicTheme.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Kolom Pencarian Transaksi
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        AppStrings.searchTransactionPlaceholder(language),
                        color = dynamicTheme.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = dynamicTheme.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = dynamicTheme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = dynamicTheme.textPrimary,
                    unfocusedTextColor = dynamicTheme.textPrimary,
                    focusedContainerColor = dynamicTheme.surface,
                    unfocusedContainerColor = dynamicTheme.surface,
                    focusedBorderColor = dynamicTheme.accent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = dynamicTheme.accent
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Filter Rentang Waktu (Minggu Ini, Bulan Ini, Bulan Lalu, Beberapa Bulan Lalu, Beberapa Tahun Lalu, Semua Waktu)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(dateFilterOptions) { (period, label) ->
                    val isSelected = selectedPeriod == period
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) dynamicTheme.accent else dynamicTheme.surface)
                            .clickable { selectedPeriod = period }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) dynamicTheme.onAccent else dynamicTheme.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. Filter Jenis Transaksi (Semua, Pengeluaran, Pemasukan, Transfer)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(typeFilterOptions) { (typeKey, label) ->
                    val isSelected = selectedTypeFilter == typeKey
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) dynamicTheme.accentLight else dynamicTheme.surfaceSecondary)
                            .clickable { selectedTypeFilter = typeKey }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) dynamicTheme.onAccentLight else dynamicTheme.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 5. Ringkasan Periode Terpilih
            SoftCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp,
                elevation = 1.dp,
                backgroundColor = dynamicTheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = AppStrings.periodSummary(language),
                            style = MaterialTheme.typography.labelSmall,
                            color = dynamicTheme.textSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isAmountHidden) "Rp •••" else formatRupiah(periodSummary.third),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                periodSummary.third > 0L -> IncomeEmerald
                                periodSummary.third < 0L -> ExpenseRed
                                else -> dynamicTheme.textPrimary
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = AppStrings.income(language),
                                style = MaterialTheme.typography.labelSmall,
                                color = dynamicTheme.textSecondary
                            )
                            Text(
                                text = if (isAmountHidden) "•••" else "+${formatRupiah(periodSummary.first)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = IncomeEmerald
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = AppStrings.expense(language),
                                style = MaterialTheme.typography.labelSmall,
                                color = dynamicTheme.textSecondary
                            )
                            Text(
                                text = if (isAmountHidden) "•••" else "-${formatRupiah(periodSummary.second)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ExpenseRed
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. Konten: Indikator Loading atau Daftar Transaksi
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = dynamicTheme.accent,
                            modifier = Modifier.size(38.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = AppStrings.loadingTransactions(language),
                            style = MaterialTheme.typography.bodyMedium,
                            color = dynamicTheme.textSecondary
                        )
                    }
                }
            } else if (filteredTransactions.isEmpty()) {
                EmptyStateView(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = AppStrings.noTransactions(language),
                    description = AppStrings.noTransactionsInPeriod(language)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 90.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filteredTransactions,
                        key = { it.id },
                        contentType = { "tx_row" }
                    ) { tx ->
                        TransactionRowItem(
                            transaction = tx,
                            isAmountHidden = isAmountHidden,
                            onClick = { selectedTransactionForDetail = tx },
                            onDelete = { transactionToDelete = tx }
                        )
                    }
                }
            }
        }
    }

    // Modal Detail Transaksi & Gambar Struk
    selectedTransactionForDetail?.let { tx ->
        TransactionDetailDialog(
            transaction = tx,
            viewModel = viewModel,
            onDismiss = { selectedTransactionForDetail = null }
        )
    }

    // Dialog Konfirmasi Hapus Transaksi
    transactionToDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = { Text(if (language == "en") "Delete Transaction?" else "Hapus Transaksi?") },
            text = { Text("Hapus transaksi '${tx.description}' (${formatRupiah(tx.amount)})?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTransaction(tx.id)
                        transactionToDelete = null
                    }
                ) {
                    Text(AppStrings.delete(language), color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { transactionToDelete = null }) {
                    Text(AppStrings.cancel(language), color = dynamicTheme.textSecondary)
                }
            }
        )
    }
}

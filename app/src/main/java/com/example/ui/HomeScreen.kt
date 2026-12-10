package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingFormatter
import com.example.data.model.BillingPeriod
import com.example.data.model.BusinessConfig
import com.example.data.model.Customer
import com.example.data.model.UiState
import com.example.data.model.WaterBill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HydroHeaderBanner
import com.example.ui.components.SearchInputField
import com.example.ui.components.StatusPill
import com.example.ui.components.WaterBillCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HomeScreen(
    config: BusinessConfig,
    selectedPeriod: BillingPeriod,
    customersState: UiState<List<Customer>>,
    billsState: UiState<List<WaterBill>>,
    isBusy: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenNewTransaction: () -> Unit,
    onGenerateMonthlyBills: () -> Unit,
    onSeed150Customers: () -> Unit,
    onQuickPayCustomer: (Customer, WaterBill?) -> Unit,
    onPayExistingBill: (WaterBill) -> Unit,
    onOpenReceipt: (WaterBill) -> Unit,
    onExportPdf: (WaterBill) -> Unit,
    onNavigateToUnpaid: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val allBills = (billsState as? UiState.Success)?.data ?: emptyList()

    val periodBills = remember(allBills, selectedPeriod.key) {
        allBills.filter { it.period == selectedPeriod.key }
    }
    val paidBillsPeriod = remember(periodBills) { periodBills.filter { it.isPaid() } }
    val unpaidBillsAll = remember(allBills) { allBills.filter { !it.isPaid() } }
    val collectedAmount = remember(paidBillsPeriod) { paidBillsPeriod.sumOf { it.amount } }

    val billByCustomerInPeriod = remember(periodBills) {
        periodBills.associateBy { it.customerId }
    }

    val matchingCustomers = remember(customers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else customers.filter {
            it.name.lowercase().contains(q) ||
                it.customerNumber.lowercase().contains(q) ||
                it.address.lowercase().contains(q)
        }.take(20)
    }

    val recentPaid = remember(allBills) {
        allBills.filter { it.isPaid() }
            .sortedByDescending { it.paidAt ?: it.updatedAt ?: it.createdAt ?: 0L }
            .take(8)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            HydroHeaderBanner(
                config = config,
                selectedPeriod = selectedPeriod,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                paidCount = paidBillsPeriod.size,
                unpaidCount = unpaidBillsAll.size,
                totalCustomers = customers.size,
                collectedAmount = collectedAmount
            )
        }

        // Primary Fast Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenNewTransaction,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("new_transaction_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddCard,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Transaksi Baru", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = onGenerateMonthlyBills,
                    enabled = !isBusy && customers.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("generate_monthly_bills_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tagih Bulan Ini", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // First-run setup card for 150 customers
        if (customersState is UiState.Success && customers.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Siapkan ${config.targetCustomers} Pelanggan ${config.address}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Belum ada data pelanggan. Buat otomatis ${config.targetCustomers} nomor pelanggan (${config.address}) dengan tarif flat ${BillingFormatter.formatRupiah(config.defaultTariff)} dalam satu ketukan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onSeed150Customers,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("seed_150_customers_button")
                        ) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buat ${config.targetCustomers} Pelanggan Sekarang")
                        }
                    }
                }
            }
        }

        // Quick Search for doorstep payment
        item {
            SearchInputField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Cari nama atau no. pelanggan (001–150)...",
                testTag = "home_search_input"
            )
        }

        if (searchQuery.isNotBlank()) {
            if (matchingCustomers.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Pelanggan tidak ditemukan",
                        description = "Coba kata kunci lain atau periksa tab Pelanggan.",
                        icon = Icons.Filled.WaterDrop
                    )
                }
            } else {
                items(matchingCustomers, key = { it.id }) { customer ->
                    val bill = billByCustomerInPeriod[customer.id]
                    QuickCustomerPayCard(
                        customer = customer,
                        billInPeriod = bill,
                        periodLabel = selectedPeriod.label,
                        onPayClick = { onQuickPayCustomer(customer, bill) },
                        onOpenReceipt = { if (bill != null) onOpenReceipt(bill) }
                    )
                }
            }
        } else {
            // Loading or Error indicators
            if (customersState is UiState.Loading || billsState is UiState.Loading) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (billsState is UiState.Error) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = billsState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Unpaid highlight banner
            if (unpaidBillsAll.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${unpaidBillsAll.size} Tagihan Belum Lunas",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total tunggakan: ${BillingFormatter.formatRupiah(unpaidBillsAll.sumOf { it.amount })}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onNavigateToUnpaid,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("view_all_unpaid_button")
                            ) {
                                Text("Lihat Semua")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Transaksi Terbaru",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (recentPaid.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Belum ada transaksi lunas",
                        description = "Ketuk 'Transaksi Baru' untuk mencatat pembayaran air bersih dan mencetak struk.",
                        icon = Icons.Filled.ReceiptLong,
                        actionLabel = "Catat Transaksi",
                        onActionClick = onOpenNewTransaction
                    )
                }
            } else {
                items(recentPaid, key = { it.id }) { bill ->
                    WaterBillCard(
                        bill = bill,
                        onReceiptClick = { onOpenReceipt(bill) },
                        onPdfClick = { onExportPdf(bill) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCustomerPayCard(
    customer: Customer,
    billInPeriod: WaterBill?,
    periodLabel: String,
    onPayClick: () -> Unit,
    onOpenReceipt: () -> Unit
) {
    val isPaid = billInPeriod?.isPaid() == true
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "#${customer.customerNumber} • ${customer.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${customer.address} • $periodLabel • ${BillingFormatter.formatRupiah(billInPeriod?.amount ?: customer.monthlyTariff)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (billInPeriod != null) {
                    StatusPill(isPaid = isPaid)
                }
            }

            if (isPaid) {
                OutlinedButton(
                    onClick = onOpenReceipt,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Struk")
                }
            } else {
                Button(
                    onClick = onPayClick,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Bayar")
                }
            }
        }
    }
}

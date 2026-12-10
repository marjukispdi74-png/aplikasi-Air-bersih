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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingFormatter
import com.example.data.model.UiState
import com.example.data.model.WaterBill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SearchInputField
import com.example.ui.components.WaterBillCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.UnpaidAmber
import com.example.ui.theme.UnpaidAmberContainer
import com.example.ui.theme.UnpaidAmberOnContainer

@Composable
fun UnpaidHistoryScreen(
    billsState: UiState<List<WaterBill>>,
    isBusy: Boolean,
    onPayBill: (WaterBill) -> Unit,
    onExportUnpaidPdf: (List<WaterBill>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPeriodFilter by rememberSaveable { mutableStateOf("ALL") }

    val allUnpaid = remember(billsState) {
        ((billsState as? UiState.Success)?.data ?: emptyList())
            .filter { !it.isPaid() }
    }

    val availablePeriods = remember(allUnpaid) {
        allUnpaid.map { it.period to it.periodLabel }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
    }

    val filteredUnpaid = remember(allUnpaid, selectedPeriodFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allUnpaid.filter { bill ->
            val matchesPeriod = selectedPeriodFilter == "ALL" || bill.period == selectedPeriodFilter
            val matchesQuery = q.isEmpty() ||
                bill.customerName.lowercase().contains(q) ||
                bill.customerNumber.lowercase().contains(q) ||
                bill.periodLabel.lowercase().contains(q)
            matchesPeriod && matchesQuery
        }
    }

    val filterLabel = remember(selectedPeriodFilter, availablePeriods) {
        if (selectedPeriodFilter == "ALL") "Semua_Bulan"
        else availablePeriods.firstOrNull { it.first == selectedPeriodFilter }?.second ?: selectedPeriodFilter
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = UnpaidAmberContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Riwayat Belum Lunas",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = UnpaidAmberOnContainer
                            )
                            Text(
                                text = "${filteredUnpaid.size} tagihan tertunggak",
                                style = MaterialTheme.typography.bodyMedium,
                                color = UnpaidAmberOnContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = BillingFormatter.formatRupiah(filteredUnpaid.sumOf { it.amount }),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = UnpaidAmber
                        )
                    }

                    OutlinedButton(
                        onClick = { onExportUnpaidPdf(filteredUnpaid, filterLabel) },
                        enabled = !isBusy && filteredUnpaid.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_unpaid_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan PDF Daftar Belum Lunas")
                    }
                }
            }
        }

        item {
            SearchInputField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Cari pelanggan belum lunas...",
                testTag = "unpaid_search_input"
            )
        }

        if (availablePeriods.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedPeriodFilter == "ALL",
                            onClick = { selectedPeriodFilter = "ALL" },
                            label = { Text("Semua Bulan (${allUnpaid.size})") }
                        )
                    }
                    items(availablePeriods, key = { it.first }) { (key, label) ->
                        val count = allUnpaid.count { it.period == key }
                        FilterChip(
                            selected = selectedPeriodFilter == key,
                            onClick = { selectedPeriodFilter = key },
                            label = { Text("$label ($count)") }
                        )
                    }
                }
            }
        }

        if (filteredUnpaid.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Semua Tagihan Lunas",
                    description = "Tidak ada riwayat tagihan belum lunas yang cocok dengan filter saat ini.",
                    icon = Icons.Filled.CheckCircle
                )
            }
        } else {
            items(filteredUnpaid, key = { it.id }) { bill ->
                WaterBillCard(
                    bill = bill,
                    onPayClick = { onPayBill(bill) }
                )
            }
        }
    }
}

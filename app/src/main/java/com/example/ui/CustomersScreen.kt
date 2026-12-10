package com.example.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.SearchInputField
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CustomersScreen(
    config: BusinessConfig,
    selectedPeriod: BillingPeriod,
    customersState: UiState<List<Customer>>,
    billsState: UiState<List<WaterBill>>,
    isBusy: Boolean,
    onAddCustomer: () -> Unit,
    onEditCustomer: (Customer) -> Unit,
    onPayCustomer: (Customer, WaterBill?) -> Unit,
    onOpenReceipt: (WaterBill) -> Unit,
    onSeed150Customers: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, PAID, UNPAID

    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val allBills = (billsState as? UiState.Success)?.data ?: emptyList()
    val billsInPeriod = remember(allBills, selectedPeriod.key) {
        allBills.filter { it.period == selectedPeriod.key }.associateBy { it.customerId }
    }

    val filteredCustomers = remember(customers, billsInPeriod, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        customers.filter { customer ->
            val bill = billsInPeriod[customer.id]
            val matchesStatus = when (statusFilter) {
                "PAID" -> bill?.isPaid() == true
                "UNPAID" -> bill?.isPaid() != true
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                customer.name.lowercase().contains(q) ||
                customer.customerNumber.lowercase().contains(q) ||
                customer.address.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddCustomer,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Tambah Pelanggan")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Daftar Pelanggan",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${customers.size} dari ${config.targetCustomers} pelanggan • ${config.address}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = selectedPeriod.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (customers.size < config.targetCustomers.toInt()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lengkapi ${config.targetCustomers} Pelanggan ${config.address}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tambahkan nomor pelanggan 001–${config.targetCustomers} otomatis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onSeed150Customers,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("fill_150_customers_button")
                            ) {
                                Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buat")
                            }
                        }
                    }
                }
            }

            item {
                SearchInputField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Cari nomor atau nama pelanggan...",
                    testTag = "customers_search_input"
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = statusFilter == "ALL",
                            onClick = { statusFilter = "ALL" },
                            label = { Text("Semua (${customers.size})") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = statusFilter == "UNPAID",
                            onClick = { statusFilter = "UNPAID" },
                            label = { Text("Belum Lunas") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = statusFilter == "PAID",
                            onClick = { statusFilter = "PAID" },
                            label = { Text("Lunas") }
                        )
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Belum ada pelanggan",
                        description = "Ketuk tombol + di kanan bawah atau 'Buat' untuk mengisi 150 pelanggan RT 11.",
                        icon = Icons.Filled.People
                    )
                }
            } else {
                items(filteredCustomers, key = { it.id }) { customer ->
                    val bill = billsInPeriod[customer.id]
                    CustomerRowCard(
                        customer = customer,
                        billInPeriod = bill,
                        onClick = { onEditCustomer(customer) },
                        onPayClick = { onPayCustomer(customer, bill) },
                        onReceiptClick = { if (bill != null) onOpenReceipt(bill) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomerRowCard(
    customer: Customer,
    billInPeriod: WaterBill?,
    onClick: () -> Unit,
    onPayClick: () -> Unit,
    onReceiptClick: () -> Unit
) {
    val isPaid = billInPeriod?.isPaid() == true
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("customer_card_${customer.customerNumber}"),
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = customer.customerNumber.take(4),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = customer.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${customer.address} • ${BillingFormatter.formatRupiah(customer.monthlyTariff)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (billInPeriod != null) {
                    StatusPill(isPaid = isPaid)
                }
            }

            if (isPaid) {
                OutlinedButton(
                    onClick = onReceiptClick,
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

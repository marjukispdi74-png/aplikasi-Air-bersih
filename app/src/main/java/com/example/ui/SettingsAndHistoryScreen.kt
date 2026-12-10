package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingFormatter
import com.example.data.model.BusinessConfig
import com.example.data.model.UiState
import com.example.data.model.WaterBill
import com.example.printer.BluetoothDeviceItem
import com.example.printer.BluetoothPrinterManager
import com.example.printer.SavedPrinter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SearchInputField
import com.example.ui.components.WaterBillCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldContainer

@Composable
fun SettingsAndHistoryScreen(
    config: BusinessConfig,
    billsState: UiState<List<WaterBill>>,
    savedPrinter: SavedPrinter,
    totalCustomersCount: Int,
    isBusy: Boolean,
    onOpenReceipt: (WaterBill) -> Unit,
    onExportPdf: (WaterBill) -> Unit,
    onSelectPrinter: (String, String) -> Unit,
    onClearPrinter: () -> Unit,
    onPrintTest: () -> Unit,
    onSaveProfile: (String, String, Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Riwayat, 1 = Printer, 2 = Profil

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                label = { Text("Riwayat Lunas") },
                modifier = Modifier.testTag("tab_paid_history")
            )
            FilterChip(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                label = { Text("Printer Bluetooth") },
                modifier = Modifier.testTag("tab_bluetooth_printer")
            )
            FilterChip(
                selected = selectedSection == 2,
                onClick = { selectedSection = 2 },
                label = { Text("Profil Biro") },
                modifier = Modifier.testTag("tab_business_profile")
            )
        }

        when (selectedSection) {
            0 -> PaidHistorySection(
                billsState = billsState,
                onOpenReceipt = onOpenReceipt,
                onExportPdf = onExportPdf
            )
            1 -> BluetoothPrinterSection(
                savedPrinter = savedPrinter,
                isBusy = isBusy,
                onSelectPrinter = onSelectPrinter,
                onClearPrinter = onClearPrinter,
                onPrintTest = onPrintTest
            )
            else -> BusinessProfileSection(
                config = config,
                totalCustomersCount = totalCustomersCount,
                totalBillsCount = ((billsState as? UiState.Success)?.data ?: emptyList()).size,
                isBusy = isBusy,
                onSaveProfile = onSaveProfile
            )
        }
    }
}

@Composable
private fun PaidHistorySection(
    billsState: UiState<List<WaterBill>>,
    onOpenReceipt: (WaterBill) -> Unit,
    onExportPdf: (WaterBill) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val paidBills = remember(billsState) {
        ((billsState as? UiState.Success)?.data ?: emptyList())
            .filter { it.isPaid() }
            .sortedByDescending { it.paidAt ?: it.updatedAt ?: it.createdAt ?: 0L }
    }

    val filteredPaid = remember(paidBills, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) paidBills
        else paidBills.filter {
            it.customerName.lowercase().contains(q) ||
                it.customerNumber.lowercase().contains(q) ||
                it.receiptNumber.lowercase().contains(q) ||
                it.periodLabel.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PaidEmeraldContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total Transaksi Lunas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${filteredPaid.size} struk tercatat",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        text = BillingFormatter.formatRupiah(filteredPaid.sumOf { it.amount }),
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = PaidEmerald
                    )
                }
            }
        }

        item {
            SearchInputField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Cari no. struk, nama, atau bulan...",
                testTag = "paid_history_search_input"
            )
        }

        if (filteredPaid.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum ada riwayat lunas",
                    description = "Transaksi yang sudah dibayar akan muncul di sini untuk dicetak ulang atau disimpan PDF.",
                    icon = Icons.Filled.ReceiptLong
                )
            }
        } else {
            items(filteredPaid, key = { it.id }) { bill ->
                WaterBillCard(
                    bill = bill,
                    onReceiptClick = { onOpenReceipt(bill) },
                    onPdfClick = { onExportPdf(bill) }
                )
            }
        }
    }
}

@Composable
private fun BluetoothPrinterSection(
    savedPrinter: SavedPrinter,
    isBusy: Boolean,
    onSelectPrinter: (String, String) -> Unit,
    onClearPrinter: () -> Unit,
    onPrintTest: () -> Unit
) {
    val context = LocalContext.current
    var pairedDevices by remember { mutableStateOf<List<BluetoothDeviceItem>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember {
        mutableStateOf(BluetoothPrinterManager.hasBluetoothPermission(context))
    }

    fun refreshDevices() {
        hasPermission = BluetoothPrinterManager.hasBluetoothPermission(context)
        if (!hasPermission) {
            statusMessage = "Berikan izin Bluetooth untuk melihat printer yang sudah dipasangkan."
            return
        }
        BluetoothPrinterManager.getPairedDevices(context).fold(
            onSuccess = { list ->
                pairedDevices = list
                statusMessage = if (list.isEmpty()) {
                    "Belum ada printer Bluetooth yang dipasangkan. Pasangkan printer thermal di Pengaturan Bluetooth HP Anda."
                } else {
                    null
                }
            },
            onFailure = { err ->
                pairedDevices = emptyList()
                statusMessage = err.localizedMessage
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshDevices()
    }

    LaunchedEffect(Unit) {
        if (hasPermission) {
            refreshDevices()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (savedPrinter.isConfigured) Icons.Filled.BluetoothConnected else Icons.Filled.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (savedPrinter.isConfigured) savedPrinter.name else "Belum Ada Printer Dipilih",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (savedPrinter.isConfigured) savedPrinter.address else "Pilih printer thermal 58mm ESC/POS di bawah",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPrintTest,
                            enabled = !isBusy && savedPrinter.isConfigured,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_print_button")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tes Cetak")
                        }
                        if (savedPrinter.isConfigured) {
                            OutlinedButton(
                                onClick = onClearPrinter,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Putus")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Printer Terpasang (Paired)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        val req = BluetoothPrinterManager.requiredPermissions()
                        if (!BluetoothPrinterManager.hasBluetoothPermission(context) && req.isNotEmpty()) {
                            permissionLauncher.launch(req)
                        } else {
                            refreshDevices()
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("scan_paired_printers_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasPermission) "Muat Ulang" else "Izinkan Bluetooth")
                }
            }
        }

        if (statusMessage != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        items(pairedDevices, key = { it.address }) { device ->
            val isSelected = device.address == savedPrinter.address
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPrinter(device.name, device.address) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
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
                            text = device.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = device.address,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Terpilih",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "Pilih",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessProfileSection(
    config: BusinessConfig,
    totalCustomersCount: Int,
    totalBillsCount: Int,
    isBusy: Boolean,
    onSaveProfile: (String, String, Long, Long) -> Unit
) {
    var name by rememberSaveable(config.businessName) { mutableStateOf(config.businessName) }
    var address by rememberSaveable(config.address) { mutableStateOf(config.address) }
    var tariffText by rememberSaveable(config.defaultTariff) { mutableStateOf(config.defaultTariff.toString()) }
    var targetText by rememberSaveable(config.targetCustomers) { mutableStateOf(config.targetCustomers.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Identitas & Tarif Biro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Biro") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Alamat Layanan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = tariffText,
                        onValueChange = { tariffText = it.filter(Char::isDigit) },
                        label = { Text("Tarif Flat Bulanan (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it.filter(Char::isDigit) },
                        label = { Text("Target Jumlah Pelanggan") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveProfile(
                                name.ifBlank { "Biro Marjuki" },
                                address.ifBlank { "RT 11" },
                                tariffText.toLongOrNull() ?: 50_000L,
                                targetText.toLongOrNull() ?: 150L
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_business_profile_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Pengaturan Biro")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Penyimpanan Lokal Perangkat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Semua data pelanggan ($totalCustomersCount) dan tagihan ($totalBillsCount) tersimpan secara offline di perangkat ini. Anda tetap dapat mencatat transaksi, menyimpan PDF, dan mencetak ke printer Bluetooth tanpa koneksi internet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

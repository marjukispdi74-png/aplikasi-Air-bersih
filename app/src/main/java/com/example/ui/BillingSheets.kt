package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BillingFormatter
import com.example.data.model.BillingPeriod
import com.example.data.model.BusinessConfig
import com.example.data.model.Customer
import com.example.data.model.WaterBill
import com.example.printer.BluetoothDeviceItem
import com.example.printer.BluetoothPrinterManager
import com.example.printer.SavedPrinter
import com.example.ui.components.SearchInputField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PaidEmeraldContainer

@Composable
fun QuickTransactionDialog(
    customers: List<Customer>,
    defaultPeriod: BillingPeriod,
    defaultTariff: Long,
    allBills: List<WaterBill>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmPay: (Customer, BillingPeriod, Long, String, String, WaterBill?) -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var selectedCustomerId by rememberSaveable { mutableStateOf(customers.firstOrNull()?.id.orEmpty()) }
    var selectedPeriodKey by rememberSaveable { mutableStateOf(defaultPeriod.key) }
    var paymentMethod by rememberSaveable { mutableStateOf("TUNAI") }
    var notes by rememberSaveable { mutableStateOf("") }

    val periods = remember { BillingFormatter.recentPeriods(12) }
    val selectedPeriod = periods.firstOrNull { it.key == selectedPeriodKey } ?: defaultPeriod
    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId }

    var amountText by remember(selectedCustomerId, defaultTariff) {
        mutableStateOf((selectedCustomer?.monthlyTariff ?: defaultTariff).toString())
    }

    val existingBill = remember(allBills, selectedCustomerId, selectedPeriodKey) {
        allBills.firstOrNull { it.customerId == selectedCustomerId && it.period == selectedPeriodKey }
    }

    val filteredCustomers = remember(customers, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) customers
        else customers.filter {
            it.name.lowercase().contains(q) || it.customerNumber.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Transaksi Pembayaran Baru",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Pilih Bulan Tagihan",
                    style = MaterialTheme.typography.labelLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(periods, key = { it.key }) { p ->
                        FilterChip(
                            selected = p.key == selectedPeriodKey,
                            onClick = { selectedPeriodKey = p.key },
                            label = { Text(p.label) }
                        )
                    }
                }

                SearchInputField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Cari no. atau nama pelanggan...",
                    testTag = "tx_customer_search"
                )

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                ) {
                    if (filteredCustomers.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            Text("Tidak ada pelanggan ditemukan.")
                        }
                    } else {
                        LazyColumn {
                            items(filteredCustomers, key = { it.id }) { cust ->
                                val isChosen = cust.id == selectedCustomerId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedCustomerId = cust.id }
                                        .background(
                                            if (isChosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${cust.customerNumber} • ${cust.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isChosen) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Dipilih",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text("Nominal Tagihan Flat (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentMethod == "TUNAI",
                        onClick = { paymentMethod = "TUNAI" },
                        label = { Text("Tunai") }
                    )
                    FilterChip(
                        selected = paymentMethod == "TRANSFER",
                        onClick = { paymentMethod = "TRANSFER" },
                        label = { Text("Transfer") }
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingBill?.isPaid() == true) {
                    Surface(
                        color = PaidEmeraldContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tagihan ${selectedCustomer?.name} untuk ${selectedPeriod.label} sudah LUNAS.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (selectedCustomer != null) {
                                onConfirmPay(
                                    selectedCustomer,
                                    selectedPeriod,
                                    amountText.toLongOrNull() ?: defaultTariff,
                                    paymentMethod,
                                    notes,
                                    existingBill
                                )
                            }
                        },
                        enabled = !isBusy && selectedCustomer != null && existingBill?.isPaid() != true,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("confirm_new_transaction_button")
                    ) {
                        Text("Bayar & Struk")
                    }
                }
            }
        }
    }
}

@Composable
fun PayConfirmDialog(
    customerName: String,
    customerNumber: String,
    periodLabel: String,
    initialAmount: Long,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, String) -> Unit
) {
    var amountText by rememberSaveable(initialAmount) { mutableStateOf(initialAmount.toString()) }
    var paymentMethod by rememberSaveable { mutableStateOf("TUNAI") }
    var notes by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Konfirmasi Pembayaran",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "#$customerNumber • $customerName\nPeriode: $periodLabel",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text("Nominal (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentMethod == "TUNAI",
                        onClick = { paymentMethod = "TUNAI" },
                        label = { Text("Tunai") }
                    )
                    FilterChip(
                        selected = paymentMethod == "TRANSFER",
                        onClick = { paymentMethod = "TRANSFER" },
                        label = { Text("Transfer") }
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(amountText.toLongOrNull() ?: initialAmount, paymentMethod, notes)
                },
                enabled = !isBusy,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_pay_button")
            ) {
                Text("Bayar & Cetak")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun CustomerEditorDialog(
    existingCustomer: Customer?,
    customerBills: List<WaterBill>,
    defaultAddress: String,
    defaultTariff: Long,
    nextNumberSuggestion: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit,
    onDelete: ((Customer) -> Unit)? = null
) {
    var number by rememberSaveable(existingCustomer?.id) {
        mutableStateOf(existingCustomer?.customerNumber ?: nextNumberSuggestion)
    }
    var name by rememberSaveable(existingCustomer?.id) {
        mutableStateOf(existingCustomer?.name.orEmpty())
    }
    var address by rememberSaveable(existingCustomer?.id) {
        mutableStateOf(existingCustomer?.address ?: defaultAddress)
    }
    var phone by rememberSaveable(existingCustomer?.id) {
        mutableStateOf(existingCustomer?.phone.orEmpty())
    }
    var tariffText by rememberSaveable(existingCustomer?.id) {
        mutableStateOf((existingCustomer?.monthlyTariff ?: defaultTariff).toString())
    }
    var isActive by rememberSaveable(existingCustomer?.id) {
        mutableStateOf(existingCustomer?.isActive() ?: true)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (existingCustomer == null) "Tambah Pelanggan" else "Detail & Edit Pelanggan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("No. Plg") },
                        singleLine = true,
                        modifier = Modifier.weight(0.35f)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Pelanggan") },
                        singleLine = true,
                        modifier = Modifier.weight(0.65f)
                    )
                }

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("No. HP (opsional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tariffText,
                        onValueChange = { tariffText = it.filter(Char::isDigit) },
                        label = { Text("Tarif Flat (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Status Pelanggan Aktif", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }

                if (existingCustomer != null && customerBills.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Riwayat Tagihan (${customerBills.size})",
                        style = MaterialTheme.typography.labelLarge
                    )
                    customerBills.take(6).forEach { bill ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = bill.periodLabel,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = if (bill.isPaid()) "LUNAS (${BillingFormatter.formatRupiah(bill.amount)})"
                                else "BELUM (${BillingFormatter.formatRupiah(bill.amount)})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (bill.isPaid()) PaidEmerald else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (existingCustomer != null && onDelete != null) {
                        TextButton(
                            onClick = { onDelete(existingCustomer) },
                            enabled = !isBusy
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Hapus", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row {
                        TextButton(onClick = onDismiss) {
                            Text("Tutup")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                val updated = (existingCustomer ?: Customer()).copy(
                                    customerNumber = number.trim(),
                                    name = name.trim(),
                                    address = address.trim().ifBlank { defaultAddress },
                                    phone = phone.trim(),
                                    monthlyTariff = tariffText.toLongOrNull() ?: defaultTariff,
                                    activeStatus = if (isActive) "ACTIVE" else "INACTIVE"
                                )
                                onSave(updated)
                            },
                            enabled = !isBusy && number.isNotBlank() && name.isNotBlank(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_customer_button")
                        ) {
                            Text("Simpan")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReceiptPreviewDialog(
    config: BusinessConfig,
    bill: WaterBill,
    savedPrinter: SavedPrinter,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSelectPrinter: (String, String) -> Unit,
    onPrintBluetooth: () -> Unit,
    onSavePdf: () -> Unit,
    onShareReceiptText: () -> Unit
) {
    val context = LocalContext.current
    var showPrinterPicker by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<BluetoothDeviceItem>>(emptyList()) }
    var btNotice by remember { mutableStateOf<String?>(null) }

    fun loadPairedPrinters() {
        BluetoothPrinterManager.getPairedDevices(context).fold(
            onSuccess = { list ->
                pairedDevices = list
                btNotice = if (list.isEmpty()) "Tidak ada printer terpasang di Bluetooth Android." else null
                showPrinterPicker = true
            },
            onFailure = { e ->
                btNotice = e.localizedMessage
                showPrinterPicker = true
            }
        )
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (BluetoothPrinterManager.hasBluetoothPermission(context)) {
            loadPairedPrinters()
        } else {
            btNotice = "Izin Bluetooth diperlukan untuk mencetak struk."
        }
    }

    val previewText = remember(config, bill) {
        BluetoothPrinterManager.buildReceiptPreviewText(config, bill)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Struk Pembayaran",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Tutup")
                    }
                }

                // Authentic thermal paper preview card
                Surface(
                    color = Color(0xFFFFFDF7),
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = Color(0xFF1A202C),
                        modifier = Modifier.padding(14.dp)
                    )
                }

                if (savedPrinter.isConfigured) {
                    Text(
                        text = "Printer aktif: ${savedPrinter.name} (${savedPrinter.address})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (btNotice != null) {
                    Text(
                        text = btNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (showPrinterPicker && pairedDevices.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "Pilih Printer Bluetooth:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(6.dp)
                            )
                            pairedDevices.forEach { dev ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectPrinter(dev.name, dev.address)
                                            showPrinterPicker = false
                                        }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(dev.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        dev.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (!BluetoothPrinterManager.hasBluetoothPermission(context)) {
                            val req = BluetoothPrinterManager.requiredPermissions()
                            if (req.isNotEmpty()) btPermLauncher.launch(req)
                        } else if (!savedPrinter.isConfigured) {
                            loadPairedPrinters()
                        } else {
                            onPrintBluetooth()
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("receipt_print_bluetooth_button")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (savedPrinter.isConfigured) "Cetak Struk (Bluetooth)"
                        else "Pilih & Cetak Printer Bluetooth"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSavePdf,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("receipt_save_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan PDF")
                    }

                    OutlinedButton(
                        onClick = onShareReceiptText,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("receipt_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan")
                    }
                }
            }
        }
    }
}

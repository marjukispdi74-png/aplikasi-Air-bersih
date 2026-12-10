package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.BillingRepository
import com.example.data.model.BillingPeriod
import com.example.data.model.Customer
import com.example.data.model.UiState
import com.example.data.model.WaterBill
import com.example.pdf.PdfReceiptGenerator
import com.example.printer.BluetoothPrinterManager
import com.example.printer.PrinterPreferences
import com.example.ui.BillingViewModel
import com.example.ui.CustomerEditorDialog
import com.example.ui.CustomersScreen
import com.example.ui.HomeScreen
import com.example.ui.PayConfirmDialog
import com.example.ui.QuickTransactionDialog
import com.example.ui.ReceiptPreviewDialog
import com.example.ui.SettingsAndHistoryScreen
import com.example.ui.UnpaidHistoryScreen
import com.example.ui.theme.BiroMarjukiTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BiroMarjukiTheme {
                BiroMarjukiApp()
            }
        }
    }
}

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val destinations = listOf(
    NavDestination("Beranda", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavDestination("Belum Lunas", Icons.Filled.WarningAmber, Icons.Outlined.WarningAmber, "nav_unpaid"),
    NavDestination("Pelanggan", Icons.Filled.People, Icons.Outlined.People, "nav_customers"),
    NavDestination("Riwayat", Icons.Filled.Print, Icons.Outlined.Print, "nav_settings")
)

@Composable
fun BiroMarjukiApp() {
    val context = LocalContext.current

    val viewModel: BillingViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                BillingViewModel(
                    repository = BillingRepository(app),
                    printerPreferences = PrinterPreferences(app)
                )
            }
        }
    )

    val config by viewModel.businessConfig.collectAsStateWithLifecycle()
    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedPrinter.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val activeReceipt by viewModel.activeReceipt.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val lastSavedPdf by viewModel.lastSavedPdf.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNewTransactionDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var pendingPayBill by remember { mutableStateOf<WaterBill?>(null) }
    var pendingPayCustomer by remember { mutableStateOf<Pair<Customer, WaterBill?>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Return to Beranda on system Back from secondary tabs
    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    LaunchedEffect(userMessage, lastSavedPdf) {
        val msg = userMessage ?: return@LaunchedEffect
        val pdfResult = lastSavedPdf
        val res = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (pdfResult != null) "Buka PDF" else null,
            duration = SnackbarDuration.Long
        )
        if (res == SnackbarResult.ActionPerformed && pdfResult != null) {
            runCatching {
                context.startActivity(PdfReceiptGenerator.buildOpenPdfIntent(pdfResult.uri))
            }.onFailure {
                runCatching {
                    context.startActivity(
                        PdfReceiptGenerator.buildSharePdfIntent(pdfResult.uri, pdfResult.fileName)
                    )
                }
            }
        }
        viewModel.clearMessage()
        viewModel.clearSavedPdf()
    }

    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val allBills = (billsState as? UiState.Success)?.data ?: emptyList()
    val unpaidCount = remember(allBills) { allBills.count { !it.isPaid() } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        destinations.forEachIndexed { index, dest ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = {
                                    if (index == 1 && unpaidCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unpaidCount") } }) {
                                            Icon(
                                                imageVector = if (selectedTab == index) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selectedTab == index) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        destinations.forEachIndexed { index, dest ->
                            NavigationRailItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = {
                                    if (index == 1 && unpaidCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unpaidCount") } }) {
                                            Icon(
                                                imageVector = if (selectedTab == index) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selectedTab == index) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (selectedTab) {
                            0 -> HomeScreen(
                                config = config,
                                selectedPeriod = selectedPeriod,
                                customersState = customersState,
                                billsState = billsState,
                                isBusy = isBusy,
                                onPreviousMonth = { viewModel.shiftSelectedPeriod(-1) },
                                onNextMonth = { viewModel.shiftSelectedPeriod(1) },
                                onOpenNewTransaction = {
                                    if (customers.isEmpty()) {
                                        selectedTab = 2
                                    } else {
                                        showNewTransactionDialog = true
                                    }
                                },
                                onGenerateMonthlyBills = { viewModel.generateBillsForPeriod(selectedPeriod) },
                                onSeed150Customers = { viewModel.seed150Customers() },
                                onQuickPayCustomer = { cust, bill ->
                                    pendingPayCustomer = cust to bill
                                },
                                onPayExistingBill = { bill -> pendingPayBill = bill },
                                onOpenReceipt = { bill -> viewModel.openReceipt(bill) },
                                onExportPdf = { bill -> viewModel.exportReceiptPdf(context, bill) },
                                onNavigateToUnpaid = { selectedTab = 1 }
                            )

                            1 -> UnpaidHistoryScreen(
                                billsState = billsState,
                                isBusy = isBusy,
                                onPayBill = { bill -> pendingPayBill = bill },
                                onExportUnpaidPdf = { list, label ->
                                    viewModel.exportUnpaidReportPdf(context, list, label)
                                }
                            )

                            2 -> CustomersScreen(
                                config = config,
                                selectedPeriod = selectedPeriod,
                                customersState = customersState,
                                billsState = billsState,
                                isBusy = isBusy,
                                onAddCustomer = { showAddCustomerDialog = true },
                                onEditCustomer = { cust -> editingCustomer = cust },
                                onPayCustomer = { cust, bill ->
                                    pendingPayCustomer = cust to bill
                                },
                                onOpenReceipt = { bill -> viewModel.openReceipt(bill) },
                                onSeed150Customers = { viewModel.seed150Customers() }
                            )

                            else -> SettingsAndHistoryScreen(
                                config = config,
                                billsState = billsState,
                                savedPrinter = savedPrinter,
                                totalCustomersCount = customers.size,
                                isBusy = isBusy,
                                onOpenReceipt = { bill -> viewModel.openReceipt(bill) },
                                onExportPdf = { bill -> viewModel.exportReceiptPdf(context, bill) },
                                onSelectPrinter = { name, addr -> viewModel.selectBluetoothPrinter(name, addr) },
                                onClearPrinter = { viewModel.clearBluetoothPrinter() },
                                onPrintTest = { viewModel.printTestBluetooth(context) },
                                onSaveProfile = { name, addr, tariff, target ->
                                    viewModel.saveBusinessProfile(name, addr, tariff, target)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewTransactionDialog) {
        QuickTransactionDialog(
            customers = customers,
            defaultPeriod = selectedPeriod,
            defaultTariff = config.defaultTariff,
            allBills = allBills,
            isBusy = isBusy,
            onDismiss = { showNewTransactionDialog = false },
            onConfirmPay = { cust, period, amount, method, notes, existing ->
                showNewTransactionDialog = false
                viewModel.payBill(
                    customer = cust,
                    period = period,
                    amount = amount,
                    paymentMethod = method,
                    notes = notes,
                    existingBill = existing,
                    openReceiptOnSuccess = true
                )
            }
        )
    }

    pendingPayBill?.let { bill ->
        PayConfirmDialog(
            customerName = bill.customerName,
            customerNumber = bill.customerNumber,
            periodLabel = bill.periodLabel,
            initialAmount = bill.amount,
            isBusy = isBusy,
            onDismiss = { pendingPayBill = null },
            onConfirm = { amount, method, notes ->
                pendingPayBill = null
                viewModel.payExistingBill(
                    bill = bill.copy(amount = amount),
                    paymentMethod = method,
                    notes = notes
                )
            }
        )
    }

    pendingPayCustomer?.let { (cust, existingBill) ->
        PayConfirmDialog(
            customerName = cust.name,
            customerNumber = cust.customerNumber,
            periodLabel = selectedPeriod.label,
            initialAmount = existingBill?.amount ?: cust.monthlyTariff,
            isBusy = isBusy,
            onDismiss = { pendingPayCustomer = null },
            onConfirm = { amount, method, notes ->
                pendingPayCustomer = null
                viewModel.payBill(
                    customer = cust,
                    period = BillingPeriod(selectedPeriod.key, selectedPeriod.label),
                    amount = amount,
                    paymentMethod = method,
                    notes = notes,
                    existingBill = existingBill,
                    openReceiptOnSuccess = true
                )
            }
        )
    }

    if (showAddCustomerDialog || editingCustomer != null) {
        val nextNum = String.format(Locale.US, "%03d", customers.size + 1)
        val targetCust = editingCustomer
        val custBills = remember(allBills, targetCust?.id) {
            if (targetCust == null) emptyList()
            else allBills.filter { it.customerId == targetCust.id }
        }
        CustomerEditorDialog(
            existingCustomer = targetCust,
            customerBills = custBills,
            defaultAddress = config.address,
            defaultTariff = config.defaultTariff,
            nextNumberSuggestion = nextNum,
            isBusy = isBusy,
            onDismiss = {
                showAddCustomerDialog = false
                editingCustomer = null
            },
            onSave = { saved ->
                showAddCustomerDialog = false
                editingCustomer = null
                viewModel.saveCustomer(saved)
            },
            onDelete = if (targetCust != null) {
                { toDelete ->
                    editingCustomer = null
                    viewModel.deleteCustomer(toDelete)
                }
            } else null
        )
    }

    activeReceipt?.let { receiptBill ->
        ReceiptPreviewDialog(
            config = config,
            bill = receiptBill,
            savedPrinter = savedPrinter,
            isBusy = isBusy,
            onDismiss = { viewModel.closeReceipt() },
            onSelectPrinter = { name, addr -> viewModel.selectBluetoothPrinter(name, addr) },
            onPrintBluetooth = { viewModel.printBillBluetooth(context, receiptBill) },
            onSavePdf = { viewModel.exportReceiptPdf(context, receiptBill) },
            onShareReceiptText = {
                val text = BluetoothPrinterManager.buildReceiptPreviewText(config, receiptBill)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Struk Pembayaran Air ${receiptBill.customerName}")
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(intent, "Bagikan Struk"))
            }
        )
    }
}

package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BillingRepository
import com.example.data.model.BillingFormatter
import com.example.data.model.BillingPeriod
import com.example.data.model.BusinessConfig
import com.example.data.model.Customer
import com.example.data.model.UiState
import com.example.data.model.WaterBill
import com.example.pdf.PdfReceiptGenerator
import com.example.pdf.SavedPdfResult
import com.example.printer.BluetoothPrinterManager
import com.example.printer.PrinterPreferences
import com.example.printer.SavedPrinter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BillingViewModel(
    private val repository: BillingRepository,
    private val printerPreferences: PrinterPreferences
) : ViewModel() {

    val businessConfig: StateFlow<BusinessConfig> = repository.observeBusinessConfig()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing business config", error)
            emit(BusinessConfig())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = BusinessConfig()
        )

    val customersState: StateFlow<UiState<List<Customer>>> = repository.observeCustomers()
        .map<List<Customer>, UiState<List<Customer>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing customers", error)
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat data pelanggan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val billsState: StateFlow<UiState<List<WaterBill>>> = repository.observeBills()
        .map<List<WaterBill>, UiState<List<WaterBill>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing bills", error)
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat data tagihan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savedPrinter: StateFlow<SavedPrinter> = printerPreferences.savedPrinter
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SavedPrinter()
        )

    private val _selectedPeriod = MutableStateFlow(BillingFormatter.currentPeriod())
    val selectedPeriod: StateFlow<BillingPeriod> = _selectedPeriod.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _activeReceipt = MutableStateFlow<WaterBill?>(null)
    val activeReceipt: StateFlow<WaterBill?> = _activeReceipt.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _lastSavedPdf = MutableStateFlow<SavedPdfResult?>(null)
    val lastSavedPdf: StateFlow<SavedPdfResult?> = _lastSavedPdf.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureBusinessConfig()
        }
    }

    fun shiftSelectedPeriod(offsetMonths: Int) {
        _selectedPeriod.value = BillingFormatter.shiftPeriod(_selectedPeriod.value.key, offsetMonths)
    }

    fun setSelectedPeriod(period: BillingPeriod) {
        _selectedPeriod.value = period
    }

    fun openReceipt(bill: WaterBill) {
        _activeReceipt.value = bill
    }

    fun closeReceipt() {
        _activeReceipt.value = null
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    fun clearSavedPdf() {
        _lastSavedPdf.value = null
    }

    fun seed150Customers() {
        val currentCustomers = (customersState.value as? UiState.Success)?.data ?: emptyList()
        val cfg = businessConfig.value
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedCustomersBatch(
                defaultAddress = cfg.address,
                defaultTariff = cfg.defaultTariff,
                targetCount = cfg.targetCustomers.toInt().coerceIn(1, 500),
                existingCustomers = currentCustomers
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { added ->
                    _userMessage.value = if (added > 0) {
                        "$added pelanggan ${cfg.address} berhasil ditambahkan."
                    } else {
                        "Seluruh nomor pelanggan (1–${cfg.targetCustomers}) sudah terdaftar."
                    }
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal membuat daftar pelanggan."
                }
            )
        }
    }

    fun saveCustomer(customer: Customer) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveCustomer(customer)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _userMessage.value = "Data pelanggan ${customer.name} tersimpan."
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal menyimpan pelanggan."
                }
            )
        }
    }

    fun deleteCustomer(customer: Customer) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteCustomer(customer.id)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _userMessage.value = "Pelanggan ${customer.name} dihapus."
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal menghapus pelanggan."
                }
            )
        }
    }

    fun generateBillsForPeriod(period: BillingPeriod = _selectedPeriod.value) {
        val customers = (customersState.value as? UiState.Success)?.data ?: emptyList()
        val bills = (billsState.value as? UiState.Success)?.data ?: emptyList()
        if (customers.isEmpty()) {
            _userMessage.value = "Tambahkan pelanggan terlebih dahulu sebelum membuat tagihan."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.generateMonthlyBills(
                period = period.key,
                periodLabel = period.label,
                customers = customers,
                existingBills = bills,
                defaultTariff = businessConfig.value.defaultTariff
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { created ->
                    _userMessage.value = if (created > 0) {
                        "$created tagihan baru (${period.label}) berhasil dibuat."
                    } else {
                        "Semua pelanggan aktif sudah memiliki tagihan untuk ${period.label}."
                    }
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal membuat tagihan bulanan."
                }
            )
        }
    }

    fun payBill(
        customer: Customer,
        period: BillingPeriod,
        amount: Long,
        paymentMethod: String,
        notes: String,
        existingBill: WaterBill? = null,
        openReceiptOnSuccess: Boolean = true
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.payBill(
                customer = customer,
                period = period.key,
                periodLabel = period.label,
                amount = amount,
                paymentMethod = paymentMethod,
                notes = notes,
                existingBill = existingBill
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { paidBill ->
                    _userMessage.value = "Pembayaran ${paidBill.customerName} (${paidBill.periodLabel}) LUNAS."
                    if (openReceiptOnSuccess) {
                        _activeReceipt.value = paidBill
                    }
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal memproses pembayaran."
                }
            )
        }
    }

    fun payExistingBill(bill: WaterBill, paymentMethod: String = "TUNAI", notes: String = "") {
        val syntheticCustomer = Customer(
            id = bill.customerId,
            customerNumber = bill.customerNumber,
            name = bill.customerName,
            address = bill.customerAddress,
            monthlyTariff = bill.amount
        )
        payBill(
            customer = syntheticCustomer,
            period = BillingPeriod(bill.period, bill.periodLabel),
            amount = bill.amount,
            paymentMethod = paymentMethod,
            notes = notes,
            existingBill = bill,
            openReceiptOnSuccess = true
        )
    }

    fun deleteBill(bill: WaterBill) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteBill(bill.id)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _userMessage.value = "Tagihan ${bill.customerName} (${bill.periodLabel}) dihapus."
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal menghapus tagihan."
                }
            )
        }
    }

    fun saveBusinessProfile(
        businessName: String,
        address: String,
        defaultTariff: Long,
        targetCustomers: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveBusinessConfig(
                businessName = businessName,
                address = address,
                defaultTariff = defaultTariff,
                targetCustomers = targetCustomers
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { _userMessage.value = "Profil biro diperbarui." },
                onFailure = { e -> _userMessage.value = e.localizedMessage ?: "Gagal memperbarui profil." }
            )
        }
    }

    fun selectBluetoothPrinter(name: String, address: String) {
        viewModelScope.launch {
            printerPreferences.savePrinter(name, address)
            _userMessage.value = "Printer dipilih: $name"
        }
    }

    fun clearBluetoothPrinter() {
        viewModelScope.launch {
            printerPreferences.clearPrinter()
            _userMessage.value = "Pengaturan printer dihapus."
        }
    }

    fun printBillBluetooth(context: Context, bill: WaterBill) {
        val printer = savedPrinter.value
        if (!printer.isConfigured) {
            _userMessage.value = "Pilih printer Bluetooth terlebih dahulu di menu Riwayat & Printer."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = BluetoothPrinterManager.printReceipt(
                context = context,
                printerAddress = printer.address,
                config = businessConfig.value,
                bill = bill
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { _userMessage.value = "Struk berhasil dicetak ke ${printer.name}." },
                onFailure = { e -> _userMessage.value = e.localizedMessage ?: "Gagal mencetak ke printer Bluetooth." }
            )
        }
    }

    fun printTestBluetooth(context: Context) {
        val printer = savedPrinter.value
        if (!printer.isConfigured) {
            _userMessage.value = "Pilih printer Bluetooth terlebih dahulu."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = BluetoothPrinterManager.printTestPage(
                context = context,
                printerAddress = printer.address,
                config = businessConfig.value
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { _userMessage.value = "Tes cetak berhasil dikirim ke ${printer.name}." },
                onFailure = { e -> _userMessage.value = e.localizedMessage ?: "Tes cetak gagal." }
            )
        }
    }

    fun exportReceiptPdf(context: Context, bill: WaterBill) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = PdfReceiptGenerator.saveBillReceiptPdf(
                context = context,
                config = businessConfig.value,
                bill = bill
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { saved ->
                    _lastSavedPdf.value = saved
                    _userMessage.value = "PDF disimpan: ${saved.displayLocation}"
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal menyimpan PDF struk."
                }
            )
        }
    }

    fun exportUnpaidReportPdf(context: Context, unpaidBills: List<WaterBill>, filterLabel: String) {
        if (unpaidBills.isEmpty()) {
            _userMessage.value = "Tidak ada tagihan belum lunas untuk diekspor."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = PdfReceiptGenerator.saveUnpaidReportPdf(
                context = context,
                config = businessConfig.value,
                unpaidBills = unpaidBills,
                filterLabel = filterLabel
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { saved ->
                    _lastSavedPdf.value = saved
                    _userMessage.value = "Laporan PDF disimpan: ${saved.displayLocation}"
                },
                onFailure = { e ->
                    _userMessage.value = e.localizedMessage ?: "Gagal menyimpan laporan PDF."
                }
            )
        }
    }

    private companion object {
        const val TAG = "BillingViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

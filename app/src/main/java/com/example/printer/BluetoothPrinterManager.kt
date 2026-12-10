package com.example.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.BillingFormatter
import com.example.data.model.BusinessConfig
import com.example.data.model.WaterBill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.util.UUID

data class BluetoothDeviceItem(
    val name: String,
    val address: String
)

object BluetoothPrinterManager {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FD")
    private const val LINE_WIDTH = 32 // Standard 58mm thermal paper width

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            emptyArray()
        }
    }

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(BluetoothManager::class.java)
        return manager?.adapter
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        return getAdapter(context)?.isEnabled == true
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): Result<List<BluetoothDeviceItem>> {
        if (!hasBluetoothPermission(context)) {
            return Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val adapter = getAdapter(context)
            ?: return Result.failure(IllegalStateException("Perangkat ini tidak mendukung Bluetooth."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth belum aktif. Silakan nyalakan Bluetooth terlebih dahulu."))
        }
        return try {
            val devices = adapter.bondedDevices
                ?.map { device ->
                    BluetoothDeviceItem(
                        name = device.name?.takeIf { it.isNotBlank() } ?: "Printer Bluetooth",
                        address = device.address
                    )
                }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
            Result.success(devices)
        } catch (se: SecurityException) {
            Result.failure(se)
        }
    }

    suspend fun printReceipt(
        context: Context,
        printerAddress: String,
        config: BusinessConfig,
        bill: WaterBill
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bytes = buildEscPosReceipt(config, bill)
        sendEscPosBytes(context, printerAddress, bytes)
    }

    suspend fun printTestPage(
        context: Context,
        printerAddress: String,
        config: BusinessConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bytes = buildEscPosTestPage(config)
        sendEscPosBytes(context, printerAddress, bytes)
    }

    @SuppressLint("MissingPermission")
    private fun sendEscPosBytes(
        context: Context,
        printerAddress: String,
        payload: ByteArray
    ): Result<Unit> {
        if (printerAddress.isBlank()) {
            return Result.failure(IllegalArgumentException("Pilih printer Bluetooth terlebih dahulu."))
        }
        if (!hasBluetoothPermission(context)) {
            return Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val adapter = getAdapter(context)
            ?: return Result.failure(IllegalStateException("Adapter Bluetooth tidak tersedia."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth tidak aktif."))
        }

        var socket: android.bluetooth.BluetoothSocket? = null
        return try {
            try {
                adapter.cancelDiscovery()
            } catch (_: SecurityException) {
                // Ignore if BLUETOOTH_SCAN not granted; bonded connect still works
            }
            val device = adapter.getRemoteDevice(printerAddress)
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            val out = socket.outputStream
            out.write(payload)
            out.flush()
            Thread.sleep(250)
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(
                IOException("Gagal terhubung ke printer ($printerAddress). Pastikan printer menyala dan dalam jangkauan.", e)
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                socket?.close()
            } catch (_: IOException) {
            }
        }
    }

    fun buildReceiptPreviewText(config: BusinessConfig, bill: WaterBill): String {
        val divider = "-".repeat(LINE_WIDTH)
        val paidTime = BillingFormatter.formatShortDate(bill.paidAt ?: bill.updatedAt)
        val method = bill.paymentMethod.ifBlank { "TUNAI" }
        return buildString {
            appendLine(centerText(config.businessName.uppercase()))
            appendLine(centerText("Pembayaran Air Bersih"))
            appendLine(centerText("Alamat: ${config.address}"))
            appendLine(divider)
            appendLine(twoCol("No. Struk", bill.receiptNumber.ifBlank { "-" }))
            appendLine(twoCol("Tanggal", paidTime))
            appendLine(twoCol("No. Plg", bill.customerNumber))
            appendLine(twoCol("Nama", bill.customerName))
            appendLine(twoCol("Alamat", bill.customerAddress))
            appendLine(twoCol("Periode", bill.periodLabel))
            appendLine(divider)
            appendLine(twoCol("Tarif Flat", BillingFormatter.formatRupiah(bill.amount)))
            appendLine(twoCol("Metode", method))
            appendLine(twoCol("Status", if (bill.isPaid()) "LUNAS" else "BELUM LUNAS"))
            if (bill.notes.isNotBlank()) {
                appendLine("Catatan: ${bill.notes}")
            }
            appendLine(divider)
            appendLine(centerText("Terima kasih atas pembayaran Anda"))
            appendLine(centerText("Simpan struk sebagai bukti sah"))
        }
    }

    private fun buildEscPosReceipt(config: BusinessConfig, bill: WaterBill): ByteArray {
        val out = ByteArrayOutputStream()
        val charset = Charset.forName("UTF-8")
        val divider = "-".repeat(LINE_WIDTH)
        val paidTime = BillingFormatter.formatShortDate(bill.paidAt ?: bill.updatedAt)
        val method = bill.paymentMethod.ifBlank { "TUNAI" }

        // Init printer
        out.write(byteArrayOf(0x1B, 0x40))
        // Center + Bold + Double height for business name
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write(byteArrayOf(0x1B, 0x45, 0x01))
        out.write(byteArrayOf(0x1D, 0x21, 0x01))
        out.write("${config.businessName.uppercase()}\n".toByteArray(charset))
        // Normal size
        out.write(byteArrayOf(0x1D, 0x21, 0x00))
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        out.write("Pembayaran Air Bersih\n".toByteArray(charset))
        out.write("Alamat: ${config.address}\n".toByteArray(charset))
        out.write("$divider\n".toByteArray(charset))

        // Left align details
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        out.write("${twoCol("No. Struk", bill.receiptNumber.ifBlank { "-" })}\n".toByteArray(charset))
        out.write("${twoCol("Tanggal", paidTime)}\n".toByteArray(charset))
        out.write("${twoCol("No. Plg", bill.customerNumber)}\n".toByteArray(charset))
        out.write("${twoCol("Nama", bill.customerName)}\n".toByteArray(charset))
        out.write("${twoCol("Alamat", bill.customerAddress)}\n".toByteArray(charset))
        out.write("${twoCol("Periode", bill.periodLabel)}\n".toByteArray(charset))
        out.write("$divider\n".toByteArray(charset))

        // Bold total
        out.write(byteArrayOf(0x1B, 0x45, 0x01))
        out.write("${twoCol("TOTAL TAGIHAN", BillingFormatter.formatRupiah(bill.amount))}\n".toByteArray(charset))
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        out.write("${twoCol("Metode", method)}\n".toByteArray(charset))
        out.write(byteArrayOf(0x1B, 0x45, 0x01))
        out.write("${twoCol("Status", if (bill.isPaid()) "LUNAS" else "BELUM LUNAS")}\n".toByteArray(charset))
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        if (bill.notes.isNotBlank()) {
            out.write("Catatan: ${bill.notes}\n".toByteArray(charset))
        }
        out.write("$divider\n".toByteArray(charset))

        // Center footer
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write("Terima kasih atas pembayaran Anda\n".toByteArray(charset))
        out.write("Simpan struk sebagai bukti sah\n\n\n\n".toByteArray(charset))
        // Partial cut (ignored gracefully by printers without cutter)
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    private fun buildEscPosTestPage(config: BusinessConfig): ByteArray {
        val out = ByteArrayOutputStream()
        val charset = Charset.forName("UTF-8")
        val divider = "-".repeat(LINE_WIDTH)
        out.write(byteArrayOf(0x1B, 0x40))
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write(byteArrayOf(0x1B, 0x45, 0x01))
        out.write("${config.businessName.uppercase()}\n".toByteArray(charset))
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        out.write("Alamat: ${config.address}\n".toByteArray(charset))
        out.write("$divider\n".toByteArray(charset))
        out.write("TES CETAK PRINTER BLUETOOTH\n".toByteArray(charset))
        out.write("Koneksi ESC/POS Berhasil!\n".toByteArray(charset))
        out.write("Tarif Flat: ${BillingFormatter.formatRupiah(config.defaultTariff)}\n".toByteArray(charset))
        out.write("$divider\n\n\n\n".toByteArray(charset))
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    private fun centerText(text: String): String {
        val trimmed = text.take(LINE_WIDTH)
        val pad = ((LINE_WIDTH - trimmed.length) / 2).coerceAtLeast(0)
        return " ".repeat(pad) + trimmed
    }

    private fun twoCol(left: String, right: String): String {
        val cleanLeft = left.take(14)
        val cleanRight = right.take(LINE_WIDTH - cleanLeft.length - 1)
        val spaces = (LINE_WIDTH - cleanLeft.length - cleanRight.length).coerceAtLeast(1)
        return cleanLeft + " ".repeat(spaces) + cleanRight
    }
}

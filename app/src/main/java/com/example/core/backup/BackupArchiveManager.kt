package com.example.core.backup

import android.content.Context
import android.net.Uri
import com.example.core.settings.AppSettingsManager
import com.example.data.local.dao.FinanceDao
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AttachmentEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.DebtPaymentEntity
import com.example.data.local.entity.FundMovementEntity
import com.example.data.local.entity.FundPotEntity
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupStats(
    val accountCount: Int,
    val transactionCount: Int,
    val potCount: Int,
    val debtCount: Int,
    val photoCount: Int
)

class BackupArchiveManager(
    private val context: Context,
    private val repository: FinanceRepository,
    private val settingsManager: AppSettingsManager
) {

    /**
     * Ekspor seluruh database (dompet, transaksi, celengan, utang piutang)
     * beserta seluruh berkas foto bukti & thumbnail ke dalam arsip ZIP (.sangu / .zip).
     */
    suspend fun createBackupArchive(outputStream: OutputStream): Result<BackupStats> = withContext(Dispatchers.IO) {
        try {
            val dao = repository.dao
            val accounts = dao.getAllAccountsOnce()
            val categories = dao.getAllCategoriesOnce()
            val transactions = dao.getAllTransactionsOnce()
            val ledgerEntries = dao.getAllLedgerEntriesOnce()
            val fundPots = dao.getAllFundPotsOnce()
            val fundMovements = dao.getAllFundMovementsOnce()
            val debts = dao.getAllDebtsOnce()
            val debtPayments = dao.getAllDebtPaymentsOnce()
            val attachments = dao.getAllAttachmentsOnce()

            val rootJson = JSONObject().apply {
                put("formatVersion", 3)
                put("appName", "Sangu")
                put("exportedAt", System.currentTimeMillis())
                put("userName", settingsManager.userName.value)

                // 1. Accounts
                val accArray = JSONArray()
                accounts.forEach { acc ->
                    accArray.put(JSONObject().apply {
                        put("id", acc.id)
                        put("name", acc.name)
                        put("type", acc.type)
                        put("colorHex", acc.colorHex)
                        put("iconName", acc.iconName)
                        put("isActive", acc.isActive)
                        put("createdAt", acc.createdAt)
                    })
                }
                put("accounts", accArray)

                // 2. Categories
                val catArray = JSONArray()
                categories.forEach { cat ->
                    catArray.put(JSONObject().apply {
                        put("id", cat.id)
                        put("name", cat.name)
                        put("type", cat.type)
                        put("iconName", cat.iconName)
                        put("colorHex", cat.colorHex)
                    })
                }
                put("categories", catArray)

                // 3. Transactions
                val txArray = JSONArray()
                transactions.forEach { tx ->
                    txArray.put(JSONObject().apply {
                        put("id", tx.id)
                        put("type", tx.type)
                        put("amount", tx.amount)
                        put("categoryId", tx.categoryId ?: JSONObject.NULL)
                        put("sourceAccountId", tx.sourceAccountId ?: JSONObject.NULL)
                        put("destinationAccountId", tx.destinationAccountId ?: JSONObject.NULL)
                        put("description", tx.description)
                        put("notes", tx.notes ?: JSONObject.NULL)
                        put("dateMillis", tx.dateMillis)
                        put("classification", tx.classification)
                        put("status", tx.status)
                        put("createdAt", tx.createdAt)
                    })
                }
                put("transactions", txArray)

                // 4. Ledger Entries
                val ledgerArray = JSONArray()
                ledgerEntries.forEach { le ->
                    ledgerArray.put(JSONObject().apply {
                        put("id", le.id)
                        put("transactionId", le.transactionId)
                        put("accountId", le.accountId)
                        put("direction", le.direction)
                        put("amount", le.amount)
                        put("entryType", le.entryType)
                        put("timestamp", le.timestamp)
                    })
                }
                put("ledgerEntries", ledgerArray)

                // 5. Fund Pots
                val potArray = JSONArray()
                fundPots.forEach { pot ->
                    potArray.put(JSONObject().apply {
                        put("id", pot.id)
                        put("title", pot.title)
                        put("targetAmount", pot.targetAmount)
                        put("currentAmount", pot.currentAmount)
                        put("colorHex", pot.colorHex)
                        put("iconName", pot.iconName)
                        put("targetDateMillis", pot.targetDateMillis ?: JSONObject.NULL)
                        put("notes", pot.notes ?: JSONObject.NULL)
                        put("imagePath", pot.imagePath ?: JSONObject.NULL)
                        put("createdAt", pot.createdAt)
                    })
                }
                put("fundPots", potArray)

                // 6. Fund Movements
                val movementArray = JSONArray()
                fundMovements.forEach { mv ->
                    movementArray.put(JSONObject().apply {
                        put("id", mv.id)
                        put("fundPotId", mv.fundPotId)
                        put("amount", mv.amount)
                        put("type", mv.type)
                        put("timestamp", mv.timestamp)
                        put("notes", mv.notes ?: JSONObject.NULL)
                    })
                }
                put("fundMovements", movementArray)

                // 7. Debts
                val debtArray = JSONArray()
                debts.forEach { d ->
                    debtArray.put(JSONObject().apply {
                        put("id", d.id)
                        put("type", d.type)
                        put("personName", d.personName)
                        put("amount", d.amount)
                        put("paidAmount", d.paidAmount)
                        put("dueDateMillis", d.dueDateMillis ?: JSONObject.NULL)
                        put("notes", d.notes ?: JSONObject.NULL)
                        put("status", d.status)
                        put("createdAt", d.createdAt)
                    })
                }
                put("debts", debtArray)

                // 8. Debt Payments
                val dpArray = JSONArray()
                debtPayments.forEach { dp ->
                    dpArray.put(JSONObject().apply {
                        put("id", dp.id)
                        put("debtId", dp.debtId)
                        put("accountId", dp.accountId)
                        put("amount", dp.amount)
                        put("dateMillis", dp.dateMillis)
                        put("notes", dp.notes ?: JSONObject.NULL)
                    })
                }
                put("debtPayments", dpArray)

                // 9. Attachments
                val attArray = JSONArray()
                attachments.forEach { att ->
                    attArray.put(JSONObject().apply {
                        put("id", att.id)
                        put("transactionId", att.transactionId)
                        put("relativePath", att.relativePath)
                        put("thumbnailRelativePath", att.thumbnailRelativePath)
                        put("purpose", att.purpose)
                        put("mimeType", att.mimeType)
                        put("width", att.width)
                        put("height", att.height)
                        put("byteSize", att.byteSize)
                        put("createdAt", att.createdAt)
                    })
                }
                put("attachments", attArray)
            }

            var exportedPhotos = 0
            ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
                // 1. Tulis manifest data JSON ke zip
                val manifestBytes = rootJson.toString(2).toByteArray(Charsets.UTF_8)
                zipOut.putNextEntry(ZipEntry("manifest.json"))
                zipOut.write(manifestBytes)
                zipOut.closeEntry()

                // 2. Tulis berkas-berkas foto (attachments & thumbnails)
                val mediaFolders = listOf(
                    File(context.filesDir, "transaction_attachments"),
                    File(context.filesDir, "transaction_thumbnails")
                )

                for (folder in mediaFolders) {
                    if (folder.exists() && folder.isDirectory) {
                        val files = folder.listFiles() ?: emptyArray()
                        for (file in files) {
                            if (file.isFile && file.length() > 0) {
                                val entryPath = "${folder.name}/${file.name}"
                                zipOut.putNextEntry(ZipEntry(entryPath))
                                file.inputStream().use { input ->
                                    input.copyTo(zipOut)
                                }
                                zipOut.closeEntry()
                                exportedPhotos++
                            }
                        }
                    }
                }
                zipOut.flush()
            }

            Result.success(
                BackupStats(
                    accountCount = accounts.size,
                    transactionCount = transactions.size,
                    potCount = fundPots.size,
                    debtCount = debts.size,
                    photoCount = exportedPhotos
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Membaca dan memulihkan seluruh data dan foto dari arsip ZIP (.sangu / .zip).
     */
    suspend fun restoreBackupArchive(inputStream: InputStream): Result<BackupStats> = withContext(Dispatchers.IO) {
        try {
            var manifestContent: String? = null
            var restoredPhotos = 0

            ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                var entry = zipIn.nextEntry
                while (entry != null) {
                    val entryName = entry.name
                    if (!entry.isDirectory) {
                        if (entryName == "manifest.json" || entryName == "data.json") {
                            val baos = ByteArrayOutputStream()
                            zipIn.copyTo(baos)
                            manifestContent = baos.toString(Charsets.UTF_8.name())
                        } else if (entryName.startsWith("transaction_attachments/") ||
                            entryName.startsWith("transaction_thumbnails/")
                        ) {
                            val destFile = File(context.filesDir, entryName)
                            destFile.parentFile?.mkdirs()
                            FileOutputStream(destFile).use { fos ->
                                zipIn.copyTo(fos)
                            }
                            restoredPhotos++
                        }
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }

            if (manifestContent == null) {
                return@withContext Result.failure(IllegalArgumentException("Format file tidak valid: manifest.json tidak ditemukan"))
            }

            val stats = repository.restoreFullManifest(manifestContent!!)
            Result.success(stats.copy(photoCount = restoredPhotos))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

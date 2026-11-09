package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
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
import kotlinx.coroutines.flow.Flow

class FinanceRepository(
    private val database: AppDatabase,
    val dao: FinanceDao
) {
    val allActiveAccounts: Flow<List<AccountEntity>> = dao.getAllActiveAccounts()
    val allAccounts: Flow<List<AccountEntity>> = dao.getAllAccounts()
    val allLedgerEntries: Flow<List<LedgerEntryEntity>> = dao.getAllLedgerEntries()
    val allTransactions: Flow<List<TransactionEntity>> = dao.getAllTransactions()
    val allCategories: Flow<List<CategoryEntity>> = dao.getAllCategories()
    val allFundPots: Flow<List<FundPotEntity>> = dao.getAllFundPots()
    val allDebts: Flow<List<DebtEntity>> = dao.getAllDebts()
    val allAttachments: Flow<List<AttachmentEntity>> = dao.getAllAttachments()

    fun getRecentTransactions(limit: Int): Flow<List<TransactionEntity>> = dao.getRecentTransactions(limit)

    suspend fun getLatestSingleTransaction(): TransactionEntity? = dao.getLatestSingleTransaction()
    suspend fun getCategoryById(id: Long): CategoryEntity? = dao.getCategoryById(id)
    suspend fun getAccountById(id: Long): AccountEntity? = dao.getAccountById(id)
    suspend fun getAttachmentsForTransactionOnce(txId: Long): List<AttachmentEntity> = dao.getAttachmentsForTransactionOnce(txId)

    suspend fun recordExpense(
        accountId: Long,
        amount: Long,
        categoryId: Long?,
        description: String,
        notes: String?,
        dateMillis: Long,
        classification: String = "PERSONAL",
        attachments: List<AttachmentEntity> = emptyList()
    ): Long = database.withTransaction {
        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "EXPENSE",
                amount = amount,
                categoryId = categoryId,
                sourceAccountId = accountId,
                destinationAccountId = null,
                description = description,
                notes = notes,
                dateMillis = dateMillis,
                classification = classification,
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = accountId,
                direction = "OUTFLOW",
                amount = amount,
                entryType = "OPERATIONAL",
                timestamp = dateMillis
            )
        )

        attachments.forEach { att ->
            dao.insertAttachment(att.copy(transactionId = txId))
        }

        txId
    }

    suspend fun recordIncome(
        accountId: Long,
        amount: Long,
        categoryId: Long?,
        description: String,
        notes: String?,
        dateMillis: Long,
        classification: String = "PERSONAL",
        attachments: List<AttachmentEntity> = emptyList()
    ): Long = database.withTransaction {
        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "INCOME",
                amount = amount,
                categoryId = categoryId,
                sourceAccountId = null,
                destinationAccountId = accountId,
                description = description,
                notes = notes,
                dateMillis = dateMillis,
                classification = classification,
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = accountId,
                direction = "INFLOW",
                amount = amount,
                entryType = "OPERATIONAL",
                timestamp = dateMillis
            )
        )

        attachments.forEach { att ->
            dao.insertAttachment(att.copy(transactionId = txId))
        }

        txId
    }

    suspend fun recordTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amount: Long,
        description: String,
        notes: String?,
        dateMillis: Long
    ): Long = database.withTransaction {
        require(fromAccountId != toAccountId) { "Akun asal dan akun tujuan tidak boleh sama" }

        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "TRANSFER",
                amount = amount,
                categoryId = null,
                sourceAccountId = fromAccountId,
                destinationAccountId = toAccountId,
                description = description.ifBlank { "Transfer Antarakun" },
                notes = notes,
                dateMillis = dateMillis,
                classification = "PERSONAL",
                status = "CONFIRMED"
            )
        )

        // Balanced ledger entries
        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = fromAccountId,
                direction = "OUTFLOW",
                amount = amount,
                entryType = "TRANSFER",
                timestamp = dateMillis
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = toAccountId,
                direction = "INFLOW",
                amount = amount,
                entryType = "TRANSFER",
                timestamp = dateMillis
            )
        )

        txId
    }

    suspend fun createAccountWithBalance(
        name: String,
        type: String,
        colorHex: String,
        iconName: String,
        initialBalance: Long
    ): Long = database.withTransaction {
        val accountId = dao.insertAccount(
            AccountEntity(
                name = name,
                type = type,
                colorHex = colorHex,
                iconName = iconName,
                isActive = true
            )
        )

        if (initialBalance > 0) {
            val now = System.currentTimeMillis()
            val txId = dao.insertTransaction(
                TransactionEntity(
                    type = "INCOME",
                    amount = initialBalance,
                    destinationAccountId = accountId,
                    description = "Saldo Awal $name",
                    dateMillis = now,
                    status = "CONFIRMED"
                )
            )

            dao.insertLedgerEntry(
                LedgerEntryEntity(
                    transactionId = txId,
                    accountId = accountId,
                    direction = "INFLOW",
                    amount = initialBalance,
                    entryType = "OPENING_BALANCE",
                    timestamp = now
                )
            )
        }

        accountId
    }

    suspend fun deleteTransaction(txId: Long) = database.withTransaction {
        dao.deleteLedgerEntriesForTransaction(txId)
        val tx = dao.getTransactionById(txId)
        if (tx != null) {
            dao.deleteTransaction(tx)
        }
    }

    suspend fun addFundPot(
        title: String,
        targetAmount: Long,
        colorHex: String,
        iconName: String,
        notes: String?,
        imagePath: String? = null
    ): Long = dao.insertFundPot(
        FundPotEntity(
            title = title,
            targetAmount = targetAmount,
            currentAmount = 0L,
            colorHex = colorHex,
            iconName = iconName,
            notes = notes,
            imagePath = imagePath
        )
    )

    suspend fun allocateToFundPot(
        potId: Long,
        sourceAccountId: Long,
        amount: Long,
        notes: String?
    ) = database.withTransaction {
        val pot = dao.getFundPotById(potId) ?: return@withTransaction
        val newCurrent = pot.currentAmount + amount
        dao.updateFundPot(pot.copy(currentAmount = newCurrent))

        val now = System.currentTimeMillis()
        dao.insertFundMovement(
            FundMovementEntity(
                fundPotId = potId,
                amount = amount,
                type = "ALLOCATION",
                timestamp = now,
                notes = notes
            )
        )

        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "EXPENSE",
                amount = amount,
                sourceAccountId = sourceAccountId,
                description = "Alokasi Pos: ${pot.title}",
                notes = notes,
                dateMillis = now,
                classification = "PERSONAL",
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = sourceAccountId,
                direction = "OUTFLOW",
                amount = amount,
                entryType = "FUND_ALLOCATION",
                timestamp = now
            )
        )
    }

    suspend fun updateAccount(account: AccountEntity) {
        dao.updateAccount(account)
    }

    suspend fun deleteAccount(accountId: Long) = database.withTransaction {
        val account = dao.getAccountById(accountId) ?: return@withTransaction
        dao.deleteAccount(account)
    }

    suspend fun deleteAccountAndTransferBalance(
        sourceAccountId: Long,
        targetAccountId: Long,
        balance: Long
    ) = database.withTransaction {
        if (balance > 0L) {
            val now = System.currentTimeMillis()
            val txId = dao.insertTransaction(
                TransactionEntity(
                    type = "TRANSFER",
                    amount = balance,
                    sourceAccountId = sourceAccountId,
                    destinationAccountId = targetAccountId,
                    description = "Pengalihan Saldo Sebelum Hapus Akun",
                    dateMillis = now,
                    classification = "PERSONAL",
                    status = "CONFIRMED"
                )
            )
            dao.insertLedgerEntry(
                LedgerEntryEntity(
                    transactionId = txId,
                    accountId = sourceAccountId,
                    direction = "OUTFLOW",
                    amount = balance,
                    entryType = "TRANSFER",
                    timestamp = now
                )
            )
            dao.insertLedgerEntry(
                LedgerEntryEntity(
                    transactionId = txId,
                    accountId = targetAccountId,
                    direction = "INFLOW",
                    amount = balance,
                    entryType = "TRANSFER",
                    timestamp = now
                )
            )
        }
        val account = dao.getAccountById(sourceAccountId) ?: return@withTransaction
        dao.deleteAccount(account)
    }

    suspend fun deleteFundPot(potId: Long) = database.withTransaction {
        val pot = dao.getFundPotById(potId) ?: return@withTransaction
        dao.deleteFundPot(pot)
    }

    suspend fun updateFundPot(pot: FundPotEntity) {
        dao.updateFundPot(pot)
    }

    suspend fun withdrawFromFundPot(
        potId: Long,
        destinationAccountId: Long,
        amount: Long,
        notes: String?
    ) = database.withTransaction {
        val pot = dao.getFundPotById(potId) ?: return@withTransaction
        val newCurrent = (pot.currentAmount - amount).coerceAtLeast(0L)
        dao.updateFundPot(pot.copy(currentAmount = newCurrent))

        val now = System.currentTimeMillis()
        dao.insertFundMovement(
            FundMovementEntity(
                fundPotId = potId,
                amount = amount,
                type = "WITHDRAWAL",
                timestamp = now,
                notes = notes
            )
        )

        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "INCOME",
                amount = amount,
                destinationAccountId = destinationAccountId,
                description = "Pencairan Pos: ${pot.title}",
                notes = notes,
                dateMillis = now,
                classification = "PERSONAL",
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = destinationAccountId,
                direction = "INFLOW",
                amount = amount,
                entryType = "FUND_ALLOCATION",
                timestamp = now
            )
        )
    }

    suspend fun spendFromFundPot(
        potId: Long,
        accountId: Long,
        amount: Long,
        categoryId: Long?,
        description: String,
        notes: String?
    ) = database.withTransaction {
        val pot = dao.getFundPotById(potId) ?: return@withTransaction
        val newCurrent = (pot.currentAmount - amount).coerceAtLeast(0L)
        dao.updateFundPot(pot.copy(currentAmount = newCurrent))

        val now = System.currentTimeMillis()
        dao.insertFundMovement(
            FundMovementEntity(
                fundPotId = potId,
                amount = amount,
                type = "WITHDRAWAL",
                timestamp = now,
                notes = "Pengeluaran langsung: $description"
            )
        )

        // Catat pengeluaran langsung
        val txId = dao.insertTransaction(
            TransactionEntity(
                type = "EXPENSE",
                amount = amount,
                categoryId = categoryId,
                sourceAccountId = accountId,
                destinationAccountId = null,
                description = description,
                notes = notes ?: "Pengeluaran dari Pos: ${pot.title}",
                dateMillis = now,
                classification = "PERSONAL",
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = accountId,
                direction = "OUTFLOW",
                amount = amount,
                entryType = "OPERATIONAL",
                timestamp = now
            )
        )
    }

    suspend fun deleteDebt(debtId: Long) = database.withTransaction {
        val debt = dao.getDebtById(debtId) ?: return@withTransaction
        dao.deleteDebt(debt)
    }

    suspend fun addDebt(
        type: String, // "UTANG" or "PIUTANG"
        personName: String,
        amount: Long,
        dueDateMillis: Long?,
        notes: String?
    ): Long = dao.insertDebt(
        DebtEntity(
            type = type,
            personName = personName,
            amount = amount,
            paidAmount = 0L,
            dueDateMillis = dueDateMillis,
            notes = notes,
            status = "ACTIVE"
        )
    )

    suspend fun payDebt(
        debtId: Long,
        accountId: Long,
        amount: Long,
        dateMillis: Long,
        notes: String?
    ) = database.withTransaction {
        val debt = dao.getDebtById(debtId) ?: return@withTransaction
        val newPaid = debt.paidAmount + amount
        val newStatus = if (newPaid >= debt.amount) "PAID_OFF" else "ACTIVE"
        dao.updateDebt(debt.copy(paidAmount = newPaid, status = newStatus))

        dao.insertDebtPayment(
            DebtPaymentEntity(
                debtId = debtId,
                accountId = accountId,
                amount = amount,
                dateMillis = dateMillis,
                notes = notes
            )
        )

        val txType = if (debt.type == "UTANG") "EXPENSE" else "INCOME"
        val desc = if (debt.type == "UTANG") "Bayar Utang: ${debt.personName}" else "Terima Piutang: ${debt.personName}"

        val txId = dao.insertTransaction(
            TransactionEntity(
                type = txType,
                amount = amount,
                sourceAccountId = if (debt.type == "UTANG") accountId else null,
                destinationAccountId = if (debt.type == "PIUTANG") accountId else null,
                description = desc,
                notes = notes,
                dateMillis = dateMillis,
                classification = "TITIPAN_KEWAJIBAN",
                status = "CONFIRMED"
            )
        )

        dao.insertLedgerEntry(
            LedgerEntryEntity(
                transactionId = txId,
                accountId = accountId,
                direction = if (debt.type == "UTANG") "OUTFLOW" else "INFLOW",
                amount = amount,
                entryType = "DEBT_PAYMENT",
                timestamp = dateMillis
            )
        )
    }

    suspend fun addCategory(name: String, type: String, iconName: String, colorHex: String): Long {
        return dao.insertCategory(
            CategoryEntity(name = name, type = type, iconName = iconName, colorHex = colorHex)
        )
    }

    suspend fun importBackupData(jsonString: String): Pair<Int, Int> = database.withTransaction {
        val root = org.json.JSONObject(jsonString)
        var importedAccounts = 0
        var importedTransactions = 0

        val accountIdMap = mutableMapOf<Long, Long>()
        if (root.has("accounts")) {
            val accArray = root.getJSONArray("accounts")
            for (i in 0 until accArray.length()) {
                val obj = accArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val name = obj.getString("name")
                val type = obj.optString("type", "CASH")
                val existing = dao.getAllAccountsOnce().find { it.name.equals(name, ignoreCase = true) }
                val targetId = if (existing != null) {
                    existing.id
                } else {
                    val newId = dao.insertAccount(
                        AccountEntity(
                            name = name,
                            type = type,
                            colorHex = "#10B981",
                            iconName = if (type == "CASH") "payments" else "account_balance"
                        )
                    )
                    importedAccounts++
                    newId
                }
                if (oldId != -1L) {
                    accountIdMap[oldId] = targetId
                }
            }
        }

        if (root.has("transactions")) {
            val txArray = root.getJSONArray("transactions")
            val allCategories = dao.getAllCategoriesOnce()
            val defaultAccount = dao.getAllAccountsOnce().firstOrNull()

            for (i in 0 until txArray.length()) {
                val obj = txArray.getJSONObject(i)
                val type = obj.optString("type", "EXPENSE")
                val amount = obj.optLong("amount", 0L)
                val desc = obj.optString("description", "")
                val dateMillis = obj.optLong("dateMillis", System.currentTimeMillis())
                val classification = obj.optString("classification", "PERSONAL")
                val catName = obj.optString("category", "")

                val catId = if (catName.isNotBlank()) {
                    val found = allCategories.find { it.name.equals(catName, ignoreCase = true) }
                    found?.id ?: dao.insertCategory(
                        CategoryEntity(name = catName, type = type, iconName = "category", colorHex = "#6B7280")
                    )
                } else null

                val targetAccId = defaultAccount?.id ?: 1L

                val txId = dao.insertTransaction(
                    TransactionEntity(
                        type = type,
                        amount = amount,
                        categoryId = catId,
                        sourceAccountId = if (type == "EXPENSE") targetAccId else null,
                        destinationAccountId = if (type == "INCOME") targetAccId else null,
                        description = desc,
                        notes = null,
                        dateMillis = dateMillis,
                        classification = classification,
                        status = "CONFIRMED"
                    )
                )

                val direction = if (type == "INCOME") "INFLOW" else "OUTFLOW"
                dao.insertLedgerEntry(
                    LedgerEntryEntity(
                        transactionId = txId,
                        accountId = targetAccId,
                        direction = direction,
                        amount = amount,
                        entryType = "OPERATIONAL",
                        timestamp = dateMillis
                    )
                )
                importedTransactions++
            }
        }

        Pair(importedAccounts, importedTransactions)
    }

    suspend fun restoreFullManifest(manifestJson: String): com.example.core.backup.BackupStats = database.withTransaction {
        val root = org.json.JSONObject(manifestJson)
        var restoredAccounts = 0
        var restoredTransactions = 0
        var restoredPots = 0
        var restoredDebts = 0

        val accountIdMap = mutableMapOf<Long, Long>()
        val existingAccounts = dao.getAllAccountsOnce()

        // 1. Accounts
        if (root.has("accounts")) {
            val accArray = root.getJSONArray("accounts")
            for (i in 0 until accArray.length()) {
                val obj = accArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val name = obj.getString("name")
                val type = obj.optString("type", "CASH")
                val colorHex = obj.optString("colorHex", "#10B981")
                val iconName = obj.optString("iconName", if (type == "CASH") "payments" else "account_balance")

                val existing = existingAccounts.find { it.name.equals(name, ignoreCase = true) }
                val targetId = if (existing != null) {
                    existing.id
                } else {
                    val newId = dao.insertAccount(
                        AccountEntity(
                            name = name,
                            type = type,
                            colorHex = colorHex,
                            iconName = iconName
                        )
                    )
                    restoredAccounts++
                    newId
                }
                if (oldId != -1L) {
                    accountIdMap[oldId] = targetId
                }
            }
        }

        // 2. Categories
        val categoryIdMap = mutableMapOf<Long, Long>()
        val existingCategories = dao.getAllCategoriesOnce()
        if (root.has("categories")) {
            val catArray = root.getJSONArray("categories")
            for (i in 0 until catArray.length()) {
                val obj = catArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val name = obj.getString("name")
                val type = obj.optString("type", "EXPENSE")
                val iconName = obj.optString("iconName", "category")
                val colorHex = obj.optString("colorHex", "#6B7280")

                val existing = existingCategories.find { it.name.equals(name, ignoreCase = true) && it.type == type }
                val targetId = if (existing != null) {
                    existing.id
                } else {
                    dao.insertCategory(
                        CategoryEntity(name = name, type = type, iconName = iconName, colorHex = colorHex)
                    )
                }
                if (oldId != -1L) {
                    categoryIdMap[oldId] = targetId
                }
            }
        }

        val defaultAccId = existingAccounts.firstOrNull()?.id ?: accountIdMap.values.firstOrNull() ?: 1L

        // 3. Transactions & Ledger
        val txIdMap = mutableMapOf<Long, Long>()
        if (root.has("transactions")) {
            val txArray = root.getJSONArray("transactions")
            for (i in 0 until txArray.length()) {
                val obj = txArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val type = obj.optString("type", "EXPENSE")
                val amount = obj.optLong("amount", 0L)
                val oldCatId = if (obj.isNull("categoryId")) null else obj.optLong("categoryId")
                val newCatId = oldCatId?.let { categoryIdMap[it] }

                val oldSrcAcc = if (obj.isNull("sourceAccountId")) null else obj.optLong("sourceAccountId")
                val newSrcAcc = oldSrcAcc?.let { accountIdMap[it] ?: defaultAccId } ?: if (type == "EXPENSE") defaultAccId else null

                val oldDstAcc = if (obj.isNull("destinationAccountId")) null else obj.optLong("destinationAccountId")
                val newDstAcc = oldDstAcc?.let { accountIdMap[it] ?: defaultAccId } ?: if (type == "INCOME") defaultAccId else null

                val desc = obj.optString("description", "")
                val notes = if (obj.isNull("notes")) null else obj.optString("notes")
                val dateMillis = obj.optLong("dateMillis", System.currentTimeMillis())
                val classification = obj.optString("classification", "PERSONAL")
                val status = obj.optString("status", "CONFIRMED")

                val newTxId = dao.insertTransaction(
                    TransactionEntity(
                        type = type,
                        amount = amount,
                        categoryId = newCatId,
                        sourceAccountId = newSrcAcc,
                        destinationAccountId = newDstAcc,
                        description = desc,
                        notes = notes,
                        dateMillis = dateMillis,
                        classification = classification,
                        status = status
                    )
                )
                if (oldId != -1L) {
                    txIdMap[oldId] = newTxId
                }
                restoredTransactions++
            }
        }

        // 4. Ledger Entries
        if (root.has("ledgerEntries")) {
            val ledgerArray = root.getJSONArray("ledgerEntries")
            for (i in 0 until ledgerArray.length()) {
                val obj = ledgerArray.getJSONObject(i)
                val oldTxId = obj.optLong("transactionId", -1L)
                val newTxId = txIdMap[oldTxId]
                if (newTxId != null) {
                    val oldAccId = obj.optLong("accountId", -1L)
                    val newAccId = accountIdMap[oldAccId] ?: defaultAccId
                    val direction = obj.optString("direction", "OUTFLOW")
                    val amount = obj.optLong("amount", 0L)
                    val entryType = obj.optString("entryType", "OPERATIONAL")
                    val timestamp = obj.optLong("timestamp", System.currentTimeMillis())

                    dao.insertLedgerEntry(
                        LedgerEntryEntity(
                            transactionId = newTxId,
                            accountId = newAccId,
                            direction = direction,
                            amount = amount,
                            entryType = entryType,
                            timestamp = timestamp
                        )
                    )
                }
            }
        }

        // 5. Fund Pots & Movements
        val potIdMap = mutableMapOf<Long, Long>()
        if (root.has("fundPots")) {
            val potArray = root.getJSONArray("fundPots")
            for (i in 0 until potArray.length()) {
                val obj = potArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val title = obj.getString("title")
                val targetAmount = obj.optLong("targetAmount", 0L)
                val currentAmount = obj.optLong("currentAmount", 0L)
                val colorHex = obj.optString("colorHex", "#10B981")
                val iconName = obj.optString("iconName", "savings")
                val targetDate = if (obj.isNull("targetDateMillis")) null else obj.optLong("targetDateMillis")
                val notes = if (obj.isNull("notes")) null else obj.optString("notes")
                val imagePath = if (obj.isNull("imagePath")) null else obj.optString("imagePath")

                val newPotId = dao.insertFundPot(
                    FundPotEntity(
                        title = title,
                        targetAmount = targetAmount,
                        currentAmount = currentAmount,
                        colorHex = colorHex,
                        iconName = iconName,
                        targetDateMillis = targetDate,
                        notes = notes,
                        imagePath = imagePath
                    )
                )
                if (oldId != -1L) {
                    potIdMap[oldId] = newPotId
                }
                restoredPots++
            }
        }

        if (root.has("fundMovements")) {
            val mvArray = root.getJSONArray("fundMovements")
            for (i in 0 until mvArray.length()) {
                val obj = mvArray.getJSONObject(i)
                val oldPotId = obj.optLong("fundPotId", -1L)
                val newPotId = potIdMap[oldPotId]
                if (newPotId != null) {
                    val amount = obj.optLong("amount", 0L)
                    val type = obj.optString("type", "ALLOCATION")
                    val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    val notes = if (obj.isNull("notes")) null else obj.optString("notes")

                    dao.insertFundMovement(
                        FundMovementEntity(
                            fundPotId = newPotId,
                            amount = amount,
                            type = type,
                            timestamp = timestamp,
                            notes = notes
                        )
                    )
                }
            }
        }

        // 6. Debts & Payments
        val debtIdMap = mutableMapOf<Long, Long>()
        if (root.has("debts")) {
            val debtArray = root.getJSONArray("debts")
            for (i in 0 until debtArray.length()) {
                val obj = debtArray.getJSONObject(i)
                val oldId = obj.optLong("id", -1L)
                val type = obj.optString("type", "UTANG")
                val person = obj.getString("personName")
                val amount = obj.optLong("amount", 0L)
                val paidAmount = obj.optLong("paidAmount", 0L)
                val dueDate = if (obj.isNull("dueDateMillis")) null else obj.optLong("dueDateMillis")
                val notes = if (obj.isNull("notes")) null else obj.optString("notes")
                val status = obj.optString("status", "ACTIVE")

                val newDebtId = dao.insertDebt(
                    DebtEntity(
                        type = type,
                        personName = person,
                        amount = amount,
                        paidAmount = paidAmount,
                        dueDateMillis = dueDate,
                        notes = notes,
                        status = status
                    )
                )
                if (oldId != -1L) {
                    debtIdMap[oldId] = newDebtId
                }
                restoredDebts++
            }
        }

        if (root.has("debtPayments")) {
            val dpArray = root.getJSONArray("debtPayments")
            for (i in 0 until dpArray.length()) {
                val obj = dpArray.getJSONObject(i)
                val oldDebtId = obj.optLong("debtId", -1L)
                val newDebtId = debtIdMap[oldDebtId]
                if (newDebtId != null) {
                    val oldAccId = obj.optLong("accountId", -1L)
                    val newAccId = accountIdMap[oldAccId] ?: defaultAccId
                    val amount = obj.optLong("amount", 0L)
                    val dateMillis = obj.optLong("dateMillis", System.currentTimeMillis())
                    val notes = if (obj.isNull("notes")) null else obj.optString("notes")

                    dao.insertDebtPayment(
                        DebtPaymentEntity(
                            debtId = newDebtId,
                            accountId = newAccId,
                            amount = amount,
                            dateMillis = dateMillis,
                            notes = notes
                        )
                    )
                }
            }
        }

        // 7. Attachments
        if (root.has("attachments")) {
            val attArray = root.getJSONArray("attachments")
            for (i in 0 until attArray.length()) {
                val obj = attArray.getJSONObject(i)
                val oldTxId = obj.optLong("transactionId", -1L)
                val newTxId = txIdMap[oldTxId] ?: 0L
                val attId = obj.optString("id", java.util.UUID.randomUUID().toString())
                val relPath = obj.optString("relativePath", "")
                val thumbPath = obj.optString("thumbnailRelativePath", "")
                val purpose = obj.optString("purpose", "RECEIPT")
                val mimeType = obj.optString("mimeType", "image/jpeg")
                val width = obj.optInt("width", 800)
                val height = obj.optInt("height", 600)
                val byteSize = obj.optLong("byteSize", 0L)

                dao.insertAttachment(
                    AttachmentEntity(
                        id = attId,
                        transactionId = newTxId,
                        relativePath = relPath,
                        thumbnailRelativePath = thumbPath,
                        purpose = purpose,
                        mimeType = mimeType,
                        width = width,
                        height = height,
                        byteSize = byteSize
                    )
                )
            }
        }

        com.example.core.backup.BackupStats(
            accountCount = restoredAccounts,
            transactionCount = restoredTransactions,
            potCount = restoredPots,
            debtCount = restoredDebts,
            photoCount = 0
        )
    }
}

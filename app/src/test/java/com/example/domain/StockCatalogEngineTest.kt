package com.example.domain

import com.example.data.StudentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockCatalogEngineTest {

    private val schoolId = "sch_main"
    private val session = "2026-2027"

    private fun sampleStudent(
        id: Long = 10L,
        name: String = "Aarav Sharma",
        status: String = StudentLifecycle.STATUS_ACTIVE
    ): StudentEntity = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = "ADM-101",
        name = name,
        fatherName = "Rajesh Sharma",
        motherName = "Anita Sharma",
        dob = "2015-04-10",
        mobile = "9876543210",
        address = "Sector 5",
        className = "Class 5",
        section = "A",
        rollNo = 1,
        status = status
    )

    @Test
    fun weightedAverageCost_andVariantBalances_andValuationInPaise() {
        val cat = StockCategory(id = "cat_uni", schoolId = schoolId, name = "Uniforms", sortOrder = 1)
        val item = StockItem(
            id = "itm_shirt",
            schoolId = schoolId,
            categoryId = "cat_uni",
            name = "White Shirt",
            unit = "pcs",
            sellingPricePaise = 45000L, // ₹450.00
            defaultCostPaise = 20000L,  // ₹200.00
            lowStockThreshold = 5,
            trackBySize = true,
            variants = listOf(
                StockVariantOption(key = "S", label = "Small", lowStockThresholdOverride = 3),
                StockVariantOption(key = "M", label = "Medium", lowStockThresholdOverride = 4)
            )
        )
        val txs = listOf(
            StockTransactionRecord(
                id = "t1", schoolId = schoolId, session = session, itemId = "itm_shirt", itemName = "White Shirt",
                txType = StockTransactionType.STOCK_IN, dateIso = "2026-04-01", quantityDelta = 10,
                unitCostRs = 200, totalCostRs = 2000, unitCostPaise = 20000L, totalCostPaise = 200000L,
                variantKey = "S", variantLabel = "Small", createdAtMs = 100L
            ),
            StockTransactionRecord(
                id = "t2", schoolId = schoolId, session = session, itemId = "itm_shirt", itemName = "White Shirt",
                txType = StockTransactionType.STOCK_IN, dateIso = "2026-04-02", quantityDelta = 10,
                unitCostRs = 300, totalCostRs = 3000, unitCostPaise = 30000L, totalCostPaise = 300000L,
                variantKey = "M", variantLabel = "Medium", createdAtMs = 200L
            ),
            StockTransactionRecord(
                id = "t3", schoolId = schoolId, session = session, itemId = "itm_shirt", itemName = "White Shirt",
                txType = StockTransactionType.SALE, dateIso = "2026-04-03", quantityDelta = -8,
                variantKey = "S", variantLabel = "Small", unitPricePaise = 45000L, totalPaise = 360000L,
                createdAtMs = 300L
            )
        )

        val summaries = StockCatalogEngine.computeUnifiedSummaries(
            schoolId = schoolId,
            session = session,
            categories = listOf(cat),
            stockItems = listOf(item),
            legacyCatalogue = emptyList(),
            transactions = txs,
            feeReceipts = emptyList()
        )
        assertEquals(1, summaries.size)
        val s = summaries.first()
        assertEquals(20, s.totalIn)
        assertEquals(8, s.totalOut)
        assertEquals(12, s.currentStock)
        // Weighted average: (10*20000 + 10*30000) / 20 = 25000 paise (₹250)
        assertEquals(25000L, s.weightedAvgCostPaise)
        assertEquals(12L * 25000L, s.valuationCostPaise)
        assertEquals(12L * 45000L, s.valuationSalePaise)
        // Variant S has 2 <= threshold 3 -> low stock triggered!
        val small = s.variantBalances.first { it.variantKey == "S" }
        val med = s.variantBalances.first { it.variantKey == "M" }
        assertEquals(2, small.currentQty)
        assertTrue(small.isLowStock)
        assertEquals(10, med.currentQty)
        assertFalse(med.isLowStock)
        assertTrue(s.isLowStock)
    }

    @Test
    fun legacyOptionalCatalogueAnd15FieldTransactions_remainFullyCompatible() {
        val legacyItem = OptionalFeeCatalogueItem(
            id = "leg_tie",
            name = "School Tie",
            price = 120,
            unit = "pcs",
            openingStock = 50,
            lowStockLevel = 10
        )
        val legacyTx = StockTransactionRecord(
            id = "tx_leg_1",
            schoolId = schoolId,
            session = session,
            itemId = "leg_tie",
            itemName = "School Tie",
            txType = StockTransactionType.STOCK_IN,
            dateIso = "2026-04-05",
            quantityDelta = 20,
            unitCostRs = 70,
            totalCostRs = 1400,
            supplier = "Old Vendor",
            reason = "Restock",
            createdAtMs = 500L
        )
        val legacyReceipt = FeeReceiptRecord(
            id = "rcp_leg_1",
            schoolId = schoolId,
            session = session,
            receiptNumber = "2026-A1-0001",
            deviceNodeCode = "A1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-06",
            studentId = "stu_1",
            studentName = "Aarav",
            studentAdmNo = "ADM-1",
            fatherName = "Rajesh",
            className = "Class 5",
            section = "A",
            rollNo = 1,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "l1",
                    lineType = FeeLineItemType.OPTIONAL_ITEM,
                    monthCode = "APR",
                    headKey = "OPTIONAL_leg_tie",
                    title = "School Tie",
                    quantity = 5,
                    unitPrice = 120,
                    lineGrossAmount = 600,
                    catalogueItemId = "leg_tie"
                )
            ),
            totalBeforeConcession = 600,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 600,
            amountPaid = 600,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "u1",
            receivedByName = "Clerk",
            issuedAtMs = 600L
        )

        val summaries = StockCatalogEngine.computeUnifiedSummaries(
            schoolId = schoolId,
            session = session,
            categories = emptyList(),
            stockItems = emptyList(),
            legacyCatalogue = listOf(legacyItem),
            transactions = listOf(legacyTx),
            feeReceipts = listOf(legacyReceipt)
        )
        assertEquals(1, summaries.size)
        val s = summaries.first()
        assertTrue(s.isLegacyOnly)
        // 50 opening + 20 stock-in - 5 receipt sale = 65
        assertEquals(65, s.currentStock)
    }

    @Test
    fun receiptDoubleDeductionGuard_andCancelledReceiptReversal() {
        val item = StockItem(id = "itm_nb", schoolId = schoolId, categoryId = "", name = "Notebook", sellingPricePaise = 5000L)
        val stockIn = StockTransactionRecord(
            id = "t_in", schoolId = schoolId, session = session, itemId = "itm_nb", itemName = "Notebook",
            txType = StockTransactionType.STOCK_IN, dateIso = "2026-04-01", quantityDelta = 30, createdAtMs = 100L
        )
        val linkedSale = StockTransactionRecord(
            id = "t_sale", schoolId = schoolId, session = session, itemId = "itm_nb", itemName = "Notebook",
            txType = StockTransactionType.SALE, dateIso = "2026-04-02", quantityDelta = -4,
            receiptId = "rcp_linked_1", createdAtMs = 200L
        )
        val issuedReceipt = FeeReceiptRecord(
            id = "rcp_linked_1", schoolId = schoolId, session = session, receiptNumber = "2026-A1-0002",
            deviceNodeCode = "A1", sequenceNo = 2, receiptDateIso = "2026-04-02", studentId = "stu_1",
            studentName = "Aarav", studentAdmNo = "A1", fatherName = "R", className = "Class 5", section = "A", rollNo = 1,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "l1", lineType = FeeLineItemType.OPTIONAL_ITEM, monthCode = "APR",
                    headKey = "OPTIONAL_itm_nb", title = "Notebook", quantity = 4, unitPrice = 50,
                    lineGrossAmount = 200, catalogueItemId = "itm_nb"
                )
            ),
            totalBeforeConcession = 200, concessionMode = ConcessionMode.NONE, concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 200, amountPaid = 200, balanceDueOnReceipt = 0, paymentMode = PaymentMode.CASH,
            status = FeeReceiptStatus.ISSUED, receivedByUid = "u1", receivedByName = "Clerk", issuedAtMs = 200L
        )

        // When ISSUED: deducted ONCE (30 - 4 = 26), NOT twice (22)!
        val whileIssued = StockCatalogEngine.computeUnifiedSummaries(
            schoolId = schoolId, session = session, categories = emptyList(), stockItems = listOf(item),
            legacyCatalogue = emptyList(), transactions = listOf(stockIn, linkedSale), feeReceipts = listOf(issuedReceipt)
        ).first()
        assertEquals(26, whileIssued.currentStock)

        // When CANCELLED: linked sale deduction is reversed -> back to 30!
        val cancelledReceipt = issuedReceipt.copy(status = FeeReceiptStatus.CANCELLED)
        val afterCancel = StockCatalogEngine.computeUnifiedSummaries(
            schoolId = schoolId, session = session, categories = emptyList(), stockItems = listOf(item),
            legacyCatalogue = emptyList(), transactions = listOf(stockIn, linkedSale), feeReceipts = listOf(cancelledReceipt)
        ).first()
        assertEquals(30, afterCancel.currentStock)
    }

    @Test
    fun negativeStockGuard_andLeftArchivedStudentBlock() {
        val item = StockItem(id = "itm_pen", schoolId = schoolId, categoryId = "", name = "Pen")
        val summary = StockUnifiedItemSummary(
            item = item, categoryName = "Stationery", isLegacyOnly = false,
            openingStock = 3, totalIn = 0, totalOut = 0, netAdjustments = 0,
            currentStock = 3, isLowStock = true, weightedAvgCostPaise = 500L,
            valuationCostPaise = 1500L, valuationSalePaise = 3000L
        )
        val lines = listOf(StockIssueLineDraft("itm_pen", "Pen", "", "", quantity = 5, unitPricePaise = 1000L))

        // Default allowNegativeStock = false -> blocks
        val blocked = StockCatalogEngine.validateOutgoingLines(
            lines = lines,
            summariesByItemId = mapOf("itm_pen" to summary),
            settings = StockSettings.defaultFor(schoolId),
            targetStudent = sampleStudent(status = StudentLifecycle.STATUS_ACTIVE)
        )
        assertTrue(blocked.any { it.code == "NEGATIVE_STOCK_BLOCKED" })

        // allowNegativeStock = true -> permits
        val allowed = StockCatalogEngine.validateOutgoingLines(
            lines = lines,
            summariesByItemId = mapOf("itm_pen" to summary),
            settings = StockSettings(schoolId = schoolId, allowNegativeStock = true),
            targetStudent = sampleStudent(status = StudentLifecycle.STATUS_ACTIVE)
        )
        assertTrue(allowed.isEmpty())

        // LEFT or ARCHIVED student -> blocked even when qty <= available
        val leftErr = StockCatalogEngine.validateStudentCanReceiveStock(sampleStudent(status = StudentLifecycle.STATUS_LEFT))
        val archErr = StockCatalogEngine.validateStudentCanReceiveStock(sampleStudent(status = StudentLifecycle.STATUS_ARCHIVED))
        assertNotNull(leftErr)
        assertEquals("STUDENT_INACTIVE", leftErr?.code)
        assertNotNull(archErr)
        assertNull(StockCatalogEngine.validateStudentCanReceiveStock(sampleStudent(status = StudentLifecycle.STATUS_ACTIVE)))
    }

    @Test
    fun stockTakeVariance_andInterSchoolTransferNetZeroConservation() {
        val rows = listOf(
            StockTakeDraftRow("i1", "Book A", "", "", systemQty = 10, countedQty = 10),
            StockTakeDraftRow("i2", "Book B", "", "", systemQty = 10, countedQty = 8),
            StockTakeDraftRow("i3", "Book C", "", "", systemQty = 5, countedQty = 7)
        )
        val (noReasonTxs, reasonErr) = StockCatalogEngine.buildStockTakeAdjustments(
            schoolId = schoolId, session = session, dateIso = "2026-04-10",
            rows = rows, reason = "   ", batchId = "st1", actorUid = "u1", actorName = "Owner", nowMs = 1000L
        )
        assertTrue(noReasonTxs.isEmpty())
        assertEquals("REASON_REQUIRED", reasonErr?.code)

        val (txs, okErr) = StockCatalogEngine.buildStockTakeAdjustments(
            schoolId = schoolId, session = session, dateIso = "2026-04-10",
            rows = rows, reason = "Term audit count", batchId = "st1", actorUid = "u1", actorName = "Owner", nowMs = 1000L
        )
        assertNull(okErr)
        assertEquals(2, txs.size) // zero-variance row skipped
        assertEquals(-2, txs[0].quantityDelta)
        assertEquals(+2, txs[1].quantityDelta)

        // Inter-school transfer: Owner-only + net-0 conservation
        val transfer = StockTransferRecord(
            id = "tr_1", fromSchoolId = "sch_1", toSchoolId = "sch_2",
            itemId = "itm_1", itemName = "Diary", quantity = 15, unitCostPaise = 8000L,
            transferGroupId = "grp_1"
        )
        val (outTx, inTx) = StockCatalogEngine.buildTransferAcceptanceTransactions(
            transfer = transfer, destinationItemId = "itm_2", session = session,
            dateIso = "2026-04-11", actorUid = "u_owner", actorName = "Owner", nowMs = 2000L
        )
        assertEquals(StockTransactionType.TRANSFER_OUT, outTx.txType)
        assertEquals(StockTransactionType.TRANSFER_IN, inTx.txType)
        assertEquals(-15, outTx.quantityDelta)
        assertEquals(+15, inTx.quantityDelta)
        assertEquals(0, outTx.quantityDelta + inTx.quantityDelta) // Net-0 conservation
        assertEquals(outTx.transferGroupId, inTx.transferGroupId)
    }

    @Test
    fun csvFormulaNeutralization_andStockDueChargesInFeeAndLeavingEngines() {
        assertEquals("'=CMD()", StockCatalogEngine.csvCell("=CMD()"))
        assertEquals("'+123", StockCatalogEngine.csvCell("+123"))
        assertEquals("'-50", StockCatalogEngine.csvCell("-50"))
        assertEquals("'@SUM(A1)", StockCatalogEngine.csvCell("@SUM(A1)"))

        // FeeHeadType.STOCK_DUE flows into FeeCollectionEngine & StudentLeavingEngine
        val student = sampleStudent()
        val structure = FeeStructureConfig(id = "fs_1", schoolId = schoolId, session = session)
        val override = StudentFeeOverride(
            id = "ov_1",
            schoolId = schoolId,
            session = session,
            studentId = "stu_10",
            studentName = student.name,
            stockDueCharges = listOf(
                StudentStockDueCharge(
                    chargeId = "sc_1",
                    itemId = "itm_shirt",
                    itemName = "White Shirt",
                    variantLabel = "M",
                    quantity = 2,
                    amountRs = 900,
                    dateIso = "2026-04-08",
                    stockTxId = "tx_1"
                )
            )
        )
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            student = student,
            studentDocId = "stu_10",
            structure = structure,
            override = override,
            receiptsForStudent = emptyList()
        )
        assertEquals(1, account.stockDueCells.size)
        assertEquals(900, account.stockDueCells.first().remainingDue)
        assertTrue(account.totalRemainingDue >= 900)

        val leavingDues = StudentLeavingEngine.summarizeAccountForLeaving(account)
        assertTrue(!leavingDues.isCleared)
        assertTrue(leavingDues.totalRemainingDueRs >= 900)
        assertTrue(leavingDues.itemisedLines.any { it.amountRs == 900 && it.headType == FeeHeadType.STOCK_DUE })
    }
}

package com.example.data.repository

import com.example.core.BillingEngine
import com.example.core.OperationType
import com.example.core.QrPayloadEngine
import com.example.core.handleFirestoreError
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.DynamicQrRecord
import com.example.data.model.Invoice
import com.example.data.model.InvoiceDiscountType
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoicePaymentStatus
import com.example.data.model.InvoiceStatus
import com.example.data.model.PurchaseItem
import com.example.data.model.PurchaseRecord
import com.example.data.model.StockTxType
import com.example.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Handles multi-product invoices, transactional stock deduction/restoration,
 * customers, suppliers, purchases, and dynamic QR codes with strict tenant scoping.
 */
class BusinessOperationsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: error("User must be signed in with Google before accessing Firestore.")

    private fun bizRef(businessId: String) =
        db.collection("businesses").document(businessId)

    fun observeInvoices(businessId: String, uid: String): Flow<List<Invoice>> =
        bizRef(businessId).collection("invoices")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeCustomers(businessId: String, uid: String): Flow<List<Customer>> =
        bizRef(businessId).collection("customers")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeSuppliers(businessId: String, uid: String): Flow<List<Supplier>> =
        bizRef(businessId).collection("suppliers")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Supplier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observePurchases(businessId: String, uid: String): Flow<List<PurchaseRecord>> =
        bizRef(businessId).collection("purchases")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(PurchaseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeDynamicQrs(businessId: String, uid: String): Flow<List<DynamicQrRecord>> =
        bizRef(businessId).collection("dynamicQrs")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DynamicQrRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    private fun lineItemToMap(item: InvoiceLineItem): Map<String, Any> = mapOf(
        "productId" to item.productId.take(128),
        "productName" to item.productName.trim().take(160),
        "sku" to item.sku.trim().take(64),
        "barcode" to item.barcode.trim().take(64),
        "variant" to item.variant.trim().take(80),
        "unit" to item.unit.trim().ifBlank { "pcs" }.take(32),
        "quantity" to item.quantity.coerceIn(1L, 100000L),
        "unitPrice" to BillingEngine.roundMoney(item.unitPrice.coerceAtLeast(0.0)),
        "costPrice" to BillingEngine.roundMoney(item.costPrice.coerceAtLeast(0.0)),
        "discountType" to InvoiceDiscountType.fromRaw(item.discountType).name,
        "discountValue" to item.discountValue.coerceAtLeast(0.0),
        "lineDiscountAmount" to BillingEngine.roundMoney(item.lineDiscountAmount.coerceAtLeast(0.0)),
        "lineTotal" to BillingEngine.roundMoney(item.lineTotal.coerceAtLeast(0.0))
    )

    private fun invoicePayload(
        business: Business,
        invoice: Invoice,
        uid: String,
        status: String,
        stockDeducted: Boolean,
        isCreate: Boolean
    ): MutableMap<String, Any> {
        val safeItems = invoice.items.take(BillingEngine.MAX_LINE_ITEMS).map(BillingEngine::normalizeLineItem)
        val totals = BillingEngine.calculateTotals(
            items = safeItems,
            invoiceDiscountType = InvoiceDiscountType.fromRaw(invoice.invoiceDiscountType),
            invoiceDiscountValue = invoice.invoiceDiscountValue,
            taxPercent = invoice.taxPercent,
            deliveryCharge = invoice.deliveryCharge,
            paidAmount = invoice.paidAmount
        )
        val points = if (status == InvoiceStatus.COMPLETED.name) {
            BillingEngine.calculateLoyaltyPoints(totals.grandTotal, business.currency)
        } else 0L

        val map = mutableMapOf<String, Any>(
            "businessId" to business.id,
            "ownerId" to business.ownerId,
            "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
            "invoiceNumber" to invoice.invoiceNumber.trim().take(48),
            "status" to status,
            "customerId" to invoice.customerId.take(128),
            "customerName" to invoice.customerName.trim().ifBlank { "Walk-in Customer" }.take(120),
            "customerPhone" to invoice.customerPhone.trim().take(40),
            "items" to safeItems.map(::lineItemToMap),
            "itemCount" to safeItems.size.toLong(),
            "totalQuantity" to safeItems.sumOf { it.quantity },
            "subtotal" to totals.subtotal,
            "invoiceDiscountType" to InvoiceDiscountType.fromRaw(invoice.invoiceDiscountType).name,
            "invoiceDiscountValue" to invoice.invoiceDiscountValue.coerceAtLeast(0.0),
            "invoiceDiscountAmount" to totals.invoiceDiscountAmount,
            "taxPercent" to invoice.taxPercent.coerceIn(0.0, 100.0),
            "taxAmount" to totals.taxAmount,
            "deliveryCharge" to totals.deliveryCharge,
            "grandTotal" to totals.grandTotal,
            "paidAmount" to totals.paidAmount,
            "dueAmount" to totals.dueAmount,
            "paymentMethod" to invoice.paymentMethod,
            "paymentStatus" to totals.paymentStatus.name,
            "currency" to business.currency,
            "notes" to invoice.notes.trim().take(500),
            "invoiceTemplateId" to invoice.invoiceTemplateId.trim().take(128),
            "loyaltyPointsAwarded" to points,
            "stockDeducted" to stockDeducted,
            "cancelReason" to invoice.cancelReason.trim().take(240),
            "createdBy" to (invoice.createdBy.ifBlank { uid }).take(128),
            "cancelledBy" to invoice.cancelledBy.take(128),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    /**
     * Saves or updates a DRAFT invoice. Never deducts inventory stock.
     */
    suspend fun saveDraftInvoice(business: Business, invoice: Invoice): Result<String> {
        val col = bizRef(business.id).collection("invoices")
        val isCreate = invoice.id.isBlank()
        val ref = if (isCreate) col.document() else col.document(invoice.id)
        return try {
            val uid = requireUserId()
            require(invoice.items.size <= BillingEngine.MAX_LINE_ITEMS) {
                "Maximum ${BillingEngine.MAX_LINE_ITEMS} line items per invoice."
            }
            val payload = invoicePayload(
                business = business,
                invoice = invoice,
                uid = uid,
                status = InvoiceStatus.DRAFT.name,
                stockDeducted = false,
                isCreate = isCreate
            )
            if (isCreate) {
                ref.set(payload).await()
            } else {
                payload.remove("businessId")
                payload.remove("ownerId")
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDraftInvoice(businessId: String, invoiceId: String): Result<Unit> {
        val path = "businesses/$businessId/invoices/$invoiceId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically completes a multi-product sale invoice:
     * 1. Reads all referenced product docs (and optional customer doc) inside a Firestore Transaction.
     * 2. Validates stock sufficiency across aggregated line quantities (prevents overselling).
     * 3. Deducts stock, appends SALE inventoryTransactions, updates customer stats/loyalty,
     *    saves COMPLETED invoice, and records an audit log entry.
     */
    suspend fun completeInvoiceTransaction(
        business: Business,
        invoice: Invoice
    ): Result<String> {
        val col = bizRef(business.id).collection("invoices")
        val isCreate = invoice.id.isBlank()
        val invRef = if (isCreate) col.document() else col.document(invoice.id)
        return try {
            val uid = requireUserId()
            require(invoice.items.isNotEmpty()) { "Add at least one product to complete the sale." }
            require(invoice.items.size <= BillingEngine.MAX_LINE_ITEMS) {
                "Maximum ${BillingEngine.MAX_LINE_ITEMS} line items per invoice."
            }
            val safeItems = invoice.items.map(BillingEngine::normalizeLineItem)
            val totals = BillingEngine.calculateTotals(
                items = safeItems,
                invoiceDiscountType = InvoiceDiscountType.fromRaw(invoice.invoiceDiscountType),
                invoiceDiscountValue = invoice.invoiceDiscountValue,
                taxPercent = invoice.taxPercent,
                deliveryCharge = invoice.deliveryCharge,
                paidAmount = invoice.paidAmount
            )
            val points = BillingEngine.calculateLoyaltyPoints(totals.grandTotal, business.currency)
            val qtyByProduct = BillingEngine.aggregateProductQuantities(safeItems)
            val members = business.memberUids.ifEmpty { listOf(business.ownerId) }
            val auditRef = db.collection("auditLogs").document()

            db.runTransaction { tx ->
                // Phase 1: ALL READS FIRST (Firestore transaction requirement)
                if (!isCreate) {
                    val existingInv = tx.get(invRef)
                    if (existingInv.exists() && existingInv.getString("status") == InvoiceStatus.COMPLETED.name) {
                        error("This invoice has already been completed.")
                    }
                    if (existingInv.exists() && existingInv.getString("status") == InvoiceStatus.CANCELLED.name) {
                        error("Cannot complete a cancelled invoice.")
                    }
                }

                val productSnaps = qtyByProduct.keys.associateWith { prodId ->
                    tx.get(bizRef(business.id).collection("products").document(prodId))
                }
                val custRef = invoice.customerId.takeIf { it.isNotBlank() }?.let {
                    bizRef(business.id).collection("customers").document(it)
                }
                val custSnap = custRef?.let { tx.get(it) }

                // Verify sufficient stock for every product before any writes
                for ((prodId, neededQty) in qtyByProduct) {
                    val snap = productSnaps[prodId]
                    if (snap == null || !snap.exists()) {
                        error("Product no longer exists in inventory.")
                    }
                    val currentStock = snap.getLong("stock") ?: 0L
                    val prodName = snap.getString("name") ?: "Product"
                    if (currentStock < neededQty) {
                        error("Insufficient stock for '$prodName': need $neededQty, available $currentStock.")
                    }
                }

                // Phase 2: ALL WRITES
                for ((prodId, neededQty) in qtyByProduct) {
                    val snap = productSnaps[prodId]!!
                    val prodRef = snap.reference
                    val prevStock = snap.getLong("stock") ?: 0L
                    val newStock = prevStock - neededQty
                    val prodName = snap.getString("name") ?: "Product"
                    tx.update(
                        prodRef,
                        mapOf(
                            "stock" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val stockTxRef = bizRef(business.id).collection("inventoryTransactions").document()
                    tx.set(
                        stockTxRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to members,
                            "productId" to prodId,
                            "productName" to prodName.take(160),
                            "type" to StockTxType.SALE.name,
                            "quantityDelta" to -neededQty,
                            "previousStock" to prevStock,
                            "newStock" to newStock,
                            "note" to "Invoice ${invoice.invoiceNumber}".take(240),
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val prevTotal = (custSnap.get("totalPurchases") as? Number)?.toDouble() ?: 0.0
                    val prevDue = (custSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val prevPts = (custSnap.get("loyaltyPoints") as? Number)?.toLong() ?: 0L
                    val prevCount = (custSnap.get("invoiceCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        custRef,
                        mapOf(
                            "totalPurchases" to BillingEngine.roundMoney(prevTotal + totals.grandTotal),
                            "outstandingBalance" to BillingEngine.roundMoney(prevDue + totals.dueAmount),
                            "loyaltyPoints" to (prevPts + points),
                            "invoiceCount" to (prevCount + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val payload = invoicePayload(
                    business = business,
                    invoice = invoice.copy(items = safeItems),
                    uid = uid,
                    status = InvoiceStatus.COMPLETED.name,
                    stockDeducted = true,
                    isCreate = isCreate
                )
                if (isCreate) {
                    tx.set(invRef, payload)
                } else {
                    payload.remove("businessId")
                    payload.remove("ownerId")
                    tx.update(invRef, payload)
                }

                tx.set(
                    auditRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorEmail" to (auth.currentUser?.email ?: "").take(180),
                        "businessId" to business.id,
                        "action" to "INVOICE_COMPLETED",
                        "summary" to "Completed ${invoice.invoiceNumber} (${safeItems.size} items, ${totals.grandTotal} ${business.currency})".take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(invRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, invRef.path)
            Result.failure(e)
        }
    }

    /**
     * Records an additional/partial payment against a COMPLETED invoice transactionally.
     */
    suspend fun recordInvoicePayment(
        business: Business,
        invoiceId: String,
        additionalAmount: Double,
        paymentMethod: String
    ): Result<Unit> {
        val invRef = bizRef(business.id).collection("invoices").document(invoiceId)
        val auditRef = db.collection("auditLogs").document()
        return try {
            val uid = requireUserId()
            require(additionalAmount > 0.0) { "Payment amount must be greater than zero." }
            db.runTransaction { tx ->
                val invSnap = tx.get(invRef)
                if (!invSnap.exists()) error("Invoice not found.")
                if (invSnap.getString("status") != InvoiceStatus.COMPLETED.name) {
                    error("Only completed invoices can receive payments.")
                }
                val grand = (invSnap.get("grandTotal") as? Number)?.toDouble() ?: 0.0
                val prevPaid = (invSnap.get("paidAmount") as? Number)?.toDouble() ?: 0.0
                val prevDue = (invSnap.get("dueAmount") as? Number)?.toDouble() ?: 0.0
                if (prevDue <= 0.009) {
                    error("Invoice is already paid in full.")
                }
                val applied = BillingEngine.roundMoney(additionalAmount.coerceAtMost(prevDue))
                val newPaid = BillingEngine.roundMoney((prevPaid + applied).coerceAtMost(grand))
                val newDue = BillingEngine.roundMoney((grand - newPaid).coerceAtLeast(0.0))
                val nextPayStatus = when {
                    newDue <= 0.009 -> InvoicePaymentStatus.PAID.name
                    newPaid > 0.009 -> InvoicePaymentStatus.PARTIAL.name
                    else -> InvoicePaymentStatus.UNPAID.name
                }
                val invNumber = invSnap.getString("invoiceNumber").orEmpty()
                val custId = invSnap.getString("customerId").orEmpty()
                val custRef = custId.takeIf { it.isNotBlank() }?.let { bizRef(business.id).collection("customers").document(it) }
                val custSnap = custRef?.let { tx.get(it) }

                tx.update(
                    invRef,
                    mapOf(
                        "paidAmount" to newPaid,
                        "dueAmount" to newDue,
                        "paymentMethod" to paymentMethod,
                        "paymentStatus" to nextPayStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val custDue = (custSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        custRef,
                        mapOf(
                            "outstandingBalance" to BillingEngine.roundMoney((custDue - applied).coerceAtLeast(0.0)),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.set(
                    auditRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorEmail" to (auth.currentUser?.email ?: "").take(180),
                        "businessId" to business.id,
                        "action" to "INVOICE_PAYMENT",
                        "summary" to "Received $applied ($paymentMethod) on $invNumber".take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invRef.path)
            Result.failure(e)
        }
    }

    /**
     * Atomically cancels an invoice and restores stock (when previously deducted)
     * along with reversing customer balance/loyalty points and writing audit logs.
     */
    suspend fun cancelInvoiceTransaction(
        business: Business,
        invoice: Invoice,
        reason: String
    ): Result<Unit> {
        val invRef = bizRef(business.id).collection("invoices").document(invoice.id)
        val auditRef = db.collection("auditLogs").document()
        return try {
            val uid = requireUserId()
            val members = business.memberUids.ifEmpty { listOf(business.ownerId) }
            val safeReason = reason.trim().ifBlank { "Cancelled by staff" }.take(240)

            db.runTransaction { tx ->
                // Phase 1: ALL READS FIRST
                val invSnap = tx.get(invRef)
                if (!invSnap.exists()) error("Invoice not found.")
                val curStatus = invSnap.getString("status").orEmpty()
                if (curStatus == InvoiceStatus.CANCELLED.name) error("Invoice is already cancelled.")
                val wasDeducted = invSnap.getBoolean("stockDeducted") == true
                val invNum = invSnap.getString("invoiceNumber").orEmpty()
                val grand = (invSnap.get("grandTotal") as? Number)?.toDouble() ?: 0.0
                val due = (invSnap.get("dueAmount") as? Number)?.toDouble() ?: 0.0
                val pts = (invSnap.get("loyaltyPointsAwarded") as? Number)?.toLong() ?: 0L
                val custId = invSnap.getString("customerId").orEmpty()

                // Parse authoritative line items from Firestore snapshot instead of trusting stale client state
                val rawItems = (invSnap.get("items") as? List<*>) ?: emptyList<Any>()
                val authoritativeItems = rawItems.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val pId = map["productId"]?.toString()?.trim().orEmpty()
                    val qty = (map["quantity"] as? Number)?.toLong() ?: 0L
                    if (pId.isBlank() || qty <= 0L) null
                    else InvoiceLineItem(productId = pId, quantity = qty)
                }
                val qtyByProduct = BillingEngine.aggregateProductQuantities(authoritativeItems)

                val productSnaps = if (wasDeducted) {
                    qtyByProduct.keys.associateWith { prodId ->
                        tx.get(bizRef(business.id).collection("products").document(prodId))
                    }
                } else emptyMap()

                val custRef = if (wasDeducted && custId.isNotBlank()) {
                    bizRef(business.id).collection("customers").document(custId)
                } else null
                val custSnap = custRef?.let { tx.get(it) }

                // Phase 2: ALL WRITES
                if (wasDeducted) {
                    for ((prodId, qtyToRestore) in qtyByProduct) {
                        val snap = productSnaps[prodId] ?: continue
                        if (!snap.exists()) continue
                        val prevStock = snap.getLong("stock") ?: 0L
                        val newStock = prevStock + qtyToRestore
                        val prodName = snap.getString("name") ?: "Product"
                        tx.update(
                            snap.reference,
                            mapOf(
                                "stock" to newStock,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.set(
                            bizRef(business.id).collection("inventoryTransactions").document(),
                            mapOf(
                                "businessId" to business.id,
                                "ownerId" to business.ownerId,
                                "memberUids" to members,
                                "productId" to prodId,
                                "productName" to prodName.take(160),
                                "type" to StockTxType.SALE_RETURN.name,
                                "quantityDelta" to qtyToRestore,
                                "previousStock" to prevStock,
                                "newStock" to newStock,
                                "note" to "Cancelled $invNum: $safeReason".take(240),
                                "createdBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val prevTotal = (custSnap.get("totalPurchases") as? Number)?.toDouble() ?: 0.0
                    val prevDue = (custSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val prevPts = (custSnap.get("loyaltyPoints") as? Number)?.toLong() ?: 0L
                    val prevCount = (custSnap.get("invoiceCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        custRef,
                        mapOf(
                            "totalPurchases" to BillingEngine.roundMoney((prevTotal - grand).coerceAtLeast(0.0)),
                            "outstandingBalance" to BillingEngine.roundMoney((prevDue - due).coerceAtLeast(0.0)),
                            "loyaltyPoints" to (prevPts - pts).coerceAtLeast(0L),
                            "invoiceCount" to (prevCount - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    invRef,
                    mapOf(
                        "status" to InvoiceStatus.CANCELLED.name,
                        "cancelReason" to safeReason,
                        "cancelledBy" to uid,
                        "cancelledAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    auditRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorEmail" to (auth.currentUser?.email ?: "").take(180),
                        "businessId" to business.id,
                        "action" to "INVOICE_CANCELLED",
                        "summary" to "Cancelled $invNum (restored=${if (wasDeducted) "yes" else "draft"}): $safeReason".take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invRef.path)
            Result.failure(e)
        }
    }

    // Customers CRUD
    suspend fun saveCustomer(business: Business, customer: Customer): Result<String> {
        val col = bizRef(business.id).collection("customers")
        val isCreate = customer.id.isBlank()
        val ref = if (isCreate) col.document() else col.document(customer.id)
        return try {
            requireUserId()
            require(customer.name.isNotBlank()) { "Customer name is required." }
            val payload = mutableMapOf<String, Any>(
                "name" to customer.name.trim().take(120),
                "phone" to customer.phone.trim().take(40),
                "email" to customer.email.trim().take(180),
                "address" to customer.address.trim().take(300),
                "notes" to customer.notes.trim().take(400),
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                payload["businessId"] = business.id
                payload["ownerId"] = business.ownerId
                payload["totalPurchases"] = 0.0
                payload["outstandingBalance"] = 0.0
                payload["loyaltyPoints"] = 0L
                payload["invoiceCount"] = 0L
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(businessId: String, customerId: String): Result<Unit> = try {
        requireUserId()
        bizRef(businessId).collection("customers").document(customerId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/customers/$customerId")
        Result.failure(e)
    }

    // Suppliers CRUD
    suspend fun saveSupplier(business: Business, supplier: Supplier): Result<String> {
        val col = bizRef(business.id).collection("suppliers")
        val isCreate = supplier.id.isBlank()
        val ref = if (isCreate) col.document() else col.document(supplier.id)
        return try {
            requireUserId()
            require(supplier.name.isNotBlank()) { "Supplier name is required." }
            val payload = mutableMapOf<String, Any>(
                "name" to supplier.name.trim().take(120),
                "company" to supplier.company.trim().take(120),
                "phone" to supplier.phone.trim().take(40),
                "email" to supplier.email.trim().take(180),
                "address" to supplier.address.trim().take(300),
                "notes" to supplier.notes.trim().take(400),
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                payload["businessId"] = business.id
                payload["ownerId"] = business.ownerId
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(businessId: String, supplierId: String): Result<Unit> = try {
        requireUserId()
        bizRef(businessId).collection("suppliers").document(supplierId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/suppliers/$supplierId")
        Result.failure(e)
    }

    /**
     * Atomically records a supplier purchase order and increments inventory stock.
     */
    suspend fun recordPurchaseTransaction(
        business: Business,
        supplierId: String,
        supplierName: String,
        referenceNo: String,
        items: List<PurchaseItem>,
        note: String
    ): Result<String> {
        val purRef = bizRef(business.id).collection("purchases").document()
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty()) { "Add at least one item to the purchase record." }
            val members = business.memberUids.ifEmpty { listOf(business.ownerId) }
            val safeItems = items.take(BillingEngine.MAX_LINE_ITEMS)
            val total = BillingEngine.roundMoney(safeItems.sumOf { it.quantity * it.unitCost.coerceAtLeast(0.0) })
            val auditRef = db.collection("auditLogs").document()

            db.runTransaction { tx ->
                // Read all products first
                val snaps = safeItems.map { it.productId }.distinct().associateWith { pid ->
                    tx.get(bizRef(business.id).collection("products").document(pid))
                }
                val runningStock = mutableMapOf<String, Long>()
                for ((pid, snap) in snaps) {
                    if (!snap.exists()) error("One of the selected products no longer exists.")
                    runningStock[pid] = snap.getLong("stock") ?: 0L
                }

                // Write stock increments & ledger
                for (item in safeItems) {
                    val snap = snaps[item.productId]!!
                    val prev = runningStock[item.productId] ?: 0L
                    val next = prev + item.quantity.coerceAtLeast(1L)
                    runningStock[item.productId] = next
                    val updates = mutableMapOf<String, Any>(
                        "stock" to next,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (item.unitCost > 0.0) updates["purchasePrice"] = BillingEngine.roundMoney(item.unitCost)
                    tx.update(snap.reference, updates)
                    tx.set(
                        bizRef(business.id).collection("inventoryTransactions").document(),
                        mapOf(
                            "businessId" to business.id,
                            "ownerId" to business.ownerId,
                            "memberUids" to members,
                            "productId" to item.productId,
                            "productName" to item.productName.take(160),
                            "type" to StockTxType.PURCHASE.name,
                            "quantityDelta" to item.quantity.coerceAtLeast(1L),
                            "previousStock" to prev,
                            "newStock" to next,
                            "note" to "PO ${referenceNo.ifBlank { purRef.id.take(6) }} from $supplierName".take(240),
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    purRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to members,
                        "supplierId" to supplierId.take(128),
                        "supplierName" to supplierName.trim().ifBlank { "Supplier" }.take(120),
                        "referenceNo" to referenceNo.trim().take(80),
                        "items" to safeItems.map {
                            mapOf(
                                "productId" to it.productId,
                                "productName" to it.productName.take(160),
                                "sku" to it.sku.take(64),
                                "quantity" to it.quantity.coerceAtLeast(1L),
                                "unitCost" to BillingEngine.roundMoney(it.unitCost.coerceAtLeast(0.0)),
                                "lineTotal" to BillingEngine.roundMoney(it.quantity.coerceAtLeast(1L) * it.unitCost.coerceAtLeast(0.0))
                            )
                        },
                        "totalAmount" to total,
                        "currency" to business.currency,
                        "note" to note.trim().take(300),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorEmail" to (auth.currentUser?.email ?: "").take(180),
                        "businessId" to business.id,
                        "action" to "PURCHASE_RECORDED",
                        "summary" to "Purchase from $supplierName ($total ${business.currency}, ${safeItems.size} items)".take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(purRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, purRef.path)
            Result.failure(e)
        }
    }

    // Dynamic QR Codes
    suspend fun saveDynamicQr(business: Business, record: DynamicQrRecord): Result<String> {
        val col = bizRef(business.id).collection("dynamicQrs")
        val isCreate = record.id.isBlank()
        val ref = if (isCreate) col.document() else col.document(record.id)
        return try {
            requireUserId()
            require(record.label.isNotBlank()) { "QR label is required." }
            val rawTarget = record.targetContent.trim()
            require(rawTarget.isNotBlank()) { "Target content is required." }
            val urlCategories = setOf("WEBSITE", "FACEBOOK", "INSTAGRAM", "YOUTUBE", "TIKTOK")
            val safeTarget = if (record.category.uppercase() in urlCategories) {
                val normalized = QrPayloadEngine.normalizeSafeUrl(rawTarget)
                require(normalized.isNotBlank()) { "Enter a valid http(s) URL." }
                normalized
            } else {
                rawTarget
            }
            val payload = mutableMapOf<String, Any>(
                "label" to record.label.trim().take(120),
                "category" to record.category.take(40),
                "targetContent" to safeTarget.take(1000),
                "fgHex" to record.fgHex.take(16),
                "sizePx" to record.sizePx.coerceIn(128L, 2048L),
                "errorCorrection" to record.errorCorrection.trim().uppercase().take(1).ifBlank { "M" },
                "active" to record.active,
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                payload["businessId"] = business.id
                payload["ownerId"] = business.ownerId
                payload["scanCount"] = 0L
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun incrementDynamicQrScan(businessId: String, qrId: String): Result<Unit> = try {
        requireUserId()
        bizRef(businessId).collection("dynamicQrs").document(qrId).update(
            mapOf(
                "scanCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/dynamicQrs/$qrId")
        Result.failure(e)
    }

    suspend fun deleteDynamicQr(businessId: String, qrId: String): Result<Unit> = try {
        requireUserId()
        bizRef(businessId).collection("dynamicQrs").document(qrId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "businesses/$businessId/dynamicQrs/$qrId")
        Result.failure(e)
    }
}

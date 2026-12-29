package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.BillingEngine
import com.example.core.LabelPrintItem
import com.example.core.userFriendlyMessage
import com.example.data.model.AdminAuthStatus
import com.example.data.model.AuditLog
import com.example.data.model.BillingRecord
import com.example.data.model.Business
import com.example.data.model.BusinessMember
import com.example.data.model.BusinessRole
import com.example.data.model.Customer
import com.example.data.model.DynamicQrRecord
import com.example.data.model.InventoryTransaction
import com.example.data.model.Invoice
import com.example.data.model.InvoiceTemplate
import com.example.data.model.LabelTemplate
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.Product
import com.example.data.model.PurchaseItem
import com.example.data.model.PurchaseRecord
import com.example.data.model.StockTxType
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import com.example.data.model.UsageCounter
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.data.model.AppReview
import com.example.data.model.AppReviewStats
import com.example.data.model.REVIEWS_PAGE_SIZE
import com.example.data.model.ReviewStatus
import com.example.data.repository.AdminRepository
import com.example.data.repository.LabelProRepository
import com.example.data.repository.ReviewRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDestination {
    DASHBOARD,
    BILLING,
    PRODUCTS,
    LABEL_STUDIO,
    BARCODE_QR,
    CUSTOMERS,
    ANALYTICS,
    HISTORY,
    INVENTORY,
    TEAM,
    SUBSCRIPTION,
    SETTINGS,
    INVOICE_CUSTOMIZER,
    PUBLIC_PROFILE_SETTINGS,
    RATE_REVIEW,
    SUPER_ADMIN
}

fun resolveBusinessRole(
    business: Business?,
    members: List<BusinessMember>,
    currentUserId: String
): BusinessRole = when {
    business == null || currentUserId.isBlank() -> BusinessRole.VIEWER
    business.ownerId == currentUserId -> BusinessRole.OWNER
    currentUserId !in business.memberUids -> BusinessRole.VIEWER
    else -> {
        val mappedRole = business.memberRoles[currentUserId]
        if (!mappedRole.isNullOrBlank()) {
            BusinessRole.fromRaw(mappedRole)
        } else {
            val matched = members.firstOrNull {
                it.businessId == business.id &&
                    it.status.equals("ACTIVE", ignoreCase = true) &&
                    it.userId.isNotBlank() &&
                    it.userId == currentUserId
            }
            if (matched != null) BusinessRole.fromRaw(matched.role)
            else BusinessRole.VIEWER
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(
    private val repo: LabelProRepository,
    private val adminRepo: AdminRepository,
    private val reviewRepo: ReviewRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserDisplayName: String,
    val currentUserPhotoUrl: String,
    initialDarkTheme: Boolean = false
) : ViewModel() {

    private val _adminAuthStatus = MutableStateFlow(AdminAuthStatus())
    val adminAuthStatus: StateFlow<AdminAuthStatus> = _adminAuthStatus.asStateFlow()

    private val _isPlatformAdmin = MutableStateFlow(false)
    val isPlatformAdmin: StateFlow<Boolean> = _isPlatformAdmin.asStateFlow()

    private val _adminLiveAdmins = MutableStateFlow<List<PlatformAdminRecord>>(emptyList())
    private val _adminLiveLogs = MutableStateFlow<List<AuditLog>>(emptyList())

    private val _darkTheme = MutableStateFlow(initialDarkTheme)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _language = MutableStateFlow("en")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _selectedDestination = MutableStateFlow(AppDestination.DASHBOARD)
    val selectedDestination: StateFlow<AppDestination> = _selectedDestination.asStateFlow()

    private val _selectedBusinessId = MutableStateFlow("")
    private val _showSetupWizard = MutableStateFlow(false)
    val showSetupWizard: StateFlow<Boolean> = _showSetupWizard.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _submittingInvoice = MutableStateFlow(false)
    val submittingInvoice: StateFlow<Boolean> = _submittingInvoice.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    // Pre-selected product when jumping from Products -> Label Studio / Barcode & QR
    private val _focusedProductId = MutableStateFlow("")
    val focusedProductId: StateFlow<String> = _focusedProductId.asStateFlow()

    // Pre-selected quantities when duplicating a batch from History -> Bulk Generator
    private val _bulkPreselectedQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())
    val bulkPreselectedQuantities: StateFlow<Map<String, Int>> = _bulkPreselectedQuantities.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = safeFlow(
        repo.observeUserProfile(currentUserId),
        fallback = null,
        tag = "UserProfile"
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val businesses: StateFlow<List<Business>> = safeFlow(
        repo.observeMyBusinesses(currentUserId),
        fallback = emptyList(),
        tag = "Businesses"
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeBusiness: StateFlow<Business?> = combine(
        businesses,
        _selectedBusinessId,
        userProfile
    ) { list, manualId, profile ->
        when {
            list.isEmpty() -> null
            manualId.isNotBlank() -> list.firstOrNull { it.id == manualId } ?: list.first()
            profile?.activeBusinessId?.isNotBlank() == true ->
                list.firstOrNull { it.id == profile.activeBusinessId } ?: list.first()
            else -> list.first()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val activeBusinessIdFlow: Flow<String> = activeBusiness
        .combine(_selectedBusinessId) { biz, manual -> biz?.id ?: manual }

    val products: StateFlow<List<Product>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.observeProducts(biz.id, currentUserId), emptyList(), "Products")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val templates: StateFlow<List<LabelTemplate>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.observeTemplates(biz.id, currentUserId), emptyList(), "Templates")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val invoiceTemplates: StateFlow<List<InvoiceTemplate>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.publicPages.observeInvoiceTemplates(biz.id, currentUserId), emptyList(), "InvoiceTemplates")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val billingRecords: StateFlow<List<BillingRecord>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.observeBillingRecords(biz.id, currentUserId), emptyList(), "BillingRecords")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryTransactions: StateFlow<List<InventoryTransaction>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.observeInventoryTransactions(biz.id, currentUserId), emptyList(), "InventoryTx")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val members: StateFlow<List<BusinessMember>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.observeMembers(biz.id, currentUserId), emptyList(), "Members")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val isAccountSuspended: StateFlow<Boolean> = userProfile
        .combine(flowOf(Unit)) { profile, _ ->
            profile?.accountStatus.equals("SUSPENDED", ignoreCase = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val isBusinessSuspended: StateFlow<Boolean> = activeBusiness
        .combine(flowOf(Unit)) { biz, _ ->
            biz?.status.equals("SUSPENDED", ignoreCase = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val currentRole: StateFlow<BusinessRole> = combine(activeBusiness, members) { biz, memList ->
        resolveBusinessRole(biz, memList, currentUserId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BusinessRole.VIEWER)

    val invoices: StateFlow<List<Invoice>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.ops.observeInvoices(biz.id, currentUserId), emptyList(), "Invoices")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val customers: StateFlow<List<Customer>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.ops.observeCustomers(biz.id, currentUserId), emptyList(), "Customers")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val suppliers: StateFlow<List<Supplier>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.ops.observeSuppliers(biz.id, currentUserId), emptyList(), "Suppliers")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val purchases: StateFlow<List<PurchaseRecord>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.ops.observePurchases(biz.id, currentUserId), emptyList(), "Purchases")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dynamicQrs: StateFlow<List<DynamicQrRecord>> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(emptyList())
        else safeFlow(repo.ops.observeDynamicQrs(biz.id, currentUserId), emptyList(), "DynamicQrs")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val usageCounter: StateFlow<UsageCounter?> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(null)
        else safeFlow(repo.observeUsageCounter(biz.id), null, "UsageCounter")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val subscription: StateFlow<Subscription?> = activeBusiness.flatMapLatest { biz ->
        if (biz == null || biz.id.isBlank()) flowOf(null)
        else safeFlow(repo.observeSubscription(biz.id), null, "Subscription")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val plans: StateFlow<List<SubscriptionPlan>> = safeFlow(
        repo.observePlans(),
        emptyList(),
        "Plans"
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Super Admin reactive streams (only subscribe when verified platform admin)
    val adminBusinesses: StateFlow<List<Business>> = isPlatformAdmin.flatMapLatest { isAdmin ->
        if (!isAdmin) flowOf(emptyList())
        else safeFlow(adminRepo.observeAllBusinesses(), emptyList(), "AdminBusinesses")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminSubscriptions: StateFlow<List<Subscription>> = isPlatformAdmin.flatMapLatest { isAdmin ->
        if (!isAdmin) flowOf(emptyList())
        else safeFlow(adminRepo.observeAllSubscriptions(), emptyList(), "AdminSubs")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminUsers: StateFlow<List<UserProfile>> = isPlatformAdmin.flatMapLatest { isAdmin ->
        if (!isAdmin) flowOf(emptyList())
        else safeFlow(adminRepo.observeAllUsers(), emptyList(), "AdminUsers")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAuditLogs: StateFlow<List<AuditLog>> = isPlatformAdmin.flatMapLatest { isAdmin ->
        if (!isAdmin) flowOf(emptyList())
        else safeFlow(adminRepo.observeAuditLogs(), emptyList(), "AdminLogs")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminPlatformAdmins: StateFlow<List<PlatformAdminRecord>> = combine(
        isPlatformAdmin.flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else safeFlow(adminRepo.observePlatformAdmins(), emptyList(), "PlatformAdmins")
        },
        _adminLiveAdmins
    ) { fsList, liveList ->
        if (liveList.isNotEmpty()) liveList else fsList
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminSecurityLogs: StateFlow<List<AuditLog>> = combine(
        adminAuditLogs,
        _adminLiveLogs
    ) { fsLogs, liveLogs ->
        if (liveLogs.isNotEmpty()) liveLogs
        else fsLogs.filter { it.action.startsWith("ADMIN_") || it.action.startsWith("SUPER_ADMIN_") }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userNotifications: StateFlow<List<UserNotification>> = safeFlow(
        repo.observeUserNotifications(currentUserId),
        fallback = emptyList(),
        tag = "Notifications"
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // ---- In-App Rate & Review State ----
    val myReview: StateFlow<AppReview?> = safeFlow(
        reviewRepo.observeMyReview(currentUserId),
        fallback = null,
        tag = "MyReview"
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _myReviewBusy = MutableStateFlow(false)
    val myReviewBusy: StateFlow<Boolean> = _myReviewBusy.asStateFlow()

    private val _myReviewError = MutableStateFlow<String?>(null)
    val myReviewError: StateFlow<String?> = _myReviewError.asStateFlow()

    // ---- Super Admin Review Moderation State (Paginated) ----
    private val _adminReviews = MutableStateFlow<List<AppReview>>(emptyList())
    val adminReviews: StateFlow<List<AppReview>> = _adminReviews.asStateFlow()

    private val _adminReviewStats = MutableStateFlow<AppReviewStats?>(null)
    val adminReviewStats: StateFlow<AppReviewStats?> = _adminReviewStats.asStateFlow()

    private val _adminReviewsFilter = MutableStateFlow("ALL")
    val adminReviewsFilter: StateFlow<String> = _adminReviewsFilter.asStateFlow()

    private val _adminReviewsLoading = MutableStateFlow(false)
    val adminReviewsLoading: StateFlow<Boolean> = _adminReviewsLoading.asStateFlow()

    private val _adminReviewsHasMore = MutableStateFlow(false)
    val adminReviewsHasMore: StateFlow<Boolean> = _adminReviewsHasMore.asStateFlow()

    private val _adminReviewsError = MutableStateFlow<String?>(null)
    val adminReviewsError: StateFlow<String?> = _adminReviewsError.asStateFlow()

    private val _adminReviewActionBusy = MutableStateFlow(false)
    val adminReviewActionBusy: StateFlow<Boolean> = _adminReviewActionBusy.asStateFlow()

    private var adminReviewsCursor: Any? = null

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureUserProfile(
                uid = currentUserId,
                email = currentUserEmail,
                displayName = currentUserDisplayName,
                photoUrl = currentUserPhotoUrl
            ).onSuccess { profile ->
                if (profile.preferredLanguage.isNotBlank()) {
                    _language.value = profile.preferredLanguage
                }
            }
            refreshAdminClaims(forceRefresh = false, showToast = false)
            _initialized.value = true
        }
    }

    fun refreshAdminClaims(forceRefresh: Boolean = true, showToast: Boolean = true) {
        viewModelScope.launch {
            val status = repo.verifyPlatformAdminSession(forceRefresh = forceRefresh)
            _adminAuthStatus.value = status
            _isPlatformAdmin.value = status.isAuthorized
            if (status.isAuthorized) {
                refreshAdminOverview()
            } else {
                _adminLiveAdmins.value = emptyList()
                _adminLiveLogs.value = emptyList()
                _adminReviews.value = emptyList()
                _adminReviewStats.value = null
                _adminReviewsHasMore.value = false
                _adminReviewsError.value = null
                adminReviewsCursor = null
                if (_selectedDestination.value == AppDestination.SUPER_ADMIN) {
                    _selectedDestination.value = AppDestination.DASHBOARD
                }
            }
            if (showToast) emitMessage(status.detail)
        }
    }

    fun refreshAdminOverview() {
        if (!_isPlatformAdmin.value) return
        // Live Firestore snapshot flows populate the overview; no callable backend is used.
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repo.markNotificationRead(currentUserId, notificationId)
        }
    }

    private fun <T> safeFlow(source: Flow<T>, fallback: T, tag: String): Flow<T> =
        source.catch { error ->
            val firestoreErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr == null && error is CancellationException) throw error
            Log.w("AppViewModel/$tag", "Stream error: ${(firestoreErr ?: error).message}")
            emit(fallback)
        }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun navigateTo(dest: AppDestination, focusProductId: String = "") {
        if (focusProductId.isNotBlank()) _focusedProductId.value = focusProductId
        if (dest == AppDestination.SUPER_ADMIN && !_isPlatformAdmin.value) {
            emitMessage("Super Admin access requires a verified platform administrator account.")
            return
        }
        _selectedDestination.value = dest
    }

    fun openSetupWizard(open: Boolean) {
        _showSetupWizard.value = open
    }

    fun toggleDarkTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun toggleLanguage() {
        val next = if (_language.value == "en") "bn" else "en"
        _language.value = next
        viewModelScope.launch {
            repo.updateUserLanguage(currentUserId, next)
        }
    }

    fun switchBusiness(businessId: String) {
        _selectedBusinessId.value = businessId
        _focusedProductId.value = ""
        viewModelScope.launch {
            repo.updateUserActiveBusiness(currentUserId, businessId)
        }
        emitMessage("Switched workspace.")
    }

    fun createBusiness(business: Business, onCreated: () -> Unit = {}) {
        if (isAccountSuspended.value) {
            emitMessage("Your account is suspended. Contact support to restore access.")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            repo.createBusinessWorkspace(business)
                .onSuccess { id ->
                    _selectedBusinessId.value = id
                    _showSetupWizard.value = false
                    _selectedDestination.value = AppDestination.DASHBOARD
                    emitMessage("Workspace '${business.name}' created.")
                    onCreated()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to create workspace.")) }
            _busy.value = false
        }
    }

    private fun requireRolePermission(allowed: Boolean, message: String): Boolean {
        if (isAccountSuspended.value) {
            emitMessage("Your account is suspended. Operations are disabled.")
            return false
        }
        if (isBusinessSuspended.value) {
            emitMessage("This workspace is suspended (read-only). Contact support to restore access.")
            return false
        }
        if (!allowed) emitMessage(message)
        return allowed
    }

    fun updateBusiness(business: Business) {
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can edit Business Profile settings."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.updateBusinessSettings(business)
                .onSuccess {
                    _language.value = business.language
                    var syncWarning: String? = null
                    if (business.publicProfileEnabled || business.publicBusinessId.length >= 16) {
                        repo.publicPages.savePublicBusinessSettings(business, regeneratePublicId = false)
                            .onFailure { syncWarning = it.userFriendlyMessage("Public profile sync failed.") }
                    }
                    if (syncWarning == null && products.value.any { it.publicProductEnabled || it.publicProductId.length >= 16 }) {
                        repo.publicPages.bulkSyncPublicProducts(business, products.value)
                            .onFailure { syncWarning = it.userFriendlyMessage("Public product sync failed.") }
                    }
                    emitMessage(
                        if (syncWarning == null) "Business settings saved."
                        else "Business settings saved, but public page sync failed: $syncWarning"
                    )
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save settings.")) }
            _busy.value = false
        }
    }

    fun saveProduct(product: Product, onSaved: () -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageProducts(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot add or edit products."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.saveProduct(biz, product)
                .onSuccess { savedId ->
                    val savedProduct = product.copy(id = savedId)
                    if (savedProduct.publicProductEnabled || savedProduct.publicProductId.isNotBlank()) {
                        repo.publicPages.syncPublicProduct(biz, savedProduct)
                    }
                    emitMessage(if (product.id.isBlank()) "Product created." else "Product updated.")
                    onSaved()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save product.")) }
            _busy.value = false
        }
    }

    fun importProducts(list: List<Product>, skippedCount: Int = 0) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageProducts(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot import products."
            )
        ) return
        if (list.isEmpty()) {
            emitMessage(
                if (skippedCount > 0) "No valid rows imported ($skippedCount skipped due to invalid or duplicate barcodes)."
                else "No valid product rows found in CSV."
            )
            return
        }
        viewModelScope.launch {
            _busy.value = true
            var count = 0
            list.take(100).forEach { prod ->
                repo.saveProduct(biz, prod).onSuccess { count++ }
            }
            val skipNote = if (skippedCount > 0) " ($skippedCount skipped)" else ""
            emitMessage("Imported $count product(s) from CSV$skipNote.")
            _busy.value = false
        }
    }

    fun deleteProduct(productId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageProducts(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot delete products."
            )
        ) return
        val existingPublicId = products.value.firstOrNull { it.id == productId }?.publicProductId.orEmpty()
        viewModelScope.launch {
            repo.deleteProduct(biz.id, productId)
                .onSuccess {
                    if (existingPublicId.isNotBlank()) {
                        repo.publicPages.removePublicProduct(existingPublicId)
                    }
                    emitMessage("Product removed.")
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to delete product.")) }
        }
    }

    fun adjustStock(product: Product, type: StockTxType, quantity: Long, note: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageInventory(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot adjust inventory stock."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.adjustStock(biz, product, type, quantity, note)
                .onSuccess { next ->
                    if (product.publicProductEnabled && product.publicProductId.isNotBlank()) {
                        repo.publicPages.syncPublicProduct(biz, product.copy(stock = next))
                    }
                    emitMessage("Stock updated to $next ${product.unit}.")
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to adjust stock.")) }
            _busy.value = false
        }
    }

    fun saveTemplate(template: LabelTemplate) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageTemplates(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot create or edit label templates."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.saveLabelTemplate(biz, template)
                .onSuccess { emitMessage("Template '${template.name}' saved.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save template.")) }
            _busy.value = false
        }
    }

    fun recordBillingBatch(
        product: Product,
        quantity: Long,
        templateName: String,
        widthMm: Long,
        heightMm: Long,
        layoutMode: String,
        pdfFileName: String
    ) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canRecordLabelBatch(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot log label billing batches."
            )
        ) return
        viewModelScope.launch {
            repo.recordBillingBatch(biz, product, quantity, templateName, widthMm, heightMm, layoutMode, pdfFileName)
                .onFailure { emitMessage(it.userFriendlyMessage("Could not log billing record.")) }
        }
    }

    fun recordBulkBillingBatch(
        items: List<LabelPrintItem>,
        template: LabelTemplate,
        layoutMode: String,
        pdfFileName: String
    ) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canRecordLabelBatch(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot log bulk label batches."
            )
        ) return
        viewModelScope.launch {
            repo.recordBulkBillingBatch(biz, items, template, layoutMode, pdfFileName)
                .onFailure { emitMessage(it.userFriendlyMessage("Could not save bulk batch record.")) }
        }
    }

    fun duplicateBatchToBulk(quantities: Map<String, Int>) {
        _bulkPreselectedQuantities.value = quantities
        _selectedDestination.value = AppDestination.LABEL_STUDIO
    }

    fun clearBulkPreselection() {
        _bulkPreselectedQuantities.value = emptyMap()
    }

    fun trackCodeGeneration(barcodeDelta: Long = 0L, qrDelta: Long = 0L) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canRecordLabelBatch(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot update generation usage counters."
            )
        ) return
        viewModelScope.launch {
            repo.incrementUsage(biz, barcodeDelta = barcodeDelta, qrDelta = qrDelta)
        }
    }

    fun inviteStaff(email: String, displayName: String, role: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageStaff(currentRole.value),
                "Only the workspace Owner can invite staff members."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.inviteStaffMember(biz, email, displayName, role)
                .onSuccess { emitMessage("Invitation saved for $email.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to invite staff.")) }
            _busy.value = false
        }
    }

    fun updateMemberRole(member: BusinessMember, role: String, status: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageStaff(currentRole.value),
                "Only the workspace Owner can modify staff roles or status."
            )
        ) return
        viewModelScope.launch {
            repo.updateMemberRoleOrStatus(biz, member, role, status)
                .onSuccess {
                    val msg = if (status.equals("REVOKED", ignoreCase = true)) {
                        "Access revoked for ${member.displayName}."
                    } else {
                        "Member updated."
                    }
                    emitMessage(msg)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to update member.")) }
        }
    }

    fun syncLegacyMemberRoles() {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageStaff(currentRole.value),
                "Only the workspace Owner can sync staff roles."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.syncLegacyMemberRoles(biz, members.value)
                .onSuccess { count ->
                    emitMessage(
                        if (count > 0) "Synced $count staff role(s) to server security policy."
                        else "All active staff roles are already synced."
                    )
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to sync staff roles.")) }
            _busy.value = false
        }
    }

    // Super Admin actions
    fun adminSetBusinessStatus(bizId: String, status: String) {
        viewModelScope.launch {
            adminRepo.setBusinessStatus(bizId, status)
                .onSuccess { emitMessage("Business status updated to $status.") }
                .onFailure {
                    emitMessage(
                        it.userFriendlyMessage(
                            fallback = "Admin update failed.",
                            permissionDeniedMessage = "Super Admin authorization required to update business status (verified email, superAdmin custom claim, and active platformAdmins record)."
                        )
                    )
                }
        }
    }

    fun adminAssignPlan(biz: Business, planCode: String, status: String, billingCycle: String, note: String) {
        viewModelScope.launch {
            adminRepo.assignPlanToBusiness(biz, planCode, status, billingCycle, note)
                .onSuccess { emitMessage("Assigned $planCode ($status) to ${biz.name}.") }
                .onFailure {
                    emitMessage(
                        it.userFriendlyMessage(
                            fallback = "Plan assignment failed.",
                            permissionDeniedMessage = "Super Admin authorization required to assign subscription plans (verified email, superAdmin custom claim, and active platformAdmins record)."
                        )
                    )
                }
        }
    }

    fun adminSavePlan(plan: SubscriptionPlan) {
        viewModelScope.launch {
            adminRepo.upsertPlan(plan)
                .onSuccess { emitMessage("Saved plan ${plan.name}.") }
                .onFailure {
                    emitMessage(
                        it.userFriendlyMessage(
                            fallback = "Failed to save plan.",
                            permissionDeniedMessage = "Super Admin authorization required to manage global subscription plans (verified email, superAdmin custom claim, and active platformAdmins record)."
                        )
                    )
                }
        }
    }

    fun adminSetUserStatus(userId: String, status: String) {
        viewModelScope.launch {
            adminRepo.setUserAccountStatus(userId, status)
                .onSuccess { emitMessage("User account set to $status.") }
                .onFailure {
                    emitMessage(
                        it.userFriendlyMessage(
                            fallback = "Failed to update user.",
                            permissionDeniedMessage = "Super Admin authorization required to update user account status (verified email, superAdmin custom claim, and active platformAdmins record)."
                        )
                    )
                }
        }
    }

    fun adminGrantSuperAdmin(uid: String, email: String, displayName: String) {
        viewModelScope.launch {
            _busy.value = true
            adminRepo.grantPlatformAdmin(uid, email, displayName)
                .onSuccess { emitMessage("Approved Super Admin access for $email. The user must sign out and sign in again.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not approve Super Admin access.")) }
            _busy.value = false
        }
    }

    fun adminRevokeSuperAdmin(userId: String, email: String) {
        viewModelScope.launch {
            _busy.value = true
            adminRepo.revokePlatformAdmin(userId, confirmed = true)
                .onSuccess { emitMessage("Super Admin access revoked for $email. Existing ID tokens may remain usable until expiry; ask the user to sign out.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not revoke Super Admin access.")) }
            _busy.value = false
        }
    }

    // ---- Multi-Product Billing & Invoices ----
    fun saveDraftInvoice(invoice: Invoice, onSaved: (String) -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canCreateInvoice(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot create or edit invoices."
            )
        ) return
        if (_submittingInvoice.value) return
        viewModelScope.launch {
            _submittingInvoice.value = true
            repo.ops.saveDraftInvoice(biz, invoice)
                .onSuccess { id ->
                    emitMessage("Draft ${invoice.invoiceNumber} saved. Stock unchanged.")
                    onSaved(id)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save draft invoice.")) }
            _submittingInvoice.value = false
        }
    }

    fun completeInvoice(invoice: Invoice, onCompleted: (String) -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canCreateInvoice(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot complete sales."
            )
        ) return
        if (_submittingInvoice.value) return // Prevent duplicate submissions
        viewModelScope.launch {
            _submittingInvoice.value = true
            repo.ops.completeInvoiceTransaction(biz, invoice)
                .onSuccess { id ->
                    emitMessage("Sale ${invoice.invoiceNumber} completed. Inventory updated.")
                    onCompleted(id)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not complete sale.")) }
            _submittingInvoice.value = false
        }
    }

    fun deleteDraftInvoice(invoiceId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canDeleteDraftInvoice(currentRole.value),
                "Only Owners and Managers can delete draft invoices."
            )
        ) return
        viewModelScope.launch {
            repo.ops.deleteDraftInvoice(biz.id, invoiceId)
                .onSuccess { emitMessage("Draft invoice deleted.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to delete draft.")) }
        }
    }

    fun recordInvoicePayment(invoiceId: String, amount: Double, method: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canCreateInvoice(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot record payments."
            )
        ) return
        if (_submittingInvoice.value) return
        viewModelScope.launch {
            _submittingInvoice.value = true
            repo.ops.recordInvoicePayment(biz, invoiceId, amount, method)
                .onSuccess { emitMessage("Payment recorded.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to record payment.")) }
            _submittingInvoice.value = false
        }
    }

    fun cancelInvoice(invoice: Invoice, reason: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canCancelInvoice(currentRole.value),
                "Only Owners and Managers can cancel invoices."
            )
        ) return
        if (_submittingInvoice.value) return
        viewModelScope.launch {
            _submittingInvoice.value = true
            repo.ops.cancelInvoiceTransaction(biz, invoice, reason)
                .onSuccess {
                    emitMessage(
                        if (invoice.stockDeducted) "Invoice cancelled and stock restored."
                        else "Draft invoice cancelled."
                    )
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to cancel invoice.")) }
            _submittingInvoice.value = false
        }
    }

    // ---- Customers ----
    fun saveCustomer(customer: Customer, onSaved: () -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageCustomers(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot add or edit customers."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.ops.saveCustomer(biz, customer)
                .onSuccess {
                    emitMessage(if (customer.id.isBlank()) "Customer added." else "Customer updated.")
                    onSaved()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save customer.")) }
            _busy.value = false
        }
    }

    fun deleteCustomer(customerId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canCancelInvoice(currentRole.value),
                "Only Owners and Managers can remove customers."
            )
        ) return
        viewModelScope.launch {
            repo.ops.deleteCustomer(biz.id, customerId)
                .onSuccess { emitMessage("Customer removed.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to remove customer.")) }
        }
    }

    // ---- Suppliers & Purchases ----
    fun saveSupplier(supplier: Supplier, onSaved: () -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageInventory(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot manage suppliers."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.ops.saveSupplier(biz, supplier)
                .onSuccess {
                    emitMessage(if (supplier.id.isBlank()) "Supplier added." else "Supplier updated.")
                    onSaved()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save supplier.")) }
            _busy.value = false
        }
    }

    fun deleteSupplier(supplierId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageInventory(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot remove suppliers."
            )
        ) return
        viewModelScope.launch {
            repo.ops.deleteSupplier(biz.id, supplierId)
                .onSuccess { emitMessage("Supplier removed.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to remove supplier.")) }
        }
    }

    fun recordPurchase(
        supplierId: String,
        supplierName: String,
        referenceNo: String,
        items: List<PurchaseItem>,
        note: String,
        onSaved: () -> Unit = {}
    ) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageInventory(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot record stock purchases."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.ops.recordPurchaseTransaction(biz, supplierId, supplierName, referenceNo, items, note)
                .onSuccess {
                    emitMessage("Purchase recorded & stock updated.")
                    onSaved()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to record purchase.")) }
            _busy.value = false
        }
    }

    // ---- Dynamic QR Codes ----
    fun saveDynamicQr(record: DynamicQrRecord, onSaved: (String) -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageDynamicQr(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot create or edit dynamic QR codes."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.ops.saveDynamicQr(biz, record)
                .onSuccess { id ->
                    emitMessage(if (record.id.isBlank()) "Dynamic QR created." else "Dynamic QR target updated (printed code stays valid).")
                    onSaved(id)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save dynamic QR.")) }
            _busy.value = false
        }
    }

    fun deleteDynamicQr(qrId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canDeleteDynamicQr(currentRole.value),
                "Only Owners and Managers can delete dynamic QR codes."
            )
        ) return
        viewModelScope.launch {
            repo.ops.deleteDynamicQr(biz.id, qrId)
                .onSuccess { emitMessage("Dynamic QR removed.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to remove dynamic QR.")) }
        }
    }

    fun recordDynamicQrScan(businessId: String, qrId: String) {
        val biz = activeBusiness.value
        if (isAccountSuspended.value || biz?.status.equals("SUSPENDED", ignoreCase = true)) return
        if (!BillingEngine.RolePermissions.canRecordLabelBatch(currentRole.value)) return
        viewModelScope.launch {
            repo.ops.incrementDynamicQrScan(businessId, qrId)
        }
    }

    // ---- Advanced Invoice Templates (Owner-managed) ----
    fun saveInvoiceTemplate(template: InvoiceTemplate, onSaved: (String) -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can create or edit invoice templates."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.publicPages.saveInvoiceTemplate(biz, template, invoiceTemplates.value)
                .onSuccess { id ->
                    emitMessage("Invoice template '${template.name}' saved.")
                    onSaved(id)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save invoice template.")) }
            _busy.value = false
        }
    }

    fun duplicateInvoiceTemplate(template: InvoiceTemplate) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can duplicate invoice templates."
            )
        ) return
        val copy = template.copy(
            id = "",
            name = "${template.name.take(65)} (Copy)",
            isDefault = false
        )
        saveInvoiceTemplate(copy)
    }

    fun setDefaultInvoiceTemplate(templateId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can set the default invoice template."
            )
        ) return
        viewModelScope.launch {
            repo.publicPages.setDefaultInvoiceTemplate(biz, templateId, invoiceTemplates.value)
                .onSuccess { emitMessage("Default invoice template updated.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to set default template.")) }
        }
    }

    fun deleteInvoiceTemplate(templateId: String) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can delete invoice templates."
            )
        ) return
        viewModelScope.launch {
            repo.publicPages.deleteInvoiceTemplate(biz.id, templateId)
                .onSuccess { emitMessage("Invoice template deleted.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to delete invoice template.")) }
        }
    }

    // ---- Public Business Profile & Product QR Pages ----
    fun savePublicBusinessSettings(
        updatedBusiness: Business,
        regeneratePublicId: Boolean = false,
        syncProductsAfter: Boolean = true,
        onSaved: (String) -> Unit = {}
    ) {
        val active = activeBusiness.value ?: return
        if (updatedBusiness.id != active.id) {
            emitMessage("Workspace changed. Please try saving again.")
            return
        }
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can manage Public Profile & QR Pages."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.publicPages.savePublicBusinessSettings(updatedBusiness, regeneratePublicId)
                .onSuccess { newPubId ->
                    val syncedBiz = updatedBusiness.copy(publicBusinessId = newPubId)
                    var productSyncError: String? = null
                    if (syncProductsAfter) {
                        repo.publicPages.bulkSyncPublicProducts(syncedBiz, products.value)
                            .onFailure { productSyncError = it.userFriendlyMessage("Failed to sync public products.") }
                    }
                    emitMessage(
                        when {
                            productSyncError != null -> "Public profile saved, but product sync failed: $productSyncError"
                            regeneratePublicId -> "Public QR ID regenerated. Update printed QR codes."
                            else -> "Public profile & QR page settings saved."
                        }
                    )
                    onSaved(newPubId)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save public profile settings.")) }
            _busy.value = false
        }
    }

    fun regenerateProductPublicId(product: Product, onSaved: (String) -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canManageProducts(currentRole.value),
                "Your role (${currentRole.value.displayName}) cannot regenerate product QR links."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.publicPages.syncPublicProduct(biz, product, regeneratePublicId = true)
                .onSuccess { newId ->
                    emitMessage("Product QR link regenerated. Old printed link disabled.")
                    onSaved(newId)
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to regenerate product QR link.")) }
            _busy.value = false
        }
    }

    fun syncAllPublicProducts() {
        val biz = activeBusiness.value ?: return
        if (!requireRolePermission(
                BillingEngine.RolePermissions.canEditBusinessProfile(currentRole.value),
                "Only the workspace Owner can sync all public product pages."
            )
        ) return
        viewModelScope.launch {
            _busy.value = true
            repo.publicPages.bulkSyncPublicProducts(biz, products.value)
                .onSuccess { count -> emitMessage("Synced $count public product page(s).") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to sync public products.")) }
            _busy.value = false
        }
    }

    // ---- In-App Rate & Review Actions ----
    fun clearMyReviewError() {
        _myReviewError.value = null
    }

    fun submitOrUpdateReview(
        rating: Int,
        reviewText: String,
        appVersion: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (_myReviewBusy.value) return
        if (isAccountSuspended.value) {
            val msg = "Your account is suspended. Contact support to restore access."
            _myReviewError.value = msg
            emitMessage(msg)
            onComplete(false)
            return
        }
        val current = myReview.value
        if (current != null && current.isHidden) {
            val msg = "This review has been hidden by an administrator and cannot be modified."
            _myReviewError.value = msg
            emitMessage(msg)
            onComplete(false)
            return
        }
        val activeBiz = activeBusiness.value
        viewModelScope.launch {
            _myReviewBusy.value = true
            _myReviewError.value = null
            val result = reviewRepo.submitOrUpdateMyReview(
                rating = rating,
                reviewText = reviewText,
                businessId = activeBiz?.id.orEmpty(),
                businessName = activeBiz?.name.orEmpty(),
                appVersion = appVersion,
                existing = current
            )
            result
                .onSuccess {
                    emitMessage(
                        if (current == null) "Thank you! Your review has been submitted."
                        else "Your review has been updated."
                    )
                    if (_isPlatformAdmin.value) refreshAdminReviews(reset = true)
                    onComplete(true)
                }
                .onFailure { err ->
                    val msg = err.userFriendlyMessage(
                        fallback = "Could not save your review. Please try again.",
                        permissionDeniedMessage = "You do not have permission to modify this review."
                    )
                    _myReviewError.value = msg
                    emitMessage(msg)
                    onComplete(false)
                }
            _myReviewBusy.value = false
        }
    }

    fun deleteMyReview(onComplete: (Boolean) -> Unit = {}) {
        if (_myReviewBusy.value) return
        val current = myReview.value ?: return
        if (current.isHidden) {
            val msg = "This review has been hidden by an administrator and cannot be deleted."
            _myReviewError.value = msg
            emitMessage(msg)
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _myReviewBusy.value = true
            _myReviewError.value = null
            reviewRepo.deleteMyReview()
                .onSuccess {
                    emitMessage("Your review has been deleted.")
                    if (_isPlatformAdmin.value) refreshAdminReviews(reset = true)
                    onComplete(true)
                }
                .onFailure { err ->
                    val msg = err.userFriendlyMessage(
                        fallback = "Could not delete your review. Please try again.",
                        permissionDeniedMessage = "You do not have permission to delete this review."
                    )
                    _myReviewError.value = msg
                    emitMessage(msg)
                    onComplete(false)
                }
            _myReviewBusy.value = false
        }
    }

    // ---- Super Admin Review Moderation (Paginated) ----
    fun setAdminReviewsFilter(filter: String) {
        val normalized = filter.trim().uppercase()
        if (_adminReviewsFilter.value == normalized && _adminReviews.value.isNotEmpty()) return
        _adminReviewsFilter.value = normalized
        refreshAdminReviews(reset = true)
    }

    fun refreshAdminReviews(reset: Boolean = true) {
        if (!_isPlatformAdmin.value) return
        if (_adminReviewsLoading.value) return
        if (!reset && !_adminReviewsHasMore.value) return

        viewModelScope.launch {
            _adminReviewsLoading.value = true
            _adminReviewsError.value = null
            if (reset) {
                adminReviewsCursor = null
                launch {
                    reviewRepo.fetchAdminReviewStats()
                        .onSuccess { stats -> _adminReviewStats.value = stats }
                        .onFailure { err ->
                            Log.w("AppViewModel/ReviewStats", "Stats error: ${err.message}")
                        }
                }
            }
            val filter = _adminReviewsFilter.value
            reviewRepo.loadReviewsPage(
                statusFilter = filter,
                pageSize = REVIEWS_PAGE_SIZE,
                cursor = if (reset) null else adminReviewsCursor
            ).onSuccess { page ->
                adminReviewsCursor = page.cursor
                _adminReviewsHasMore.value = page.hasMore
                _adminReviews.value = if (reset) page.items else {
                    val existingIds = _adminReviews.value.map { it.userId }.toSet()
                    _adminReviews.value + page.items.filterNot { it.userId in existingIds }
                }
            }.onFailure { err ->
                val rawMsg = err.message.orEmpty()
                val msg = if (rawMsg.contains("index", ignoreCase = true) ||
                    rawMsg.contains("FAILED_PRECONDITION", ignoreCase = true)
                ) {
                    "Firestore index required for status-filtered pagination on appReviews (status ASC, updatedAt DESC). Deploy firestore.indexes.json or switch filter to ALL."
                } else {
                    err.userFriendlyMessage(
                        fallback = "Failed to load user reviews.",
                        permissionDeniedMessage = "Super Admin authorization is required to view user reviews."
                    )
                }
                _adminReviewsError.value = msg
                emitMessage(msg)
            }
            _adminReviewsLoading.value = false
        }
    }

    fun adminModerateReview(targetUserId: String, newStatus: ReviewStatus) {
        if (!_isPlatformAdmin.value || _adminReviewActionBusy.value) return
        viewModelScope.launch {
            _adminReviewActionBusy.value = true
            reviewRepo.moderateReview(targetUserId, newStatus)
                .onSuccess {
                    emitMessage("Review marked as ${newStatus.displayLabel}.")
                    _adminReviews.value = _adminReviews.value.map { r ->
                        if (r.userId == targetUserId) r.copy(status = newStatus.raw) else r
                    }
                    reviewRepo.fetchAdminReviewStats()
                        .onSuccess { _adminReviewStats.value = it }
                }
                .onFailure { err ->
                    emitMessage(
                        err.userFriendlyMessage(
                            fallback = "Failed to update review status.",
                            permissionDeniedMessage = "Super Admin authorization is required to moderate reviews."
                        )
                    )
                }
            _adminReviewActionBusy.value = false
        }
    }

    fun adminDeleteReview(targetUserId: String) {
        if (!_isPlatformAdmin.value || _adminReviewActionBusy.value) return
        viewModelScope.launch {
            _adminReviewActionBusy.value = true
            reviewRepo.adminDeleteReview(targetUserId)
                .onSuccess {
                    emitMessage("Review deleted.")
                    _adminReviews.value = _adminReviews.value.filterNot { it.userId == targetUserId }
                    reviewRepo.fetchAdminReviewStats()
                        .onSuccess { _adminReviewStats.value = it }
                }
                .onFailure { err ->
                    emitMessage(
                        err.userFriendlyMessage(
                            fallback = "Failed to delete review.",
                            permissionDeniedMessage = "Super Admin authorization is required to delete reviews."
                        )
                    )
                }
            _adminReviewActionBusy.value = false
        }
    }
}

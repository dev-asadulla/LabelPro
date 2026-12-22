package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LabelPrintItem
import com.example.core.userFriendlyMessage
import com.example.data.model.AdminAuthStatus
import com.example.data.model.AuditLog
import com.example.data.model.BillingRecord
import com.example.data.model.Business
import com.example.data.model.BusinessMember
import com.example.data.model.InventoryTransaction
import com.example.data.model.LabelTemplate
import com.example.data.model.PlatformAdminInvite
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.Product
import com.example.data.model.StockTxType
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UsageCounter
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.data.repository.AdminRepository
import com.example.data.repository.LabelProRepository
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
    PRODUCTS,
    LABEL_STUDIO,
    BARCODE_QR,
    HISTORY,
    INVENTORY,
    TEAM,
    SUBSCRIPTION,
    SETTINGS,
    SUPER_ADMIN
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(
    private val repo: LabelProRepository,
    private val adminRepo: AdminRepository,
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

    private val _adminBackendNotice = MutableStateFlow<String?>(null)
    val adminBackendNotice: StateFlow<String?> = _adminBackendNotice.asStateFlow()

    private val _adminLiveAdmins = MutableStateFlow<List<PlatformAdminRecord>>(emptyList())
    private val _adminLiveInvites = MutableStateFlow<List<PlatformAdminInvite>>(emptyList())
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

    val adminInvites: StateFlow<List<PlatformAdminInvite>> = combine(
        isPlatformAdmin.flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else safeFlow(adminRepo.observePlatformAdminInvites(), emptyList(), "PlatformAdminInvites")
        },
        _adminLiveInvites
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
                _adminLiveInvites.value = emptyList()
                _adminLiveLogs.value = emptyList()
                if (_selectedDestination.value == AppDestination.SUPER_ADMIN) {
                    _selectedDestination.value = AppDestination.DASHBOARD
                }
            }
            if (showToast) emitMessage(status.detail)
        }
    }

    fun refreshAdminOverview() {
        if (!_isPlatformAdmin.value) return
        viewModelScope.launch {
            adminRepo.fetchAdminOverviewViaBackend()
                .onSuccess { payload ->
                    _adminLiveAdmins.value = payload.admins
                    _adminLiveInvites.value = payload.invites
                    _adminLiveLogs.value = payload.adminLogs
                    _adminBackendNotice.value = null
                }
                .onFailure { err ->
                    _adminBackendNotice.value = err.message
                }
        }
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

    fun updateBusiness(business: Business) {
        viewModelScope.launch {
            _busy.value = true
            repo.updateBusinessSettings(business)
                .onSuccess {
                    _language.value = business.language
                    emitMessage("Business settings saved.")
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save settings.")) }
            _busy.value = false
        }
    }

    fun saveProduct(product: Product, onSaved: () -> Unit = {}) {
        val biz = activeBusiness.value ?: return
        viewModelScope.launch {
            _busy.value = true
            repo.saveProduct(biz, product)
                .onSuccess {
                    emitMessage(if (product.id.isBlank()) "Product created." else "Product updated.")
                    onSaved()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save product.")) }
            _busy.value = false
        }
    }

    fun importProducts(list: List<Product>, skippedCount: Int = 0) {
        val biz = activeBusiness.value ?: return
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
        viewModelScope.launch {
            repo.deleteProduct(biz.id, productId)
                .onSuccess { emitMessage("Product removed.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to delete product.")) }
        }
    }

    fun adjustStock(product: Product, type: StockTxType, quantity: Long, note: String) {
        val biz = activeBusiness.value ?: return
        viewModelScope.launch {
            _busy.value = true
            repo.adjustStock(biz, product, type, quantity, note)
                .onSuccess { next -> emitMessage("Stock updated to $next ${product.unit}.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to adjust stock.")) }
            _busy.value = false
        }
    }

    fun saveTemplate(template: LabelTemplate) {
        val biz = activeBusiness.value ?: return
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
        viewModelScope.launch {
            repo.incrementUsage(biz, barcodeDelta = barcodeDelta, qrDelta = qrDelta)
        }
    }

    fun inviteStaff(email: String, displayName: String, role: String) {
        val biz = activeBusiness.value ?: return
        viewModelScope.launch {
            _busy.value = true
            repo.inviteStaffMember(biz, email, displayName, role)
                .onSuccess { emitMessage("Invitation saved for $email.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to invite staff.")) }
            _busy.value = false
        }
    }

    fun updateMemberRole(memberId: String, role: String, status: String) {
        val biz = activeBusiness.value ?: return
        viewModelScope.launch {
            repo.updateMemberRoleOrStatus(biz.id, memberId, role, status)
                .onSuccess { emitMessage("Member updated.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to update member.")) }
        }
    }

    // Super Admin actions
    fun adminSetBusinessStatus(bizId: String, status: String) {
        viewModelScope.launch {
            adminRepo.setBusinessStatus(bizId, status)
                .onSuccess { emitMessage("Business status updated to $status.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Admin update failed.")) }
        }
    }

    fun adminAssignPlan(biz: Business, planCode: String, status: String, billingCycle: String, note: String) {
        viewModelScope.launch {
            adminRepo.assignPlanToBusiness(biz, planCode, status, billingCycle, note)
                .onSuccess { emitMessage("Assigned $planCode ($status) to ${biz.name}.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Plan assignment failed.")) }
        }
    }

    fun adminSavePlan(plan: SubscriptionPlan) {
        viewModelScope.launch {
            adminRepo.upsertPlan(plan)
                .onSuccess { emitMessage("Saved plan ${plan.name}.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to save plan.")) }
        }
    }

    fun adminSetUserStatus(userId: String, status: String) {
        viewModelScope.launch {
            adminRepo.setUserAccountStatus(userId, status)
                .onSuccess { emitMessage("User account set to $status.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Failed to update user.")) }
        }
    }

    fun adminInviteSuperAdmin(email: String, note: String) {
        viewModelScope.launch {
            _busy.value = true
            adminRepo.invitePlatformAdmin(email, note)
                .onSuccess { res ->
                    val statusMsg = when {
                        res.accountExists && res.emailVerified -> "Account found & verified — ready to grant access."
                        res.accountExists -> "Account found, email NOT verified yet."
                        else -> "No Firebase account yet. Ask them to sign in first."
                    }
                    emitMessage("Invited ${res.email}. $statusMsg")
                    refreshAdminOverview()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not send admin invitation.")) }
            _busy.value = false
        }
    }

    fun adminGrantSuperAdminByEmail(email: String) {
        viewModelScope.launch {
            _busy.value = true
            adminRepo.grantPlatformAdmin(email, confirmed = true)
                .onSuccess {
                    emitMessage("Granted Super Admin claim & active access to $email.")
                    refreshAdminOverview()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not grant Super Admin access.")) }
            _busy.value = false
        }
    }

    fun adminRevokeSuperAdmin(userId: String, email: String) {
        viewModelScope.launch {
            _busy.value = true
            adminRepo.revokePlatformAdmin(userId, confirmed = true)
                .onSuccess {
                    emitMessage("Revoked Super Admin access & refresh tokens for $email.")
                    refreshAdminOverview()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not revoke Super Admin.")) }
            _busy.value = false
        }
    }

    fun adminCancelAdminInvite(inviteId: String, email: String) {
        viewModelScope.launch {
            adminRepo.cancelAdminInvite(inviteId)
                .onSuccess {
                    emitMessage("Cancelled invitation for $email.")
                    refreshAdminOverview()
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not cancel invitation.")) }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.stringsFor
import com.example.ui.components.WorkspaceSwitcherChip
import com.example.ui.components.WorkspaceSwitcherSheet
import com.example.ui.state.AppDestination
import com.example.ui.state.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(
    viewModel: AppViewModel,
    onSignOut: () -> Unit
) {
    val initialized by viewModel.initialized.collectAsStateWithLifecycle()
    val businesses by viewModel.businesses.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val showSetupWizard by viewModel.showSetupWizard.collectAsStateWithLifecycle()
    val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()
    val submittingInvoice by viewModel.submittingInvoice.collectAsStateWithLifecycle()
    val isPlatformAdmin by viewModel.isPlatformAdmin.collectAsStateWithLifecycle()
    val currentRole by viewModel.currentRole.collectAsStateWithLifecycle()
    val isAccountSuspended by viewModel.isAccountSuspended.collectAsStateWithLifecycle()
    val isBusinessSuspended by viewModel.isBusinessSuspended.collectAsStateWithLifecycle()

    val products by viewModel.products.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val invoiceTemplates by viewModel.invoiceTemplates.collectAsStateWithLifecycle()
    val billingRecords by viewModel.billingRecords.collectAsStateWithLifecycle()
    val inventoryTx by viewModel.inventoryTransactions.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val dynamicQrs by viewModel.dynamicQrs.collectAsStateWithLifecycle()
    val usageCounter by viewModel.usageCounter.collectAsStateWithLifecycle()
    val subscription by viewModel.subscription.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val focusedProductId by viewModel.focusedProductId.collectAsStateWithLifecycle()
    val bulkPreselectedQuantities by viewModel.bulkPreselectedQuantities.collectAsStateWithLifecycle()

    val adminBusinesses by viewModel.adminBusinesses.collectAsStateWithLifecycle()
    val adminSubs by viewModel.adminSubscriptions.collectAsStateWithLifecycle()
    val adminUsers by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminLogs by viewModel.adminAuditLogs.collectAsStateWithLifecycle()
    val adminSecurityLogs by viewModel.adminSecurityLogs.collectAsStateWithLifecycle()
    val adminPlatformAdmins by viewModel.adminPlatformAdmins.collectAsStateWithLifecycle()
    val adminAuthStatus by viewModel.adminAuthStatus.collectAsStateWithLifecycle()
    val userNotifications by viewModel.userNotifications.collectAsStateWithLifecycle()
    val myReview by viewModel.myReview.collectAsStateWithLifecycle()
    val myReviewBusy by viewModel.myReviewBusy.collectAsStateWithLifecycle()
    val myReviewError by viewModel.myReviewError.collectAsStateWithLifecycle()
    val adminReviews by viewModel.adminReviews.collectAsStateWithLifecycle()
    val adminReviewStats by viewModel.adminReviewStats.collectAsStateWithLifecycle()
    val adminReviewsFilter by viewModel.adminReviewsFilter.collectAsStateWithLifecycle()
    val adminReviewsLoading by viewModel.adminReviewsLoading.collectAsStateWithLifecycle()
    val adminReviewsHasMore by viewModel.adminReviewsHasMore.collectAsStateWithLifecycle()
    val adminReviewsError by viewModel.adminReviewsError.collectAsStateWithLifecycle()
    val adminReviewActionBusy by viewModel.adminReviewActionBusy.collectAsStateWithLifecycle()

    val strings = stringsFor(language)
    val snackbarHostState = remember { SnackbarHostState() }
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (!initialized) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (isAccountSuspended && !isPlatformAdmin) {
        SuspendedAccountScreen(
            email = viewModel.currentUserEmail,
            onSignOut = onSignOut
        )
        return
    }

    if (businesses.isEmpty() || showSetupWizard || activeBusiness == null) {
        BusinessSetupWizard(
            userEmail = viewModel.currentUserEmail,
            userDisplayName = viewModel.currentUserDisplayName,
            isPlatformAdmin = isPlatformAdmin,
            isBusy = isBusy,
            canCancel = businesses.isNotEmpty(),
            onCancel = { viewModel.openSetupWizard(false) },
            onComplete = { biz -> viewModel.createBusiness(biz) }
        )
        return
    }

    if (destination != AppDestination.DASHBOARD) {
        BackHandler {
            val backTarget = when (destination) {
                AppDestination.INVOICE_CUSTOMIZER -> AppDestination.BILLING
                AppDestination.PUBLIC_PROFILE_SETTINGS -> AppDestination.SETTINGS
                else -> AppDestination.DASHBOARD
            }
            viewModel.navigateTo(backTarget)
        }
    }

    val business = activeBusiness!!
    val activePlan = plans.firstOrNull { it.planCode == (subscription?.planId ?: business.planId) }

    val primaryNavItems = listOf(
        Triple(AppDestination.DASHBOARD, strings.navDashboard, Icons.Default.Dashboard),
        Triple(AppDestination.BILLING, strings.navBilling, Icons.Default.PointOfSale),
        Triple(AppDestination.PRODUCTS, strings.navProducts, Icons.Default.Inventory2),
        Triple(AppDestination.LABEL_STUDIO, strings.navLabelStudio, Icons.Default.Style),
    )

    val allNavItems = buildList {
        addAll(primaryNavItems)
        add(Triple(AppDestination.BARCODE_QR, strings.navBarcodeQr, Icons.Default.QrCode2))
        add(Triple(AppDestination.CUSTOMERS, strings.navCustomers, Icons.Default.People))
        add(Triple(AppDestination.ANALYTICS, strings.navAnalytics, Icons.Default.Analytics))
        add(Triple(AppDestination.INVENTORY, strings.navInventory, Icons.Default.Warehouse))
        add(Triple(AppDestination.HISTORY, strings.navHistory, Icons.Default.History))
        add(Triple(AppDestination.TEAM, strings.navTeam, Icons.Default.Group))
        add(Triple(AppDestination.SUBSCRIPTION, strings.navSubscription, Icons.Default.CreditCard))
        add(Triple(AppDestination.SETTINGS, strings.navSettings, Icons.Default.Settings))
        add(Triple(AppDestination.RATE_REVIEW, strings.navRateReview, Icons.Default.RateReview))
        if (isPlatformAdmin) add(Triple(AppDestination.SUPER_ADMIN, strings.navSuperAdmin, Icons.Default.Shield))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        WorkspaceSwitcherChip(
                            business = business,
                            onClick = { showWorkspaceSheet = true }
                        )
                    },
                    actions = {
                        IconButton(onClick = { viewModel.toggleLanguage() }) {
                            Icon(Icons.Default.Language, contentDescription = "Toggle English or Bangla")
                        }
                        IconButton(onClick = { viewModel.toggleDarkTheme() }) {
                            Icon(
                                if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar {
                        primaryNavItems.forEach { (dest, label, icon) ->
                            NavigationBarItem(
                                selected = destination == dest,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                        NavigationBarItem(
                            selected = destination !in primaryNavItems.map { it.first },
                            onClick = { showMoreSheet = true },
                            icon = { Icon(Icons.Default.Menu, contentDescription = strings.navMore) },
                            label = { Text(strings.navMore, maxLines = 1) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        allNavItems.forEach { (dest, label, icon) ->
                            NavigationRailItem(
                                selected = destination == dest,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (isBusinessSuspended && destination != AppDestination.SUPER_ADMIN) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = "Workspace suspended",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    "Workspace suspended (read-only). Changes are blocked until restored by an administrator.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (destination) {
                        AppDestination.DASHBOARD -> DashboardScreen(
                            business = business,
                            products = products,
                            billingRecords = billingRecords,
                            invoices = invoices,
                            usageCounter = usageCounter,
                            subscription = subscription,
                            activePlan = activePlan,
                            isPlatformAdmin = isPlatformAdmin,
                            strings = strings,
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                        AppDestination.BILLING -> BillingScreen(
                            business = business,
                            products = products,
                            customers = customers,
                            invoices = invoices,
                            invoiceTemplates = invoiceTemplates,
                            currentRole = currentRole,
                            isSubmitting = submittingInvoice,
                            strings = strings,
                            currentUserId = viewModel.currentUserId,
                            onSaveDraft = viewModel::saveDraftInvoice,
                            onCompleteInvoice = viewModel::completeInvoice,
                            onDeleteDraft = viewModel::deleteDraftInvoice,
                            onRecordPayment = viewModel::recordInvoicePayment,
                            onCancelInvoice = viewModel::cancelInvoice,
                            onOpenInvoiceCustomizer = { viewModel.navigateTo(AppDestination.INVOICE_CUSTOMIZER) },
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.PRODUCTS -> ProductsScreen(
                            business = business,
                            products = products,
                            currentRole = currentRole,
                            onSaveProduct = viewModel::saveProduct,
                            onDeleteProduct = viewModel::deleteProduct,
                            onImportProducts = viewModel::importProducts,
                            onOpenLabelStudio = { p -> viewModel.navigateTo(AppDestination.LABEL_STUDIO, p.id) }
                        )
                        AppDestination.LABEL_STUDIO -> LabelStudioScreen(
                            business = business,
                            products = products,
                            savedTemplates = templates,
                            focusedProductId = focusedProductId,
                            bulkPreselectedQuantities = bulkPreselectedQuantities,
                            onClearBulkPreselection = viewModel::clearBulkPreselection,
                            onSaveTemplate = viewModel::saveTemplate,
                            onBatchGenerated = viewModel::recordBillingBatch,
                            onBulkBatchGenerated = viewModel::recordBulkBillingBatch,
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.BARCODE_QR -> BarcodeQrScreen(
                            business = business,
                            products = products,
                            dynamicQrs = dynamicQrs,
                            onSaveDynamicQr = viewModel::saveDynamicQr,
                            onDeleteDynamicQr = viewModel::deleteDynamicQr,
                            onRecordDynamicQrScan = viewModel::recordDynamicQrScan,
                            onTrackGeneration = viewModel::trackCodeGeneration,
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.CUSTOMERS -> CustomersScreen(
                            business = business,
                            customers = customers,
                            invoices = invoices,
                            currentRole = currentRole,
                            onSaveCustomer = viewModel::saveCustomer,
                            onDeleteCustomer = viewModel::deleteCustomer
                        )
                        AppDestination.ANALYTICS -> AnalyticsScreen(
                            business = business,
                            invoices = invoices,
                            products = products
                        )
                        AppDestination.HISTORY -> HistoryScreen(
                            business = business,
                            records = billingRecords,
                            products = products,
                            onDuplicateBatch = viewModel::duplicateBatchToBulk,
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.INVENTORY -> InventoryScreen(
                            business = business,
                            products = products,
                            transactions = inventoryTx,
                            suppliers = suppliers,
                            purchases = purchases,
                            currentRole = currentRole,
                            onAdjustStock = viewModel::adjustStock,
                            onSaveSupplier = viewModel::saveSupplier,
                            onDeleteSupplier = viewModel::deleteSupplier,
                            onRecordPurchase = viewModel::recordPurchase
                        )
                        AppDestination.TEAM -> TeamScreen(
                            business = business,
                            members = members,
                            staffLimit = activePlan?.staffLimit ?: 1L,
                            currentRole = currentRole,
                            onInvite = viewModel::inviteStaff,
                            onUpdateRole = viewModel::updateMemberRole,
                            onSyncLegacyRoles = viewModel::syncLegacyMemberRoles
                        )
                        AppDestination.SUBSCRIPTION -> SubscriptionScreen(
                            business = business,
                            subscription = subscription,
                            plans = plans,
                            usageCounter = usageCounter,
                            productCount = products.size,
                            staffCount = members.size,
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.SETTINGS -> BusinessSettingsScreen(
                            business = business,
                            darkTheme = darkTheme,
                            currentRole = currentRole,
                            adminAuthStatus = adminAuthStatus,
                            unreadNotifications = userNotifications.filter { !it.read },
                            onRefreshAdminClaims = { viewModel.refreshAdminClaims(forceRefresh = true, showToast = true) },
                            onMarkNotificationRead = viewModel::markNotificationRead,
                            onToggleTheme = viewModel::toggleDarkTheme,
                            onSave = viewModel::updateBusiness,
                            onOpenPublicProfileSettings = { viewModel.navigateTo(AppDestination.PUBLIC_PROFILE_SETTINGS) },
                            onOpenInvoiceCustomizer = { viewModel.navigateTo(AppDestination.INVOICE_CUSTOMIZER) },
                            onMessage = viewModel::emitMessage,
                            onSignOut = onSignOut
                        )
                        AppDestination.INVOICE_CUSTOMIZER -> InvoiceCustomizerScreen(
                            business = business,
                            invoices = invoices,
                            savedTemplates = invoiceTemplates,
                            currentRole = currentRole,
                            onBack = { viewModel.navigateTo(AppDestination.BILLING) },
                            onSaveTemplate = viewModel::saveInvoiceTemplate,
                            onDuplicateTemplate = viewModel::duplicateInvoiceTemplate,
                            onSetDefaultTemplate = viewModel::setDefaultInvoiceTemplate,
                            onDeleteTemplate = viewModel::deleteInvoiceTemplate,
                            onOpenPublicProfileSettings = { viewModel.navigateTo(AppDestination.PUBLIC_PROFILE_SETTINGS) },
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.PUBLIC_PROFILE_SETTINGS -> PublicProfileSettingsScreen(
                            business = business,
                            products = products,
                            currentRole = currentRole,
                            isBusy = isBusy,
                            onBack = { viewModel.navigateTo(AppDestination.SETTINGS) },
                            onSave = { updated, regen, onSaved ->
                                viewModel.savePublicBusinessSettings(updated, regen, syncProductsAfter = true, onSaved = onSaved)
                            },
                            onSyncAllProducts = viewModel::syncAllPublicProducts,
                            onMessage = viewModel::emitMessage
                        )
                        AppDestination.RATE_REVIEW -> RateReviewScreen(
                            strings = strings,
                            existingReview = myReview,
                            isBusy = myReviewBusy,
                            errorMessage = myReviewError,
                            onClearError = viewModel::clearMyReviewError,
                            onSubmitOrUpdate = viewModel::submitOrUpdateReview,
                            onDelete = viewModel::deleteMyReview
                        )
                        AppDestination.SUPER_ADMIN -> SuperAdminScreen(
                            currentUserUid = viewModel.currentUserId,
                            authStatus = adminAuthStatus,
                            allBusinesses = adminBusinesses,
                            allSubscriptions = adminSubs,
                            allUsers = adminUsers,
                            platformAdmins = adminPlatformAdmins,
                            plans = plans,
                            auditLogs = adminLogs,
                            adminSecurityLogs = adminSecurityLogs,
                            adminReviews = adminReviews,
                            adminReviewStats = adminReviewStats,
                            adminReviewsFilter = adminReviewsFilter,
                            adminReviewsLoading = adminReviewsLoading,
                            adminReviewsHasMore = adminReviewsHasMore,
                            adminReviewsError = adminReviewsError,
                            adminReviewActionBusy = adminReviewActionBusy,
                            onSetBusinessStatus = viewModel::adminSetBusinessStatus,
                            onAssignPlan = viewModel::adminAssignPlan,
                            onSavePlan = viewModel::adminSavePlan,
                            onSetUserStatus = viewModel::adminSetUserStatus,
                            onRefreshClaims = { viewModel.refreshAdminClaims(forceRefresh = true, showToast = true) },
                            onRefreshOverview = { viewModel.refreshAdminOverview() },
                            onGrantAdmin = viewModel::adminGrantSuperAdmin,
                            onRevokeAdmin = viewModel::adminRevokeSuperAdmin,
                            onFilterReviews = viewModel::setAdminReviewsFilter,
                            onRefreshReviews = { viewModel.refreshAdminReviews(reset = true) },
                            onLoadMoreReviews = { viewModel.refreshAdminReviews(reset = false) },
                            onModerateReview = viewModel::adminModerateReview,
                            onDeleteReview = viewModel::adminDeleteReview
                        )
                    }
                    }
                }
            }
        }
    }

    if (showWorkspaceSheet) {
        WorkspaceSwitcherSheet(
            businesses = businesses,
            activeBusinessId = business.id,
            isPlatformAdmin = isPlatformAdmin,
            onSelect = viewModel::switchBusiness,
            onCreateNew = { viewModel.openSetupWizard(true) },
            onOpenSuperAdmin = { viewModel.navigateTo(AppDestination.SUPER_ADMIN) },
            onDismiss = { showWorkspaceSheet = false }
        )
    }

    if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("Workspace Modules", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.size(8.dp))
                MoreRow(strings.navBarcodeQr, Icons.Default.QrCode2) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.BARCODE_QR)
                }
                MoreRow(strings.navCustomers, Icons.Default.People) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.CUSTOMERS)
                }
                MoreRow(strings.navAnalytics, Icons.Default.Analytics) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.ANALYTICS)
                }
                MoreRow(strings.navInventory, Icons.Default.Warehouse) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.INVENTORY)
                }
                MoreRow(strings.navHistory, Icons.Default.History) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.HISTORY)
                }
                MoreRow(strings.navTeam, Icons.Default.Group) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.TEAM)
                }
                MoreRow(strings.navSubscription, Icons.Default.CreditCard) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.SUBSCRIPTION)
                }
                MoreRow(strings.navSettings, Icons.Default.Settings) {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.SETTINGS)
                }
                MoreRow(strings.navRateReview, Icons.Default.RateReview, testTag = "more_menu_rate_review") {
                    showMoreSheet = false; viewModel.navigateTo(AppDestination.RATE_REVIEW)
                }
                if (isPlatformAdmin) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    MoreRow(strings.navSuperAdmin, Icons.Default.Shield) {
                        showMoreSheet = false; viewModel.navigateTo(AppDestination.SUPER_ADMIN)
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreRow(label: String, icon: ImageVector, testTag: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SuspendedAccountScreen(
    email: String,
    onSignOut: () -> Unit
) {
    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = "Account suspended",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        "Account Suspended",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Access for $email has been suspended. Tenant data and workspace creation are disabled until a platform administrator restores your account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(onClick = onSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }
    }
}

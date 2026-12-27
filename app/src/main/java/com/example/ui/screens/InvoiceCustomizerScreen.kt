package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.core.BillingEngine
import com.example.core.InvoicePdfEngine
import com.example.core.PdfEngine
import com.example.core.QrPayloadEngine
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Invoice
import com.example.data.model.InvoiceAlign
import com.example.data.model.InvoiceFontChoice
import com.example.data.model.InvoiceLayoutPreset
import com.example.data.model.InvoiceLogoPlacement
import com.example.data.model.InvoiceNumberPlacement
import com.example.data.model.InvoicePaperSize
import com.example.data.model.InvoiceTableStyle
import com.example.data.model.InvoiceTemplate
import com.example.data.model.InvoiceTemplatePresets
import com.example.ui.components.InvoiceLivePreviewCard
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.components.parseComposeColor
import com.example.ui.theme.JetBrainsMono

private val COLOR_SWATCHES = listOf(
    "#0EA5E9", "#0284C7", "#1E3A8A", "#4F46E5", "#7C3AED",
    "#059669", "#047857", "#92400E", "#B45309", "#EA580C",
    "#DC2626", "#DB2777", "#111827", "#374151", "#64748B",
    "#CBD5E1", "#E2E8F0", "#F1F5F9", "#F8FAFC", "#ECFDF5",
    "#FFFBEB", "#FDF2F8", "#EEF2FF", "#FFFFFF"
)

@Composable
fun InvoiceCustomizerScreen(
    business: Business,
    invoices: List<Invoice>,
    savedTemplates: List<InvoiceTemplate>,
    currentRole: BusinessRole,
    onBack: () -> Unit,
    onSaveTemplate: (InvoiceTemplate, (String) -> Unit) -> Unit,
    onDuplicateTemplate: (InvoiceTemplate) -> Unit,
    onSetDefaultTemplate: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onOpenPublicProfileSettings: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val canEdit = BillingEngine.RolePermissions.canEditBusinessProfile(currentRole)

    var draft by remember(savedTemplates.firstOrNull()?.id) {
        mutableStateOf(
            savedTemplates.firstOrNull { it.isDefault }
                ?: savedTemplates.firstOrNull()
                ?: InvoiceTemplatePresets.fromPreset(
                    InvoiceLayoutPreset.MODERN_MINIMAL,
                    businessId = business.id,
                    ownerId = business.ownerId,
                    memberUids = business.memberUids
                )
        )
    }
    var activeTab by remember { mutableIntStateOf(0) }
    var colorPickerTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<InvoiceTemplate?>(null) }

    val previewInvoice = remember(invoices) {
        invoices.firstOrNull { it.status == "COMPLETED" } ?: invoices.firstOrNull()
    }

    Column {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Invoice Customizer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (canEdit) "Colors, fonts, branding, thermal & QR" else "Owner only (read-only preview)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    val sample = previewInvoice ?: Invoice(
                        invoiceNumber = "PREVIEW-001",
                        customerName = "Walk-in Customer",
                        currency = business.currency
                    )
                    val qrBmp = if (draft.includeDynamicBusinessQr) {
                        val url = QrPayloadEngine.buildPublicBusinessUrl(business.publicBaseDomain, business.publicBusinessId, business.id)
                        BarcodeEngine.renderQrBitmap(url, sizePx = 320)
                    } else null
                    val pdf = InvoicePdfEngine.generateInvoicePdf(
                        context = context,
                        business = business,
                        invoice = sample,
                        businessLogo = decodeDataUrlBitmap(business.logoDataUrl),
                        template = draft,
                        dynamicQrBitmap = qrBmp
                    )
                    PdfEngine.sharePdf(context, pdf)
                }
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = "Preview PDF")
            }
            if (canEdit) {
                Button(
                    onClick = {
                        onSaveTemplate(draft) { savedId ->
                            draft = draft.copy(id = savedId)
                        }
                    },
                    modifier = Modifier.testTag("save_invoice_template_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
        }

        // Saved Templates selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canEdit) {
                OutlinedButton(
                    onClick = {
                        draft = InvoiceTemplatePresets.fromPreset(
                            InvoiceLayoutPreset.MODERN_MINIMAL,
                            businessId = business.id,
                            ownerId = business.ownerId,
                            memberUids = business.memberUids
                        ).copy(name = "New Template ${savedTemplates.size + 1}")
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
            savedTemplates.forEach { t ->
                FilterChip(
                    selected = draft.id == t.id,
                    onClick = { draft = t },
                    leadingIcon = if (t.isDefault) {
                        { Icon(Icons.Default.Star, contentDescription = "Default", modifier = Modifier.size(14.dp)) }
                    } else null,
                    label = { Text(t.name) }
                )
            }
        }

        // Live preview card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            InvoiceLivePreviewCard(business = business, template = draft, invoice = previewInvoice)
        }

        TabRow(selectedTabIndex = activeTab) {
            Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Layout") })
            Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Colors") })
            Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Fonts") })
            Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text("Brand & QR") })
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = { if (canEdit) draft = draft.copy(name = it.take(80)) },
                            label = { Text("Template Name") },
                            singleLine = true,
                            enabled = canEdit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (canEdit && draft.id.isNotBlank()) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onSetDefaultTemplate(draft.id); draft = draft.copy(isDefault = true) }) {
                                    Icon(
                                        if (draft.isDefault) Icons.Default.Star else Icons.Outlined.StarOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (draft.isDefault) "Default" else "Set Default")
                                }
                                OutlinedButton(onClick = { onDuplicateTemplate(draft) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Duplicate")
                                }
                                IconButton(onClick = { showDeleteConfirm = draft }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete template", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    item {
                        Text("Layout Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InvoiceLayoutPreset.entries.forEach { preset ->
                                val selected = draft.layoutPreset == preset.name
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canEdit) {
                                            val styled = InvoiceTemplatePresets.fromPreset(preset, business.id, business.ownerId, business.memberUids)
                                            draft = styled.copy(
                                                id = draft.id,
                                                name = draft.name,
                                                isDefault = draft.isDefault,
                                                includeDynamicBusinessQr = draft.includeDynamicBusinessQr,
                                                termsAndConditions = draft.termsAndConditions,
                                                thankYouMessage = draft.thankYouMessage,
                                                footerCustomText = draft.footerCustomText
                                            )
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(preset.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        ChipChoiceRow(
                            title = "Paper / Receipt Size",
                            options = InvoicePaperSize.entries.map { it.name to it.displayName },
                            selected = draft.paperSize,
                            enabled = canEdit,
                            onSelect = { draft = draft.copy(paperSize = it) }
                        )
                    }
                    item {
                        ChipChoiceRow(
                            title = "Logo Placement",
                            options = InvoiceLogoPlacement.entries.map { it.name to it.displayName },
                            selected = draft.logoPlacement,
                            enabled = canEdit,
                            onSelect = { draft = draft.copy(logoPlacement = it) }
                        )
                    }
                    item {
                        ChipChoiceRow(
                            title = "Header Alignment",
                            options = InvoiceAlign.entries.map { it.name to it.displayName },
                            selected = draft.headerAlignment,
                            enabled = canEdit,
                            onSelect = { draft = draft.copy(headerAlignment = it) }
                        )
                    }
                    item {
                        ChipChoiceRow(
                            title = "Invoice Number Position",
                            options = InvoiceNumberPlacement.entries.map { it.name to it.displayName },
                            selected = draft.invoiceNumberPlacement,
                            enabled = canEdit,
                            onSelect = { draft = draft.copy(invoiceNumberPlacement = it) }
                        )
                    }
                    item {
                        ChipChoiceRow(
                            title = "Product Table Style",
                            options = InvoiceTableStyle.entries.map { it.name to it.displayName },
                            selected = draft.tableStyle,
                            enabled = canEdit,
                            onSelect = { draft = draft.copy(tableStyle = it) }
                        )
                    }
                }

                1 -> {
                    item {
                        Text("Color Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InvoiceTemplatePresets.colorPalettes.forEach { pal ->
                                Surface(
                                    modifier = Modifier.clickable(enabled = canEdit) {
                                        draft = draft.copy(
                                            primaryColorHex = pal.primary,
                                            secondaryColorHex = pal.secondary,
                                            headerBgHex = pal.headerBg,
                                            tableHeaderBgHex = pal.tableHeader,
                                            tableRowBgHex = pal.tableRow,
                                            textColorHex = pal.text,
                                            totalHighlightHex = pal.totalHighlight,
                                            borderColorHex = pal.border,
                                            footerBgHex = pal.footerBg
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(Modifier.size(16.dp).clip(CircleShape).background(parseComposeColor(pal.primary, Color.Gray)))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(parseComposeColor(pal.headerBg, Color.White)).border(0.5.dp, Color.Gray, CircleShape))
                                        Text(pal.label, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                    val colorRows = listOf(
                        Triple("primary", "Primary Color", draft.primaryColorHex),
                        Triple("secondary", "Secondary Color", draft.secondaryColorHex),
                        Triple("headerBg", "Header Background", draft.headerBgHex),
                        Triple("tableHeaderBg", "Table Header Color", draft.tableHeaderBgHex),
                        Triple("tableRowBg", "Table Row Background", draft.tableRowBgHex),
                        Triple("text", "Text Color", draft.textColorHex),
                        Triple("totalHighlight", "Total Highlight", draft.totalHighlightHex),
                        Triple("border", "Border Color", draft.borderColorHex),
                        Triple("footerBg", "Footer Background", draft.footerBgHex)
                    )
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            colorRows.forEach { (key, label, value) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(parseComposeColor(value, Color.Gray))
                                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                            .clickable(enabled = canEdit) { colorPickerTarget = key to value }
                                    )
                                    OutlinedTextField(
                                        value = value,
                                        onValueChange = { raw ->
                                            if (canEdit) {
                                                val v = raw.trim().uppercase().take(7)
                                                draft = applyColorField(draft, key, v)
                                            }
                                        },
                                        label = { Text(label) },
                                        singleLine = true,
                                        enabled = canEdit,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        Text(
                            "Bangla text automatically uses Noto Sans Bengali in both preview and exported PDFs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = draft.invoiceTitleText,
                            onValueChange = { if (canEdit) draft = draft.copy(invoiceTitleText = it.take(40)) },
                            label = { Text("Invoice Title Text (e.g. INVOICE / ক্যাশ মেমো)") },
                            singleLine = true,
                            enabled = canEdit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        ChipChoiceRow("Invoice Title Font", InvoiceFontChoice.entries.map { it.name to it.displayName }, draft.titleFont, canEdit) {
                            draft = draft.copy(titleFont = it)
                        }
                    }
                    item {
                        ChipChoiceRow("Business Name Font", InvoiceFontChoice.entries.map { it.name to it.displayName }, draft.businessNameFont, canEdit) {
                            draft = draft.copy(businessNameFont = it)
                        }
                    }
                    item {
                        ChipChoiceRow("Body Font", InvoiceFontChoice.entries.map { it.name to it.displayName }, draft.bodyFont, canEdit) {
                            draft = draft.copy(bodyFont = it)
                        }
                    }
                    item {
                        ChipChoiceRow("Product Table Font", InvoiceFontChoice.entries.map { it.name to it.displayName }, draft.tableFont, canEdit) {
                            draft = draft.copy(tableFont = it)
                        }
                    }
                    item {
                        ChipChoiceRow("Total Highlight Font", InvoiceFontChoice.entries.map { it.name to it.displayName }, draft.totalFont, canEdit) {
                            draft = draft.copy(totalFont = it)
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ToggleRow("Bold Invoice Title", draft.titleBold, canEdit) { draft = draft.copy(titleBold = it) }
                            ToggleRow("Bold Business Name", draft.businessNameBold, canEdit) { draft = draft.copy(businessNameBold = it) }
                            ToggleRow("Bold Table Header", draft.tableHeaderBold, canEdit) { draft = draft.copy(tableHeaderBold = it) }
                            ToggleRow("Bold Grand Total", draft.totalBold, canEdit) { draft = draft.copy(totalBold = it) }
                            Text("Logo Size (${draft.logoSizePt.toInt()} pt)", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = draft.logoSizePt,
                                onValueChange = { if (canEdit) draft = draft.copy(logoSizePt = it) },
                                valueRange = 24f..68f,
                                enabled = canEdit
                            )
                        }
                    }
                }

                3 -> {
                    item {
                        Text("Visible Business Details on Invoice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Column {
                            ToggleRow("Logo", draft.showLogo, canEdit) { draft = draft.copy(showLogo = it) }
                            ToggleRow("Business Name", draft.showBusinessName, canEdit) { draft = draft.copy(showBusinessName = it) }
                            ToggleRow("Tagline", draft.showTagline, canEdit) { draft = draft.copy(showTagline = it) }
                            ToggleRow("Address", draft.showAddress, canEdit) { draft = draft.copy(showAddress = it) }
                            ToggleRow("Phone", draft.showPhone, canEdit) { draft = draft.copy(showPhone = it) }
                            ToggleRow("WhatsApp", draft.showWhatsapp, canEdit) { draft = draft.copy(showWhatsapp = it) }
                            ToggleRow("Email", draft.showEmail, canEdit) { draft = draft.copy(showEmail = it) }
                            ToggleRow("Website", draft.showWebsite, canEdit) { draft = draft.copy(showWebsite = it) }
                            ToggleRow("Facebook Link", draft.showFacebook, canEdit) { draft = draft.copy(showFacebook = it) }
                            ToggleRow("Instagram Link", draft.showInstagram, canEdit) { draft = draft.copy(showInstagram = it) }
                            ToggleRow("YouTube Link", draft.showYoutube, canEdit) { draft = draft.copy(showYoutube = it) }
                            ToggleRow("TikTok Link", draft.showTiktok, canEdit) { draft = draft.copy(showTiktok = it) }
                            ToggleRow("Google Maps", draft.showMaps, canEdit) { draft = draft.copy(showMaps = it) }
                            ToggleRow("VAT / Tax ID", draft.showTaxId, canEdit) { draft = draft.copy(showTaxId = it) }
                        }
                    }
                    item {
                        HorizontalDivider()
                        Text("Invoice Sections", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Column {
                            ToggleRow("Customer Details Box", draft.showCustomerSection, canEdit) { draft = draft.copy(showCustomerSection = it) }
                            ToggleRow("Payment Info", draft.showPaymentInfo, canEdit) { draft = draft.copy(showPaymentInfo = it) }
                            ToggleRow("Show Product SKU", draft.showItemSku, canEdit) { draft = draft.copy(showItemSku = it) }
                            ToggleRow("Show Item Discount Column", draft.showItemDiscount, canEdit) { draft = draft.copy(showItemDiscount = it) }
                            ToggleRow("Show Notes", draft.showNotes, canEdit) { draft = draft.copy(showNotes = it) }
                            ToggleRow("Show Footer", draft.showFooter, canEdit) { draft = draft.copy(showFooter = it) }
                        }
                    }
                    item {
                        ChipChoiceRow("Footer Alignment", InvoiceAlign.entries.map { it.name to it.displayName }, draft.footerAlignment, canEdit) {
                            draft = draft.copy(footerAlignment = it)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.thankYouMessage,
                            onValueChange = { if (canEdit) draft = draft.copy(thankYouMessage = it.take(200)) },
                            label = { Text("Thank-you Message") },
                            enabled = canEdit,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.termsAndConditions,
                            onValueChange = { if (canEdit) draft = draft.copy(termsAndConditions = it.take(800)) },
                            label = { Text("Terms & Conditions") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = canEdit,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.footerCustomText,
                            onValueChange = { if (canEdit) draft = draft.copy(footerCustomText = it.take(240)) },
                            label = { Text("Custom Footer Text") },
                            enabled = canEdit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        HorizontalDivider()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToggleRow(
                                    "Embed Dynamic Business QR on Invoice",
                                    draft.includeDynamicBusinessQr,
                                    canEdit
                                ) { draft = draft.copy(includeDynamicBusinessQr = it) }
                                Text(
                                    if (business.publicProfileEnabled && business.publicBaseDomain.isNotBlank())
                                        "Links to: ${QrPayloadEngine.buildPublicBusinessUrl(business.publicBaseDomain, business.publicBusinessId, business.id)}"
                                    else
                                        "Enable Public Profile & set your HTTPS domain in Settings → Public Profile & QR Pages for browser-openable QR codes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (draft.includeDynamicBusinessQr) {
                                    OutlinedTextField(
                                        value = draft.qrCaption,
                                        onValueChange = { if (canEdit) draft = draft.copy(qrCaption = it.take(80)) },
                                        label = { Text("QR Caption") },
                                        singleLine = true,
                                        enabled = canEdit,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text("QR Size (${draft.qrSizePt.toInt()} pt)", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = draft.qrSizePt,
                                        onValueChange = { if (canEdit) draft = draft.copy(qrSizePt = it) },
                                        valueRange = 44f..86f,
                                        enabled = canEdit
                                    )
                                    TextButton(onClick = onOpenPublicProfileSettings) {
                                        Text("Configure Public Business Profile & QR")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    colorPickerTarget?.let { (fieldKey, currentHex) ->
        AlertDialog(
            onDismissRequest = { colorPickerTarget = null },
            title = { Text("Choose Color") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    COLOR_SWATCHES.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(parseComposeColor(hex, Color.Gray))
                                        .border(
                                            if (hex.equals(currentHex, ignoreCase = true)) 2.5.dp else 1.dp,
                                            if (hex.equals(currentHex, ignoreCase = true)) MaterialTheme.colorScheme.primary else Color.Gray,
                                            CircleShape
                                        )
                                        .clickable {
                                            draft = applyColorField(draft, fieldKey, hex)
                                            colorPickerTarget = null
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { colorPickerTarget = null }) { Text("Close") } }
        )
    }

    showDeleteConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("Existing invoices are not affected, but this template will be removed.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteTemplate(target.id)
                    showDeleteConfirm = null
                    draft = InvoiceTemplatePresets.fromPreset(InvoiceLayoutPreset.MODERN_MINIMAL, business.id, business.ownerId, business.memberUids)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = null }) { Text("Cancel") } }
        )
    }
}

private fun applyColorField(t: InvoiceTemplate, key: String, hex: String): InvoiceTemplate = when (key) {
    "primary" -> t.copy(primaryColorHex = hex)
    "secondary" -> t.copy(secondaryColorHex = hex)
    "headerBg" -> t.copy(headerBgHex = hex)
    "tableHeaderBg" -> t.copy(tableHeaderBgHex = hex)
    "tableRowBg" -> t.copy(tableRowBgHex = hex)
    "text" -> t.copy(textColorHex = hex)
    "totalHighlight" -> t.copy(totalHighlightHex = hex)
    "border" -> t.copy(borderColorHex = hex)
    "footerBg" -> t.copy(footerBgHex = hex)
    else -> t
}

@Composable
private fun ChipChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (key, label) ->
                FilterChip(
                    selected = selected == key,
                    onClick = { if (enabled) onSelect(key) },
                    enabled = enabled,
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

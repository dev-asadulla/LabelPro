package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BarcodeEngine
import com.example.core.CurrencyFormatter
import com.example.core.QrPayloadEngine
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceAlign
import com.example.data.model.InvoiceFontChoice
import com.example.data.model.InvoiceLayoutPreset
import com.example.data.model.InvoiceLogoPlacement
import com.example.data.model.InvoiceNumberPlacement
import com.example.data.model.InvoicePaperSize
import com.example.data.model.InvoiceTableStyle
import com.example.data.model.InvoiceTemplate
import com.example.ui.theme.InterFont
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NotoSansBengali
import com.example.ui.theme.PlusJakartaSans

fun parseComposeColor(hex: String, fallback: Color): Color = try {
    val clean = QrPayloadEngine.sanitizeHexColor(hex, "")
    if (clean.isBlank()) fallback else Color(android.graphics.Color.parseColor(clean))
} catch (_: Exception) {
    fallback
}

private fun isDarkColor(color: Color): Boolean {
    val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return lum < 0.52f
}

private fun fontFamilyFor(choiceRaw: String, sample: String = ""): FontFamily {
    if (sample.any { it in '\u0980'..'\u09FF' }) return NotoSansBengali
    return when (InvoiceFontChoice.fromRaw(choiceRaw)) {
        InvoiceFontChoice.NOTO_SANS_BENGALI -> NotoSansBengali
        InvoiceFontChoice.PLUS_JAKARTA_SANS -> PlusJakartaSans
        InvoiceFontChoice.INTER -> InterFont
        InvoiceFontChoice.JETBRAINS_MONO -> JetBrainsMono
    }
}

private fun toTextAlign(align: InvoiceAlign): TextAlign = when (align) {
    InvoiceAlign.LEFT -> TextAlign.Start
    InvoiceAlign.CENTER -> TextAlign.Center
    InvoiceAlign.RIGHT -> TextAlign.End
}

private fun toHorizAlign(align: InvoiceAlign): Alignment.Horizontal = when (align) {
    InvoiceAlign.LEFT -> Alignment.Start
    InvoiceAlign.CENTER -> Alignment.CenterHorizontally
    InvoiceAlign.RIGHT -> Alignment.End
}

/**
 * Real-time WYSIWYG preview card for [InvoiceTemplate], matching colors, fonts,
 * alignment, logo placement, paper size, terms, footer, and dynamic business QR.
 * Uses the provided real [invoice] if available; otherwise renders an honest empty layout preview.
 */
@Composable
fun InvoiceLivePreviewCard(
    business: Business,
    template: InvoiceTemplate,
    invoice: Invoice? = null,
    modifier: Modifier = Modifier
) {
    val paper = InvoicePaperSize.fromRaw(template.paperSize)
    val preset = InvoiceLayoutPreset.fromRaw(template.layoutPreset)
    val isThermal = paper.isThermal || preset == InvoiceLayoutPreset.COMPACT_THERMAL
    val logoPlace = InvoiceLogoPlacement.fromRaw(template.logoPlacement)
    val headerAlign = InvoiceAlign.fromRaw(template.headerAlignment)
    val numPlace = InvoiceNumberPlacement.fromRaw(template.invoiceNumberPlacement)
    val tableStyle = InvoiceTableStyle.fromRaw(template.tableStyle)
    val footerAlign = InvoiceAlign.fromRaw(template.footerAlignment)

    val primary = parseComposeColor(template.primaryColorHex, Color(0xFF0EA5E9))
    val secondary = parseComposeColor(template.secondaryColorHex, Color(0xFF0F172A))
    val headerBg = parseComposeColor(template.headerBgHex, Color.White)
    val tableHdrBg = parseComposeColor(template.tableHeaderBgHex, primary)
    val tableRowBg = parseComposeColor(template.tableRowBgHex, Color(0xFFF8FAFC))
    val textColor = parseComposeColor(template.textColorHex, Color(0xFF0F172A))
    val totalColor = parseComposeColor(template.totalHighlightHex, primary)
    val borderColor = parseComposeColor(template.borderColorHex, Color(0xFFCBD5E1))
    val footerBg = parseComposeColor(template.footerBgHex, Color.White)
    val headerOnBg = if (isDarkColor(headerBg)) Color.White else textColor
    val headerMuted = if (isDarkColor(headerBg)) Color.White.copy(alpha = 0.8f) else secondary.copy(alpha = 0.72f)
    val tableHdrFg = if (isDarkColor(tableHdrBg)) Color.White else Color(0xFF0F172A)
    val footerOnBg = if (isDarkColor(footerBg)) Color.White.copy(alpha = 0.9f) else secondary.copy(alpha = 0.75f)

    val qrUrl = remember(business.publicBaseDomain, business.publicBusinessId, business.id, template.includeDynamicBusinessQr) {
        if (template.includeDynamicBusinessQr) {
            QrPayloadEngine.buildPublicBusinessUrl(business.publicBaseDomain, business.publicBusinessId, business.id)
        } else ""
    }
    val qrBitmap = remember(qrUrl) {
        if (qrUrl.isNotBlank()) BarcodeEngine.renderQrBitmap(qrUrl, sizePx = 180) else null
    }

    val titleFf = fontFamilyFor(template.titleFont, template.invoiceTitleText)
    val bizFf = fontFamilyFor(template.businessNameFont, business.name)
    val bodyFf = fontFamilyFor(template.bodyFont, business.address + (invoice?.customerName ?: ""))
    val tableFf = fontFamilyFor(template.tableFont, invoice?.items?.firstOrNull()?.productName ?: "")
    val totalFf = fontFamilyFor(template.totalFont)

    val displayInvNo = invoice?.invoiceNumber ?: "PREVIEW-001"
    val displayCustomer = invoice?.customerName?.ifBlank { "Walk-in Customer" } ?: "Customer Name"
    val displayPhone = invoice?.customerPhone.orEmpty()
    val displayItems = invoice?.items.orEmpty()
    val currency = invoice?.currency ?: business.currency

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier
                .then(if (isThermal) Modifier.widthIn(max = 260.dp).fillMaxWidth() else Modifier.fillMaxWidth()),
            shape = RoundedCornerShape(if (preset == InvoiceLayoutPreset.CLASSIC) 2.dp else 10.dp),
            color = Color.White,
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = toHorizAlign(headerAlign)
                ) {
                    if (template.showLogo && logoPlace == InvoiceLogoPlacement.TOP_CENTER) {
                        BusinessLogoAvatar(business.logoDataUrl, business.name, size = 34.dp)
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (template.showLogo && logoPlace == InvoiceLogoPlacement.LEFT && !isThermal) {
                            BusinessLogoAvatar(business.logoDataUrl, business.name, size = 32.dp)
                        }
                        if (!isThermal && numPlace == InvoiceNumberPlacement.TOP_LEFT) {
                            Column(modifier = Modifier.width(86.dp)) {
                                Text(
                                    template.invoiceTitleText.ifBlank { "INVOICE" },
                                    fontFamily = titleFf,
                                    fontWeight = if (template.titleBold) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp,
                                    color = if (isDarkColor(headerBg)) headerOnBg else primary
                                )
                                Text(displayInvNo, fontFamily = JetBrainsMono, fontSize = 8.sp, color = headerOnBg)
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = toHorizAlign(headerAlign)
                        ) {
                            if (template.showBusinessName) {
                                Text(
                                    business.name.ifBlank { "Your Business" },
                                    fontFamily = bizFf,
                                    fontWeight = if (template.businessNameBold) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = if (isThermal) 11.sp else 13.sp,
                                    color = headerOnBg,
                                    textAlign = toTextAlign(headerAlign),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (template.showTagline && business.tagline.isNotBlank()) {
                                Text(
                                    business.tagline,
                                    fontFamily = bodyFf,
                                    fontSize = 8.5.sp,
                                    color = headerMuted,
                                    textAlign = toTextAlign(headerAlign),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val contactLine = buildList {
                                if (template.showPhone && business.phone.isNotBlank()) add(business.phone)
                                if (template.showEmail && business.email.isNotBlank()) add(business.email)
                            }.joinToString(" • ")
                            if (contactLine.isNotBlank()) {
                                Text(contactLine, fontFamily = bodyFf, fontSize = 7.5.sp, color = headerMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (template.showAddress && business.address.isNotBlank()) {
                                Text(business.address, fontFamily = bodyFf, fontSize = 7.5.sp, color = headerMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (template.showWebsite && business.website.isNotBlank()) {
                                Text(business.website, fontFamily = bodyFf, fontSize = 7.5.sp, color = headerMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!isThermal && numPlace == InvoiceNumberPlacement.TOP_RIGHT) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    template.invoiceTitleText.ifBlank { "INVOICE" },
                                    fontFamily = titleFf,
                                    fontWeight = if (template.titleBold) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    color = if (isDarkColor(headerBg)) headerOnBg else primary
                                )
                                Text(displayInvNo, fontFamily = JetBrainsMono, fontSize = 8.sp, color = headerOnBg)
                                Text(invoice?.paymentStatus ?: "PREVIEW", fontFamily = bodyFf, fontSize = 7.sp, color = headerMuted)
                            }
                        }
                        if (template.showLogo && logoPlace == InvoiceLogoPlacement.RIGHT && !isThermal) {
                            BusinessLogoAvatar(business.logoDataUrl, business.name, size = 32.dp)
                        }
                    }
                }
                HorizontalDivider(color = primary, thickness = 1.5.dp)

                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isThermal || numPlace == InvoiceNumberPlacement.BELOW_HEADER) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tableRowBg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(template.invoiceTitleText.ifBlank { "INVOICE" }, fontFamily = titleFf, fontWeight = FontWeight.Bold, fontSize = 8.5.sp, color = primary)
                            Text(displayInvNo, fontFamily = JetBrainsMono, fontSize = 8.sp, color = textColor)
                        }
                    }

                    if (template.showCustomerSection || template.showPaymentInfo) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tableRowBg, RoundedCornerShape(if (preset == InvoiceLayoutPreset.CLASSIC) 0.dp else 5.dp))
                                .then(if (preset == InvoiceLayoutPreset.CLASSIC) Modifier.border(0.7.dp, borderColor) else Modifier)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (template.showCustomerSection) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("BILL TO", fontFamily = bodyFf, fontSize = 6.5.sp, fontWeight = FontWeight.Bold, color = secondary.copy(alpha = 0.65f))
                                    Text(displayCustomer, fontFamily = bodyFf, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (displayPhone.isNotBlank()) Text(displayPhone, fontFamily = bodyFf, fontSize = 7.sp, color = textColor)
                                }
                            }
                            if (template.showPaymentInfo) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("PAYMENT", fontFamily = bodyFf, fontSize = 6.5.sp, fontWeight = FontWeight.Bold, color = secondary.copy(alpha = 0.65f))
                                    Text(invoice?.paymentMethod ?: "CASH", fontFamily = bodyFf, fontSize = 8.sp, color = textColor)
                                }
                            }
                        }
                    }

                    // Table header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tableHdrBg)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val hdrWeight = if (template.tableHeaderBold) FontWeight.Bold else FontWeight.Normal
                        Text("Item", fontFamily = tableFf, fontWeight = hdrWeight, fontSize = 7.5.sp, color = tableHdrFg, modifier = Modifier.weight(1f))
                        Text("Qty", fontFamily = tableFf, fontWeight = hdrWeight, fontSize = 7.5.sp, color = tableHdrFg, modifier = Modifier.width(26.dp), textAlign = TextAlign.End)
                        Text("Total", fontFamily = tableFf, fontWeight = hdrWeight, fontSize = 7.5.sp, color = tableHdrFg, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    }

                    if (displayItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tableRowBg)
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            Text(
                                "Invoice line items appear here when exported or printed.",
                                fontFamily = tableFf,
                                fontSize = 7.5.sp,
                                color = secondary.copy(alpha = 0.65f)
                            )
                        }
                    } else {
                        displayItems.take(3).forEachIndexed { idx, line ->
                            val rowBg = if (tableStyle == InvoiceTableStyle.STRIPED && idx % 2 == 1) tableRowBg else Color.White
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .then(if (tableStyle == InvoiceTableStyle.BORDERED) Modifier.border(0.5.dp, borderColor) else Modifier)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.productName, fontFamily = tableFf, fontSize = 7.5.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (template.showItemSku && line.sku.isNotBlank()) {
                                        Text(line.sku, fontFamily = JetBrainsMono, fontSize = 6.sp, color = secondary.copy(alpha = 0.6f))
                                    }
                                }
                                Text("${line.quantity}", fontFamily = tableFf, fontSize = 7.5.sp, color = textColor, modifier = Modifier.width(26.dp), textAlign = TextAlign.End)
                                Text(CurrencyFormatter.format(line.lineTotal, currency), fontFamily = tableFf, fontSize = 7.5.sp, color = textColor, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                            }
                            if (tableStyle != InvoiceTableStyle.BORDERED) HorizontalDivider(color = borderColor, thickness = 0.5.dp)
                        }
                    }

                    // Bottom row: QR + Totals
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (template.includeDynamicBusinessQr && qrBitmap != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Business Profile QR Preview",
                                    modifier = Modifier.size(38.dp).border(0.6.dp, borderColor, RoundedCornerShape(4.dp)).padding(2.dp)
                                )
                                Text(
                                    template.qrCaption.ifBlank { "Scan profile" },
                                    fontFamily = bodyFf,
                                    fontSize = 6.5.sp,
                                    color = secondary.copy(alpha = 0.72f),
                                    maxLines = 2,
                                    modifier = Modifier.widthIn(max = 78.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.width(4.dp))
                        }

                        Column(
                            modifier = Modifier
                                .background(totalColor.copy(alpha = 0.09f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text("GRAND TOTAL", fontFamily = bodyFf, fontSize = 6.sp, color = secondary.copy(alpha = 0.7f))
                            Text(
                                CurrencyFormatter.format(invoice?.grandTotal ?: 0.0, currency),
                                fontFamily = totalFf,
                                fontWeight = if (template.totalBold) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp,
                                color = totalColor
                            )
                        }
                    }

                    if (template.termsAndConditions.isNotBlank()) {
                        Text(
                            "Terms: ${template.termsAndConditions}",
                            fontFamily = bodyFf,
                            fontSize = 6.5.sp,
                            color = secondary.copy(alpha = 0.68f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (template.showFooter) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(footerBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = toHorizAlign(footerAlign)
                    ) {
                        HorizontalDivider(color = borderColor, thickness = 0.5.dp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            template.thankYouMessage.ifBlank { "Thank you for your business!" },
                            fontFamily = bodyFf,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 7.5.sp,
                            color = if (isDarkColor(footerBg)) footerOnBg else primary,
                            textAlign = toTextAlign(footerAlign)
                        )
                        if (template.footerCustomText.isNotBlank()) {
                            Text(
                                template.footerCustomText,
                                fontFamily = bodyFf,
                                fontSize = 6.5.sp,
                                color = footerOnBg,
                                textAlign = toTextAlign(footerAlign)
                            )
                        }
                    }
                }
            }
        }
    }
}

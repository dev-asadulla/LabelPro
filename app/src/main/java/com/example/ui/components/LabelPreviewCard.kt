package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BarcodeEngine
import com.example.core.CurrencyFormatter
import com.example.core.LabelLayoutEngine
import com.example.core.LabelRect
import com.example.core.PdfEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.LabelFooterAlign
import com.example.data.model.LabelPresets
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import com.example.ui.theme.JetBrainsMono

private fun hexToColor(hex: String, fallback: Color): Color = try {
    Color(AndroidColor.parseColor(hex))
} catch (_: Exception) {
    fallback
}

private fun hexToInt(hex: String, fallback: Int): Int = try {
    AndroidColor.parseColor(hex)
} catch (_: Exception) {
    fallback
}

/**
 * Exact real-time preview powered by [LabelLayoutEngine] — the exact same layout
 * calculator used by [PdfEngine], guaranteeing preview and exported PDF match.
 */
@Composable
fun LabelPreviewCard(
    business: Business,
    product: Product,
    template: LabelTemplate,
    modifier: Modifier = Modifier
) {
    val colors = remember(
        template.stylePreset, template.accentHex, template.bgHex,
        template.textHex, template.secondaryTextHex, template.borderHex,
        template.barcodeBgHex, template.qrBgHex
    ) {
        LabelPresets.resolveColors(template)
    }
    val preset = colors.preset

    val bgColor = hexToColor(colors.bgHex, Color.White)
    val gradEnd = colors.gradientEndHex?.let { hexToColor(it, bgColor) }
    val textColor = hexToColor(colors.textHex, Color(0xFF0F172A))
    val secondaryColor = hexToColor(colors.secondaryTextHex, Color(0xFF475569))
    val accentColor = hexToColor(colors.accentHex, Color(0xFF0EA5E9))
    val borderColor = hexToColor(colors.borderHex, Color(0xFFCBD5E1))
    val headerBgColor = hexToColor(colors.headerBgHex, accentColor)
    val headerTextColor = hexToColor(colors.headerTextHex, Color.White)
    val footerBgColor = hexToColor(colors.footerBgHex, bgColor)
    val footerTextColor = hexToColor(colors.footerTextHex, secondaryColor)
    val barcodeBgColor = hexToColor(colors.barcodeBgHex, Color.White)
    val qrBgColor = hexToColor(colors.qrBgHex, Color.White)

    val logoBitmap = remember(business.logoDataUrl, template.showLogo) {
        if (!template.showLogo) null else decodeDataUrlBitmap(business.logoDataUrl)
    }
    val hasHeader = (template.showBusinessName && business.name.isNotBlank()) ||
        (template.showLogo && logoBitmap != null)
    val footerText = remember(
        template.customText,
        template.showFooterPhone,
        template.showFooterWebsite,
        template.showFooterEmail,
        template.showFooterAddress,
        business.phone,
        business.website,
        business.email,
        business.address
    ) {
        PdfEngine.buildFooterText(template, business)
    }
    val hasFooter = footerText.isNotBlank()

    val spec = remember(template, hasHeader, hasFooter) {
        LabelLayoutEngine.compute(template, hasHeader = hasHeader, hasFooter = hasFooter)
    }

    val barcodeBitmap = remember(product.barcode, product.barcodeFormat, spec.barcodeRect != null, colors.barcodeBgHex) {
        if (spec.barcodeRect == null) null
        else BarcodeEngine.renderBarcodeBitmap(
            value = product.barcode.ifBlank { product.sku.ifBlank { "LP-000001" } },
            type = BarcodeFormatType.fromRaw(product.barcodeFormat),
            widthPx = 640,
            heightPx = 180,
            fgColor = AndroidColor.BLACK,
            bgColor = hexToInt(colors.barcodeBgHex, AndroidColor.WHITE)
        )
    }

    val qrPayload = product.qrPayload.ifBlank { "${product.sku} | ${product.name} | ${product.barcode}" }
    val qrBitmap = remember(qrPayload, spec.qrRect != null, colors.qrBgHex) {
        if (spec.qrRect == null) null
        else BarcodeEngine.renderQrBitmap(
            content = qrPayload,
            sizePx = 280,
            fgColor = AndroidColor.BLACK,
            bgColor = hexToInt(colors.qrBgHex, AndroidColor.WHITE)
        )
    }

    val ratio = (spec.totalWidthMm / spec.totalHeightMm.coerceAtLeast(10f)).coerceIn(0.65f, 3.0f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.2.dp, borderColor),
        shadowElevation = 4.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (gradEnd != null) {
                        Modifier.background(Brush.linearGradient(listOf(bgColor, gradEnd)))
                    } else {
                        Modifier.background(bgColor)
                    }
                )
        ) {
            val dpPerMmX = maxWidth / spec.totalWidthMm
            val dpPerMmY = maxHeight / spec.totalHeightMm
            val density = LocalDensity.current
            val heightPx = with(density) { maxHeight.toPx() }
            val pxToSp = 1f / density.fontScale

            fun Modifier.placeRect(r: LabelRect): Modifier =
                this
                    .offset(x = dpPerMmX * r.left, y = dpPerMmY * r.top)
                    .width(dpPerMmX * r.width)
                    .height(dpPerMmY * r.height)

            // Header background band runs full width (matches PDF!)
            spec.headerRect?.let { hr ->
                if (spec.hasHeaderBand) {
                    Box(
                        modifier = Modifier
                            .offset(x = 0.dp, y = 0.dp)
                            .width(maxWidth)
                            .height(dpPerMmY * hr.bottom)
                            .background(headerBgColor)
                    )
                }
                Row(
                    modifier = Modifier.placeRect(hr),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap.asImageBitmap(),
                            contentDescription = "Business logo",
                            modifier = Modifier
                                .size((dpPerMmY * hr.height * 0.78f).coerceIn(8.dp, 26.dp))
                                .clip(RoundedCornerShape(3.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (template.showBusinessName && business.name.isNotBlank()) {
                        val headerSp = with(density) { (dpPerMmY.toPx() * hr.height * 0.56f).toSp() }.value.coerceIn(7f, 15f)
                        Text(
                            text = if (preset.uppercaseHeader) business.name.uppercase() else business.name,
                            color = if (spec.hasHeaderBand) headerTextColor else accentColor,
                            fontSize = headerSp.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Body section
            Column(
                modifier = Modifier
                    .placeRect(spec.bodyRect)
                    .padding(horizontal = (dpPerMmX * spec.marginsMm.innerPadding * 0.3f)),
                verticalArrangement = Arrangement.Top
            ) {
                val nameSp = ((heightPx * 0.088f) * pxToSp / density.density).coerceIn(9f, 18f)
                val metaSp = ((heightPx * 0.056f) * pxToSp / density.density).coerceIn(7f, 12f)
                val priceSp = ((heightPx * 0.098f) * pxToSp / density.density).coerceIn(10f, 20f)

                Text(
                    text = product.name.ifBlank { "Sample Product" },
                    color = textColor,
                    fontSize = nameSp.sp,
                    lineHeight = (nameSp * 1.12f).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (template.showSku && product.sku.isNotBlank()) {
                    Text(
                        text = "SKU: ${product.sku}",
                        color = secondaryColor,
                        fontSize = metaSp.sp,
                        lineHeight = (metaSp * 1.15f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (template.showPrice) {
                    val showDisc = template.showDiscount && product.discountPercent > 0.0
                    val finalPrice = if (showDisc) product.discountedPrice else product.sellingPrice
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = CurrencyFormatter.format(finalPrice, business.currency),
                            color = accentColor,
                            fontSize = priceSp.sp,
                            lineHeight = (priceSp * 1.1f).sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        if (showDisc) {
                            Text(
                                text = CurrencyFormatter.format(product.sellingPrice, business.currency),
                                color = secondaryColor.copy(alpha = 0.75f),
                                fontSize = (metaSp * 0.95f).sp,
                                textDecoration = TextDecoration.LineThrough,
                                maxLines = 1
                            )
                            Text(
                                text = "-${product.discountPercent.toInt()}%",
                                color = Color(0xFFDC2626),
                                fontSize = (metaSp * 0.9f).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
                val meta = buildList {
                    if (template.showBatch && product.batchNumber.isNotBlank()) add("B:${product.batchNumber}")
                    if (template.showMfgDate && product.mfgDate.isNotBlank()) add("M:${product.mfgDate}")
                    if (template.showExpiryDate && product.expiryDate.isNotBlank()) add("E:${product.expiryDate}")
                }
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta.joinToString(" • "),
                        color = secondaryColor,
                        fontSize = (metaSp * 0.92f).sp,
                        lineHeight = (metaSp * 1.1f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Barcode section (solid crisp background, never receives gradients)
            spec.barcodeRect?.let { bSlot ->
                Box(
                    modifier = Modifier
                        .placeRect(bSlot)
                        .background(barcodeBgColor)
                ) {
                    val imgRect = spec.barcodeImageRect ?: bSlot
                    val relLeft = dpPerMmX * (imgRect.left - bSlot.left)
                    val relTop = dpPerMmY * (imgRect.top - bSlot.top)
                    if (barcodeBitmap != null) {
                        Image(
                            bitmap = barcodeBitmap.asImageBitmap(),
                            contentDescription = "Barcode ${product.barcode}",
                            modifier = Modifier
                                .offset(x = relLeft, y = relTop)
                                .width(dpPerMmX * imgRect.width)
                                .height(dpPerMmY * imgRect.height),
                            contentScale = ContentScale.FillBounds
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .offset(x = relLeft, y = relTop)
                                .width(dpPerMmX * imgRect.width)
                                .height(dpPerMmY * imgRect.height),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Invalid code", fontSize = 9.sp, color = Color(0xFFDC2626))
                        }
                    }
                    val codeSp = ((heightPx * 0.052f) * pxToSp / density.density).coerceIn(6.5f, 11f)
                    Text(
                        text = product.barcode,
                        fontFamily = JetBrainsMono,
                        color = Color(0xFF0F172A),
                        fontSize = codeSp.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = 1.dp)
                    )
                }
            }

            // QR section (square, crisp solid background)
            spec.qrRect?.let { qSlot ->
                val side = minOf(dpPerMmX * qSlot.width, dpPerMmY * qSlot.height)
                val cx = dpPerMmX * qSlot.centerX
                val cy = dpPerMmY * qSlot.centerY
                Box(
                    modifier = Modifier
                        .offset(x = cx - side / 2f, y = cy - side / 2f)
                        .size(side)
                        .background(qrBgColor)
                        .padding(1.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }

            // Footer section (full band + wrapped alignment inside printable bounds)
            spec.footerRect?.let { fr ->
                if (spec.hasFooterBand) {
                    Box(
                        modifier = Modifier
                            .offset(x = 0.dp, y = dpPerMmY * fr.top)
                            .width(maxWidth)
                            .height(maxHeight - dpPerMmY * fr.top)
                            .background(footerBgColor)
                    )
                }
                val align = when (spec.footerAlign) {
                    LabelFooterAlign.LEFT -> TextAlign.Start
                    LabelFooterAlign.RIGHT -> TextAlign.End
                    LabelFooterAlign.CENTER -> TextAlign.Center
                }
                val boxAlign = when (spec.footerAlign) {
                    LabelFooterAlign.LEFT -> Alignment.CenterStart
                    LabelFooterAlign.RIGHT -> Alignment.CenterEnd
                    LabelFooterAlign.CENTER -> Alignment.Center
                }
                val fSp = ((heightPx * 0.052f) * pxToSp / density.density).coerceIn(6.5f, 11f)
                Box(
                    modifier = Modifier.placeRect(fr),
                    contentAlignment = boxAlign
                ) {
                    Text(
                        text = footerText,
                        color = footerTextColor,
                        fontSize = fSp.sp,
                        lineHeight = (fSp * 1.15f).sp,
                        textAlign = align,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

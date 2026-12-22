package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.core.LabelPrintItem
import com.example.core.PdfEngine
import com.example.core.PdfLayoutMode
import com.example.data.model.BillingRecord
import com.example.data.model.Business
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    business: Business,
    records: List<BillingRecord>,
    products: List<Product>,
    onDuplicateBatch: (Map<String, Int>) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var detailRecord by remember { mutableStateOf<BillingRecord?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.US) }

    val filtered = remember(records, search) {
        records.sortedByDescending { it.createdAt?.seconds ?: 0L }.filter { r ->
            val q = search.trim().lowercase()
            q.isEmpty() ||
                r.productName.lowercase().contains(q) ||
                r.templateName.lowercase().contains(q) ||
                r.items.any { it.productName.lowercase().contains(q) || it.sku.lowercase().contains(q) }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter single & bulk label batches") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyCatalogCard(
                    title = "No Billing Records",
                    subtitle = "Single and bulk label batches are preserved here with historical prices for reprinting and duplicating."
                )
            }
        } else {
            items(filtered, key = { it.id }) { rec ->
                val isBulk = rec.batchType == "BULK" || rec.items.size > 1
                val dateLabel = rec.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.productName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(dateLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                CurrencyFormatter.format(rec.totalAmount, rec.currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Sky500
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(if (isBulk) "BULK • ${rec.itemCount} items" else "SINGLE", if (isBulk) Emerald600 else Sky500)
                            StatusPill("${rec.quantity} labels", Sky500)
                            Text(
                                "${rec.widthMm}×${rec.heightMm}mm",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { detailRecord = rec }) {
                                Icon(Icons.Default.Info, contentDescription = "View batch details", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = {
                                val qtyMap = if (rec.items.isNotEmpty()) {
                                    rec.items.associate { it.productId to it.quantity.toInt().coerceIn(1, 500) }
                                } else {
                                    mapOf(rec.productId to rec.quantity.toInt().coerceIn(1, 500))
                                }
                                onDuplicateBatch(qtyMap)
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate batch", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = {
                                reprintRecord(context, business, rec, products, isPrint = false)
                                onMessage("Regenerated PDF using historical prices.")
                            }) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = "Download PDF", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = {
                                reprintRecord(context, business, rec, products, isPrint = true)
                            }) {
                                Icon(Icons.Default.Print, contentDescription = "Reprint batch", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    detailRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { detailRecord = null },
            title = { Text("Batch Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rec.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Template: ${rec.templateName} • ${rec.widthMm}×${rec.heightMm}mm • ${rec.layoutMode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Total Labels: ${rec.quantity} • Total Value: ${CurrencyFormatter.format(rec.totalAmount, rec.currency)}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (rec.items.isNotEmpty()) {
                        rec.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text("${item.sku} • ${item.barcode}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "${item.quantity}x • ${CurrencyFormatter.format(item.historicalPrice, rec.currency)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    } else {
                        Text(
                            "Historical unit price: ${CurrencyFormatter.format(rec.historicalPrice, rec.currency)} (disc ${rec.discountPercent.toInt()}%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    reprintRecord(context, business, rec, products, isPrint = false)
                    detailRecord = null
                }) {
                    Text("Download PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = { detailRecord = null }) { Text("Close") }
            }
        )
    }
}

private fun reprintRecord(
    context: android.content.Context,
    business: Business,
    rec: BillingRecord,
    products: List<Product>,
    isPrint: Boolean
) {
    val printItems = if (rec.items.isNotEmpty()) {
        rec.items.map { snap ->
            val p = Product(
                id = snap.productId,
                name = snap.productName,
                sku = snap.sku,
                barcode = snap.barcode,
                barcodeFormat = snap.barcodeFormat,
                sellingPrice = snap.historicalPrice,
                discountPercent = snap.discountPercent
            )
            LabelPrintItem(p, snap.quantity.toInt().coerceIn(1, 500))
        }
    } else {
        val current = products.firstOrNull { it.id == rec.productId }
        val historicalProd = (current ?: Product(name = rec.productName, sku = rec.productId, barcode = "2000000000007")).copy(
            name = rec.productName,
            sellingPrice = rec.historicalPrice,
            discountPercent = rec.discountPercent
        )
        listOf(LabelPrintItem(historicalProd, rec.quantity.toInt().coerceIn(1, 500)))
    }
    val tpl = LabelTemplate(
        name = rec.templateName,
        widthMm = rec.widthMm,
        heightMm = rec.heightMm,
        showBarcode = true,
        showQr = false,
        codeMode = "BARCODE_ONLY"
    )
    val mode = if (rec.layoutMode == "THERMAL") PdfLayoutMode.THERMAL else PdfLayoutMode.A4_GRID
    val file = PdfEngine.generateLabelPdf(
        context = context,
        business = business,
        template = tpl,
        items = printItems,
        layoutMode = mode,
        businessLogo = decodeDataUrlBitmap(business.logoDataUrl),
        outputName = "reprint_${rec.id}.pdf"
    )
    if (isPrint) PdfEngine.printPdf(context, file, "Reprint - ${rec.productName}")
    else PdfEngine.sharePdf(context, file)
}

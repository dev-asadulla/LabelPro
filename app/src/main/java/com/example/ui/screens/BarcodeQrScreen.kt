package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.Product
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.theme.JetBrainsMono
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

@Composable
fun BarcodeQrScreen(
    business: Business,
    products: List<Product>,
    onTrackGeneration: (Long, Long) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf(BarcodeFormatType.CODE_128) }
    var barcodeValue by remember { mutableStateOf(products.firstOrNull()?.barcode ?: BarcodeEngine.generateAutoBarcode(BarcodeFormatType.CODE_128)) }
    var qrContent by remember { mutableStateOf(products.firstOrNull()?.let { "${it.name} | SKU:${it.sku} | ${it.barcode}" } ?: "https://labelpro.app") }
    var fgHex by remember { mutableStateOf("#0EA5E9") }
    var ecLevel by remember { mutableStateOf(ErrorCorrectionLevel.M) }
    var includeLogo by remember { mutableStateOf(business.logoDataUrl.isNotBlank()) }
    var showScanner by remember { mutableStateOf(false) }

    val logoBitmap = remember(business.logoDataUrl, includeLogo) {
        if (includeLogo) decodeDataUrlBitmap(business.logoDataUrl) else null
    }
    val fgInt = remember(fgHex) {
        try { AndroidColor.parseColor(fgHex) } catch (_: Exception) { AndroidColor.BLACK }
    }
    val validationErr = remember(barcodeValue, format) { BarcodeEngine.validate(barcodeValue, format) }
    val barcodeBitmap = remember(barcodeValue, format, fgInt, validationErr) {
        if (validationErr == null) BarcodeEngine.renderBarcodeBitmap(barcodeValue, format, 760, 220, fgInt) else null
    }
    val qrBitmap = remember(qrContent, fgInt, ecLevel, logoBitmap) {
        BarcodeEngine.renderQrBitmap(qrContent, 640, fgInt, AndroidColor.WHITE, ecLevel, logoBitmap)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Barcode Studio") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("QR Studio") })
            }
        }

        // Quick product lookup chips
        if (products.isNotEmpty()) {
            item {
                Text("Load from Product", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    products.take(12).forEach { prod ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                format = BarcodeFormatType.fromRaw(prod.barcodeFormat)
                                barcodeValue = prod.barcode
                                qrContent = prod.qrPayload.ifBlank { "${prod.name} | SKU:${prod.sku} | ${prod.barcode}" }
                            },
                            label = { Text(prod.name) }
                        )
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tab == 0) {
                        if (barcodeBitmap != null) {
                            Image(
                                bitmap = barcodeBitmap.asImageBitmap(),
                                contentDescription = "Generated barcode",
                                modifier = Modifier.fillMaxWidth().height(110.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                BarcodeEngine.normalizeForEncoding(barcodeValue, format),
                                fontFamily = JetBrainsMono,
                                color = Color(0xFF0F172A),
                                style = MaterialTheme.typography.titleMedium
                            )
                        } else {
                            Text(validationErr ?: "Enter a valid barcode", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Generated QR code",
                                modifier = Modifier.size(210.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text("Enter text or URL to generate QR", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (tab == 0) {
                        Text("Barcode Format", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BarcodeFormatType.entries.forEach { fmt ->
                                FilterChip(
                                    selected = format == fmt,
                                    onClick = { format = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = barcodeValue,
                            onValueChange = { barcodeValue = it },
                            label = { Text("${format.label} Value") },
                            supportingText = { Text(validationErr ?: format.hint) },
                            isError = validationErr != null,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    barcodeValue = BarcodeEngine.generateAutoBarcode(format)
                                    onTrackGeneration(1L, 0L)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Auto")
                            }
                            OutlinedButton(
                                onClick = { showScanner = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan")
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = qrContent,
                            onValueChange = { qrContent = it },
                            label = { Text("QR Payload (URL, SKU, Product Info)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Error Correction", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(ErrorCorrectionLevel.L, ErrorCorrectionLevel.M, ErrorCorrectionLevel.Q, ErrorCorrectionLevel.H).forEach { lvl ->
                                FilterChip(selected = ecLevel == lvl, onClick = { ecLevel = lvl }, label = { Text(lvl.name) })
                            }
                        }
                        if (business.logoDataUrl.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Embed Business Logo in QR", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = includeLogo, onCheckedChange = { includeLogo = it })
                            }
                        }
                    }

                    Text("Foreground Ink Color", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("#0EA5E9", "#38BDF8", "#000000", "#059669", "#7C3AED", "#DC2626").forEach { hex ->
                            val c = Color(AndroidColor.parseColor(hex))
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .clickable { fgHex = hex }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (fgHex == hex) {
                                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = if (tab == 0) barcodeBitmap != null else qrBitmap != null,
                            onClick = {
                                if (tab == 0 && barcodeBitmap != null) {
                                    BarcodeEngine.shareBitmapPng(context, barcodeBitmap, "barcode_${barcodeValue}.png")
                                    onTrackGeneration(1L, 0L)
                                } else if (tab == 1 && qrBitmap != null) {
                                    BarcodeEngine.shareBitmapPng(context, qrBitmap, "labelpro_qr.png")
                                    onTrackGeneration(0L, 1L)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PNG")
                        }
                        OutlinedButton(
                            enabled = if (tab == 0) validationErr == null else qrContent.isNotBlank(),
                            onClick = {
                                val svg = BarcodeEngine.generateSvg(
                                    value = if (tab == 0) barcodeValue else qrContent,
                                    isQr = tab == 1,
                                    type = format,
                                    fgHex = fgHex,
                                    errorCorrection = ecLevel
                                )
                                if (svg != null) {
                                    BarcodeEngine.shareTextFile(
                                        context, svg,
                                        if (tab == 0) "barcode_${barcodeValue}.svg" else "labelpro_qr.svg",
                                        "image/svg+xml"
                                    )
                                    if (tab == 0) onTrackGeneration(1L, 0L) else onTrackGeneration(0L, 1L)
                                } else {
                                    onMessage("Could not generate SVG for this value.")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export SVG")
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan Code",
            onCodeScanned = { code ->
                val match = products.firstOrNull { it.barcode == code || it.sku == code }
                if (match != null) {
                    format = BarcodeFormatType.fromRaw(match.barcodeFormat)
                    barcodeValue = match.barcode
                    onMessage("Matched product: ${match.name}")
                } else {
                    barcodeValue = code
                }
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

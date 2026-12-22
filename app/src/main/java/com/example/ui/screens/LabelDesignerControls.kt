package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.LabelCodeMode
import com.example.data.model.LabelElementPosition
import com.example.data.model.LabelFooterAlign
import com.example.data.model.LabelPresets
import com.example.data.model.LabelTemplate

private fun safeComposeColor(hex: String, fallback: Color = Color(0xFF0EA5E9)): Color = try {
    Color(AndroidColor.parseColor(hex))
} catch (_: Exception) {
    fallback
}

@Composable
fun LabelDesignerCard(
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun LabelPresetPickerRow(
    selectedPresetId: String,
    onSelectPreset: (String) -> Unit
) {
    val active = LabelPresets.resolve(selectedPresetId).id
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LabelPresets.all.forEach { preset ->
            val isSelected = active == preset.id
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.clickable { onSelectPreset(preset.id) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(safeComposeColor(preset.accentHex))
                            .border(1.5.dp, safeComposeColor(preset.bgHex, Color.White), CircleShape)
                    )
                    Text(
                        preset.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun LabelPlacementControls(
    template: LabelTemplate,
    onChange: (LabelTemplate) -> Unit
) {
    val mode = template.effectiveCodeMode()
    Text("Code Display", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LabelCodeMode.entries.forEach { m ->
            FilterChip(
                selected = mode == m,
                onClick = {
                    onChange(
                        template.copy(
                            codeMode = m.name,
                            showBarcode = m == LabelCodeMode.BARCODE_ONLY || m == LabelCodeMode.BOTH,
                            showQr = m == LabelCodeMode.QR_ONLY || m == LabelCodeMode.BOTH
                        )
                    )
                },
                label = { Text(m.label) }
            )
        }
    }

    if (mode != LabelCodeMode.QR_ONLY) {
        Text("Barcode Position", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabelElementPosition.entries.forEach { pos ->
                FilterChip(
                    selected = template.barcodePosition == pos.name,
                    onClick = { onChange(template.copy(barcodePosition = pos.name)) },
                    label = { Text(pos.label) }
                )
            }
        }
    }

    if (mode != LabelCodeMode.BARCODE_ONLY) {
        Text("QR Code Position", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabelElementPosition.entries.forEach { pos ->
                FilterChip(
                    selected = template.qrPosition == pos.name,
                    onClick = { onChange(template.copy(qrPosition = pos.name)) },
                    label = { Text(pos.label) }
                )
            }
        }
    }
}

@Composable
fun LabelMarginControls(
    template: LabelTemplate,
    onChange: (LabelTemplate) -> Unit
) {
    fun fmt(v: Double): String = if (v < 0.0) "" else String.format(java.util.Locale.US, "%.1f", v)
    fun parse(s: String): Double = if (s.isBlank()) -1.0 else (s.toDoubleOrNull() ?: -1.0).coerceIn(0.0, 20.0)

    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Leave blank for smart auto-margins", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = {
            onChange(
                template.copy(
                    marginTopMm = -1.0,
                    marginBottomMm = -1.0,
                    marginLeftMm = -1.0,
                    marginRightMm = -1.0,
                    innerPaddingMm = -1.0,
                    elementGapMm = -1.0
                )
            )
        }) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Auto")
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = fmt(template.marginTopMm),
            onValueChange = { onChange(template.copy(marginTopMm = parse(it))) },
            label = { Text("Top mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = fmt(template.marginBottomMm),
            onValueChange = { onChange(template.copy(marginBottomMm = parse(it))) },
            label = { Text("Bottom mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = fmt(template.marginLeftMm),
            onValueChange = { onChange(template.copy(marginLeftMm = parse(it))) },
            label = { Text("Left mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = fmt(template.marginRightMm),
            onValueChange = { onChange(template.copy(marginRightMm = parse(it))) },
            label = { Text("Right mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = fmt(template.innerPaddingMm),
            onValueChange = { onChange(template.copy(innerPaddingMm = parse(it))) },
            label = { Text("Padding mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = fmt(template.elementGapMm),
            onValueChange = { onChange(template.copy(elementGapMm = parse(it))) },
            label = { Text("Gap mm") },
            placeholder = { Text("Auto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun LabelColorControls(
    template: LabelTemplate,
    onChange: (LabelTemplate) -> Unit
) {
    val preset = LabelPresets.resolve(template.stylePreset)
    val swatches = listOf("#0EA5E9", "#0284C7", "#1E3A8A", "#059669", "#B45309", "#EA580C", "#DC2626", "#7C3AED", "#0F172A", "#FFFFFF")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Codes always render on solid backgrounds for scanning.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {
            onChange(
                template.copy(
                    bgHex = "",
                    textHex = "",
                    secondaryTextHex = "",
                    accentHex = "",
                    borderHex = "",
                    barcodeBgHex = "",
                    qrBgHex = ""
                )
            )
        }) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset to Preset")
        }
    }

    HexColorField("Background", template.bgHex.ifBlank { preset.bgHex }, swatches) {
        onChange(template.copy(bgHex = it))
    }
    HexColorField("Primary Text", template.textHex.ifBlank { preset.textHex }, swatches) {
        onChange(template.copy(textHex = it))
    }
    HexColorField("Secondary Text", template.secondaryTextHex.ifBlank { preset.secondaryTextHex }, swatches) {
        onChange(template.copy(secondaryTextHex = it))
    }
    HexColorField("Accent Color", template.accentHex.ifBlank { preset.accentHex }, swatches) {
        onChange(template.copy(accentHex = it))
    }
    HexColorField("Border Color", template.borderHex.ifBlank { preset.borderHex }, swatches) {
        onChange(template.copy(borderHex = it))
    }
    HexColorField("Barcode Background", template.barcodeBgHex.ifBlank { preset.barcodeBgHex }, listOf("#FFFFFF", "#F8FAFC", "#FEF9C3", "#F0F9FF")) {
        onChange(template.copy(barcodeBgHex = it))
    }
    HexColorField("QR Background", template.qrBgHex.ifBlank { preset.qrBgHex }, listOf("#FFFFFF", "#F8FAFC", "#FEF9C3", "#F0F9FF")) {
        onChange(template.copy(qrBgHex = it))
    }
}

@Composable
private fun HexColorField(
    label: String,
    value: String,
    swatches: List<String>,
    onChange: (String) -> Unit
) {
    val isValid = LabelPresets.isValidHex(value)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(safeComposeColor(value, Color.White))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            )
            OutlinedTextField(
                value = value,
                onValueChange = { onChange(it.take(9)) },
                label = { Text("$label (HEX)") },
                isError = !isValid,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            swatches.forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(safeComposeColor(hex, Color.White))
                        .border(
                            width = if (value.equals(hex, ignoreCase = true)) 2.dp else 1.dp,
                            color = if (value.equals(hex, ignoreCase = true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onChange(hex) }
                )
            }
        }
    }
}

@Composable
fun LabelFooterControls(
    template: LabelTemplate,
    onChange: (LabelTemplate) -> Unit
) {
    OutlinedTextField(
        value = template.customText,
        onValueChange = { onChange(template.copy(customText = it)) },
        label = { Text("Custom Footer Text") },
        placeholder = { Text("e.g. Thank you for shopping!") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text("Footer Alignment", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LabelFooterAlign.entries.forEach { align ->
            FilterChip(
                selected = template.footerAlign == align.name,
                onClick = { onChange(template.copy(footerAlign = align.name)) },
                label = { Text(align.label) }
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Show Business Phone in Footer", style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = template.showFooterPhone,
            onCheckedChange = { onChange(template.copy(showFooterPhone = it)) }
        )
    }
}

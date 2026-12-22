package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurrencyFormatter
import com.example.data.model.Business
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.encodeLogoUriToDataUrl

@Composable
fun BusinessSetupWizard(
    userEmail: String,
    userDisplayName: String,
    isPlatformAdmin: Boolean,
    isBusy: Boolean,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onComplete: (Business) -> Unit
) {
    if (canCancel) {
        BackHandler { onCancel() }
    }
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf(userDisplayName.ifBlank { userEmail.substringBefore("@") }) }
    var email by remember { mutableStateOf(userEmail) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("Bangladesh") }
    var city by remember { mutableStateOf("Dhaka") }
    var category by remember { mutableStateOf("Retail & Commerce") }
    var website by remember { mutableStateOf("") }
    var taxId by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("BDT") }
    var language by remember { mutableStateOf("en") }
    var logoDataUrl by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeLogoUriToDataUrl(context, uri)?.let { logoDataUrl = it }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canCancel) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Business Setup Wizard",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Step ${step + 1} of 3 • Isolated Tenant Workspace",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(16.dp))

            Image(
                painter = painterResource(R.drawable.img_workspace_banner),
                contentDescription = "Isolated business workspace illustration",
                modifier = Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(18.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (step) {
                        0 -> {
                            Text("Identity & Branding", style = MaterialTheme.typography.titleLarge)
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it; validationError = null },
                                label = { Text("Business Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("wizard_biz_name_input")
                            )
                            OutlinedTextField(
                                value = ownerName,
                                onValueChange = { ownerName = it },
                                label = { Text("Owner Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = category,
                                onValueChange = { category = it },
                                label = { Text("Business Category") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BusinessLogoAvatar(logoDataUrl, name.ifBlank { "LP" }, size = 56.dp)
                                OutlinedButton(
                                    onClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (logoDataUrl.isBlank()) "Upload Logo" else "Replace")
                                }
                                if (logoDataUrl.isNotBlank()) {
                                    IconButton(onClick = { logoDataUrl = "" }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove logo")
                                    }
                                }
                            }
                        }

                        1 -> {
                            Text("Contact, Location & Tax", style = MaterialTheme.typography.titleLarge)
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Business Email *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Phone Number") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text("Street Address") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = city,
                                    onValueChange = { city = it },
                                    label = { Text("City") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = country,
                                    onValueChange = { country = it },
                                    label = { Text("Country") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = taxId,
                                    onValueChange = { taxId = it },
                                    label = { Text("VAT / Tax ID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = website,
                                    onValueChange = { website = it },
                                    label = { Text("Website") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        else -> {
                            Text("Regional Preferences", style = MaterialTheme.typography.titleLarge)
                            Text("Default Currency", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CurrencyFormatter.supportedCurrencies.forEach { code ->
                                    FilterChip(
                                        selected = currency == code,
                                        onClick = { currency = code },
                                        label = { Text(code) }
                                    )
                                }
                            }
                            Text("Preferred Language", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = language == "en",
                                    onClick = { language = "en" },
                                    label = { Text("English") }
                                )
                                FilterChip(
                                    selected = language == "bn",
                                    onClick = { language = "bn" },
                                    label = { Text("বাংলা (Bangla)") }
                                )
                            }
                            Text(
                                "Every new workspace is created as an isolated standard business account. Platform administrator access is managed strictly by authorized Super Admins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (validationError != null) {
                        Text(
                            validationError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    enabled = !isBusy,
                    onClick = {
                        when (step) {
                            0 -> {
                                if (name.trim().length < 2) {
                                    validationError = "Enter a business name (at least 2 characters)."
                                } else {
                                    validationError = null
                                    step = 1
                                }
                            }
                            1 -> {
                                if (email.trim().isEmpty() || !email.contains("@")) {
                                    validationError = "Enter a valid business email."
                                } else {
                                    validationError = null
                                    step = 2
                                }
                            }
                            else -> {
                                onComplete(
                                    Business(
                                        name = name.trim(),
                                        ownerName = ownerName.trim().ifBlank { "Owner" },
                                        email = email.trim(),
                                        phone = phone.trim(),
                                        address = address.trim(),
                                        country = country.trim(),
                                        city = city.trim(),
                                        category = category.trim(),
                                        website = website.trim(),
                                        taxId = taxId.trim(),
                                        logoDataUrl = logoDataUrl,
                                        currency = currency,
                                        language = language,
                                        privateOwnerWorkspace = false
                                    )
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp).testTag("wizard_next_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(if (step < 2) "Continue" else "Create Workspace")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.FormulaBasis
import com.example.domain.PetWeightCalculator
import com.example.ui.ManualFormState
import com.example.ui.components.BaseWeightResultHeroCard
import com.example.ui.components.GrowthCurveCard
import com.example.ui.components.TargetAgeProjectionCard
import com.example.ui.components.TierScaleCard

private data class QuickPreset(
    val label: String,
    val species: String,
    val rarity: String,
    val weightKg: String,
    val age: String
)

private val QUICK_PRESETS = listOf(
    QuickPreset("Glacier Turtle (Contoh)", "Glacier Turtle", "Divine", "18.36", "50"),
    QuickPreset("Huge Age 1", "Dragonfly", "Divine", "6.20", "1"),
    QuickPreset("Titanic Age 40", "Peacock", "Mythical", "38.50", "40"),
    QuickPreset("Godly Age 75", "Mimic Octopus", "Mythical", "71.20", "75")
)

@Composable
fun ManualScreen(
    form: ManualFormState,
    onSpeciesChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onAgeChange: (String) -> Unit,
    onTargetAgeChange: (Int) -> Unit,
    onBasisChange: (FormulaBasis) -> Unit,
    onPresetSelected: (species: String, rarity: String, weight: String, age: String) -> Unit,
    onSaveHistory: () -> Unit,
    onCopySummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val weightError = form.weightInput.isNotBlank() && PetWeightCalculator.parseDecimal(form.weightInput) == null
    val ageError = form.ageInput.isNotBlank() && PetWeightCalculator.parseAge(form.ageInput) == null
    val result = form.result

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Kalkulator Manual",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Masukkan berat dan umur pet saat ini untuk menghitung base weight dan proyeksi Age 100–125.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Input Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Data Pet Saat Ini",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        OutlinedTextField(
                            value = form.species,
                            onValueChange = onSpeciesChange,
                            label = { Text("Nama / Spesies Pet (Opsional)") },
                            placeholder = { Text("Contoh: Glacier Turtle") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_species_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = form.weightInput,
                                onValueChange = onWeightChange,
                                label = { Text("Weight (KG)") },
                                placeholder = { Text("18.36") },
                                singleLine = true,
                                isError = weightError,
                                supportingText = if (weightError) {
                                    { Text("Isi angka > 0") }
                                } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_weight_input")
                            )

                            OutlinedTextField(
                                value = form.ageInput,
                                onValueChange = onAgeChange,
                                label = { Text("Age") },
                                placeholder = { Text("50") },
                                singleLine = true,
                                isError = ageError,
                                supportingText = if (ageError) {
                                    { Text("0 – 500") }
                                } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manual_age_input")
                            )
                        }

                        Text(
                            text = "Preset Cepat:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QUICK_PRESETS.forEach { preset ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(100.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                        .clickable {
                                            onPresetSelected(
                                                preset.species,
                                                preset.rarity,
                                                preset.weightKg,
                                                preset.age
                                            )
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (result != null) {
                item {
                    BaseWeightResultHeroCard(
                        species = form.species.ifBlank { "Pet Grow a Garden" },
                        rarity = form.rarity,
                        nickname = form.nickname,
                        result = result,
                        basis = form.basis,
                        onBasisChange = onBasisChange,
                        onSaveClick = onSaveHistory,
                        onCopyClick = onCopySummary
                    )
                }

                item {
                    TierScaleCard(currentTier = result.tier)
                }

                item {
                    TargetAgeProjectionCard(
                        result = result,
                        onTargetAgeChange = onTargetAgeChange
                    )
                }

                item {
                    GrowthCurveCard(result = result)
                }
            }

            // Formula Explanation Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Perbedaan Age 1 (Hatch) & Age 0 (Base)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Di Grow a Garden, berat saat menetas (Age 1) = (Berat × 11) ÷ (Age + 10), sedangkan nilai dasar matematis (Age 0) = (Berat × 10) ÷ (Age + 10). Keduanya linear hingga Age 100–125.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

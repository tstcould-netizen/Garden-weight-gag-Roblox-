package com.example.domain

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.RarityDivine
import com.example.ui.theme.RarityLegendary
import com.example.ui.theme.RarityMythical
import com.example.ui.theme.RarityPrismatic
import com.example.ui.theme.RarityRare
import com.example.ui.theme.TierColossal
import com.example.ui.theme.TierGodly
import com.example.ui.theme.TierHuge
import com.example.ui.theme.TierLarge
import com.example.ui.theme.TierNormal
import com.example.ui.theme.TierSemiHuge
import com.example.ui.theme.TierSemiTitanic
import com.example.ui.theme.TierSmall
import com.example.ui.theme.TierTitanic
import java.util.Locale

enum class FormulaBasis(val label: String, val ageTag: String, val multiplier: Double) {
    AGE_1_HATCH("Hatch (Age 1)", "Age 1", 11.0),
    AGE_0_BASE("Base (Age 0)", "Age 0", 10.0)
}

enum class PetSizeTier(
    val displayName: String,
    val rangeLabel: String,
    val minHatchKg: Double,
    val descriptionId: String,
    val accentColor: Color
) {
    SMALL("Small", "< 1.00 KG", 0.0, "Ukuran mini, cocok untuk koleksi atau utility.", TierSmall),
    NORMAL("Normal", "1.00 – 1.99 KG", 1.0, "Ukuran standar hasil tetasan telur biasa.", TierNormal),
    LARGE("Large", "2.00 – 2.99 KG", 2.0, "Di atas rata-rata, pasif mulai terasa lebih cepat.", TierLarge),
    SEMI_HUGE("Semi-Huge", "3.00 – 4.99 KG", 3.0, "Cukup besar & populer untuk trade menengah ke atas.", TierSemiHuge),
    HUGE("Huge", "5.00 – 6.99 KG", 5.0, "Langka! Skala berat tinggi dengan nilai trade kuat.", TierHuge),
    SEMI_TITANIC("Semi-Titanic", "7.00 – 7.99 KG", 7.0, "Sangat besar, pasif jauh lebih cepat saat Age 100.", TierSemiTitanic),
    TITANIC("Titanic", "8.00 – 8.99 KG", 8.0, "Raksasa super langka incaran kolektor.", TierTitanic),
    GODLY("Godly", "9.00 – 9.99 KG", 9.0, "Tier elit mendekati 100 KG di Age 100.", TierGodly),
    COLOSSAL("Colossal", "≥ 10.00 KG", 10.0, "Ukuran kolosal ekstrem (> 100 KG di Age 100)!", TierColossal);

    companion object {
        fun fromHatchWeightAge1(hatchKg: Double): PetSizeTier = when {
            hatchKg < 1.0 -> SMALL
            hatchKg < 2.0 -> NORMAL
            hatchKg < 3.0 -> LARGE
            hatchKg < 5.0 -> SEMI_HUGE
            hatchKg < 7.0 -> HUGE
            hatchKg < 8.0 -> SEMI_TITANIC
            hatchKg < 9.0 -> TITANIC
            hatchKg < 10.0 -> GODLY
            else -> COLOSSAL
        }
    }
}

data class AgeMilestone(
    val age: Int,
    val weightKg: Double
)

data class PetWeightResult(
    val currentWeightKg: Double,
    val currentAge: Int,
    val hatchWeightAge1Kg: Double,
    val baseWeightAge0Kg: Double,
    val weightAtAge50Kg: Double,
    val weightAtAge100Kg: Double,
    val weightAtAge125Kg: Double,
    val targetAge: Int,
    val weightAtTargetAgeKg: Double,
    val tier: PetSizeTier,
    val milestones: List<AgeMilestone>
) {
    fun primaryWeight(basis: FormulaBasis): Double = when (basis) {
        FormulaBasis.AGE_1_HATCH -> hatchWeightAge1Kg
        FormulaBasis.AGE_0_BASE -> baseWeightAge0Kg
    }

    fun formulaExplanation(basis: FormulaBasis): String {
        val wStr = PetWeightCalculator.formatNumber(currentWeightKg)
        return when (basis) {
            FormulaBasis.AGE_1_HATCH ->
                "($wStr × 11) ÷ ($currentAge + 10) = ${PetWeightCalculator.formatKg(hatchWeightAge1Kg)}"
            FormulaBasis.AGE_0_BASE ->
                "($wStr × 10) ÷ ($currentAge + 10) = ${PetWeightCalculator.formatKg(baseWeightAge0Kg)}"
        }
    }
}

object PetWeightCalculator {
    private val MILESTONE_AGES = listOf(0, 1, 25, 50, 75, 100, 125)

    fun parseDecimal(input: String): Double? {
        val normalized = input
            .trim()
            .replace(",", ".")
            .replace("kg", "", ignoreCase = true)
            .replace(" ", "")
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 && it <= 5000.0 }
    }

    fun parseAge(input: String): Int? {
        val normalized = input.trim()
        return normalized.toIntOrNull()?.takeIf { it in 0..500 }
    }

    fun calculate(
        currentWeightKg: Double,
        currentAge: Int,
        targetAge: Int = 100
    ): PetWeightResult {
        val safeAge = currentAge.coerceIn(0, 500)
        val safeTarget = targetAge.coerceIn(0, 125)
        val denominator = safeAge + 10.0

        val baseAge0 = (currentWeightKg * 10.0) / denominator
        val hatchAge1 = (currentWeightKg * 11.0) / denominator
        val at50 = (currentWeightKg * 60.0) / denominator
        val at100 = (currentWeightKg * 110.0) / denominator
        val at125 = (currentWeightKg * 135.0) / denominator
        val atTarget = (currentWeightKg * (safeTarget + 10.0)) / denominator

        val milestones = MILESTONE_AGES.map { age ->
            AgeMilestone(
                age = age,
                weightKg = (currentWeightKg * (age + 10.0)) / denominator
            )
        }

        return PetWeightResult(
            currentWeightKg = currentWeightKg,
            currentAge = safeAge,
            hatchWeightAge1Kg = hatchAge1,
            baseWeightAge0Kg = baseAge0,
            weightAtAge50Kg = at50,
            weightAtAge100Kg = at100,
            weightAtAge125Kg = at125,
            targetAge = safeTarget,
            weightAtTargetAgeKg = atTarget,
            tier = PetSizeTier.fromHatchWeightAge1(hatchAge1),
            milestones = milestones
        )
    }

    fun formatNumber(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun formatKg(value: Double): String = "${formatNumber(value)} KG"

    fun buildTradeSummary(
        species: String,
        nickname: String,
        rarity: String,
        mutation: String,
        result: PetWeightResult
    ): String = buildString {
        val title = buildString {
            append(species.ifBlank { "Grow a Garden Pet" })
            if (rarity.isNotBlank()) append(" [$rarity]")
        }
        appendLine(title)
        if (nickname.isNotBlank()) appendLine("Nama: $nickname")
        appendLine("Current: ${formatKg(result.currentWeightKg)} (Age ${result.currentAge})")
        appendLine("Hatch Weight (Age 1): ${formatKg(result.hatchWeightAge1Kg)}")
        appendLine("Base Weight (Age 0): ${formatKg(result.baseWeightAge0Kg)}")
        appendLine("Tier: ${result.tier.displayName}")
        appendLine("Proyeksi Age 100: ${formatKg(result.weightAtAge100Kg)}")
        append("Proyeksi Age 125: ${formatKg(result.weightAtAge125Kg)}")
        if (mutation.isNotBlank()) {
            appendLine()
            append("Mutasi: $mutation")
        }
    }

    fun rarityAccent(rarity: String): Color {
        val r = rarity.lowercase(Locale.ROOT)
        return when {
            "divine" in r -> RarityDivine
            "prismatic" in r -> RarityPrismatic
            "mythic" in r -> RarityMythical
            "legendary" in r -> RarityLegendary
            "rare" in r -> RarityRare
            else -> TierNormal
        }
    }
}

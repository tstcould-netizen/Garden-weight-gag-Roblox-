package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.PetCalculationEntity
import com.example.data.PetCardScanner
import com.example.data.PetHistoryRepository
import com.example.data.ScannedPetCard
import com.example.domain.FormulaBasis
import com.example.domain.PetWeightCalculator
import com.example.domain.PetWeightResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "GardenWeightVM"

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Analyzing : ScanUiState
    data class Success(val card: ScannedPetCard) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

data class ScanFormState(
    val selectedImageUri: Uri? = null,
    val species: String = "",
    val rarity: String = "",
    val nickname: String = "",
    val weightInput: String = "",
    val ageInput: String = "",
    val targetAge: Int = 100,
    val expText: String = "",
    val hungerText: String = "",
    val mutationName: String = "",
    val mutationNote: String = "",
    val passiveSummary: String = "",
    val confidenceNote: String = "",
    val basis: FormulaBasis = FormulaBasis.AGE_1_HATCH,
    val isPetCardWarning: Boolean = false
) {
    val parsedWeight: Double? get() = PetWeightCalculator.parseDecimal(weightInput)
    val parsedAge: Int? get() = PetWeightCalculator.parseAge(ageInput)
    val result: PetWeightResult?
        get() {
            val w = parsedWeight ?: return null
            val a = parsedAge ?: return null
            return PetWeightCalculator.calculate(w, a, targetAge)
        }
}

data class ManualFormState(
    val species: String = "",
    val rarity: String = "",
    val nickname: String = "",
    val mutationName: String = "",
    val weightInput: String = "18.36",
    val ageInput: String = "50",
    val targetAge: Int = 100,
    val basis: FormulaBasis = FormulaBasis.AGE_1_HATCH
) {
    val parsedWeight: Double? get() = PetWeightCalculator.parseDecimal(weightInput)
    val parsedAge: Int? get() = PetWeightCalculator.parseAge(ageInput)
    val result: PetWeightResult?
        get() {
            val w = parsedWeight ?: return null
            val a = parsedAge ?: return null
            return PetWeightCalculator.calculate(w, a, targetAge)
        }
}

class GardenWeightViewModel(application: Application) : AndroidViewModel(application) {
    private val scanner = PetCardScanner()
    private val repository = PetHistoryRepository(
        AppDatabase.getInstance(application).petCalculationDao()
    )

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _scanForm = MutableStateFlow(ScanFormState())
    val scanForm: StateFlow<ScanFormState> = _scanForm.asStateFlow()

    private val _manualForm = MutableStateFlow(ManualFormState())
    val manualForm: StateFlow<ManualFormState> = _manualForm.asStateFlow()

    val historyEntries: StateFlow<List<PetCalculationEntity>> = repository.allEntries
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var pendingCameraUri: Uri? = null

    fun createCameraPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "scan_photos").apply { mkdirs() }
        val photoFile = File(dir, "pet_scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        ).also { pendingCameraUri = it }
    }

    fun consumePendingCameraUri(): Uri? = pendingCameraUri

    fun onPhotoSelected(uri: Uri) {
        _scanForm.update {
            ScanFormState(
                selectedImageUri = uri,
                basis = it.basis,
                targetAge = it.targetAge
            )
        }
        analyzeSelectedPhoto(uri)
    }

    fun retryAnalysis() {
        val uri = _scanForm.value.selectedImageUri ?: return
        analyzeSelectedPhoto(uri)
    }

    private fun analyzeSelectedPhoto(uri: Uri) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Analyzing
            try {
                val card = scanner.analyzePetPhoto(getApplication(), uri)
                _scanForm.update { current ->
                    current.copy(
                        species = card.petSpecies,
                        rarity = card.rarity,
                        nickname = card.nickname,
                        weightInput = card.currentWeightKg?.let { PetWeightCalculator.formatNumber(it) } ?: "",
                        ageInput = card.currentAge?.toString() ?: "",
                        expText = card.expText,
                        hungerText = card.hungerText,
                        mutationName = card.mutationName,
                        mutationNote = card.mutationNote,
                        passiveSummary = card.passiveSummary,
                        confidenceNote = card.confidenceNote,
                        isPetCardWarning = !card.isPetCard
                    )
                }
                _scanState.value = ScanUiState.Success(card)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Pet scan timed out after fallback", e)
                _scanState.value = ScanUiState.Error(
                    "Waktu pemindaian habis. Pastikan koneksi internet aktif lalu coba lagi."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to scan pet card photo", e)
                val friendly = when {
                    e.message.orEmpty().contains("app check", ignoreCase = true) ||
                        e.message.orEmpty().contains("403") ->
                        "Verifikasi layanan AI gagal (403 App Check). Pastikan aplikasi berjalan dari build terbaru."
                    else -> e.localizedMessage
                        ?: "Gagal membaca foto pet. Coba gunakan foto yang lebih terang dan lurus."
                }
                _scanState.value = ScanUiState.Error(friendly)
            }
        }
    }

    fun updateScanWeight(value: String) {
        _scanForm.update { it.copy(weightInput = value) }
    }

    fun updateScanAge(value: String) {
        _scanForm.update { it.copy(ageInput = value) }
    }

    fun updateScanSpecies(value: String) {
        _scanForm.update { it.copy(species = value) }
    }

    fun updateScanTargetAge(age: Int) {
        _scanForm.update { it.copy(targetAge = age.coerceIn(1, 125)) }
    }

    fun updateScanBasis(basis: FormulaBasis) {
        _scanForm.update { it.copy(basis = basis) }
    }

    fun clearScan() {
        _scanForm.value = ScanFormState()
        _scanState.value = ScanUiState.Idle
    }

    fun updateManualSpecies(value: String) {
        _manualForm.update { it.copy(species = value) }
    }

    fun updateManualWeight(value: String) {
        _manualForm.update { it.copy(weightInput = value) }
    }

    fun updateManualAge(value: String) {
        _manualForm.update { it.copy(ageInput = value) }
    }

    fun updateManualTargetAge(age: Int) {
        _manualForm.update { it.copy(targetAge = age.coerceIn(1, 125)) }
    }

    fun updateManualBasis(basis: FormulaBasis) {
        _manualForm.update { it.copy(basis = basis) }
    }

    fun applyManualPreset(species: String, rarity: String, weightKg: String, age: String) {
        _manualForm.update {
            it.copy(
                species = species,
                rarity = rarity,
                nickname = "",
                mutationName = "",
                weightInput = weightKg,
                ageInput = age
            )
        }
    }

    fun saveScanToHistory() {
        val form = _scanForm.value
        val result = form.result ?: return
        viewModelScope.launch {
            repository.save(
                PetCalculationEntity(
                    species = form.species.ifBlank { "Pet Grow a Garden" },
                    rarity = form.rarity,
                    nickname = form.nickname,
                    mutationName = form.mutationName,
                    currentWeightKg = result.currentWeightKg,
                    currentAge = result.currentAge,
                    hatchWeightAge1Kg = result.hatchWeightAge1Kg,
                    baseWeightAge0Kg = result.baseWeightAge0Kg,
                    weightAtAge100Kg = result.weightAtAge100Kg,
                    tierName = result.tier.displayName,
                    source = "Scan AI"
                )
            )
            _toastMessage.tryEmit("Hasil pindaian disimpan ke Riwayat")
        }
    }

    fun saveManualToHistory() {
        val form = _manualForm.value
        val result = form.result ?: return
        viewModelScope.launch {
            repository.save(
                PetCalculationEntity(
                    species = form.species.ifBlank { "Perhitungan Manual" },
                    rarity = form.rarity,
                    nickname = form.nickname,
                    mutationName = form.mutationName,
                    currentWeightKg = result.currentWeightKg,
                    currentAge = result.currentAge,
                    hatchWeightAge1Kg = result.hatchWeightAge1Kg,
                    baseWeightAge0Kg = result.baseWeightAge0Kg,
                    weightAtAge100Kg = result.weightAtAge100Kg,
                    tierName = result.tier.displayName,
                    source = "Manual"
                )
            )
            _toastMessage.tryEmit("Perhitungan disimpan ke Riwayat")
        }
    }

    fun loadHistoryIntoManual(entry: PetCalculationEntity) {
        _manualForm.value = ManualFormState(
            species = entry.species,
            rarity = entry.rarity,
            nickname = entry.nickname,
            mutationName = entry.mutationName,
            weightInput = PetWeightCalculator.formatNumber(entry.currentWeightKg),
            ageInput = entry.currentAge.toString(),
            targetAge = 100
        )
    }

    fun deleteHistoryItem(id: Int) {
        viewModelScope.launch {
            repository.deleteById(id)
            _toastMessage.tryEmit("Item dihapus dari Riwayat")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAll()
            _toastMessage.tryEmit("Semua riwayat telah dibersihkan")
        }
    }

    fun notifyCopied() {
        _toastMessage.tryEmit("Ringkasan disalin ke clipboard")
    }
}

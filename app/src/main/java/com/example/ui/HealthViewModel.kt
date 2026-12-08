package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.MedicalJournalApp
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import com.example.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.FormBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.workers.HealthAlertsWorker
import com.example.workers.MedicationReminderWorker
import java.util.concurrent.TimeUnit

class HealthViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MedicalJournalApp
    private val repository = app.repository
    private val sharedPrefs = app.getSharedPreferences("medical_journal_prefs", Context.MODE_PRIVATE)

    // --- Bottom Navigation State ---
    private val _selectedTab = MutableStateFlow("home")
    val selectedTab: StateFlow<String> = _selectedTab.asStateFlow()

    fun selectTab(tab: String) {
        _selectedTab.value = tab
    }

    // --- Settings States ---
    private val _language = MutableStateFlow(sharedPrefs.getString("lang", "en") ?: "en")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _theme = MutableStateFlow(sharedPrefs.getString("theme", "dark") ?: "dark")
    val theme: StateFlow<String> = _theme.asStateFlow()

    private val _heightCm = MutableStateFlow(sharedPrefs.getFloat("heightCm", 174.0f))
    val heightCm: StateFlow<Float> = _heightCm.asStateFlow()

    private val _aiProvider = MutableStateFlow(sharedPrefs.getString("aiProvider", "Gemini") ?: "Gemini")
    val aiProvider: StateFlow<String> = _aiProvider.asStateFlow()

    private val _modelName = MutableStateFlow(sharedPrefs.getString("modelName", "gemini-3.5-flash") ?: "gemini-3.5-flash")
    val modelName: StateFlow<String> = _modelName.asStateFlow()

    private val _apiKey = MutableStateFlow(sharedPrefs.getString("apiKey", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _manualDriveToken = MutableStateFlow(sharedPrefs.getString("manual_drive_token", "") ?: "")
    val manualDriveToken: StateFlow<String> = _manualDriveToken.asStateFlow()

    fun updateManualDriveToken(token: String) {
        _manualDriveToken.value = token
        sharedPrefs.edit().putString("manual_drive_token", token).apply()
    }

    private val _googleClientId = MutableStateFlow(sharedPrefs.getString("google_client_id", DEFAULT_GOOGLE_CLIENT_ID) ?: DEFAULT_GOOGLE_CLIENT_ID)
    val googleClientId: StateFlow<String> = _googleClientId.asStateFlow()

    fun updateGoogleClientId(clientId: String) {
        _googleClientId.value = clientId
        sharedPrefs.edit().putString("google_client_id", clientId).apply()
    }

    // The bundled default Client ID is a placeholder and is not registered with any
    // Google Cloud project, so Google always returns "Error 401: invalid_client" for it.
    // Users must create their own OAuth Web Application Client ID to use Drive sync.
    fun isUsingPlaceholderClientId(): Boolean {
        val current = _googleClientId.value.trim()
        return current.isEmpty() || current == DEFAULT_GOOGLE_CLIENT_ID
    }

    companion object {
        const val DEFAULT_GOOGLE_CLIENT_ID = "1046908332468-bgcrp7ve4776u26j5it93fef6n6hco2q.apps.googleusercontent.com"
        private const val NOTIF_ID_DANGER = 1000
    }

    // --- Danger alerts ---
    private val _dangerAlert = MutableStateFlow<DangerAlert?>(null)
    val dangerAlert: StateFlow<DangerAlert?> = _dangerAlert.asStateFlow()

    fun dismissDangerAlert() { _dangerAlert.value = null }

    private fun evaluateBpDanger(systolic: Int, diastolic: Int, heartRate: Int) {
        _dangerAlert.value = when {
            systolic >= 180 || diastolic >= 120 -> DangerAlert(
                DangerSeverity.CRISIS, "Hypertensive Crisis",
                "BP at $systolic/$diastolic mmHg is a medical emergency. Seek emergency care immediately."
            )
            systolic >= 140 || diastolic >= 90 -> DangerAlert(
                DangerSeverity.HIGH, "Stage 2 High Blood Pressure",
                "BP at $systolic/$diastolic mmHg is very high. Contact your doctor today."
            )
            systolic < 90 || diastolic < 60 -> DangerAlert(
                DangerSeverity.WARNING, "Low Blood Pressure",
                "BP at $systolic/$diastolic mmHg is low. Rest and monitor for dizziness or fainting."
            )
            heartRate > 130 -> DangerAlert(
                DangerSeverity.WARNING, "Elevated Heart Rate",
                "Heart rate at $heartRate bpm is high. If at rest, contact your doctor."
            )
            heartRate < 45 -> DangerAlert(
                DangerSeverity.WARNING, "Low Heart Rate",
                "Heart rate at $heartRate bpm is very low. If at rest, consult your doctor."
            )
            else -> null
        }
        _dangerAlert.value?.let { sendDangerNotification(it) }
    }

    private fun evaluateBloodSugarDanger(valueMgDl: Float) {
        _dangerAlert.value = when {
            valueMgDl < 70f -> DangerAlert(
                DangerSeverity.CRISIS, "Hypoglycemia",
                "Blood sugar at ${valueMgDl.toInt()} mg/dL is dangerously low. Consume fast-acting glucose immediately."
            )
            valueMgDl > 250f -> DangerAlert(
                DangerSeverity.HIGH, "Very High Blood Sugar",
                "Blood sugar at ${valueMgDl.toInt()} mg/dL is very high. Check for ketones and contact your doctor."
            )
            valueMgDl > 180f -> DangerAlert(
                DangerSeverity.WARNING, "Elevated Blood Sugar",
                "Blood sugar at ${valueMgDl.toInt()} mg/dL is above target range. Review recent meals and medication."
            )
            else -> null
        }
        _dangerAlert.value?.let { sendDangerNotification(it) }
    }

    private fun sendDangerNotification(alert: DangerAlert) {
        val ctx = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (!nm.areNotificationsEnabled()) return
        }
        val notification = NotificationCompat.Builder(ctx, MedicalJournalApp.CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(alert.title)
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setPriority(
                if (alert.severity == DangerSeverity.CRISIS) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_HIGH
            )
            .setAutoCancel(true)
            .build()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID_DANGER, notification)
    }

    fun scheduleDailyPatternCheck() {
        val request = PeriodicWorkRequestBuilder<HealthAlertsWorker>(1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(getApplication())
            .enqueueUniquePeriodicWork(
                HealthAlertsWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }

    // Runs every 15 minutes (WorkManager's minimum periodic interval) and checks the live
    // medication list each time for reminders due in the current window — this means per-
    // medication custom times just work without any per-medication job bookkeeping on
    // add/edit/delete; medications without a custom time keep the old once-daily default.
    fun scheduleMedicationReminder() {
        val request = PeriodicWorkRequestBuilder<MedicationReminderWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(getApplication())
            .enqueueUniquePeriodicWork(
                MedicationReminderWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }

    private val _googleAccountEmail = MutableStateFlow(sharedPrefs.getString("google_account_email", "") ?: "")
    val googleAccountEmail: StateFlow<String> = _googleAccountEmail.asStateFlow()

    private val _isGoogleSignedIn = MutableStateFlow(!sharedPrefs.getString("google_oauth2_refresh_token", "").isNullOrEmpty())
    val isGoogleSignedIn: StateFlow<Boolean> = _isGoogleSignedIn.asStateFlow()

    // --- Search query state ---
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // --- Active profile (0 = main user; else FamilyMemberProfile.id) ---
    private val _activeProfileId = MutableStateFlow(0)
    val activeProfileId: StateFlow<Int> = _activeProfileId.asStateFlow()

    private val _activeProfileName = MutableStateFlow("")
    val activeProfileName: StateFlow<String> = _activeProfileName.asStateFlow()

    fun setActiveProfile(member: FamilyMemberProfile?) {
        _activeProfileId.value = member?.id ?: 0
        _activeProfileName.value = member?.name ?: ""
    }

    private fun <T> Flow<List<T>>.forActiveProfile(profileOf: (T) -> Int): StateFlow<List<T>> =
        combine(this, _activeProfileId) { list, pid -> list.filter { profileOf(it) == pid } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Flows from DB (filtered to the active profile) ---
    val bloodPressureRecords: StateFlow<List<BloodPressureRecord>> =
        repository.allBloodPressure.forActiveProfile { it.profileId }

    val weightRecords: StateFlow<List<WeightRecord>> =
        repository.allWeight.forActiveProfile { it.profileId }

    val medications: StateFlow<List<MedicationRecord>> =
        repository.allMedications.forActiveProfile { it.profileId }

    val symptoms: StateFlow<List<SymptomRecord>> =
        repository.allSymptoms.forActiveProfile { it.profileId }

    val sleepRecords: StateFlow<List<SleepRecord>> =
        repository.allSleep.forActiveProfile { it.profileId }

    val labResults: StateFlow<List<LabResultRecord>> =
        repository.allLabResults.forActiveProfile { it.profileId }

    val lifestyleRecords: StateFlow<List<LifestyleRecord>> =
        repository.allLifestyle.forActiveProfile { it.profileId }

    val attachments: StateFlow<List<AttachmentRecord>> =
        repository.allAttachments.forActiveProfile { it.profileId }

    val emergencyInfo: StateFlow<EmergencyInfo?> = repository.emergencyInfo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val bloodSugarRecords: StateFlow<List<BloodSugarRecord>> =
        repository.allBloodSugar.forActiveProfile { it.profileId }

    val moodRecords: StateFlow<List<MoodRecord>> =
        repository.allMoods.forActiveProfile { it.profileId }

    val medicationDoses: StateFlow<List<MedicationDoseRecord>> =
        repository.allMedicationDoses.forActiveProfile { it.profileId }

    val heightRecords: StateFlow<List<HeightRecord>> =
        repository.allHeights.forActiveProfile { it.profileId }

    val periodRecords: StateFlow<List<PeriodRecord>> =
        repository.allPeriods.forActiveProfile { it.profileId }

    val vaccinations: StateFlow<List<VaccinationRecord>> =
        repository.allVaccinations.forActiveProfile { it.profileId }

    val familyMembers: StateFlow<List<FamilyMemberProfile>> = repository.allFamilyMembers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appointments: StateFlow<List<AppointmentRecord>> = repository.allAppointments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Water goal (ml/day) stored in SharedPrefs
    private val _waterGoalMl = MutableStateFlow(sharedPrefs.getInt("waterGoalMl", 2000))
    val waterGoalMl: StateFlow<Int> = _waterGoalMl.asStateFlow()

    fun updateWaterGoal(ml: Int) {
        _waterGoalMl.value = ml
        sharedPrefs.edit().putInt("waterGoalMl", ml).apply()
    }

    // Weekly AI narrative
    private val _weeklyNarrative = MutableStateFlow("")
    val weeklyNarrative: StateFlow<String> = _weeklyNarrative.asStateFlow()

    private val _weeklyNarrativeLoading = MutableStateFlow(false)
    val weeklyNarrativeLoading: StateFlow<Boolean> = _weeklyNarrativeLoading.asStateFlow()

    // --- Blood Pressure pattern analysis (sleep, smoking, activity correlation) ---
    val bpCorrelationData: StateFlow<BpCorrelationData> = combine(
        bloodPressureRecords, sleepRecords, lifestyleRecords
    ) { bpList, sleepList, lifestyleList ->
        val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val sleepByDay = sleepList.groupBy { dayFormat.format(Date(it.timestamp)) }
            .mapValues { (_, recs) -> recs.sumOf { it.hours.toDouble() }.toFloat() }

        val smokingByDay = lifestyleList.filter { it.type == "smoking" }
            .groupBy { dayFormat.format(Date(it.timestamp)) }
            .mapValues { (_, recs) -> recs.sumOf { it.amount.toDouble() }.toFloat() }

        val exerciseByDay = lifestyleList.filter { it.type == "exercise" }
            .groupBy { dayFormat.format(Date(it.timestamp)) }
            .mapValues { (_, recs) -> recs.sumOf { it.amount.toDouble() }.toFloat() }

        val sleepOrder = listOf("<6h", "6-10h", ">10h")
        val smokingOrder = listOf("0-5", "6-10", "11-20", ">20")
        val activityOrder = listOf("Active", "No Activity")

        val sleepItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val smokingItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val activityItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val sleepSmokingItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val sleepActivityItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val smokingActivityItems = mutableListOf<Pair<String, BloodPressureRecord>>()
        val allThreeItems = mutableListOf<Pair<String, BloodPressureRecord>>()

        for (bp in bpList) {
            val dayKey = dayFormat.format(Date(bp.timestamp))
            val sleepHours = sleepByDay[dayKey]
            val smokingCount = smokingByDay[dayKey] ?: 0f
            val exerciseMinutes = exerciseByDay[dayKey] ?: 0f

            val smokingLabel = smokingBucketLabel(smokingCount)
            val activityLabel = activityBucketLabel(exerciseMinutes)
            smokingItems.add(smokingLabel to bp)
            activityItems.add(activityLabel to bp)
            smokingActivityItems.add("$smokingLabel + $activityLabel" to bp)

            if (sleepHours != null) {
                val sleepLabel = sleepBucketLabel(sleepHours)
                sleepItems.add(sleepLabel to bp)
                sleepSmokingItems.add("$sleepLabel + $smokingLabel" to bp)
                sleepActivityItems.add("$sleepLabel + $activityLabel" to bp)
                allThreeItems.add("$sleepLabel + $smokingLabel + $activityLabel" to bp)
            }
        }

        BpCorrelationData(
            bySleep = buildBpBuckets(sleepItems, sleepOrder),
            bySmoking = buildBpBuckets(smokingItems, smokingOrder),
            byActivity = buildBpBuckets(activityItems, activityOrder),
            bySleepSmoking = buildBpBuckets(sleepSmokingItems, sleepOrder.flatMap { s -> smokingOrder.map { c -> "$s + $c" } }),
            bySleepActivity = buildBpBuckets(sleepActivityItems, sleepOrder.flatMap { s -> activityOrder.map { a -> "$s + $a" } }),
            bySmokingActivity = buildBpBuckets(smokingActivityItems, smokingOrder.flatMap { c -> activityOrder.map { a -> "$c + $a" } }),
            byAllThree = buildBpBuckets(allThreeItems, sleepOrder.flatMap { s -> smokingOrder.flatMap { c -> activityOrder.map { a -> "$s + $c + $a" } } })
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BpCorrelationData())

    private val _lastLocalBackupTime = MutableStateFlow(sharedPrefs.getLong("last_local_backup_time", 0L))
    val lastLocalBackupTime: StateFlow<Long> = _lastLocalBackupTime.asStateFlow()

    private val _lastDriveBackupTime = MutableStateFlow(sharedPrefs.getLong("last_drive_backup_time", 0L))
    val lastDriveBackupTime: StateFlow<Long> = _lastDriveBackupTime.asStateFlow()

    private val _lastDoctorExportTime = MutableStateFlow(sharedPrefs.getLong("last_doctor_export_time", 0L))
    val lastDoctorExportTime: StateFlow<Long> = _lastDoctorExportTime.asStateFlow()

    private val _googleDriveSyncStatus = MutableStateFlow("Not Connected")
    val googleDriveSyncStatus: StateFlow<String> = _googleDriveSyncStatus.asStateFlow()

    private val _googleDriveIsSyncing = MutableStateFlow(false)
    val googleDriveIsSyncing: StateFlow<Boolean> = _googleDriveIsSyncing.asStateFlow()



    // --- Database Operations ---
    fun addBloodSugar(value: Float, unit: String = "mg/dL", category: String, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertBloodSugar(
                BloodSugarRecord(
                    profileId = _activeProfileId.value,
                    value = value,
                    unit = unit,
                    category = category,
                    notes = notes,
                    timestamp = timestamp
                )
            )
            evaluateBloodSugarDanger(normalizeBloodSugarToMgDl(value, unit))
        }
    }

    fun deleteBloodSugar(record: BloodSugarRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteBloodSugar(record)
        }
    }

    fun updateBloodSugar(record: BloodSugarRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertBloodSugar(record)
            evaluateBloodSugarDanger(normalizeBloodSugarToMgDl(record.value, record.unit))
        }
    }

    fun addBloodPressure(systolic: Int, diastolic: Int, heartRate: Int, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertBloodPressure(
                BloodPressureRecord(
                    profileId = _activeProfileId.value,
                    systolic = systolic,
                    diastolic = diastolic,
                    heartRate = heartRate,
                    timestamp = timestamp,
                    notes = notes
                )
            )
            evaluateBpDanger(systolic, diastolic, heartRate)
        }
    }

    fun deleteBloodPressure(record: BloodPressureRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteBloodPressure(record)
        }
    }

    fun updateBloodPressure(record: BloodPressureRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertBloodPressure(record)
            evaluateBpDanger(record.systolic, record.diastolic, record.heartRate)
        }
    }

    fun addWeight(weightKg: Float, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertWeight(
                WeightRecord(
                    profileId = _activeProfileId.value,
                    weightKg = weightKg,
                    timestamp = timestamp,
                    notes = notes
                )
            )
        }
    }

    fun deleteWeight(record: WeightRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteWeight(record)
        }
    }

    fun updateWeight(record: WeightRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertWeight(record)
        }
    }

    fun addMedication(
        name: String, dosage: String, frequency: String, isActive: Boolean,
        reminderTimeMinutes: Int? = null, reminderEnabled: Boolean = true
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertMedication(
                MedicationRecord(
                    profileId = _activeProfileId.value,
                    name = name,
                    dosage = dosage,
                    frequency = frequency,
                    isActive = isActive,
                    reminderTimeMinutes = reminderTimeMinutes,
                    reminderEnabled = reminderEnabled
                )
            )
        }
    }

    fun deleteMedication(record: MedicationRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteMedication(record)
        }
    }

    fun updateMedication(record: MedicationRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertMedication(record)
        }
    }

    fun addSymptom(symptomName: String, severity: String, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertSymptom(
                SymptomRecord(
                    profileId = _activeProfileId.value,
                    symptomName = symptomName,
                    severity = severity,
                    timestamp = timestamp,
                    notes = notes
                )
            )
        }
    }

    fun deleteSymptom(record: SymptomRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSymptom(record)
        }
    }

    fun updateSymptom(record: SymptomRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertSymptom(record)
        }
    }

    fun addSleep(hours: Float, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertSleep(
                SleepRecord(
                    profileId = _activeProfileId.value,
                    hours = hours,
                    timestamp = timestamp,
                    notes = notes
                )
            )
        }
    }

    fun deleteSleep(record: SleepRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSleep(record)
        }
    }

    fun updateSleep(record: SleepRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertSleep(record)
        }
    }

    fun addLabResult(testName: String, value: Float, unit: String, referenceRange: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertLabResult(
                LabResultRecord(
                    profileId = _activeProfileId.value,
                    testName = testName,
                    value = value,
                    unit = unit,
                    referenceRange = referenceRange,
                    timestamp = timestamp
                )
            )
        }
    }

    fun deleteLabResult(record: LabResultRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteLabResult(record)
        }
    }

    fun updateLabResult(record: LabResultRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertLabResult(record)
        }
    }

    fun quickAddWater() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertLifestyle(
                LifestyleRecord(
                    profileId = _activeProfileId.value,
                    type = "water",
                    amount = 250f,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun addLifestyleEntry(type: String, amount: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertLifestyle(
                LifestyleRecord(
                    profileId = _activeProfileId.value,
                    type = type,
                    amount = amount,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteLifestyle(record: LifestyleRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteLifestyle(record)
        }
    }

    fun addAttachment(title: String, fileUri: String, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // Copy into app storage so the file survives permission loss and is
            // always readable for ZIP export
            val storedUri = try {
                val ctx = getApplication<Application>().applicationContext
                val ext = fileUri.substringAfterLast('.', "").take(5)
                val dir = File(ctx.filesDir, "attachments").apply { mkdirs() }
                val dest = File(dir, "att_${System.currentTimeMillis()}" + if (ext.isNotEmpty()) ".$ext" else "")
                ctx.contentResolver.openInputStream(Uri.parse(fileUri))?.use { input ->
                    dest.outputStream().use { input.copyTo(it) }
                }
                if (dest.exists() && dest.length() > 0) Uri.fromFile(dest).toString() else fileUri
            } catch (e: Exception) {
                Log.w("Attachment", "Copy to app storage failed, keeping original URI: ${e.localizedMessage}")
                fileUri
            }
            repository.insertAttachment(
                AttachmentRecord(
                    profileId = _activeProfileId.value,
                    title = title,
                    fileUri = storedUri,
                    notes = notes,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteAttachment(record: AttachmentRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAttachment(record)
        }
    }

    fun saveEmergencyCard(
        fullName: String,
        bloodType: String,
        chronicConditions: String,
        allergies: String,
        contactName: String,
        contactPhone: String,
        additionalNotes: String,
        sex: String,
        numberOfChildren: Int,
        dateOfBirth: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertEmergencyInfo(
                EmergencyInfo(
                    fullName = fullName,
                    bloodType = bloodType,
                    chronicConditions = chronicConditions,
                    allergies = allergies,
                    contactName = contactName,
                    contactPhone = contactPhone,
                    additionalNotes = additionalNotes,
                    sex = sex,
                    numberOfChildren = numberOfChildren,
                    dateOfBirth = dateOfBirth
                )
            )
        }
    }

    // --- Mood ---
    fun addMood(score: Int, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertMood(MoodRecord(score = score, notes = notes, profileId = _activeProfileId.value))
        }
    }

    fun deleteMood(record: MoodRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteMood(record) }
    }

    // --- Medication Dose Log ---
    fun logMedicationDose(medication: com.example.data.MedicationRecord, taken: Boolean, notes: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertMedicationDose(
                MedicationDoseRecord(
                    profileId = _activeProfileId.value,
                    medicationId = medication.id,
                    medicationName = medication.name,
                    taken = taken,
                    notes = notes
                )
            )
        }
    }

    fun deleteMedicationDose(record: MedicationDoseRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteMedicationDose(record) }
    }

    // --- Onboarding ---
    val onboardingCompleted: Boolean get() = sharedPrefs.getBoolean("onboarding_completed", false)

    fun markOnboardingComplete() {
        sharedPrefs.edit().putBoolean("onboarding_completed", true).apply()
    }

    // --- App Lock (biometric / PIN) ---
    private val _appLockEnabled = MutableStateFlow(sharedPrefs.getBoolean("app_lock_enabled", false))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    fun setAppLockEnabled(enabled: Boolean) {
        _appLockEnabled.value = enabled
        sharedPrefs.edit().putBoolean("app_lock_enabled", enabled).apply()
    }

    fun hasAppLockPin(): Boolean = sharedPrefs.getString("app_lock_pin_hash", null) != null

    private fun hashPin(pin: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(pin.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun setAppLockPin(pin: String) {
        sharedPrefs.edit().putString("app_lock_pin_hash", hashPin(pin)).apply()
    }

    fun verifyAppLockPin(pin: String): Boolean {
        val stored = sharedPrefs.getString("app_lock_pin_hash", null) ?: return false
        return stored == hashPin(pin)
    }

    fun clearAppLockPin() {
        sharedPrefs.edit().remove("app_lock_pin_hash").apply()
        setAppLockEnabled(false)
    }

    fun completeOnboarding(info: EmergencyInfo, heightCm: Float, weightKg: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertEmergencyInfo(info)
            if (weightKg > 0f) {
                repository.insertWeight(WeightRecord(weightKg = weightKg, timestamp = System.currentTimeMillis(), notes = "Initial weight"))
            }
        }
        sharedPrefs.edit()
            .putBoolean("onboarding_completed", true)
            .putFloat("heightCm", heightCm)
            .apply()
        // emergencyInfo state updates automatically via Room's Flow
    }

    // --- Family Members ---
    fun addFamilyMember(
        name: String, relationship: String, dateOfBirth: String, bloodType: String, notes: String,
        sex: String = "", chronicConditions: String = "", allergies: String = "",
        emergencyContactName: String = "", emergencyContactPhone: String = "",
        heightCm: Float = 0f, weightKg: Float = 0f
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertFamilyMember(
                FamilyMemberProfile(
                    name = name, relationship = relationship, dateOfBirth = dateOfBirth,
                    bloodType = bloodType, notes = notes, sex = sex,
                    chronicConditions = chronicConditions, allergies = allergies,
                    emergencyContactName = emergencyContactName, emergencyContactPhone = emergencyContactPhone,
                    heightCm = heightCm, weightKg = weightKg
                )
            )
        }
    }

    fun updateFamilyMember(profile: FamilyMemberProfile) {
        viewModelScope.launch(Dispatchers.IO) { repository.insertFamilyMember(profile) }
    }

    fun deleteFamilyMember(profile: FamilyMemberProfile) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteFamilyMember(profile) }
    }

    // --- Appointments ---
    fun addAppointment(title: String, type: String, dateTimestamp: Long, notes: String,
                       profileId: Int = 0, profileName: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertAppointment(
                AppointmentRecord(title = title, type = type, dateTimestamp = dateTimestamp,
                    notes = notes, profileId = profileId, profileName = profileName)
            )
        }
    }

    fun updateAppointment(record: AppointmentRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.updateAppointment(record) }
    }

    fun deleteAppointment(record: AppointmentRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteAppointment(record) }
    }

    fun toggleAppointmentComplete(record: AppointmentRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateAppointment(record.copy(isCompleted = !record.isCompleted))
        }
    }

    // --- Height (child growth tracking) ---
    fun addHeight(heightCm: Float, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertHeight(
                HeightRecord(
                    profileId = _activeProfileId.value,
                    heightCm = heightCm,
                    timestamp = timestamp,
                    notes = notes
                )
            )
        }
    }

    fun updateHeight(record: HeightRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.insertHeight(record) }
    }

    fun deleteHeight(record: HeightRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteHeight(record) }
    }

    // --- Vaccinations (child growth tracking) ---
    fun addVaccination(vaccineName: String, doseNumber: Int, scheduledDate: Long?, administeredDate: Long?, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertVaccination(
                VaccinationRecord(
                    profileId = _activeProfileId.value,
                    vaccineName = vaccineName,
                    doseNumber = doseNumber,
                    scheduledDate = scheduledDate,
                    administeredDate = administeredDate,
                    notes = notes
                )
            )
        }
    }

    fun updateVaccination(record: VaccinationRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.updateVaccination(record) }
    }

    fun markVaccinationGiven(record: VaccinationRecord, givenOn: Long = System.currentTimeMillis()) {
        viewModelScope.launch(Dispatchers.IO) { repository.updateVaccination(record.copy(administeredDate = givenOn)) }
    }

    fun deleteVaccination(record: VaccinationRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteVaccination(record) }
    }

    // --- Period tracking (women) ---
    fun addPeriod(startTimestamp: Long, endTimestamp: Long, flow: String, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.insertPeriod(
                PeriodRecord(
                    profileId = _activeProfileId.value,
                    startTimestamp = startTimestamp,
                    endTimestamp = endTimestamp,
                    flow = flow,
                    notes = notes
                )
            )
        }
    }

    fun updatePeriod(record: PeriodRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.insertPeriod(record) }
    }

    fun deletePeriod(record: PeriodRecord) {
        viewModelScope.launch(Dispatchers.IO) { repository.deletePeriod(record) }
    }

    /**
     * Cycle statistics from period history (records sorted newest-first):
     * average cycle length in days (start-to-start, last 6 cycles) and the
     * predicted next period start timestamp. Null when fewer than 2 periods.
     */
    fun cycleStats(records: List<PeriodRecord>): Pair<Int, Long>? {
        val starts = records.map { it.startTimestamp }.sortedDescending()
        if (starts.size < 2) return null
        val gaps = starts.zipWithNext { newer, older -> ((newer - older) / 86_400_000L).toInt() }
            .filter { it in 15..60 }  // ignore gaps that are clearly not consecutive cycles
            .take(6)
        if (gaps.isEmpty()) return null
        val avg = gaps.average().toInt()
        val next = starts.first() + avg * 86_400_000L
        return Pair(avg, next)
    }

    /** True when the active profile is female (main user via emergency info, family member via profile). */
    fun isActiveProfileFemale(): Boolean {
        val femaleValues = setOf("female", "أنثى")
        return if (_activeProfileId.value == 0) {
            (emergencyInfo.value?.sex ?: "").lowercase() in femaleValues
        } else {
            (familyMembers.value.firstOrNull { it.id == _activeProfileId.value }?.sex ?: "").lowercase() in femaleValues
        }
    }

    /** Age in years from a DD/MM/YYYY date-of-birth string, or null if unparseable. */
    fun ageYears(dateOfBirth: String): Int? {
        val parts = dateOfBirth.split("/", "-", ".")
        if (parts.size != 3) return null
        val day = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val year = parts[2].toIntOrNull() ?: return null
        if (year < 1900) return null
        val dob = Calendar.getInstance().apply { set(year, month - 1, day) }
        val now = Calendar.getInstance()
        var age = now.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
        if (now.get(Calendar.DAY_OF_YEAR) < dob.get(Calendar.DAY_OF_YEAR)) age--
        return if (age in 0..150) age else null
    }

    fun exportProfileData(context: Context, familyMember: FamilyMemberProfile?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val profileId = familyMember?.id ?: 0
                val jsonString = generateDoctorJSON(profileFilter = profileId)
                val profileLabel = familyMember?.name?.replace(" ", "_") ?: "main"
                val filename = "medical_export_${profileLabel}_${System.currentTimeMillis()}.json"
                val file = File(context.cacheDir, filename)
                file.writeText(jsonString)

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                shareFile(context, uri, "application/json", "Medical data — ${familyMember?.name ?: "My Profile"}")
            } catch (e: Exception) {
                Log.e("Export", "Profile export failed: ${e.localizedMessage}")
            }
        }
    }


    fun shareFileViaWhatsApp(context: Context, familyMember: FamilyMemberProfile?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val info = if (familyMember == null) emergencyInfo.value else null
                val name = familyMember?.name ?: info?.fullName ?: "profile"
                val json = if (familyMember == null) generateJSON() else {
                    val obj = JSONObject()
                    obj.put("name", familyMember.name)
                    obj.put("relationship", familyMember.relationship)
                    obj.put("date_of_birth", familyMember.dateOfBirth)
                    obj.put("blood_type", familyMember.bloodType)
                    obj.put("sex", familyMember.sex)
                    obj.put("height_cm", familyMember.heightCm)
                    obj.put("weight_kg", familyMember.weightKg)
                    obj.put("chronic_conditions", familyMember.chronicConditions)
                    obj.put("allergies", familyMember.allergies)
                    obj.toString(2)
                }
                val filename = "whatsapp_share_${name.replace(" ", "_")}.json"
                val file = File(context.cacheDir, filename)
                file.writeText(json)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        setPackage("com.whatsapp")
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val resolved = intent.resolveActivity(context.packageManager)
                    if (resolved != null) {
                        context.startActivity(intent)
                    } else {
                        // WhatsApp not installed — fall back to share sheet
                        shareFile(context, uri, "application/json", "Medical data — $name")
                    }
                }
            } catch (e: Exception) {
                Log.e("Export", "WhatsApp share failed: ${e.localizedMessage}")
            }
        }
    }

    // --- Full ZIP export: data.json + attachment files. profileFilter null = all profiles ---
    fun exportFullZip(context: Context, profileFilter: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val root = generateFullJSON(profileFilter)
                val attachmentList = repository.allAttachments.first()
                    .filter { profileFilter == null || it.profileId == profileFilter }

                val label = when (profileFilter) {
                    null -> "all"
                    0 -> "main"
                    else -> repository.allFamilyMembers.first()
                        .firstOrNull { it.id == profileFilter }?.name?.replace(" ", "_") ?: "profile$profileFilter"
                }
                val zipFile = File(context.cacheDir, "medical_backup_${label}_${System.currentTimeMillis()}.zip")

                ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
                    zos.putNextEntry(ZipEntry("data.json"))
                    zos.write(root.toString(2).toByteArray())
                    zos.closeEntry()

                    attachmentList.forEach { att ->
                        try {
                            context.contentResolver.openInputStream(Uri.parse(att.fileUri))?.use { input ->
                                val ext = att.fileUri.substringAfterLast('.', "").take(5)
                                val entryName = "files/att_${att.id}" + if (ext.isNotEmpty()) ".$ext" else ""
                                zos.putNextEntry(ZipEntry(entryName))
                                input.copyTo(zos)
                                zos.closeEntry()
                            }
                        } catch (e: Exception) {
                            Log.w("Export", "Skipping unreadable attachment ${att.id}: ${e.localizedMessage}")
                        }
                    }
                }

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
                shareFile(context, uri, "application/zip", "Medical backup — $label")
            } catch (e: Exception) {
                Log.e("Export", "ZIP export failed: ${e.localizedMessage}")
            }
        }
    }

    /** Full snapshot of ALL tables from the DB (not the active-profile-filtered flows). */
    /**
     * 30-day summary block added to JSON exports: BP/blood-sugar/weight averages and extremes,
     * plus a Stage-2-hypertension reading count (systolic >= 140 or diastolic >= 90, the same
     * threshold already used in generateHTMLContent's BP status badges). Skips a metric entirely
     * when there's no data in the window rather than reporting misleading zeros. Takes already
     * profile-scoped lists (rather than fetching them itself) so it can be called from both the
     * non-suspend generateJSON() and the suspend generateFullJSON().
     */
    private fun buildExportSummary(
        bpRecords: List<BloodPressureRecord>,
        sugarRecords: List<BloodSugarRecord>,
        weightRecords: List<WeightRecord>
    ): JSONObject {
        val since = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val summary = JSONObject()
        summary.put("period_days", 30)

        val bpList = bpRecords.filter { it.timestamp >= since }
        if (bpList.isNotEmpty()) {
            summary.put("blood_pressure", JSONObject().apply {
                put("avg_systolic", bpList.map { it.systolic }.average())
                put("avg_diastolic", bpList.map { it.diastolic }.average())
                put("avg_heart_rate", bpList.map { it.heartRate }.average())
                put("highest_systolic", bpList.maxOf { it.systolic })
                put("lowest_systolic", bpList.minOf { it.systolic })
                put("hypertension_stage2_count", bpList.count { it.systolic >= 140 || it.diastolic >= 90 })
            })
        }

        val sugarList = sugarRecords.filter { it.timestamp >= since }
        if (sugarList.isNotEmpty()) {
            val mgDlValues = sugarList.map { normalizeBloodSugarToMgDl(it.value, it.unit) }
            summary.put("blood_sugar", JSONObject().apply {
                put("avg_mgdl", mgDlValues.average())
                put("highest_mgdl", mgDlValues.maxOf { it })
                put("lowest_mgdl", mgDlValues.minOf { it })
            })
        }

        val weightList = weightRecords.filter { it.timestamp >= since }
        if (weightList.isNotEmpty()) {
            summary.put("weight", JSONObject().apply {
                put("avg_kg", weightList.map { it.weightKg }.average())
                put("highest_kg", weightList.maxOf { it.weightKg })
                put("lowest_kg", weightList.minOf { it.weightKg })
            })
        }

        return summary
    }

    private suspend fun generateFullJSON(profileFilter: Int?): JSONObject {
        fun <T> List<T>.byProfile(profileOf: (T) -> Int): List<T> =
            if (profileFilter == null) this else filter { profileOf(it) == profileFilter }

        val root = JSONObject()
        root.put("blood_pressure", toJsonArray(repository.allBloodPressure.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("systolic", it.systolic).put("diastolic", it.diastolic)
                .put("heartRate", it.heartRate).put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("weight", toJsonArray(repository.allWeight.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("weightKg", it.weightKg)
                .put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("medications", toJsonArray(repository.allMedications.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("name", it.name).put("dosage", it.dosage)
                .put("frequency", it.frequency).put("isActive", it.isActive)
        }))
        root.put("symptoms", toJsonArray(repository.allSymptoms.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("symptomName", it.symptomName)
                .put("severity", it.severity).put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("sleep", toJsonArray(repository.allSleep.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("hours", it.hours)
                .put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("blood_sugar", toJsonArray(repository.allBloodSugar.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("value", it.value).put("unit", it.unit)
                .put("category", it.category).put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("lab_results", toJsonArray(repository.allLabResults.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("testName", it.testName).put("value", it.value)
                .put("unit", it.unit).put("referenceRange", it.referenceRange).put("timestamp", formatDate(it.timestamp))
        }))
        root.put("mood_records", toJsonArray(repository.allMoods.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("score", it.score)
                .put("notes", it.notes).put("timestamp", formatDate(it.timestamp))
        }))
        root.put("height_records", toJsonArray(repository.allHeights.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("heightCm", it.heightCm)
                .put("timestamp", formatDate(it.timestamp)).put("notes", it.notes)
        }))
        root.put("period_records", toJsonArray(repository.allPeriods.first().byProfile { it.profileId }.map {
            JSONObject().put("profileId", it.profileId).put("startTimestamp", formatDate(it.startTimestamp))
                .put("endTimestamp", if (it.endTimestamp > 0) formatDate(it.endTimestamp) else "").put("flow", it.flow).put("notes", it.notes)
        }))
        root.put("attachments", toJsonArray(repository.allAttachments.first().byProfile { it.profileId }.map {
            val ext = it.fileUri.substringAfterLast('.', "").take(5)
            JSONObject().put("profileId", it.profileId).put("title", it.title).put("notes", it.notes)
                .put("timestamp", formatDate(it.timestamp))
                .put("zipName", "files/att_${it.id}" + if (ext.isNotEmpty()) ".$ext" else "")
        }))
        // Family profiles always included so profileId references resolve after import
        root.put("family_members", toJsonArray(repository.allFamilyMembers.first().map {
            JSONObject().put("id", it.id).put("name", it.name).put("relationship", it.relationship)
                .put("dateOfBirth", it.dateOfBirth).put("bloodType", it.bloodType).put("notes", it.notes)
                .put("sex", it.sex).put("chronicConditions", it.chronicConditions).put("allergies", it.allergies)
                .put("emergencyContactName", it.emergencyContactName).put("emergencyContactPhone", it.emergencyContactPhone)
                .put("heightCm", it.heightCm).put("weightKg", it.weightKg)
        }))
        if (profileFilter == null || profileFilter == 0) {
            repository.emergencyInfo.first()?.let { info ->
                root.put("emergency_info", JSONObject().apply {
                    put("fullName", info.fullName); put("bloodType", info.bloodType)
                    put("chronicConditions", info.chronicConditions); put("allergies", info.allergies)
                    put("contactName", info.contactName); put("contactPhone", info.contactPhone)
                    put("additionalNotes", info.additionalNotes); put("sex", info.sex)
                    put("numberOfChildren", info.numberOfChildren)
                    put("dateOfBirth", info.dateOfBirth)
                    put("age", ageYears(info.dateOfBirth) ?: JSONObject.NULL)
                    put("heightCm", heightCm.value)
                })
            }
        }
        root.put(
            "summary",
            buildExportSummary(
                repository.allBloodPressure.first().byProfile { it.profileId },
                repository.allBloodSugar.first().byProfile { it.profileId },
                repository.allWeight.first().byProfile { it.profileId }
            )
        )
        root.put("export_date", formatDate(System.currentTimeMillis()))
        root.put("format", "zip_full_v1")
        return root
    }

    // --- ZIP import: restores data.json and extracts attachment files ---
    fun importZipBackup(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                var dataJson: String? = null
                val extractedFiles = mutableMapOf<String, File>()

                withContext(Dispatchers.IO) {
                    val attachmentsDir = File(context.filesDir, "attachments").apply { mkdirs() }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.util.zip.ZipInputStream(input.buffered()).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null) {
                                when {
                                    entry.name == "data.json" ->
                                        dataJson = zis.readBytes().toString(Charsets.UTF_8)
                                    entry.name.startsWith("files/") && !entry.isDirectory -> {
                                        // Guard against zip-slip: use base name only
                                        val safeName = File(entry.name).name
                                        val out = File(attachmentsDir, "${System.currentTimeMillis()}_$safeName")
                                        out.outputStream().use { zis.copyTo(it) }
                                        extractedFiles[entry.name] = out
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    }
                }

                val json = dataJson
                if (json == null) {
                    onResult(false, "data.json not found in ZIP")
                    return@launch
                }

                val ok = restoreFromJSON(json)
                if (!ok) {
                    onResult(false, "Could not parse backup data")
                    return@launch
                }

                // Attachments: re-link extracted files
                withContext(Dispatchers.IO) {
                    val root = JSONObject(json)
                    root.optJSONArray("attachments")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val zipName = obj.optString("zipName")
                            val file = extractedFiles[zipName] ?: continue
                            repository.insertAttachment(
                                AttachmentRecord(
                                    profileId = obj.optInt("profileId", 0),
                                    title = obj.optString("title"),
                                    fileUri = Uri.fromFile(file).toString(),
                                    notes = obj.optString("notes"),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                                )
                            )
                        }
                    }
                }

                onResult(true, "Backup restored (${extractedFiles.size} files)")
            } catch (e: Exception) {
                Log.e("Restore", "ZIP import failed", e)
                onResult(false, e.localizedMessage ?: "ZIP import error")
            }
        }
    }

    private fun toJsonArray(list: List<JSONObject>): JSONArray {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr
    }

    private fun shareFile(context: Context, uri: Uri, mimeType: String, subject: String) {
        viewModelScope.launch(Dispatchers.Main) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share via...").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }
    }

    // --- Share with AI (no API key needed — hands a readable summary to the share sheet) ---
    fun shareWithAI(context: Context, lang: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val profileName = if (_activeProfileId.value == 0) {
                    LocalStrings.get("my_profile", lang)
                } else {
                    familyMembers.value.firstOrNull { it.id == _activeProfileId.value }?.name ?: ""
                }
                val summary = generateContextSummary()
                val header = "My Medical Journal — ${LocalStrings.get("share_with_ai_title", lang)}" +
                    (if (profileName.isNotEmpty()) " ($profileName)" else "") +
                    "\n${formatDate(System.currentTimeMillis())}\n\n"
                val body = if (summary.isBlank()) {
                    header + LocalStrings.get("no_records", lang)
                } else {
                    header + summary
                }

                val filename = "health_summary_${System.currentTimeMillis()}.txt"
                val file = File(context.cacheDir, filename)
                file.writeText(body)

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                shareFile(context, uri, "text/plain", LocalStrings.get("share_with_ai_title", lang))
            } catch (e: Exception) {
                Log.e("ShareWithAI", "Failed to build share-with-AI summary: ${e.localizedMessage}")
            }
        }
    }

    // --- Weekly AI Health Narrative ---
    fun generateWeeklyNarrative() {
        var key = _apiKey.value
        val provider = _aiProvider.value
        val model = _modelName.value

        if (key.isEmpty() && provider == "Gemini") {
            key = try {
                val field = BuildConfig::class.java.getField("GEMINI_API_KEY")
                field.get(null) as? String ?: ""
            } catch (e: Exception) { "" }
        }

        if (key.isEmpty()) {
            _weeklyNarrative.value = "Please configure your API key in Settings to generate a weekly health summary."
            return
        }

        _weeklyNarrativeLoading.value = true
        _weeklyNarrative.value = ""

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val weekMs = 7L * 24 * 3600 * 1000
                val since = System.currentTimeMillis() - weekMs
                val sb = StringBuilder()

                sb.append("WEEKLY HEALTH SUMMARY (Last 7 Days):\n\n")

                val bpList = bloodPressureRecords.value.filter { it.timestamp >= since }
                if (bpList.isNotEmpty()) {
                    val avgSys = bpList.map { it.systolic }.average()
                    val avgDia = bpList.map { it.diastolic }.average()
                    val avgHr = bpList.map { it.heartRate }.average()
                    sb.append("Blood Pressure (${bpList.size} readings): Avg ${avgSys.toInt()}/${avgDia.toInt()} mmHg, HR ${avgHr.toInt()} bpm\n")
                }

                val sugarList = bloodSugarRecords.value.filter { it.timestamp >= since }
                if (sugarList.isNotEmpty()) {
                    val avg = sugarList.map { normalizeBloodSugarToMgDl(it.value, it.unit) }.average()
                    sb.append("Blood Sugar (${sugarList.size} readings): Avg ${avg.toInt()} mg/dL\n")
                }

                val weightList = weightRecords.value.filter { it.timestamp >= since }
                if (weightList.isNotEmpty()) {
                    sb.append("Weight: ${weightList.last().weightKg} kg → ${weightList.first().weightKg} kg (${weightList.size} entries)\n")
                }

                val sleepList = sleepRecords.value.filter { it.timestamp >= since }
                if (sleepList.isNotEmpty()) {
                    val avg = sleepList.map { it.hours }.average()
                    sb.append("Sleep: Avg ${String.format(Locale.US, "%.1f", avg)} hours/night (${sleepList.size} nights)\n")
                }

                val moodList = moodRecords.value.filter { it.timestamp >= since }
                if (moodList.isNotEmpty()) {
                    val avg = moodList.map { it.score }.average()
                    sb.append("Mood: Avg ${String.format(Locale.US, "%.1f", avg)}/5 (${moodList.size} logs)\n")
                }

                val activeMeds = medications.value.filter { it.isActive }
                if (activeMeds.isNotEmpty()) {
                    sb.append("Active Medications: ${activeMeds.joinToString { it.name }}\n")
                }

                val symptomList = symptoms.value.filter { it.timestamp >= since }
                if (symptomList.isNotEmpty()) {
                    sb.append("Symptoms this week: ${symptomList.joinToString { "${it.symptomName} (${it.severity})" }}\n")
                }

                val lifestyle = lifestyleRecords.value.filter { it.timestamp >= since }
                val waterTotal = lifestyle.filter { it.type == "water" }.sumOf { it.amount.toDouble() }
                val exerciseTotal = lifestyle.filter { it.type == "exercise" }.sumOf { it.amount.toDouble() }
                if (waterTotal > 0) sb.append("Total water intake: ${waterTotal.toInt()} ml\n")
                if (exerciseTotal > 0) sb.append("Total exercise: ${exerciseTotal.toInt()} minutes\n")

                val prompt = "You are a personal health assistant. Analyze this patient's 7-day health data and write a warm, clear, 3-4 paragraph weekly health narrative. Highlight trends, improvements, concerns, and actionable suggestions. Always remind the user that this is informational only and not a medical diagnosis.\n\n${sb}"

                val narrative = when (provider) {
                    "Gemini" -> callGeminiAPI(key, model, prompt)
                    "OpenAI", "DeepSeek" -> callChatCompletionsAPI(provider, key, model, prompt)
                    else -> "Unsupported AI Provider"
                }
                _weeklyNarrative.value = narrative
            } catch (e: Exception) {
                _weeklyNarrative.value = "Error generating summary: ${e.localizedMessage}"
            } finally {
                _weeklyNarrativeLoading.value = false
            }
        }
    }

    // --- Settings Updaters ---
    fun updateLanguage(lang: String) {
        _language.value = lang
        sharedPrefs.edit().putString("lang", lang).apply()
    }

    fun updateTheme(themeMode: String) {
        _theme.value = themeMode
        sharedPrefs.edit().putString("theme", themeMode).apply()
    }

    fun saveHeight(height: Float) {
        _heightCm.value = height
        sharedPrefs.edit().putFloat("heightCm", height).apply()
    }

    fun saveAISettings(provider: String, model: String, key: String) {
        _aiProvider.value = provider
        _modelName.value = model
        _apiKey.value = key
        sharedPrefs.edit()
            .putString("aiProvider", provider)
            .putString("modelName", model)
            .putString("apiKey", key)
            .apply()
    }

    // --- AI Assistant Query ---
    private val _aiResponse = MutableStateFlow<String>("")
    val aiResponse: StateFlow<String> = _aiResponse.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    fun queryAIAssistant(userMsg: String) {
        var key = _apiKey.value
        val provider = _aiProvider.value
        val model = _modelName.value

        // Safely check for developer's fallback GEMINI_API_KEY if the user hasn't set their own
        if (key.isEmpty() && provider == "Gemini") {
            key = try {
                val field = BuildConfig::class.java.getField("GEMINI_API_KEY")
                field.get(null) as? String ?: ""
            } catch (e: Exception) {
                ""
            }
        }

        if (key.isEmpty()) {
            _aiResponse.value = if (_language.value == "ar") 
                "يرجى تحديد مفتاح API الخاص بك في الإعدادات أولاً لمتابعة المحادثة. (يمكنك الحصول على مفتاح Gemini مجانًا في 30 ثانية من Google AI Studio)" 
              else 
                "Please configure your API key in Settings first. (You can get a free, private Gemini API key in 30 seconds from Google AI Studio to unlock immediate local access!)"
            return
        }

        _aiLoading.value = true
        _aiResponse.value = ""

        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Compile context summary to prompt
                val summary = generateContextSummary()
                val fullPrompt = "You are a highly capable offline-first Personal Health Assistant inside the 'My Medical Journal' Android app.\n" +
                        "Here is the user's latest logged health data:\n\n" +
                        summary + "\n\n" +
                        "User query: $userMsg\n\n" +
                        "Provide a concise, supportive informational response. Emphasize that your advice is not medical diagnostics or therapeutic decisions, and they should contact a healthcare professional."

                val response = when (provider) {
                    "Gemini" -> callGeminiAPI(key, model, fullPrompt)
                    "OpenAI", "DeepSeek" -> callChatCompletionsAPI(provider, key, model, fullPrompt)
                    else -> "Unsupported AI Provider"
                }

                _aiResponse.value = response
            } catch (e: Exception) {
                _aiResponse.value = "Error: ${e.localizedMessage ?: "Unknown network error or invalid API key."}"
            } finally {
                _aiLoading.value = false
            }
        }
    }

    private fun generateContextSummary(): String {
        val s = StringBuilder()
        val bp = bloodPressureRecords.value.firstOrNull()
        if (bp != null) {
            s.append("- Latest Blood Pressure: ${bp.systolic}/${bp.diastolic} mmHg (Heart Rate: ${bp.heartRate} bpm) on ${formatDate(bp.timestamp)}\n")
        }
        val w = weightRecords.value.firstOrNull()
        if (w != null) {
            val bmi = w.weightKg / ((_heightCm.value / 100f) * (_heightCm.value / 100f))
            s.append("- Latest Weight: ${w.weightKg} kg (Calculated BMI: ${String.format(Locale.US, "%.1f", bmi)}) on ${formatDate(w.timestamp)}\n")
        }
        val sl = sleepRecords.value.firstOrNull()
        if (sl != null) {
            s.append("- Latest Sleep: ${sl.hours} hours on ${formatDate(sl.timestamp)}\n")
        }
        val bs = bloodSugarRecords.value.firstOrNull()
        if (bs != null) {
            s.append("- Latest Blood Sugar: ${bs.value} ${bs.unit} (${bs.category}) on ${formatDate(bs.timestamp)}\n")
        }
        val activeMeds = medications.value.filter { it.isActive }
        if (activeMeds.isNotEmpty()) {
            s.append("- Active Medications: ")
            s.append(activeMeds.joinToString { "${it.name} (${it.dosage}, ${it.frequency})" })
            s.append("\n")
        }
        val recentSymptoms = symptoms.value.take(3)
        if (recentSymptoms.isNotEmpty()) {
            s.append("- Recent Symptoms: ")
            s.append(recentSymptoms.joinToString { "${it.symptomName} (${it.severity})" })
            s.append("\n")
        }
        val labs = labResults.value.take(4)
        if (labs.isNotEmpty()) {
            s.append("- Latest Labs: ")
            s.append(labs.joinToString { "${it.testName}: ${it.value} ${it.unit}" })
            s.append("\n")
        }
        return s.toString()
    }

    private suspend fun callGeminiAPI(apiKey: String, model: String, prompt: String): String {
        val client = OkHttpClient()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        
        val jsonPayload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
        }

        val request = Request.Builder()
            .url(url)
            .post(jsonPayload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val bodyStr = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                return "Gemini API error ($code): ${extractErrorMsg(bodyStr)}"
            }
            val root = JSONObject(bodyStr)
            val candidates = root.getJSONArray("candidates")
            if (candidates.length() > 0) {
                val first = candidates.getJSONObject(0)
                val content = first.getJSONObject("content")
                val parts = content.getJSONArray("parts")
                if (parts.length() > 0) {
                    return parts.getJSONObject(0).getString("text")
                }
            }
            return "No content returned."
        }
    }

    private suspend fun callChatCompletionsAPI(provider: String, apiKey: String, model: String, prompt: String): String {
        val client = OkHttpClient()
        val url = if (provider.lowercase() == "deepseek") {
            "https://api.deepseek.com/v1/chat/completions"
        } else {
            "https://api.openai.com/v1/chat/completions"
        }

        val jsonPayload = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(jsonPayload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val bodyStr = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                return "$provider error ($code): ${extractErrorMsg(bodyStr)}"
            }
            val root = JSONObject(bodyStr)
            val choices = root.getJSONArray("choices")
            if (choices.length() > 0) {
                val msg = choices.getJSONObject(0).getJSONObject("message")
                return msg.getString("content")
            }
            return "No content returned."
        }
    }

    private fun extractErrorMsg(jsonStr: String): String {
        return try {
            val obj = JSONObject(jsonStr)
            if (obj.has("error")) {
                val err = obj.get("error")
                if (err is JSONObject && err.has("message")) {
                    err.getString("message")
                } else {
                    err.toString()
                }
            } else {
                jsonStr
            }
        } catch (e: Exception) {
            jsonStr.take(150)
        }
    }

    // --- Helper Formatting ---
    fun formatDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy: HH:mm", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    fun formatDateOnly(timestamp: Long): String {
        val sdf = SimpleDateFormat("MMM dd", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    // --- Data Export & Sharing ---
    fun exportData(context: Context, format: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val contentString = when (format.uppercase()) {
                    "CSV" -> generateCSV()
                    "JSON" -> generateJSON()
                    "TXT" -> generateTXT()
                    else -> generateTXT()
                }

                val ext = format.lowercase()
                val mimeType = when (format.uppercase()) {
                    "CSV" -> "text/csv"
                    "JSON" -> "application/json"
                    "TXT" -> "text/plain"
                    else -> "text/plain"
                }

                val filename = "medical_journal_export_${System.currentTimeMillis()}.$ext"
                val cacheFile = File(context.cacheDir, filename)
                cacheFile.writeText(contentString)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    cacheFile
                )

                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "My Medical Journal Export")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val chooserIntent = Intent.createChooser(intent, "Share Report via...").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                withContext(Dispatchers.Main) {
                    context.startActivity(chooserIntent)
                }
            } catch (e: Exception) {
                Log.e("Export", "Error exporting data: ${e.localizedMessage}")
            }
        }
    }

    fun generateHTMLContent(context: Context, lang: String = "en"): String {
        fun trans(key: String) = LocalStrings.get(key, lang)
        // The active profile (0 = main user) drives which patient's name/demographics head the report —
        // the record tables below (bloodPressureRecords.value etc.) are already filtered to this same profile.
        val activeMember = if (_activeProfileId.value != 0) {
            familyMembers.value.firstOrNull { it.id == _activeProfileId.value }
        } else null
        val patientName = activeMember?.name ?: emergencyInfo.value?.fullName ?: ""
        val reportHeightCm = activeMember?.heightCm?.takeIf { it > 0f } ?: heightCm.value

        val html = java.lang.StringBuilder()
        html.append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Health Record Summary</title><style>")
        html.append("body { font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif; color: #1E293B; background-color: #FFFFFF; padding: 30px; margin: 0; line-height: 1.5; }")
        html.append(".header-container { border-bottom: 3px solid #14B8A6; padding-bottom: 12px; margin-bottom: 24px; }")
        html.append(".header-title { font-size: 26px; font-weight: 800; color: #0F172A; text-transform: uppercase; margin: 0; letter-spacing: 0.5px; }")
        html.append(".header-sub { font-size: 13px; color: #64748B; margin: 4px 0 0 0; }")
        html.append(".section-card { background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 8px; padding: 16px; margin-bottom: 20px; }")
        html.append(".section-title { font-size: 16px; font-weight: 700; color: #0F172A; border-bottom: 2px solid #E2E8F0; padding-bottom: 6px; margin-top: 0; margin-bottom: 12px; }")
        html.append("table { width: 100%; border-collapse: collapse; margin-top: 8px; margin-bottom: 8px; }")
        html.append("th, td { padding: 8px 12px; font-size: 13px; text-align: left; border-bottom: 1px solid #E2E8F0; }")
        html.append("th { background-color: #0F172A; color: #FFFFFF; font-weight: 600; text-transform: uppercase; font-size: 11px; letter-spacing: 0.5px; }")
        html.append("tr:nth-child(even) { background-color: #F8FAFC; }")
        html.append(".badge { display: inline-block; padding: 2px 6px; font-size: 11px; font-weight: bold; border-radius: 4px; text-transform: uppercase; }")
        html.append(".badge-active { background-color: #D1FAE5; color: #065F46; }")
        html.append(".badge-inactive { background-color: #FEE2E2; color: #991B1B; }")
        html.append(".badge-elevated { background-color: #FEF3C7; color: #92400E; }")
        html.append(".badge-critical { background-color: #FEE2E2; color: #991B1B; }")
        html.append(".badge-normal { background-color: #D1FAE5; color: #065F46; }")
        html.append(".meta-info { margin-bottom: 20px; font-size: 12px; color: #64748B; display: flex; justify-content: space-between; }")
        html.append(".footer { margin-top: 45px; font-size: 10px; text-align: center; color: #94A3B8; border-top: 1px solid #E2E8F0; padding-top: 12px; }")
        html.append("</style></head><body>")
        
        html.append("<div class='header-container'>")
        html.append("<h1 class='header-title'>${trans("report_title")}</h1>")
        html.append("<p class='header-sub'>${trans("report_subtitle")}</p>")
        if (patientName.isNotEmpty()) {
            html.append("<p class='header-sub'><strong>${trans("full_name_label_pdf")}:</strong> $patientName</p>")
        }
        html.append("</div>")

        html.append("<div class='meta-info'>")
        html.append("<span><strong>${trans("report_generated_label")}:</strong> ${formatDate(System.currentTimeMillis())}</span>")
        html.append("<span><strong>${trans("report_app_label")}:</strong> My Medical Journal</span>")
        html.append("</div>")

        // 1. Emergency / profile info — main user's EmergencyInfo, or the active family member's own record
        if (activeMember != null) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("emergency_section_title")}</div>")
            html.append("<table>")
            html.append("<tr><td><strong>${trans("full_name_label_pdf")}:</strong></td><td>${activeMember.name}</td><td><strong>${trans("blood_type_label_pdf")}:</strong></td><td><span class='badge badge-critical'>${activeMember.bloodType}</span></td></tr>")
            val sexLabel = activeMember.sex.ifEmpty { trans("not_specified_pdf") }
            html.append("<tr><td><strong>${trans("sex_label_pdf")}:</strong></td><td>$sexLabel</td><td><strong>${trans("date_of_birth")}:</strong></td><td>${activeMember.dateOfBirth}</td></tr>")
            html.append("<tr><td><strong>${trans("chronic_conditions_label_pdf")}:</strong></td><td>${activeMember.chronicConditions}</td><td><strong>${trans("allergies_label_pdf")}:</strong></td><td>${activeMember.allergies}</td></tr>")
            html.append("<tr><td><strong>${trans("emergency_contact_label_pdf")}:</strong></td><td>${activeMember.emergencyContactName}</td><td><strong>${trans("contact_phone_label_pdf")}:</strong></td><td>${activeMember.emergencyContactPhone}</td></tr>")
            if (activeMember.notes.isNotEmpty()) {
                html.append("<tr><td><strong>${trans("notes")}:</strong></td><td colspan='3'>${activeMember.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        } else {
            emergencyInfo.value?.let { info ->
                html.append("<div class='section-card'>")
                html.append("<div class='section-title'>${trans("emergency_section_title")}</div>")
                html.append("<table>")
                html.append("<tr><td><strong>${trans("full_name_label_pdf")}:</strong></td><td>${info.fullName}</td><td><strong>${trans("blood_type_label_pdf")}:</strong></td><td><span class='badge badge-critical'>${info.bloodType}</span></td></tr>")
                val sexLabel = info.sex.ifEmpty { trans("not_specified_pdf") }
                val childrenLabel = if (info.sex == "Female") "${info.numberOfChildren}" else trans("na_label_pdf")
                html.append("<tr><td><strong>${trans("sex_label_pdf")}:</strong></td><td>$sexLabel</td><td><strong>${trans("number_of_children_label_pdf")}:</strong></td><td>$childrenLabel</td></tr>")
                html.append("<tr><td><strong>${trans("chronic_conditions_label_pdf")}:</strong></td><td>${info.chronicConditions}</td><td><strong>${trans("allergies_label_pdf")}:</strong></td><td>${info.allergies}</td></tr>")
                html.append("<tr><td><strong>${trans("emergency_contact_label_pdf")}:</strong></td><td>${info.contactName}</td><td><strong>${trans("contact_phone_label_pdf")}:</strong></td><td>${info.contactPhone}</td></tr>")
                if (info.additionalNotes.isNotEmpty()) {
                    html.append("<tr><td><strong>${trans("notes")}:</strong></td><td colspan='3'>${info.additionalNotes}</td></tr>")
                }
                html.append("</table>")
                html.append("</div>")
            }
        }

        // 2. Blood Pressure Logs
        val bpList = bloodPressureRecords.value
        if (bpList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_bp_logs")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Reading (mmHg)</th><th>Heart Rate (bpm)</th><th>Status</th><th>Clinical Comments</th></tr>")
            bpList.forEach {
                val statusBadge = if (it.systolic >= 140 || it.diastolic >= 90) {
                    "<span class='badge badge-critical'>Stage 2 Hypertension</span>"
                } else if (it.systolic >= 130 || it.diastolic >= 80) {
                    "<span class='badge badge-elevated'>Stage 1 Hypertension</span>"
                } else if (it.systolic >= 120) {
                    "<span class='badge badge-elevated'>Elevated</span>"
                } else {
                    "<span class='badge badge-normal'>Normal</span>"
                }
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.systolic} / ${it.diastolic}</strong></td><td>${it.heartRate} bpm</td><td>$statusBadge</td><td>${it.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 3. Blood Sugar Logs
        val sugarList = bloodSugarRecords.value
        if (sugarList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_sugar_logs")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Value</th><th>Category</th><th>Status</th><th>Notes</th></tr>")
            sugarList.forEach {
                val statusBadge = if (it.value >= 140) {
                    "<span class='badge badge-critical'>High (Hyperglycemia)</span>"
                } else if (it.value < 70) {
                    "<span class='badge badge-critical'>Low (Hypoglycemia)</span>"
                } else {
                    "<span class='badge badge-normal'>Normal</span>"
                }
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.value} ${it.unit}</strong></td><td>${it.category}</td><td>$statusBadge</td><td>${it.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 4. Weight & BMI logs
        val weightList = weightRecords.value
        if (weightList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_weight_bmi")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Weight</th><th>Calculated BMI</th><th>Status</th><th>Notes</th></tr>")
            weightList.forEach {
                val heightM = reportHeightCm / 100f
                val bmi = if (heightM > 0) it.weightKg / (heightM * heightM) else 0f
                val bmiStr = if (bmi > 0) String.format(Locale.US, "%.1f", bmi) else "N/A"
                val bmiStatus = if (bmi <= 0) ""
                else if (bmi < 18.5) "<span class='badge badge-elevated'>Underweight</span>"
                else if (bmi < 25.0) "<span class='badge badge-normal'>Healthy weight</span>"
                else if (bmi < 30.0) "<span class='badge badge-elevated'>Overweight</span>"
                else "<span class='badge badge-critical'>Obesity</span>"
                
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.weightKg} kg</strong></td><td>$bmiStr</td><td>$bmiStatus</td><td>${it.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 5. Medications
        val medList = medications.value
        if (medList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_medications")}</div>")
            html.append("<table><tr><th>Medication Name</th><th>Dosage Form</th><th>Frequency Details</th><th>Therapeutic Status</th></tr>")
            medList.forEach {
                val statusBadge = if (it.isActive) "<span class='badge badge-active'>Active</span>" else "<span class='badge badge-inactive'>Inactive</span>"
                html.append("<tr><td><strong>${it.name}</strong></td><td>${it.dosage}</td><td>${it.frequency}</td><td>$statusBadge</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 6. Symptoms Tracker
        val symptomList = symptoms.value
        if (symptomList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_symptoms")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Symptom Name</th><th>Reported Severity</th><th>Patient Notes</th></tr>")
            symptomList.forEach {
                val sevBadge = when(it.severity.lowercase(Locale.US)) {
                    "severe" -> "<span class='badge badge-critical'>Severe</span>"
                    "moderate" -> "<span class='badge badge-elevated'>Moderate</span>"
                    else -> "<span class='badge badge-normal'>Mild</span>"
                }
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.symptomName}</strong></td><td>$sevBadge</td><td>${it.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 7. Sleep Logs
        val sleepList = sleepRecords.value
        if (sleepList.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_sleep")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Sleep Duration</th><th>Status</th><th>Notes</th></tr>")
            sleepList.forEach {
                val statusBadge = if (it.hours < 6f) "<span class='badge badge-critical'>Sleep Deprived</span>"
                else if (it.hours > 9f) "<span class='badge badge-elevated'>Over-slept</span>"
                else "<span class='badge badge-normal'>Restful</span>"
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.hours} hours</strong></td><td>$statusBadge</td><td>${it.notes}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 8. Lab Results
        val labs = labResults.value
        if (labs.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_labs")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Test Parameter</th><th>Value Measured</th><th>Reference Standard</th></tr>")
            labs.forEach {
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.testName}</strong></td><td><strong>${it.value} ${it.unit}</strong></td><td>${it.referenceRange}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        // 9. Lifestyle Records
        val lifestyle = lifestyleRecords.value
        if (lifestyle.isNotEmpty()) {
            html.append("<div class='section-card'>")
            html.append("<div class='section-title'>${trans("section_lifestyle")}</div>")
            html.append("<table><tr><th>Date/Time</th><th>Category</th><th>Registered Amount</th></tr>")
            lifestyle.forEach {
                html.append("<tr><td>${formatDate(it.timestamp)}</td><td><strong>${it.type.replaceFirstChar { c -> c.uppercase() }}</strong></td><td>${it.amount}</td></tr>")
            }
            html.append("</table>")
            html.append("</div>")
        }

        html.append(attachmentsHtmlSection(context, lang))

        html.append("<div class='footer'>${trans("report_disclaimer")}</div>")
        html.append("</body></html>")
        return html.toString()
    }

    // Embeds attached images and PDFs (e.g. lab test reports) as inline images so they
    // appear as extra pages when this report is printed/saved to a single PDF.
    private fun attachmentsHtmlSection(context: Context, lang: String = "en"): String {
        fun trans(key: String) = LocalStrings.get(key, lang)
        val items = attachments.value
        if (items.isEmpty()) return ""

        val sb = StringBuilder()
        sb.append("<div class='section-card' style='page-break-before: always;'>")
        sb.append("<div class='section-title'>${trans("section_attachments")}</div>")
        items.forEach { att ->
            try {
                val uri = Uri.parse(att.fileUri)
                sb.append("<div style='margin-bottom:18px;'>")
                sb.append("<p style='font-weight:600;font-size:13px;margin:4px 0;'>${att.title} <span style='color:#64748B;font-weight:400;'>(${formatDate(att.timestamp)})</span></p>")
                if (att.notes.isNotEmpty()) {
                    sb.append("<p style='font-size:12px;color:#64748B;margin:2px 0 6px 0;'>${att.notes}</p>")
                }

                val mimeType = context.contentResolver.getType(uri) ?: ""
                if (mimeType == "application/pdf" || att.fileUri.endsWith(".pdf", ignoreCase = true)) {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        val renderer = android.graphics.pdf.PdfRenderer(pfd)
                        for (i in 0 until renderer.pageCount) {
                            val page = renderer.openPage(i)
                            val bitmap = android.graphics.Bitmap.createBitmap(
                                page.width * 2, page.height * 2, android.graphics.Bitmap.Config.ARGB_8888
                            )
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val baos = java.io.ByteArrayOutputStream()
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, baos)
                            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                            sb.append("<img src='data:image/png;base64,$base64' style='width:100%;border:1px solid #E2E8F0;border-radius:4px;margin-bottom:8px;' />")
                            page.close()
                            bitmap.recycle()
                        }
                        renderer.close()
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readBytes()
                        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        sb.append("<img src='data:image/*;base64,$base64' style='max-width:100%;border:1px solid #E2E8F0;border-radius:4px;margin-bottom:8px;' />")
                    }
                }
                sb.append("</div>")
            } catch (e: Exception) {
                Log.e("PDFAttach", "Failed to embed attachment '${att.title}': ${e.localizedMessage}")
                sb.append("<p style='color:#991B1B;font-size:12px;'>${trans("attachment_load_failed")}: ${att.title}</p>")
                sb.append("</div>")
            }
        }
        sb.append("</div>")
        return sb.toString()
    }

    fun printPDFReport(context: Context, lang: String = "en") {
        viewModelScope.launch {
            try {
                val htmlContent = withContext(Dispatchers.IO) { generateHTMLContent(context, lang) }
                val webView = android.webkit.WebView(context)
                webView.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
                        if (printManager != null) {
                            val jobName = "HealthSummary_${System.currentTimeMillis()}"
                            val printAdapter = webView.createPrintDocumentAdapter(jobName)
                            printManager.print(
                                jobName,
                                printAdapter,
                                android.print.PrintAttributes.Builder().build()
                            )
                        } else {
                            Log.e("PDFPrint", "PrintManager not available")
                        }
                    }
                }
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            } catch (e: Exception) {
                Log.e("PDFPrint", "Error creating PDF print job: ${e.localizedMessage}")
            }
        }
    }

    /**
     * One-tap PDF export: drives the WebView's PrintDocumentAdapter directly to a file instead
     * of handing it to the OS PrintManager, so the user gets a real .pdf attachment immediately
     * instead of having to navigate the system print dialog and manually choose "Save as PDF".
     */
    fun exportProfilePdf(context: Context, lang: String = "en") {
        viewModelScope.launch {
            try {
                val htmlContent = withContext(Dispatchers.IO) { generateHTMLContent(context, lang) }
                val webView = android.webkit.WebView(context)
                webView.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                        val jobName = "HealthSummary_${System.currentTimeMillis()}"
                        val adapter = webView.createPrintDocumentAdapter(jobName)
                        val pdfFile = File(context.cacheDir, "$jobName.pdf")
                        val attrs = android.print.PrintAttributes.Builder()
                            .setMediaSize(android.print.PrintAttributes.MediaSize.ISO_A4)
                            .setResolution(android.print.PrintAttributes.Resolution("pdf", "pdf", 300, 300))
                            .setMinMargins(android.print.PrintAttributes.Margins.NO_MARGINS)
                            .build()

                        adapter.onLayout(
                            null, attrs, null,
                            object : android.print.PrintDocumentAdapter.LayoutResultCallback() {
                                override fun onLayoutFinished(info: android.print.PrintDocumentInfo?, changed: Boolean) {
                                    try {
                                        val fd = android.os.ParcelFileDescriptor.open(
                                            pdfFile,
                                            android.os.ParcelFileDescriptor.MODE_WRITE_ONLY or
                                                android.os.ParcelFileDescriptor.MODE_CREATE or
                                                android.os.ParcelFileDescriptor.MODE_TRUNCATE
                                        )
                                        adapter.onWrite(
                                            arrayOf(android.print.PageRange.ALL_PAGES),
                                            fd,
                                            android.os.CancellationSignal(),
                                            object : android.print.PrintDocumentAdapter.WriteResultCallback() {
                                                override fun onWriteFinished(pages: Array<out android.print.PageRange>?) {
                                                    fd.close()
                                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                                    shareFile(context, uri, "application/pdf", LocalStrings.get("export_pdf_doctor", lang))
                                                }
                                                override fun onWriteFailed(error: CharSequence?) {
                                                    Log.e("PDFExport", "Write failed: $error")
                                                }
                                            }
                                        )
                                    } catch (e: Exception) {
                                        Log.e("PDFExport", "onLayoutFinished error: ${e.localizedMessage}")
                                    }
                                }
                                override fun onLayoutFailed(error: CharSequence?) {
                                    Log.e("PDFExport", "Layout failed: $error")
                                }
                            },
                            null
                        )
                    }
                }
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            } catch (e: Exception) {
                Log.e("PDFExport", "Error exporting PDF: ${e.localizedMessage}")
            }
        }
    }

    fun shareHTMLReport(context: Context, lang: String = "en") {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val html = generateHTMLContent(context, lang)

                val filename = "medical_journal_report_${System.currentTimeMillis()}.html"
                val cacheFile = File(context.cacheDir, filename)
                cacheFile.writeText(html)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    cacheFile
                )

                shareFile(context, uri, "text/html", LocalStrings.get("report_title", lang))
            } catch (e: Exception) {
                Log.e("ReportHTML", e.localizedMessage ?: "HTML Share Error")
            }
        }
    }

    fun writeLocalBackupToUri(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dbData = generateJSON()
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(dbData.toByteArray())
                }
                val now = System.currentTimeMillis()
                _lastLocalBackupTime.value = now
                sharedPrefs.edit().putLong("last_local_backup_time", now).apply()
                withContext(Dispatchers.Main) {
                    onResult(true, "Success")
                }
            } catch (e: Exception) {
                Log.e("Backup", "Error writing backup to URI: ${e.localizedMessage}")
                withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage ?: "Unknown Error")
                }
            }
        }
    }

    fun writeExportToUri(context: Context, uri: Uri, format: String, onResult: (Boolean, String) -> Unit = {_,_ ->}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val contentString = when (format.uppercase()) {
                    "CSV" -> generateCSV()
                    "JSON" -> generateJSON()
                    "TXT" -> generateTXT()
                    else -> generateTXT()
                }
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(contentString.toByteArray())
                }
                withContext(Dispatchers.Main) {
                    onResult(true, "Success")
                }
            } catch (e: Exception) {
                Log.e("Export", "Error writing export to URI: ${e.localizedMessage}")
                withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage ?: "Unknown Error")
                }
            }
        }
    }

    private fun csvField(value: String): String {
        val needsQuoting = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuoting) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun generateCSV(): String {
        val s = StringBuilder()
        s.append("Category,Date_Time,Value1,Value2,Value3,Unit,Notes\n")
        bloodPressureRecords.value.forEach {
            s.append("BloodPressure,${formatDate(it.timestamp)},${it.systolic},${it.diastolic},${it.heartRate},mmHg,${csvField(it.notes)}\n")
        }
        bloodSugarRecords.value.forEach {
            s.append("BloodSugar,${formatDate(it.timestamp)},${it.value},${csvField(it.category)},,${it.unit},${csvField(it.notes)}\n")
        }
        weightRecords.value.forEach {
            s.append("Weight,${formatDate(it.timestamp)},${it.weightKg},,,kg,${csvField(it.notes)}\n")
        }
        medications.value.forEach {
            s.append("Medication,,${csvField(it.name)},${csvField(it.dosage)},${csvField(it.frequency)},,${if (it.isActive) "Active" else "Inactive"}\n")
        }
        symptoms.value.forEach {
            s.append("Symptom,${formatDate(it.timestamp)},${csvField(it.symptomName)},${csvField(it.severity)},,,${csvField(it.notes)}\n")
        }
        sleepRecords.value.forEach {
            s.append("Sleep,${formatDate(it.timestamp)},${it.hours},,,hours,${csvField(it.notes)}\n")
        }
        labResults.value.forEach {
            s.append("LabResult,${formatDate(it.timestamp)},${csvField(it.testName)},${it.value},,${csvField(it.unit)},${csvField(it.referenceRange)}\n")
        }
        lifestyleRecords.value.forEach {
            s.append("Lifestyle,${formatDate(it.timestamp)},${csvField(it.type)},${it.amount},,,\n")
        }
        return s.toString()
    }

    // Converts a blood sugar reading to mg/dL so the value is unambiguous for clinics
    // that default to mg/dL (e.g. DataDoctorPro stores it as a plain string with no unit).
    private fun normalizeBloodSugarToMgDl(value: Float, unit: String): Float {
        return if (unit.equals("mmol/L", ignoreCase = true)) value * 18.0182f else value
    }


    // Builds a CSV scoped to the date range and to the record categories DataDoctorPro's
    // "Import Journal Data" dialog understands (BloodPressure, BloodSugar, Weight, Sleep),
    // plus Symptom/LabResult rows which are forward-compatible and safely ignored today.
    private fun generateDoctorCSV(startTime: Long, endTime: Long): String {
        val s = StringBuilder()
        s.append("Category,Date_Time,Value1,Value2,Value3,Unit,Notes\n")
        bloodPressureRecords.value.filter { it.timestamp in startTime..endTime }.forEach {
            s.append("BloodPressure,${formatDate(it.timestamp)},${it.systolic},${it.diastolic},${it.heartRate},mmHg,${csvField(it.notes)}\n")
        }
        bloodSugarRecords.value.filter { it.timestamp in startTime..endTime }.forEach {
            val mgDl = normalizeBloodSugarToMgDl(it.value, it.unit)
            val valueStr = if (mgDl == mgDl.toInt().toFloat()) mgDl.toInt().toString() else String.format(Locale.US, "%.1f", mgDl)
            s.append("BloodSugar,${formatDate(it.timestamp)},$valueStr,${csvField(it.category)},,mg/dL,${csvField(it.notes)}\n")
        }
        weightRecords.value.filter { it.timestamp in startTime..endTime }.forEach {
            s.append("Weight,${formatDate(it.timestamp)},${it.weightKg},,,kg,${csvField(it.notes)}\n")
        }
        sleepRecords.value.filter { it.timestamp in startTime..endTime }.forEach {
            s.append("Sleep,${formatDate(it.timestamp)},${it.hours},,,hours,${csvField(it.notes)}\n")
        }
        symptoms.value.filter { it.timestamp in startTime..endTime }.forEach {
            s.append("Symptom,${formatDate(it.timestamp)},${csvField(it.symptomName)},${csvField(it.severity)},,,${csvField(it.notes)}\n")
        }
        labResults.value.filter { it.timestamp in startTime..endTime }.forEach {
            s.append("LabResult,${formatDate(it.timestamp)},${csvField(it.testName)},${it.value},,${csvField(it.unit)},${csvField(it.referenceRange)}\n")
        }
        return s.toString()
    }

    // rangeOption: "last30", "last90", "all", "sinceLast"
    fun exportForDoctor(context: Context, rangeOption: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val day = 24L * 60L * 60L * 1000L
                val startTime = when (rangeOption) {
                    "last30" -> now - (30 * day)
                    "last90" -> now - (90 * day)
                    "sinceLast" -> _lastDoctorExportTime.value
                    else -> 0L
                }

                val csv = generateDoctorCSV(startTime, now)

                val filename = "DoctorExport_${System.currentTimeMillis()}.csv"
                val cacheFile = File(context.cacheDir, filename)
                cacheFile.writeText(csv)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    cacheFile
                )

                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Health Records for Doctor")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val chooserIntent = Intent.createChooser(intent, "Send to Doctor via...").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                _lastDoctorExportTime.value = now
                sharedPrefs.edit().putLong("last_doctor_export_time", now).apply()

                withContext(Dispatchers.Main) {
                    context.startActivity(chooserIntent)
                }
            } catch (e: Exception) {
                Log.e("DoctorExport", "Error exporting for doctor: ${e.localizedMessage}")
            }
        }
    }

    fun exportForDoctorJSON(context: Context, rangeOption: String = "all") {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val json = generateDoctorJSON(profileFilter = null)
                val filename = "DoctorExport_${System.currentTimeMillis()}.json"
                val cacheFile = File(context.cacheDir, filename)
                cacheFile.writeText(json)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    cacheFile
                )

                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Health Records for Doctor (JSON)")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                val chooserIntent = Intent.createChooser(intent, "Send to Doctor via...").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                _lastDoctorExportTime.value = now
                sharedPrefs.edit().putLong("last_doctor_export_time", now).apply()

                withContext(Dispatchers.Main) {
                    context.startActivity(chooserIntent)
                }
            } catch (e: Exception) {
                Log.e("DoctorExport", "Error exporting JSON for doctor: ${e.localizedMessage}")
            }
        }
    }

    fun evaluateClinicalTriage(
        latestBp: BloodPressureRecord?,
        latestSugar: BloodSugarRecord?,
        latestWeight: Float?,
        heightCm: Float?
    ): JSONObject {
        val alertObj = JSONObject()
        val findings = JSONArray()
        var triageLevel = "NORMAL"

        latestBp?.let { bp ->
            if (bp.systolic >= 180 || bp.diastolic >= 120) {
                findings.put(JSONObject().apply {
                    put("type", "HYPERTENSIVE_CRISIS")
                    put("severity", "CRITICAL")
                    put("message", "Immediate clinical assessment recommended: Blood pressure ${bp.systolic}/${bp.diastolic} mmHg reaches hypertensive crisis threshold (>=180/120)")
                    put("value", "${bp.systolic}/${bp.diastolic}")
                    put("unit", "mmHg")
                })
                triageLevel = "CRITICAL"
            } else if (bp.systolic >= 140 || bp.diastolic >= 90) {
                findings.put(JSONObject().apply {
                    put("type", "STAGE_2_HYPERTENSION")
                    put("severity", "WARNING")
                    put("message", "Stage 2 Hypertension detected: Blood pressure ${bp.systolic}/${bp.diastolic} mmHg (>=140/90)")
                    put("value", "${bp.systolic}/${bp.diastolic}")
                    put("unit", "mmHg")
                })
                if (triageLevel != "CRITICAL") triageLevel = "WARNING"
            } else if (bp.systolic < 90 || bp.diastolic < 60) {
                findings.put(JSONObject().apply {
                    put("type", "HYPOTENSION")
                    put("severity", "WARNING")
                    put("message", "Hypotension detected: Blood pressure ${bp.systolic}/${bp.diastolic} mmHg (<90/60)")
                    put("value", "${bp.systolic}/${bp.diastolic}")
                    put("unit", "mmHg")
                })
                if (triageLevel != "CRITICAL") triageLevel = "WARNING"
            }

            if (bp.heartRate > 100) {
                findings.put(JSONObject().apply {
                    put("type", "TACHYCARDIA")
                    put("severity", "WARNING")
                    put("message", "Resting heart rate elevated: ${bp.heartRate} bpm (>100)")
                    put("value", bp.heartRate)
                    put("unit", "bpm")
                })
                if (triageLevel != "CRITICAL") triageLevel = "WARNING"
            } else if (bp.heartRate in 1..49) {
                findings.put(JSONObject().apply {
                    put("type", "BRADYCARDIA")
                    put("severity", "WARNING")
                    put("message", "Resting heart rate low: ${bp.heartRate} bpm (<50)")
                    put("value", bp.heartRate)
                    put("unit", "bpm")
                })
                if (triageLevel != "CRITICAL") triageLevel = "WARNING"
            }
        }

        latestSugar?.let { bs ->
            val isMmol = bs.unit.contains("mmol", ignoreCase = true)
            val mgDlValue = if (isMmol) bs.value * 18.018f else bs.value
            if (mgDlValue < 70f) {
                findings.put(JSONObject().apply {
                    put("type", "HYPOGLYCEMIA")
                    put("severity", "CRITICAL")
                    put("message", "Critical hypoglycemia reading: ${bs.value} ${bs.unit} (<70 mg/dL)")
                    put("value", bs.value)
                    put("unit", bs.unit)
                })
                triageLevel = "CRITICAL"
            } else if (mgDlValue > 250f) {
                findings.put(JSONObject().apply {
                    put("type", "SEVERE_HYPERGLYCEMIA")
                    put("severity", "CRITICAL")
                    put("message", "Severe hyperglycemia reading: ${bs.value} ${bs.unit} (>250 mg/dL)")
                    put("value", bs.value)
                    put("unit", bs.unit)
                })
                triageLevel = "CRITICAL"
            } else if (mgDlValue > 180f) {
                findings.put(JSONObject().apply {
                    put("type", "HYPERGLYCEMIA")
                    put("severity", "WARNING")
                    put("message", "Elevated blood glucose: ${bs.value} ${bs.unit} (>180 mg/dL)")
                    put("value", bs.value)
                    put("unit", bs.unit)
                })
                if (triageLevel != "CRITICAL") triageLevel = "WARNING"
            }
        }

        alertObj.put("status", if (findings.length() > 0) "ATTENTION_REQUIRED" else "NORMAL")
        alertObj.put("triage_level", triageLevel)
        alertObj.put("high_priority_findings", findings)

        val vitalsSummary = JSONObject()
        latestBp?.let {
            vitalsSummary.put("latest_blood_pressure", "${it.systolic}/${it.diastolic} mmHg")
            vitalsSummary.put("latest_heart_rate", "${it.heartRate} bpm")
        }
        latestSugar?.let {
            vitalsSummary.put("latest_blood_glucose", "${it.value} ${it.unit} (${it.category})")
        }
        if (latestWeight != null && latestWeight > 0f) {
            vitalsSummary.put("latest_weight_kg", latestWeight)
            if (heightCm != null && heightCm > 0f) {
                val heightM = heightCm / 100f
                val bmi = latestWeight / (heightM * heightM)
                vitalsSummary.put("calculated_bmi", String.format(Locale.US, "%.2f", bmi).toDoubleOrNull() ?: bmi)
            }
        }
        alertObj.put("recent_vitals_summary", vitalsSummary)
        return alertObj
    }

    fun generateDoctorJSON(profileFilter: Int? = null): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val root = JSONObject()
        root.put("schema_version", "2.0.0")

        val meta = JSONObject().apply {
            put("generated_at", sdf.format(Date()))
            put("application", "My Medical Journal")
            put("export_purpose", "Physician Clinical Review & EHR Ingestion")
            put("profile_scope", if (profileFilter == null) "full_family_record" else "profile_$profileFilter")
        }
        root.put("export_metadata", meta)

        val bpList = if (profileFilter == null) bloodPressureRecords.value else bloodPressureRecords.value.filter { it.profileId == profileFilter }
        val sugarList = if (profileFilter == null) bloodSugarRecords.value else bloodSugarRecords.value.filter { it.profileId == profileFilter }
        val weightList = if (profileFilter == null) weightRecords.value else weightRecords.value.filter { it.profileId == profileFilter }
        val heightList = if (profileFilter == null) heightRecords.value else heightRecords.value.filter { it.profileId == profileFilter }

        val latestBp = bpList.maxByOrNull { it.timestamp }
        val latestSugar = sugarList.maxByOrNull { it.timestamp }
        val latestWeight = weightList.maxByOrNull { it.timestamp }?.weightKg
        val latestHeight = heightList.maxByOrNull { it.timestamp }?.heightCm

        root.put("clinical_triage_alerts", evaluateClinicalTriage(latestBp, latestSugar, latestWeight, latestHeight))

        val info = emergencyInfo.value
        val patientObj = JSONObject().apply {
            put("full_name", info?.fullName ?: "")
            put("sex", info?.sex ?: "")
            put("blood_type", info?.bloodType ?: "")
            latestHeight?.let { put("height_cm", it) }
            latestWeight?.let { put("weight_kg", it) }
            if (latestWeight != null && latestHeight != null && latestHeight > 0f) {
                val hM = latestHeight / 100f
                val bmi = latestWeight / (hM * hM)
                put("bmi", String.format(Locale.US, "%.2f", bmi).toDoubleOrNull() ?: bmi)
            }
            val chronicArr = JSONArray()
            info?.chronicConditions?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach {
                chronicArr.put(it)
            }
            put("chronic_conditions", chronicArr)

            val allergiesArr = JSONArray()
            info?.allergies?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach {
                allergiesArr.put(it)
            }
            put("allergies", allergiesArr)

            put("emergency_contact", JSONObject().apply {
                put("name", info?.contactName ?: "")
                put("phone", info?.contactPhone ?: "")
            })
            put("additional_clinical_notes", info?.additionalNotes ?: "")
        }
        root.put("patient_profile", patientObj)

        val famArr = JSONArray()
        familyMembers.value.forEach { fam ->
            val famObj = JSONObject().apply {
                put("id", fam.id)
                put("name", fam.name)
                put("relationship", fam.relationship)
                put("date_of_birth", fam.dateOfBirth)
                put("sex", fam.sex)
                put("blood_type", fam.bloodType)
                put("height_cm", fam.heightCm)
                put("weight_kg", fam.weightKg)
                val condArr = JSONArray()
                fam.chronicConditions.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { condArr.put(it) }
                put("chronic_conditions", condArr)
                val algArr = JSONArray()
                fam.allergies.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { algArr.put(it) }
                put("allergies", algArr)
                put("emergency_contact", JSONObject().apply {
                    put("name", fam.emergencyContactName)
                    put("phone", fam.emergencyContactPhone)
                })
                put("notes", fam.notes)
            }
            famArr.put(famObj)
        }
        root.put("family_members", famArr)

        val medList = if (profileFilter == null) medications.value else medications.value.filter { it.profileId == profileFilter }
        val medArr = JSONArray()
        medList.forEach { med ->
            medArr.put(JSONObject().apply {
                put("name", med.name)
                put("dosage", med.dosage)
                put("frequency", med.frequency)
                put("status", if (med.isActive) "active" else "stopped")
                put("start_date", sdf.format(Date(med.timestamp)))
                put("profile_id", med.profileId)
            })
        }
        root.put("medications", medArr)

        val vitalsObj = JSONObject()
        val bpArr = JSONArray()
        bpList.forEach { bp ->
            bpArr.put(JSONObject().apply {
                put("measured_at", sdf.format(Date(bp.timestamp)))
                put("systolic", bp.systolic)
                put("diastolic", bp.diastolic)
                put("unit", "mmHg")
                put("heart_rate", bp.heartRate)
                put("heart_rate_unit", "bpm")
                put("notes", bp.notes)
                put("profile_id", bp.profileId)
            })
        }
        vitalsObj.put("blood_pressure", bpArr)

        val sugarArr = JSONArray()
        sugarList.forEach { bs ->
            sugarArr.put(JSONObject().apply {
                put("measured_at", sdf.format(Date(bs.timestamp)))
                put("value", bs.value)
                put("unit", bs.unit)
                put("meal_context", bs.category.lowercase().replace(" ", "_"))
                put("notes", bs.notes)
                put("profile_id", bs.profileId)
            })
        }
        vitalsObj.put("blood_glucose", sugarArr)

        val wArr = JSONArray()
        weightList.forEach { w ->
            wArr.put(JSONObject().apply {
                put("recorded_at", sdf.format(Date(w.timestamp)))
                put("weight_kg", w.weightKg)
                put("notes", w.notes)
                put("profile_id", w.profileId)
            })
        }
        vitalsObj.put("weight_logs", wArr)

        val hArr = JSONArray()
        heightList.forEach { h ->
            hArr.put(JSONObject().apply {
                put("recorded_at", sdf.format(Date(h.timestamp)))
                put("height_cm", h.heightCm)
                put("notes", h.notes)
                put("profile_id", h.profileId)
            })
        }
        vitalsObj.put("height_logs", hArr)
        root.put("vital_signs", vitalsObj)

        val sympList = if (profileFilter == null) symptoms.value else symptoms.value.filter { it.profileId == profileFilter }
        val sympArr = JSONArray()
        sympList.forEach { sym ->
            sympArr.put(JSONObject().apply {
                put("recorded_at", sdf.format(Date(sym.timestamp)))
                put("symptom", sym.symptomName)
                put("severity", sym.severity)
                put("notes", sym.notes)
                put("profile_id", sym.profileId)
            })
        }
        root.put("symptoms", sympArr)

        val labsList = if (profileFilter == null) labResults.value else labResults.value.filter { it.profileId == profileFilter }
        val labArr = JSONArray()
        labsList.forEach { lab ->
            labArr.put(JSONObject().apply {
                put("test_date", sdf.format(Date(lab.timestamp)))
                put("test_name", lab.testName)
                put("value", lab.value)
                put("unit", lab.unit)
                put("reference_range", lab.referenceRange)
                put("profile_id", lab.profileId)
            })
        }
        root.put("laboratory_results", labArr)

        val lifeObj = JSONObject()
        val slList = if (profileFilter == null) sleepRecords.value else sleepRecords.value.filter { it.profileId == profileFilter }
        val slArr = JSONArray()
        slList.forEach { sl ->
            slArr.put(JSONObject().apply {
                put("logged_at", sdf.format(Date(sl.timestamp)))
                put("hours", sl.hours)
                put("notes", sl.notes)
                put("profile_id", sl.profileId)
            })
        }
        lifeObj.put("sleep", slArr)

        val moodList = if (profileFilter == null) moodRecords.value else moodRecords.value.filter { it.profileId == profileFilter }
        val moodArr = JSONArray()
        moodList.forEach { m ->
            moodArr.put(JSONObject().apply {
                put("logged_at", sdf.format(Date(m.timestamp)))
                put("score", m.score)
                put("notes", m.notes)
                put("profile_id", m.profileId)
            })
        }
        lifeObj.put("mood", moodArr)
        root.put("lifestyle_logs", lifeObj)

        return root.toString(2)
    }

    private fun generateJSON(): String {
        return generateDoctorJSON(null)
    }

    private fun generateTXT(): String {
        val s = StringBuilder()
        s.append("MY MEDICAL JOURNAL - EXPORTED HEALTH RECORD STATUS\n")
        s.append("==================================================\n")
        s.append("Exported: ${formatDate(System.currentTimeMillis())}\n\n")

        s.append("BLOOD PRESSURE READINGS:\n")
        bloodPressureRecords.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.systolic}/${it.diastolic} mmHg (HR: ${it.heartRate} bpm) | Notes: ${it.notes}\n")
        }
        s.append("\nWEIGHT LOGS:\n")
        weightRecords.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.weightKg} kg | Notes: ${it.notes}\n")
        }
        s.append("\nMEDICATIONS:\n")
        medications.value.forEach {
            s.append("- ${it.name} (${it.dosage} - ${it.frequency}) | Active: ${it.isActive}\n")
        }
        s.append("\nSYMPTOMS:\n")
        symptoms.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.symptomName} [${it.severity}] | Notes: ${it.notes}\n")
        }
        s.append("\nSLEEP RECORDS:\n")
        sleepRecords.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.hours} hours | Notes: ${it.notes}\n")
        }
        s.append("\nLAB RESULTS:\n")
        labResults.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.testName} = ${it.value} ${it.unit} (Ref: ${it.referenceRange})\n")
        }
        s.append("\nBLOOD SUGAR RECORDS:\n")
        bloodSugarRecords.value.forEach {
            s.append("- ${formatDate(it.timestamp)}: ${it.value} ${it.unit} (${it.category}) | Notes: ${it.notes}\n")
        }
        return s.toString()
    }

    fun backupZIP(context: Context) {
        // Full backup: data.json for every profile plus all attachment files
        exportFullZip(context, null)
    }

    fun backupLocally(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dbData = generateJSON()
                val backupFile = File(context.cacheDir, "MyMedicalJournalBackup.json")
                backupFile.writeText(dbData)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    backupFile
                )

                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "My Medical Journal Local Backup")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, "Save Local Backup JSON..."))
                }

                val now = System.currentTimeMillis()
                _lastLocalBackupTime.value = now
                sharedPrefs.edit().putLong("last_local_backup_time", now).apply()
            } catch (e: Exception) {
                Log.e("Backup", e.localizedMessage ?: "Local Backup Error")
            }
        }
    }

    fun importLocalBackup(context: Context, uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            try {
                val jsonStr = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { inputStream ->
                        inputStream.bufferedReader().use { it.readText() }
                    }
                }
                if (jsonStr.isNullOrEmpty()) {
                    onResult(false, "File is empty")
                    return@launch
                }
                
                val result = restoreFromJSON(jsonStr)
                if (result) {
                    val now = System.currentTimeMillis()
                    _lastLocalBackupTime.value = now
                    sharedPrefs.edit().putLong("last_local_backup_time", now).apply()
                    onResult(true, "Data imported successfully!")
                } else {
                    onResult(false, "Failed to restore. Invalid file format.")
                }
            } catch (e: Exception) {
                onResult(false, e.localizedMessage ?: "Unknown Error")
            }
        }
    }

    // --- Google OAuth 2.0 PKCE Flow Support ---
    private fun generateCodeVerifier(): String {
        val secureRandom = SecureRandom()
        val code = ByteArray(32)
        secureRandom.nextBytes(code)
        return Base64.encodeToString(code, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val bytes = verifier.toByteArray(Charsets.US_ASCII)
        val messageDigest = MessageDigest.getInstance("SHA-256")
        val digest = messageDigest.digest(bytes)
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun getGoogleAuthUrl(): String {
        val verifier = generateCodeVerifier()
        sharedPrefs.edit().putString("google_oauth2_code_verifier", verifier).apply()
        
        val challenge = generateCodeChallenge(verifier)
        val clientId = _googleClientId.value.trim()
        val redirectUri = "http://localhost"
        
        val scope = java.net.URLEncoder.encode(
            "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/userinfo.email",
            "UTF-8"
        )
        
        return "https://accounts.google.com/o/oauth2/v2/auth" +
                "?client_id=$clientId" +
                "&redirect_uri=$redirectUri" +
                "&response_type=code" +
                "&scope=$scope" +
                "&code_challenge=$challenge" +
                "&code_challenge_method=S256" +
                "&access_type=offline" +
                "&prompt=consent"
    }

    fun completeGoogleSignIn(code: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _googleDriveIsSyncing.value = true
                _googleDriveSyncStatus.value = "Exchanging code for tokens..."
                
                val verifier = sharedPrefs.getString("google_oauth2_code_verifier", "") ?: ""
                val clientId = _googleClientId.value.trim()
                
                if (verifier.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onResult(false, "Authentication flow verifier missing. Retrying.")
                    }
                    _googleDriveSyncStatus.value = "Sign-in failed."
                    _googleDriveIsSyncing.value = false
                    return@launch
                }
                
                val client = OkHttpClient()
                val formBody = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("code_verifier", verifier)
                    .add("code", code)
                    .add("redirect_uri", "http://localhost")
                    .add("grant_type", "authorization_code")
                    .build()
                
                val request = Request.Builder()
                    .url("https://oauth2.googleapis.com/token")
                    .post(formBody)
                    .build()
                
                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: ""
                    if (response.isSuccessful && bodyStr.isNotEmpty()) {
                        val json = JSONObject(bodyStr)
                        val accessToken = json.optString("access_token")
                        val refreshToken = json.optString("refresh_token")
                        val expiresIn = json.optLong("expires_in", 3600)
                        val expiryTime = System.currentTimeMillis() + (expiresIn * 1000L)
                        
                        sharedPrefs.edit()
                            .putString("google_oauth2_access_token", accessToken)
                            .putString("google_oauth2_refresh_token", refreshToken)
                            .putLong("google_oauth2_token_expiry", expiryTime)
                            .apply()
                        
                        _isGoogleSignedIn.value = true
                        _googleDriveSyncStatus.value = "Retrieving account details..."
                        
                        fetchGoogleProfileEmail(accessToken)
                        
                        _googleDriveSyncStatus.value = "Logged in successfully!"
                        withContext(Dispatchers.Main) {
                            onResult(true, "Signed in successfully!")
                        }
                    } else {
                        Log.e("OAuth", "Code exchange failed: $bodyStr")
                        _googleDriveSyncStatus.value = "Sign-in exchange failed."
                        withContext(Dispatchers.Main) {
                            onResult(false, "OAuth Code exchange failed. Double check your Client ID.")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("OAuth", "Error Completing Login: ${e.localizedMessage}")
                _googleDriveSyncStatus.value = "Connection error."
                withContext(Dispatchers.Main) {
                    onResult(false, "Connection error: ${e.localizedMessage}")
                }
            } finally {
                _googleDriveIsSyncing.value = false
            }
        }
    }

    private suspend fun getOrRefreshToken(): String? {
        val refreshToken = sharedPrefs.getString("google_oauth2_refresh_token", "") ?: ""
        if (refreshToken.isEmpty()) {
            return null
        }
        
        val expiry = sharedPrefs.getLong("google_oauth2_token_expiry", 0L)
        val accessToken = sharedPrefs.getString("google_oauth2_access_token", "") ?: ""
        
        // If still valid (with 5 min safety buffer), return current access token
        if (System.currentTimeMillis() < expiry - 300_000L && accessToken.isNotEmpty()) {
            return accessToken
        }
        
        // Needs automatic refresh!
        try {
            _googleDriveSyncStatus.value = "Refreshing connection token..."
            val clientId = _googleClientId.value.trim()
            val client = OkHttpClient()
            val formBody = FormBody.Builder()
                .add("client_id", clientId)
                .add("refresh_token", refreshToken)
                .add("grant_type", "refresh_token")
                .build()
            
            val request = Request.Builder()
                .url("https://oauth2.googleapis.com/token")
                .post(formBody)
                .build()
            
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.isSuccessful && bodyStr.isNotEmpty()) {
                    val json = JSONObject(bodyStr)
                    val newAccessToken = json.optString("access_token")
                    val expiresIn = json.optLong("expires_in", 3600)
                    val expiryTime = System.currentTimeMillis() + (expiresIn * 1000L)
                    
                    val optNewRefreshToken = json.optString("refresh_token", "")
                    
                    val editor = sharedPrefs.edit()
                    editor.putString("google_oauth2_access_token", newAccessToken)
                    editor.putLong("google_oauth2_token_expiry", expiryTime)
                    if (optNewRefreshToken.isNotEmpty()) {
                        editor.putString("google_oauth2_refresh_token", optNewRefreshToken)
                    }
                    editor.apply()
                    
                    return newAccessToken
                } else {
                    Log.e("OAuth", "Refresh failed: $bodyStr")
                }
            }
        } catch (e: Exception) {
            Log.e("OAuth", "Refresh network error: ${e.localizedMessage}")
        }
        
        return null
    }

    private fun fetchGoogleProfileEmail(accessToken: String) {
        val client = OkHttpClient()
        val request = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v3/userinfo")
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        
        try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.isSuccessful && bodyStr.isNotEmpty()) {
                    val json = JSONObject(bodyStr)
                    val email = json.optString("email", "")
                    if (email.isNotEmpty()) {
                        _googleAccountEmail.value = email
                        sharedPrefs.edit().putString("google_account_email", email).apply()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("OAuth", "Profile fetch failed: ${e.localizedMessage}")
        }
    }

    fun googleSignOut() {
        sharedPrefs.edit()
            .remove("google_oauth2_access_token")
            .remove("google_oauth2_refresh_token")
            .remove("google_oauth2_token_expiry")
            .remove("google_oauth2_code_verifier")
            .remove("google_account_email")
            .apply()
        
        _googleAccountEmail.value = ""
        _isGoogleSignedIn.value = false
        _googleDriveSyncStatus.value = "Disconnected"
    }

    fun syncToGoogleDrive(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _googleDriveIsSyncing.value = true
            _googleDriveSyncStatus.value = "Authenticating..."
            delay(1000)

            try {
                val dbJson = generateJSON()
                
                // Try dynamic auto token first
                var oauthToken = getOrRefreshToken() ?: ""
                
                // Fallback to manual custom token or BuildConfig compile token
                if (oauthToken.isEmpty()) {
                    oauthToken = _manualDriveToken.value
                    if (oauthToken.isEmpty()) {
                        oauthToken = try {
                            val field = BuildConfig::class.java.getField("GOOGLE_DRIVE_OAUTH_TOKEN")
                            field.get(null) as? String ?: ""
                        } catch (e: Exception) {
                            ""
                        }
                    }
                }

                if (oauthToken.isNotEmpty() && oauthToken != "null") {
                    _googleDriveSyncStatus.value = "Uploading to Google Drive..."
                    val client = OkHttpClient()
                    val mediaType = "application/json; charset=UTF-8".toMediaType()

                    val query = "name='MyMedicalJournalBackup.json' and trashed=false"
                    val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
                    val searchRequest = Request.Builder()
                        .url("https://www.googleapis.com/drive/v3/files?q=$encodedQuery")
                        .addHeader("Authorization", "Bearer $oauthToken")
                        .build()

                    var existingFileId: String? = null
                    client.newCall(searchRequest).execute().use { response ->
                        if (response.isSuccessful) {
                            val resData = response.body?.string() ?: ""
                            val resJson = JSONObject(resData)
                            val files = resJson.optJSONArray("files")
                            if (files != null && files.length() > 0) {
                                existingFileId = files.getJSONObject(0).optString("id")
                            }
                        }
                    }

                    val url = if (existingFileId != null) {
                        "https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=media"
                    } else {
                        "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
                    }

                    val requestBody = if (existingFileId != null) {
                        dbJson.toRequestBody(mediaType)
                    } else {
                        val boundary = "MyCustomBoundary"
                        val multipartContent = buildString {
                            append("--$boundary\r\n")
                            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                            append("{\"name\": \"MyMedicalJournalBackup.json\", \"mimeType\": \"application/json\"}\r\n")
                            append("--$boundary\r\n")
                            append("Content-Type: application/json\r\n\r\n")
                            append(dbJson)
                            append("\r\n--$boundary--\r\n")
                        }
                        multipartContent.toRequestBody("multipart/related; boundary=$boundary".toMediaType())
                    }

                    val uploadRequest = Request.Builder()
                        .url(url)
                        .method(if (existingFileId != null) "PATCH" else "POST", requestBody)
                        .addHeader("Authorization", "Bearer $oauthToken")
                        .build()

                    client.newCall(uploadRequest).execute().use { response ->
                        if (response.isSuccessful) {
                            val now = System.currentTimeMillis()
                            _lastDriveBackupTime.value = now
                            sharedPrefs.edit().putLong("last_drive_backup_time", now).apply()
                            _googleDriveSyncStatus.value = "Synced successfully!"
                        } else {
                            val errorMsg = response.body?.string() ?: ""
                            Log.e("Upload", "Google Drive Upload Failed: $errorMsg")
                            _googleDriveSyncStatus.value = "Sync failed: expired connection or server error."
                        }
                    }
                } else {
                    _googleDriveSyncStatus.value = "Sign-in required to sync."
                }
            } catch (e: Exception) {
                _googleDriveSyncStatus.value = "Sync failed: ${e.localizedMessage ?: "Unknown network error."}"
            } finally {
                _googleDriveIsSyncing.value = false
            }
        }
    }

    fun restoreFromGoogleDrive(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            _googleDriveIsSyncing.value = true
            _googleDriveSyncStatus.value = "Searching backup in Drive..."
            delay(1000)

            try {
                // Try dynamic auto token first
                var oauthToken = getOrRefreshToken() ?: ""
                
                // Fallback to manual custom token or BuildConfig compile token
                if (oauthToken.isEmpty()) {
                    oauthToken = _manualDriveToken.value
                    if (oauthToken.isEmpty()) {
                        oauthToken = try {
                            val field = BuildConfig::class.java.getField("GOOGLE_DRIVE_OAUTH_TOKEN")
                            field.get(null) as? String ?: ""
                        } catch (e: Exception) {
                            ""
                        }
                    }
                }

                if (oauthToken.isNotEmpty() && oauthToken != "null") {
                    val client = OkHttpClient()

                    val query = "name='MyMedicalJournalBackup.json' and trashed=false"
                    val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
                    val searchRequest = Request.Builder()
                        .url("https://www.googleapis.com/drive/v3/files?q=$encodedQuery")
                        .addHeader("Authorization", "Bearer $oauthToken")
                        .build()

                    var fileId: String? = null
                    client.newCall(searchRequest).execute().use { response ->
                        if (response.isSuccessful) {
                            val resJson = JSONObject(response.body?.string() ?: "")
                            val files = resJson.optJSONArray("files")
                            if (files != null && files.length() > 0) {
                                fileId = files.getJSONObject(0).optString("id")
                            }
                        }
                    }

                    if (fileId != null) {
                        _googleDriveSyncStatus.value = "Downloading backup logs..."
                        val downloadRequest = Request.Builder()
                            .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                            .addHeader("Authorization", "Bearer $oauthToken")
                            .build()

                        client.newCall(downloadRequest).execute().use { response ->
                            if (response.isSuccessful) {
                                val jsonStr = response.body?.string() ?: ""
                                val parsed = restoreFromJSON(jsonStr)
                                if (parsed) {
                                    val now = System.currentTimeMillis()
                                    _lastDriveBackupTime.value = now
                                    sharedPrefs.edit().putLong("last_drive_backup_time", now).apply()
                                    _googleDriveSyncStatus.value = "Logs restored completely from Drive!"
                                } else {
                                    _googleDriveSyncStatus.value = "Restore failed: Invalid backup format."
                                }
                            } else {
                                _googleDriveSyncStatus.value = "Download failed."
                            }
                        }
                    } else {
                        _googleDriveSyncStatus.value = "No backup found in Google Drive."
                    }
                } else {
                    _googleDriveSyncStatus.value = "Sign-in required to restore."
                }
            } catch (e: Exception) {
                _googleDriveSyncStatus.value = "Restore failed: ${e.localizedMessage ?: "Unknown network error."}"
            } finally {
                _googleDriveIsSyncing.value = false
            }
        }
    }

    private fun parseTimestampValue(obj: JSONObject, vararg keys: String): Long {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val v = obj.get(k)
                if (v is Number) return v.toLong()
                val s = v.toString().trim()
                val longVal = s.toLongOrNull()
                if (longVal != null) return longVal
                try {
                    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                    val parsed = sdf.parse(s)
                    if (parsed != null) return parsed.time
                } catch (e: Exception) {}
            }
        }
        return System.currentTimeMillis()
    }

    private suspend fun restoreFromJSON(jsonStr: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(jsonStr)
            val vitals = root.optJSONObject("vital_signs")
            val lifestyle = root.optJSONObject("lifestyle_logs")

            // 1. Blood Pressure
            val bpArr = vitals?.optJSONArray("blood_pressure") ?: root.optJSONArray("blood_pressure")
            bpArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val profileId = obj.optInt("profileId", 0)
                    val systolic = obj.optInt("systolic")
                    val diastolic = obj.optInt("diastolic")
                    val heartRate = obj.optInt("heartRate")
                    val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    val key = bpKey(profileId, timestamp, systolic, diastolic, heartRate)
                    if (!existing.add(key)) continue
                    repository.insertBloodPressure(
                        BloodPressureRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            systolic = obj.optInt("systolic"),
                            diastolic = obj.optInt("diastolic"),
                            heartRate = if (obj.has("heart_rate")) obj.optInt("heart_rate") else obj.optInt("heartRate"),
                            timestamp = parseTimestampValue(obj, "measured_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 2. Weight
            val weightArr = vitals?.optJSONArray("weight_logs") ?: root.optJSONArray("weight")
            weightArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val wt = if (obj.has("weight_kg")) obj.optDouble("weight_kg") else obj.optDouble("weightKg")
                    repository.insertWeight(
                        WeightRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            weightKg = wt.toFloat(),
                            timestamp = parseTimestampValue(obj, "recorded_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 3. Medications
            root.optJSONArray("medications")?.let { arr ->
                val existing = repository.allMedications.first()
                    .map { medicationKey(it.profileId, it.name, it.dosage, it.frequency) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val active = if (obj.has("status")) {
                        obj.optString("status").equals("active", ignoreCase = true)
                    } else {
                        obj.optBoolean("isActive", true)
                    }
                    repository.insertMedication(
                        MedicationRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            name = obj.optString("name"),
                            dosage = obj.optString("dosage"),
                            frequency = obj.optString("frequency"),
                            isActive = active,
                            timestamp = parseTimestampValue(obj, "start_date", "timestamp")
                        )
                    )
                }
            }

            // 4. Symptoms
            root.optJSONArray("symptoms")?.let { arr ->
                val existing = repository.allSymptoms.first()
                    .map { symptomKey(it.profileId, it.timestamp, it.symptomName, it.severity) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = if (obj.has("symptom")) obj.optString("symptom") else obj.optString("symptomName")
                    repository.insertSymptom(
                        SymptomRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            symptomName = name,
                            severity = obj.optString("severity", "Mild"),
                            timestamp = parseTimestampValue(obj, "recorded_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 5. Sleep
            val sleepArr = lifestyle?.optJSONArray("sleep") ?: root.optJSONArray("sleep")
            sleepArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val profileId = obj.optInt("profileId", 0)
                    val hours = obj.optDouble("hours").toFloat()
                    val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    val key = sleepKey(profileId, timestamp, hours)
                    if (!existing.add(key)) continue
                    repository.insertSleep(
                        SleepRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            hours = obj.optDouble("hours").toFloat(),
                            timestamp = parseTimestampValue(obj, "logged_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 6. Blood Sugar
            val sugarArr = vitals?.optJSONArray("blood_glucose") ?: root.optJSONArray("blood_sugar")
            sugarArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val cat = if (obj.has("meal_context")) obj.optString("meal_context") else obj.optString("category", "Fasting")
                    repository.insertBloodSugar(
                        BloodSugarRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            value = obj.optDouble("value").toFloat(),
                            unit = obj.optString("unit", "mg/dL"),
                            category = cat,
                            timestamp = parseTimestampValue(obj, "measured_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 7. Lab Results
            val labArr = root.optJSONArray("laboratory_results") ?: root.optJSONArray("lab_results")
            labArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val testName = if (obj.has("test_name")) obj.optString("test_name") else obj.optString("testName")
                    val refRange = if (obj.has("reference_range")) obj.optString("reference_range") else obj.optString("referenceRange")
                    repository.insertLabResult(
                        LabResultRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            testName = testName,
                            value = obj.optDouble("value").toFloat(),
                            unit = obj.optString("unit"),
                            referenceRange = refRange,
                            timestamp = parseTimestampValue(obj, "test_date", "timestamp")
                        )
                    )
                }
            }

            // 8. Emergency Info / Patient Profile
            val patientProfile = root.optJSONObject("patient_profile")
            val emergencyInfoObj = root.optJSONObject("emergency_info")
            if (patientProfile != null) {
                val chronicConditionsStr = when (val c = patientProfile.opt("chronic_conditions")) {
                    is JSONArray -> (0 until c.length()).joinToString(", ") { c.getString(it) }
                    else -> patientProfile.optString("chronic_conditions", "")
                }
                val allergiesStr = when (val a = patientProfile.opt("allergies")) {
                    is JSONArray -> (0 until a.length()).joinToString(", ") { a.getString(it) }
                    else -> patientProfile.optString("allergies", "")
                }
                val contactObj = patientProfile.optJSONObject("emergency_contact")
                repository.insertEmergencyInfo(
                    EmergencyInfo(
                        id = 1,
                        fullName = patientProfile.optString("full_name", patientProfile.optString("fullName")),
                        bloodType = patientProfile.optString("blood_type", patientProfile.optString("bloodType")),
                        allergies = allergiesStr,
                        chronicConditions = chronicConditionsStr,
                        contactName = contactObj?.optString("name") ?: patientProfile.optString("contactName"),
                        contactPhone = contactObj?.optString("phone") ?: patientProfile.optString("contactPhone"),
                        additionalNotes = patientProfile.optString("additional_clinical_notes", patientProfile.optString("additionalNotes")),
                        sex = patientProfile.optString("sex"),
                        numberOfChildren = patientProfile.optInt("numberOfChildren", 0)
                    )
                )
            } else if (emergencyInfoObj != null) {
                repository.insertEmergencyInfo(
                    EmergencyInfo(
                        id = emergencyInfoObj.optInt("id", 1),
                        fullName = emergencyInfoObj.optString("fullName"),
                        bloodType = emergencyInfoObj.optString("bloodType"),
                        allergies = emergencyInfoObj.optString("allergies"),
                        chronicConditions = emergencyInfoObj.optString("chronicConditions"),
                        contactName = emergencyInfoObj.optString("contactName"),
                        contactPhone = emergencyInfoObj.optString("contactPhone"),
                        additionalNotes = emergencyInfoObj.optString("additionalNotes"),
                        sex = emergencyInfoObj.optString("sex"),
                        numberOfChildren = emergencyInfoObj.optInt("numberOfChildren", 0)
                    )
                )
            }

            // 9. Mood Records
            val moodArr = lifestyle?.optJSONArray("mood") ?: root.optJSONArray("mood_records")
            moodArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val profileId = obj.optInt("profileId", 0)
                    val score = obj.optInt("score", 3)
                    val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    val key = moodKey(profileId, timestamp, score)
                    if (!existing.add(key)) continue
                    repository.insertMood(
                        MoodRecord(
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            score = obj.optInt("score", 3),
                            notes = obj.optString("notes"),
                            timestamp = parseTimestampValue(obj, "logged_at", "timestamp")
                        )
                    )
                }
            }

            // 10. Family Members
            root.optJSONArray("family_members")?.let { arr ->
                val existing = repository.allFamilyMembers.first()
                    .map { familyMemberKey(it.name, it.relationship, it.dateOfBirth) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val famChronic = when (val c = obj.opt("chronic_conditions")) {
                        is JSONArray -> (0 until c.length()).joinToString(", ") { c.getString(it) }
                        else -> obj.optString("chronicConditions", obj.optString("chronic_conditions", ""))
                    }
                    val famAllergies = when (val a = obj.opt("allergies")) {
                        is JSONArray -> (0 until a.length()).joinToString(", ") { a.getString(it) }
                        else -> obj.optString("allergies", "")
                    }
                    val famContact = obj.optJSONObject("emergency_contact")
                    val contactName = famContact?.optString("name") ?: obj.optString("emergencyContactName")
                    val contactPhone = famContact?.optString("phone") ?: obj.optString("emergencyContactPhone")
                    val h = if (obj.has("height_cm")) obj.optDouble("height_cm", 0.0) else obj.optDouble("heightCm", 0.0)
                    val w = if (obj.has("weight_kg")) obj.optDouble("weight_kg", 0.0) else obj.optDouble("weightKg", 0.0)

                    repository.insertFamilyMember(
                        FamilyMemberProfile(
                            id = obj.optInt("id", 0),
                            name = obj.optString("name"),
                            relationship = obj.optString("relationship"),
                            dateOfBirth = if (obj.has("date_of_birth")) obj.optString("date_of_birth") else obj.optString("dateOfBirth"),
                            bloodType = if (obj.has("blood_type")) obj.optString("blood_type") else obj.optString("bloodType"),
                            notes = obj.optString("notes"),
                            sex = obj.optString("sex"),
                            chronicConditions = famChronic,
                            allergies = famAllergies,
                            emergencyContactName = contactName,
                            emergencyContactPhone = contactPhone,
                            heightCm = h.toFloat(),
                            weightKg = w.toFloat()
                        )
                    )
                }
            }

            // 11. Height records (child growth)
            val heightArr = vitals?.optJSONArray("height_logs") ?: root.optJSONArray("height_records")
            heightArr?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val h = if (obj.has("height_cm")) obj.optDouble("height_cm") else obj.optDouble("heightCm")
                    repository.insertHeight(
                        HeightRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            heightCm = h.toFloat(),
                            timestamp = parseTimestampValue(obj, "recorded_at", "timestamp"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            // 12. Period records
            root.optJSONArray("period_records")?.let { arr ->
                val existing = repository.allPeriods.first()
                    .map { periodKey(it.profileId, it.startTimestamp, it.endTimestamp, it.flow) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val profileId = obj.optInt("profileId", 0)
                    val startTimestamp = obj.optLong("startTimestamp", System.currentTimeMillis())
                    val endTimestamp = obj.optLong("endTimestamp", 0L)
                    val flow = obj.optString("flow", "Medium")
                    val key = periodKey(profileId, startTimestamp, endTimestamp, flow)
                    if (!existing.add(key)) continue
                    repository.insertPeriod(
                        PeriodRecord(
                            id = obj.optInt("id", 0),
                            profileId = obj.optInt("profile_id", obj.optInt("profileId", 0)),
                            startTimestamp = parseTimestampValue(obj, "startTimestamp"),
                            endTimestamp = obj.optLong("endTimestamp", 0L),
                            flow = obj.optString("flow", "Medium"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }

            true
        } catch (e: Exception) {
            Log.e("Restore", "Failed to parse json backup", e)
            false
        }
    }

    /**
     * One-time cleanup for records duplicated by old backup imports (before the dedup fix in
     * restoreFromJSON above existed). Groups each table by the same identity key used there and
     * deletes every row in a group after the first. Returns a map of table name -> rows removed.
     */
    fun deduplicateExistingRecords(onResult: (Map<String, Int>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = mutableMapOf<String, Int>()

            val bpList = repository.allBloodPressure.first()
            removed["blood_pressure"] = bpList.groupBy { bpKey(it.profileId, it.timestamp, it.systolic, it.diastolic, it.heartRate) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteBloodPressure(it) }.size }

            val weightList = repository.allWeight.first()
            removed["weight"] = weightList.groupBy { weightKey(it.profileId, it.timestamp, it.weightKg) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteWeight(it) }.size }

            val medList = repository.allMedications.first()
            removed["medications"] = medList.groupBy { medicationKey(it.profileId, it.name, it.dosage, it.frequency) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteMedication(it) }.size }

            val symptomList = repository.allSymptoms.first()
            removed["symptoms"] = symptomList.groupBy { symptomKey(it.profileId, it.timestamp, it.symptomName, it.severity) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteSymptom(it) }.size }

            val sleepList = repository.allSleep.first()
            removed["sleep"] = sleepList.groupBy { sleepKey(it.profileId, it.timestamp, it.hours) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteSleep(it) }.size }

            val sugarList = repository.allBloodSugar.first()
            removed["blood_sugar"] = sugarList.groupBy { bloodSugarKey(it.profileId, it.timestamp, it.value, it.unit, it.category) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteBloodSugar(it) }.size }

            val labList = repository.allLabResults.first()
            removed["lab_results"] = labList.groupBy { labResultKey(it.profileId, it.timestamp, it.testName, it.value, it.unit) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteLabResult(it) }.size }

            val moodList = repository.allMoods.first()
            removed["mood_records"] = moodList.groupBy { moodKey(it.profileId, it.timestamp, it.score) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteMood(it) }.size }

            val familyList = repository.allFamilyMembers.first()
            removed["family_members"] = familyList.groupBy { familyMemberKey(it.name, it.relationship, it.dateOfBirth) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteFamilyMember(it) }.size }

            val heightList = repository.allHeights.first()
            removed["height_records"] = heightList.groupBy { heightKey(it.profileId, it.timestamp, it.heightCm) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deleteHeight(it) }.size }

            val periodList = repository.allPeriods.first()
            removed["period_records"] = periodList.groupBy { periodKey(it.profileId, it.startTimestamp, it.endTimestamp, it.flow) }
                .values.sumOf { group -> group.drop(1).onEach { repository.deletePeriod(it) }.size }

            withContext(Dispatchers.Main) { onResult(removed) }
        }
    }
}

enum class DangerSeverity { CRISIS, HIGH, WARNING }

data class DangerAlert(
    val severity: DangerSeverity,
    val title: String,
    val message: String
)

data class BpCorrelationBucket(
    val label: String,
    val avgSystolic: Float,
    val avgDiastolic: Float,
    val count: Int
)

data class BpCorrelationData(
    val bySleep: List<BpCorrelationBucket> = emptyList(),
    val bySmoking: List<BpCorrelationBucket> = emptyList(),
    val byActivity: List<BpCorrelationBucket> = emptyList(),
    val bySleepSmoking: List<BpCorrelationBucket> = emptyList(),
    val bySleepActivity: List<BpCorrelationBucket> = emptyList(),
    val bySmokingActivity: List<BpCorrelationBucket> = emptyList(),
    val byAllThree: List<BpCorrelationBucket> = emptyList()
)

private fun sleepBucketLabel(hours: Float): String = when {
    hours < 6f -> "<6h"
    hours <= 10f -> "6-10h"
    else -> ">10h"
}

private fun smokingBucketLabel(cigarettes: Float): String = when {
    cigarettes <= 5f -> "0-5"
    cigarettes <= 10f -> "6-10"
    cigarettes <= 20f -> "11-20"
    else -> ">20"
}

private fun activityBucketLabel(exerciseMinutes: Float): String =
    if (exerciseMinutes > 0f) "Active" else "No Activity"

private fun buildBpBuckets(
    items: List<Pair<String, BloodPressureRecord>>,
    order: List<String>
): List<BpCorrelationBucket> {
    val grouped = items.groupBy({ it.first }, { it.second })
    return order.mapNotNull { label ->
        val recs = grouped[label]
        if (recs.isNullOrEmpty()) return@mapNotNull null
        BpCorrelationBucket(
            label = label,
            avgSystolic = recs.map { it.systolic }.average().toFloat(),
            avgDiastolic = recs.map { it.diastolic }.average().toFloat(),
            count = recs.size
        )
    }
}

/**
 * Shared mg/dL <-> mmol/L conversion factors. Previously there were three independently
 * maintained copies of the glucose factor (HealthViewModel.normalizeBloodSugarToMgDl and two
 * inline copies in MainScreen.kt's getBloodSugarStatus/getBloodSugarStatusColor) that could
 * drift out of sync with each other; this consolidates them and adds cholesterol/triglyceride
 * factors for lab-result export normalization.
 */
class HealthViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HealthViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HealthViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

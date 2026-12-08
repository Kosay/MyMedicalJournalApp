package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.LocalStrings
import com.example.ui.HealthViewModel
import com.example.ui.DangerAlert
import com.example.ui.DangerSeverity
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.ui.theme.*
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: HealthViewModel) {
    val selectedTab by viewModel.selectedTab.collectAsState()
    val currentLang by viewModel.language.collectAsState()
    
    // Quick translation helper
    fun trans(key: String): String = LocalStrings.get(key, currentLang)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = trans(selectedTab),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 8.dp
            ) {
                listOf("home", "track", "lifestyle", "more", "settings").forEach { tab ->
                    val isSelected = selectedTab == tab
                    val label = when (tab) {
                        "home" -> trans("home")
                        "track" -> trans("track")
                        "lifestyle" -> trans("lifestyle")
                        "more" -> trans("more")
                        else -> trans("settings")
                    }
                    val icon = when (tab) {
                        "home" -> Icons.Default.Home
                        "track" -> Icons.Default.Favorite
                        "lifestyle" -> Icons.Default.DirectionsRun
                        "more" -> Icons.Default.Menu
                        else -> Icons.Default.Settings
                    }

                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { viewModel.selectTab(tab) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        icon = { Icon(icon, contentDescription = label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            indicatorColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                "home" -> DashboardScreen(viewModel, currentLang)
                "track" -> TrackScreen(viewModel, currentLang)
                "lifestyle" -> LifestyleScreen(viewModel, currentLang)
                "more" -> MoreScreen(viewModel, currentLang)
                "settings" -> SettingsScreen(viewModel, currentLang)
            }
        }
    }
}

// Profile selector: switch whose records are shown/added across the whole app
@Composable
fun ProfileSelectorRow(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String): String = LocalStrings.get(key, lang)
    val familyMembers by viewModel.familyMembers.collectAsState()
    val activeId by viewModel.activeProfileId.collectAsState()

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = activeId == 0,
                onClick = { viewModel.setActiveProfile(null) },
                label = { Text(trans("me"), fontWeight = if (activeId == 0) FontWeight.Bold else FontWeight.Normal) },
                leadingIcon = { Icon(Icons.Default.Person, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = HighlightTeal,
                    selectedLabelColor = SlateDarkBg,
                    selectedLeadingIconColor = SlateDarkBg
                )
            )
        }
        items(familyMembers) { member ->
            val selected = activeId == member.id
            FilterChip(
                selected = selected,
                onClick = { viewModel.setActiveProfile(member) },
                label = { Text(member.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                leadingIcon = { Icon(Icons.Default.Group, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = HighlightTeal,
                    selectedLabelColor = SlateDarkBg,
                    selectedLeadingIconColor = SlateDarkBg
                )
            )
        }
    }
}

// ==========================================
// 1. DASHBOARD SCREEN
// ==========================================
@Composable
fun DashboardScreen(viewModel: HealthViewModel, lang: String) {
    val bpList by viewModel.bloodPressureRecords.collectAsState()
    val weightList by viewModel.weightRecords.collectAsState()
    val sleepList by viewModel.sleepRecords.collectAsState()
    val labList by viewModel.labResults.collectAsState()
    val sugarList by viewModel.bloodSugarRecords.collectAsState()
    val heightCm by viewModel.heightCm.collectAsState()

    fun trans(key: String): String = LocalStrings.get(key, lang)

    val bpLatest = bpList.firstOrNull()
    val weightLatest = weightList.firstOrNull()
    val sleepLatest = sleepList.firstOrNull()
    val cholesterolLatest = labList.firstOrNull { it.testName.lowercase() == "cholesterol" } ?: labList.firstOrNull { it.testName.lowercase().contains("chol") }
    val trigLatest = labList.firstOrNull { it.testName.lowercase() == "triglycerides" } ?: labList.firstOrNull { it.testName.lowercase().contains("trig") }
    val sugarLatest = sugarList.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ProfileSelectorRow(viewModel, lang)
        }

        item {
            // High fidelity 2x3 Grid Layout of medical metrics matched to Screenshot 1!
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Blood Pressure Card — show "--" until a real record exists
                DashboardCard(
                    title = trans("blood_pressure"),
                    value = bpLatest?.let { "${it.systolic}/${it.diastolic}" } ?: "--",
                    unit = if (bpLatest != null) "mmHg" else "",
                    statusText = bpLatest?.let { getBloodPressureStatus(it.systolic, it.diastolic, lang) } ?: trans("no_records"),
                    statusColor = bpLatest?.let { getBloodPressureStatusColor(it.systolic, it.diastolic) } ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.weight(1f)
                )
                // Weight & Dynamic BMI Card
                val wVal = weightLatest?.weightKg
                val bmi = if (wVal != null && heightCm > 0f) wVal / ((heightCm / 100f) * (heightCm / 100f)) else null
                DashboardCard(
                    title = trans("weight"),
                    value = wVal?.let { "$it kg" } ?: "--",
                    statusText = bmi?.let { "BMI ${String.format(Locale.US, "%.1f", it)}" } ?: trans("no_records"),
                    statusColor = when {
                        bmi == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        bmi in 18.5..24.9 -> HighlightTeal
                        else -> WarningYellow
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Heart Rate Card
                DashboardCard(
                    title = trans("heart_rate"),
                    value = bpLatest?.let { "${it.heartRate} bpm" } ?: "--",
                    statusText = bpLatest?.let { if (it.heartRate in 60..100) trans("normal") else trans("elevated") } ?: trans("no_records"),
                    statusColor = if (bpLatest != null) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.weight(1f)
                )
                // Sleep Card
                DashboardCard(
                    title = trans("sleep"),
                    value = sleepLatest?.let { "${it.hours} h" } ?: "--",
                    statusText = sleepLatest?.let { if (it.hours >= 7.0f) trans("normal") else trans("low") } ?: trans("no_records"),
                    statusColor = if (sleepLatest != null) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Cholesterol (Standard range < 200 mg/dL)
                val cholVal = cholesterolLatest?.value
                DashboardCard(
                    title = trans("cholesterol"),
                    value = cholVal?.let { "${it.toInt()}" } ?: "--",
                    unit = if (cholVal != null) "mg/dL" else "",
                    statusText = cholVal?.let { if (it < 200) trans("normal") else trans("high") } ?: trans("no_records"),
                    statusColor = when {
                        cholVal == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        cholVal < 200 -> HighlightTeal
                        else -> AlertRed
                    },
                    modifier = Modifier.weight(1f)
                )
                // Triglycerides
                val trigVal = trigLatest?.value
                val isTrigHigh = trigVal != null && trigVal >= 150
                DashboardCard(
                    title = trans("triglycerides"),
                    value = trigVal?.let { "${it.toInt()}" } ?: "--",
                    unit = if (trigVal != null) "mg/dL" else "",
                    statusText = trigVal?.let { if (isTrigHigh) trans("high") else trans("normal") } ?: trans("no_records"),
                    statusColor = when {
                        trigVal == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        isTrigHigh -> AlertRed
                        else -> HighlightTeal
                    },
                    showWarningIcon = isTrigHigh,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (sugarLatest != null) {
                    val sugarStatus = getBloodSugarStatus(sugarLatest.value, sugarLatest.category, lang, sugarLatest.unit)
                    val sugarColor = getBloodSugarStatusColor(sugarLatest.value, sugarLatest.category, sugarLatest.unit)
                    DashboardCard(
                        title = trans("blood_sugar"),
                        value = "${sugarLatest.value.toInt()}",
                        unit = sugarLatest.unit,
                        statusText = "${sugarLatest.category} - $sugarStatus",
                        statusColor = sugarColor,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    DashboardCard(
                        title = trans("blood_sugar"),
                        value = "--",
                        statusText = trans("no_records"),
                        statusColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun DashboardCard(
    title: String,
    value: String,
    unit: String = "",
    statusText: String,
    statusColor: Color,
    showWarningIcon: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(140.dp)
            .clip(RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.SemiBold
            )
            
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showWarningIcon) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Warning",
                        tint = AlertRed,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = statusText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = statusColor
                )
            }
        }
    }
}

// Helpers for BP Classifications
fun getBloodPressureStatus(systolic: Int, diastolic: Int, lang: String): String {
    val en = lang == "en"
    return when {
        systolic < 120 && diastolic < 80 -> if (en) "NORMAL" else "طبيعي"
        systolic in 120..129 && diastolic < 80 -> if (en) "ELEVATED" else "مرتفع نسبيًا"
        else -> if (en) "HIGH" else "مرتفع"
    }
}

fun getBloodPressureStatusColor(systolic: Int, diastolic: Int): Color {
    return when {
        systolic < 120 && diastolic < 80 -> HighlightTeal
        systolic in 120..129 && diastolic < 80 -> WarningYellow
        else -> AlertRed
    }
}

// Helpers for Blood Sugar Classifications
fun getBloodSugarStatus(value: Float, category: String, lang: String, unit: String = "mg/dL"): String {
    val mgDl = if (unit == "mmol/L") value * 18.0182f else value
    val en = lang == "en"
    return when (category.lowercase(Locale.US)) {
        "fasting" -> {
            when {
                mgDl < 70 -> if (en) "LOW" else "منخفض"
                mgDl < 100 -> if (en) "NORMAL" else "طبيعي"
                mgDl < 126 -> if (en) "PREDIABETIC" else "مرحلة ما قبل السكري"
                else -> if (en) "DIABETIC" else "مرتفع (سكري)"
            }
        }
        "post-prandial", "after meal", "after breakfast", "after lunch", "after dinner" -> {
            when {
                mgDl < 70 -> if (en) "LOW" else "منخفض"
                mgDl < 140 -> if (en) "NORMAL" else "طبيعي"
                mgDl < 200 -> if (en) "PREDIABETIC" else "مرحلة ما قبل السكري"
                else -> if (en) "DIABETIC" else "مرتفع (سكري)"
            }
        }
        else -> {
            when {
                mgDl < 70 -> if (en) "LOW" else "منخفض"
                mgDl < 140 -> if (en) "NORMAL" else "طبيعي"
                else -> if (en) "HIGH" else "مرتفع"
            }
        }
    }
}

fun getBloodSugarStatusColor(value: Float, category: String, unit: String = "mg/dL"): Color {
    val mgDl = if (unit == "mmol/L") value * 18.0182f else value
    return when (category.lowercase(Locale.US)) {
        "fasting" -> {
            when {
                mgDl < 70 -> AlertRed
                mgDl < 100 -> HighlightTeal
                mgDl < 126 -> WarningYellow
                else -> AlertRed
            }
        }
        "post-prandial", "after meal", "after breakfast", "after lunch", "after dinner" -> {
            when {
                mgDl < 70 -> AlertRed
                mgDl < 140 -> HighlightTeal
                mgDl < 200 -> WarningYellow
                else -> AlertRed
            }
        }
        else -> {
            when {
                mgDl < 70 -> AlertRed
                mgDl < 140 -> HighlightTeal
                else -> AlertRed
            }
        }
    }
}

fun getBloodSugarReferenceRange(category: String, unit: String): String {
    val mmol = unit == "mmol/L"
    return when (category.lowercase(Locale.US)) {
        "fasting" -> if (mmol)
            "LOW <3.9 | NORMAL 3.9–5.5 | PRE-DM 5.6–6.9 | DM ≥7.0 mmol/L"
        else
            "LOW <70 | NORMAL 70–99 | PRE-DM 100–125 | DM ≥126 mg/dL"
        "post-prandial", "after meal", "after breakfast", "after lunch", "after dinner" -> if (mmol)
            "LOW <3.9 | NORMAL 3.9–7.7 | PRE-DM 7.8–11.0 | DM ≥11.1 mmol/L"
        else
            "LOW <70 | NORMAL 70–139 | PRE-DM 140–199 | DM ≥200 mg/dL"
        else -> if (mmol)
            "LOW <3.9 | NORMAL 3.9–7.7 | HIGH ≥7.8 mmol/L"
        else
            "LOW <70 | NORMAL 70–139 | HIGH ≥140 mg/dL"
    }
}

// ==========================================
// 2. TRACK SCREEN (Minds Screenshot 3)
// ==========================================
enum class TrackSection { NONE, BP, BLOOD_SUGAR, WEIGHT, MEDS, SYMPTOMS, SLEEP, LAB_RESULTS, HEIGHT, PERIOD, VACCINATION }

@Composable
fun TrackScreen(viewModel: HealthViewModel, lang: String) {
    var activeSection by remember { mutableStateOf(TrackSection.NONE) }
    fun trans(key: String): String = LocalStrings.get(key, lang)

    if (activeSection == TrackSection.NONE) {
        val familyMembers by viewModel.familyMembers.collectAsState()
        val activeId by viewModel.activeProfileId.collectAsState()
        val emergencyInfoState by viewModel.emergencyInfo.collectAsState()
        // Height tracking is offered for family members under 18 (child growth)
        val activeMember = familyMembers.firstOrNull { it.id == activeId }
        val isChildProfile = activeMember?.let { m ->
            viewModel.ageYears(m.dateOfBirth)?.let { it < 18 } ?: false
        } ?: false
        // Period tracking is offered for female profiles (sex stored localized for family members)
        val femaleValues = setOf("female", "أنثى")
        val isFemaleProfile = if (activeId == 0) {
            (emergencyInfoState?.sex ?: "").lowercase() in femaleValues
        } else {
            (activeMember?.sex ?: "").lowercase() in femaleValues
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ProfileSelectorRow(viewModel, lang)
            }

            val list = buildList {
                add(Pair("blood_pressure", TrackSection.BP))
                add(Pair("blood_sugar", TrackSection.BLOOD_SUGAR))
                add(Pair("weight", TrackSection.WEIGHT))
                if (isChildProfile) add(Pair("height_track", TrackSection.HEIGHT))
                if (isChildProfile) add(Pair("vaccination_track", TrackSection.VACCINATION))
                if (isFemaleProfile) add(Pair("period_track", TrackSection.PERIOD))
                add(Pair("medications", TrackSection.MEDS))
                add(Pair("symptoms", TrackSection.SYMPTOMS))
                add(Pair("sleep", TrackSection.SLEEP))
                add(Pair("lab_results", TrackSection.LAB_RESULTS))
            }

            items(list) { (stringKey, section) ->
                TrackMenuItemCard(
                    title = trans(stringKey),
                    onClick = { activeSection = section }
                )
            }
        }
    } else {
        // Render Detail View for the active section with a lovely floating overlay
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header back navigation row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { activeSection = TrackSection.NONE }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = trans("back"),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when(activeSection) {
                            TrackSection.BP -> trans("blood_pressure")
                            TrackSection.BLOOD_SUGAR -> trans("blood_sugar")
                            TrackSection.WEIGHT -> trans("weight")
                            TrackSection.MEDS -> trans("medications")
                            TrackSection.SYMPTOMS -> trans("symptoms")
                            TrackSection.SLEEP -> trans("sleep")
                            TrackSection.HEIGHT -> trans("height_track")
                            TrackSection.PERIOD -> trans("period_track")
                            TrackSection.VACCINATION -> trans("vaccination_track")
                            else -> trans("lab_results")
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Inner content matching the track category
                Box(modifier = Modifier.weight(1f)) {
                    when(activeSection) {
                        TrackSection.BP -> BpDetailView(viewModel, lang)
                        TrackSection.BLOOD_SUGAR -> BloodSugarDetailView(viewModel, lang)
                        TrackSection.WEIGHT -> WeightDetailView(viewModel, lang)
                        TrackSection.MEDS -> MedicationDetailView(viewModel, lang)
                        TrackSection.SYMPTOMS -> SymptomDetailView(viewModel, lang)
                        TrackSection.SLEEP -> SleepDetailView(viewModel, lang)
                        TrackSection.LAB_RESULTS -> LabResultDetailView(viewModel, lang)
                        TrackSection.HEIGHT -> HeightDetailView(viewModel, lang)
                        TrackSection.PERIOD -> PeriodDetailView(viewModel, lang)
                        TrackSection.VACCINATION -> VaccinationDetailView(viewModel, lang)
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
fun TrackMenuItemCard(title: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}

// ------------------------------------------
// DANGER ALERT BANNER
// ------------------------------------------
@Composable
fun DangerAlertBanner(alert: DangerAlert, onDismiss: () -> Unit) {
    val (bgColor, borderColor) = when (alert.severity) {
        DangerSeverity.CRISIS -> Color(0xFFFFCDD2) to Color(0xFFD32F2F)
        DangerSeverity.HIGH   -> Color(0xFFFFE0B2) to Color(0xFFE65100)
        DangerSeverity.WARNING -> Color(0xFFFFF9C4) to Color(0xFFF9A825)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = borderColor,
                modifier = Modifier.padding(top = 2.dp, end = 8.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = borderColor
                )
                Text(
                    text = alert.message,
                    fontSize = 13.sp,
                    color = Color(0xFF333333)
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = borderColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ------------------------------------------
// CATEGORY DETAILS VIEWS & INPUT OVERLAYS
// ------------------------------------------
@Composable
fun BpDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.bloodPressureRecords.collectAsState()
    val correlationData by viewModel.bpCorrelationData.collectAsState()
    val dangerAlert by viewModel.dangerAlert.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.BloodPressureRecord?>(null) }
    var isPatternAnalysisExpanded by remember { mutableStateOf(false) }

    var systolicStr by remember { mutableStateOf("") }
    var diastolicStr by remember { mutableStateOf("") }
    var hrStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        dangerAlert?.let { alert ->
            DangerAlertBanner(alert = alert, onDismiss = { viewModel.dismissDangerAlert() })
        }

        if (records.size >= 2) {
            val systolicPoints = records.take(7).reversed().map { it.systolic.toFloat() }
            val diastolicPoints = records.take(7).reversed().map { it.diastolic.toFloat() }
            DualTrendLineChart(
                points1 = systolicPoints, label1 = trans("systolic_label"),
                points2 = diastolicPoints, label2 = trans("diastolic_label")
            )
        }

        // Expandable pattern analysis section (sleep / smoking / activity correlation)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isPatternAnalysisExpanded = !isPatternAnalysisExpanded }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                trans("pattern_analysis_title"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = if (isPatternAnalysisExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isPatternAnalysisExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                BpCorrelationBarChart(trans("corr_sleep_duration"), correlationData.bySleep, lang = lang)
                BpCorrelationBarChart(trans("corr_smoking"), correlationData.bySmoking, lang = lang)
                BpCorrelationBarChart(trans("corr_activity"), correlationData.byActivity, lang = lang)
                BpCorrelationBarChart(trans("corr_sleep_smoking"), correlationData.bySleepSmoking, lang = lang)
                BpCorrelationBarChart(trans("corr_sleep_activity"), correlationData.bySleepActivity, lang = lang)
                BpCorrelationBarChart(trans("corr_smoking_activity"), correlationData.bySmokingActivity, lang = lang)
                BpCorrelationBarChart(trans("corr_all_three"), correlationData.byAllThree, lang = lang)
            }
        }

        Button(
            onClick = {
                editingRecord = null
                systolicStr = ""; diastolicStr = ""; hrStr = ""; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${record.systolic}/${record.diastolic} mmHg (HR: ${record.heartRate} bpm)",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (record.notes.isNotEmpty()) {
                                Text(record.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = viewModel.formatDate(record.timestamp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                systolicStr = record.systolic.toString()
                                diastolicStr = record.diastolic.toString()
                                hrStr = record.heartRate.toString()
                                notesStr = record.notes
                                customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteBloodPressure(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (editingRecord != null) trans("edit_bp") else trans("record_bp"),
                        fontWeight = FontWeight.Bold, fontSize = 16.sp
                    )
                    OutlinedTextField(
                        value = systolicStr, onValueChange = { systolicStr = it },
                        label = { Text(trans("systolic_mmhg")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = diastolicStr, onValueChange = { diastolicStr = it },
                        label = { Text(trans("diastolic_mmhg")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hrStr, onValueChange = { hrStr = it },
                        label = { Text(trans("heart_rate_bpm")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("notes")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DateTimePickerInline(
                        context = context,
                        timestamp = customTimestamp,
                        onTimestampChange = { customTimestamp = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val s = systolicStr.toIntOrNull() ?: 120
                                val d = diastolicStr.toIntOrNull() ?: 80
                                val h = hrStr.toIntOrNull() ?: 70
                                val rec = editingRecord
                                if (rec != null) {
                                    viewModel.updateBloodPressure(rec.copy(systolic = s, diastolic = d, heartRate = h, notes = notesStr, timestamp = customTimestamp))
                                } else {
                                    viewModel.addBloodPressure(s, d, h, notesStr, customTimestamp)
                                }
                                showDialog = false; editingRecord = null
                                systolicStr = ""; diastolicStr = ""; hrStr = ""; notesStr = ""
                            }
                        ) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BloodSugarDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.bloodSugarRecords.collectAsState()
    val dangerAlert by viewModel.dangerAlert.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.BloodSugarRecord?>(null) }

    var sugarStr by remember { mutableStateOf("") }
    var categorySelection by remember { mutableStateOf("Fasting") }
    val categories = listOf("Fasting", "Post-Prandial", "Random", "Bedtime")
    var unitSelection by remember { mutableStateOf("mg/dL") }
    val units = listOf("mg/dL", "mmol/L")
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        dangerAlert?.let { alert ->
            DangerAlertBanner(alert = alert, onDismiss = { viewModel.dismissDangerAlert() })
        }

        if (records.isNotEmpty()) {
            val chartPoints = records.take(7).reversed().map { it.value }
            TrendLineChart(
                points = chartPoints,
                label = trans("blood_sugar_chart_label").replace("%1", records.firstOrNull()?.unit ?: "mg/dL"),
                lang = lang
            )
        }

        Button(
            onClick = {
                editingRecord = null
                sugarStr = ""; categorySelection = "Fasting"; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                val statusString = getBloodSugarStatus(record.value, record.category, lang, record.unit)
                val statusColor = getBloodSugarStatusColor(record.value, record.category, record.unit)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${record.value.toInt()} ${record.unit}",
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.2f)),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = statusString, color = statusColor,
                                        fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(record.category, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = getBloodSugarReferenceRange(record.category, record.unit),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                lineHeight = 14.sp
                            )
                            if (record.notes.isNotEmpty()) {
                                Text(record.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                            }
                            Text(viewModel.formatDate(record.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                sugarStr = record.value.toString()
                                unitSelection = record.unit.ifEmpty { "mg/dL" }
                                categorySelection = record.category
                                notesStr = record.notes
                                customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteBloodSugar(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        trans("blood_sugar"),
                        fontWeight = FontWeight.Bold, fontSize = 16.sp
                    )
                    OutlinedTextField(
                        value = sugarStr, onValueChange = { sugarStr = it },
                        label = { Text(trans("blood_sugar_value")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(trans("unit_short"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        units.forEach { u ->
                            val isSelected = unitSelection == u
                            Card(
                                modifier = Modifier.weight(1f).clickable { unitSelection = u },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (isSelected) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(u, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isSelected) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Text(trans("measurement_category"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            val isSelected = categorySelection == cat
                            Card(
                                modifier = Modifier.weight(1f).clickable { categorySelection = cat },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (isSelected) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(cat, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSelected) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    // Reference range hint — updates live with unit/category selection
                    Card(
                        colors = CardDefaults.cardColors(containerColor = HighlightTeal.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(
                                text = "Reference ranges (${unitSelection})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HighlightTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = getBloodSugarReferenceRange(categorySelection, unitSelection),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth()
                    )
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val s = sugarStr.toFloatOrNull() ?: 100f
                                val rec = editingRecord
                                if (rec != null) {
                                    viewModel.updateBloodSugar(rec.copy(value = s, unit = unitSelection, category = categorySelection, notes = notesStr, timestamp = customTimestamp))
                                } else {
                                    viewModel.addBloodSugar(s, unitSelection, categorySelection, notesStr, customTimestamp)
                                }
                                showDialog = false; editingRecord = null
                                sugarStr = ""; notesStr = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                        ) {
                            Text(if (editingRecord != null) "Update" else "Save", color = SlateDarkBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeightDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.weightRecords.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.WeightRecord?>(null) }

    var weightStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        if (records.isNotEmpty()) {
            val chartPoints = records.take(7).reversed().map { it.weightKg }
            TrendLineChart(points = chartPoints, label = trans("weight_chart_label"), lang = lang)
        }

        Button(
            onClick = {
                editingRecord = null; weightStr = ""; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${record.weightKg} kg", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            if (record.notes.isNotEmpty()) {
                                Text(record.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(viewModel.formatDate(record.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                weightStr = record.weightKg.toString()
                                notesStr = record.notes
                                customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteWeight(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_weight") else trans("add_weight"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = weightStr, onValueChange = { weightStr = it },
                        label = { Text(trans("weight_kg_label")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth()
                    )
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val w = weightStr.toFloatOrNull() ?: 70.0f
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateWeight(rec.copy(weightKg = w, notes = notesStr, timestamp = customTimestamp))
                            } else {
                                viewModel.addWeight(w, notesStr, customTimestamp)
                            }
                            showDialog = false; editingRecord = null
                            weightStr = ""; notesStr = ""
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HeightDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.heightRecords.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.HeightRecord?>(null) }

    var heightStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        if (records.isNotEmpty()) {
            val chartPoints = records.take(7).reversed().map { it.heightCm }
            TrendLineChart(points = chartPoints, label = trans("height_cm"), lang = lang)
        }

        Button(
            onClick = {
                editingRecord = null; heightStr = ""; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(trans("add_height"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${record.heightCm} cm", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            if (record.notes.isNotEmpty()) {
                                Text(record.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(viewModel.formatDate(record.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                heightStr = record.heightCm.toString()
                                notesStr = record.notes
                                customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteHeight(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_height") else trans("add_height"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = heightStr, onValueChange = { heightStr = it },
                        label = { Text(trans("height_cm")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth()
                    )
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val h = heightStr.toFloatOrNull() ?: 0f
                            if (h > 0f) {
                                val rec = editingRecord
                                if (rec != null) {
                                    viewModel.updateHeight(rec.copy(heightCm = h, notes = notesStr, timestamp = customTimestamp))
                                } else {
                                    viewModel.addHeight(h, notesStr, customTimestamp)
                                }
                            }
                            showDialog = false; editingRecord = null
                            heightStr = ""; notesStr = ""
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaccinationDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.vaccinations.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.VaccinationRecord?>(null) }

    var vaccineNameStr by remember { mutableStateOf("") }
    var doseNumberStr by remember { mutableStateOf("1") }
    var isGiven by remember { mutableStateOf(false) }
    var dateTs by remember { mutableStateOf(System.currentTimeMillis()) }
    var notesStr by remember { mutableStateOf("") }
    val context = LocalContext.current
    var nameExpanded by remember { mutableStateOf(false) }

    fun resetDialog() {
        vaccineNameStr = ""; doseNumberStr = "1"; isGiven = false
        dateTs = System.currentTimeMillis(); notesStr = ""
    }

    // Standard schedule entries with no matching logged record yet — a quick "still due" checklist
    val loggedKeys = records.map { "${it.vaccineName}|${it.doseNumber}" }.toSet()
    val suggestedDue = com.example.data.VaccineSchedule.standardSchedule
        .filter { "${it.vaccineName}|${it.doseNumber}" !in loggedKeys }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = { editingRecord = null; resetDialog(); showDialog = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(trans("add_vaccination"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        if (records.isEmpty() && suggestedDue.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(trans("no_vaccinations_logged"), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records) { record ->
                    val isDue = record.administeredDate == null
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${record.vaccineName} — ${trans("dose_number")} ${record.doseNumber}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (record.administeredDate != null) {
                                    Text("${trans("date_given")}: ${viewModel.formatDateOnly(record.administeredDate)}", fontSize = 12.sp, color = HighlightTeal)
                                } else {
                                    Text(trans("date_due"), fontSize = 12.sp, color = WarningYellow)
                                }
                                if (record.notes.isNotEmpty()) {
                                    Text(record.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                                }
                            }
                            Row {
                                if (isDue) {
                                    IconButton(onClick = { viewModel.markVaccinationGiven(record) }) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = trans("mark_as_given"), tint = HighlightTeal)
                                    }
                                }
                                IconButton(onClick = {
                                    editingRecord = record
                                    vaccineNameStr = record.vaccineName
                                    doseNumberStr = record.doseNumber.toString()
                                    isGiven = record.administeredDate != null
                                    dateTs = record.administeredDate ?: record.scheduledDate ?: System.currentTimeMillis()
                                    notesStr = record.notes
                                    showDialog = true
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                                }
                                IconButton(onClick = { viewModel.deleteVaccination(record) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                                }
                            }
                        }
                    }
                }

                if (suggestedDue.isNotEmpty()) {
                    item {
                        Text(trans("date_due"), fontWeight = FontWeight.Bold, color = WarningYellow, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(suggestedDue) { entry ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                editingRecord = null
                                vaccineNameStr = entry.vaccineName
                                doseNumberStr = entry.doseNumber.toString()
                                isGiven = false
                                dateTs = System.currentTimeMillis()
                                notesStr = ""
                                showDialog = true
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${entry.vaccineName} — ${trans("dose_number")} ${entry.doseNumber}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(Icons.Default.Add, contentDescription = trans("add_vaccination"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_vaccination_title") else trans("add_vaccination"), fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = vaccineNameStr,
                            onValueChange = { vaccineNameStr = it },
                            label = { Text(trans("vaccine_name")) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.clickable { nameExpanded = true }) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(expanded = nameExpanded, onDismissRequest = { nameExpanded = false }) {
                            com.example.data.VaccineSchedule.standardSchedule.map { it.vaccineName }.distinct().forEach { name ->
                                DropdownMenuItem(text = { Text(name) }, onClick = { vaccineNameStr = name; nameExpanded = false })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = doseNumberStr, onValueChange = { doseNumberStr = it },
                        label = { Text(trans("dose_number")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isGiven, onCheckedChange = { isGiven = it }, colors = CheckboxDefaults.colors(checkedColor = HighlightTeal))
                        Text(trans("mark_as_given"), fontSize = 13.sp)
                    }
                    if (isGiven) {
                        DateTimePickerInline(context = context, timestamp = dateTs, onTimestampChange = { dateTs = it }, label = trans("date_given"))
                    }

                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("vaccination_notes")) }, modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val dose = doseNumberStr.toIntOrNull() ?: 1
                            val administered = if (isGiven) dateTs else null
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateVaccination(rec.copy(
                                    vaccineName = vaccineNameStr, doseNumber = dose,
                                    administeredDate = administered, notes = notesStr
                                ))
                            } else {
                                viewModel.addVaccination(vaccineNameStr, dose, null, administered, notesStr)
                            }
                            showDialog = false; editingRecord = null
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PeriodDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.periodRecords.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.PeriodRecord?>(null) }

    var startTs by remember { mutableStateOf(System.currentTimeMillis()) }
    var endTs by remember { mutableStateOf(0L) }
    var hasEnded by remember { mutableStateOf(false) }
    var flowStr by remember { mutableStateOf("Medium") }
    var notesStr by remember { mutableStateOf("") }
    val context = LocalContext.current

    val flowLabels = mapOf(
        "Light" to trans("flow_light"),
        "Medium" to trans("flow_medium"),
        "Heavy" to trans("flow_heavy")
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Cycle summary: average length + predicted next period
        val stats = viewModel.cycleStats(records)
        if (stats != null) {
            val (avgDays, nextTs) = stats
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = HighlightTeal.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(trans("avg_cycle"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$avgDays ${trans("days_unit")}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HighlightTeal)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(trans("next_expected"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(viewModel.formatDateOnly(nextTs), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HighlightTeal)
                    }
                }
            }
        }

        // Cycle-length trend chart (days between consecutive period starts)
        val cycleLengths = records.map { it.startTimestamp }.sortedDescending()
            .zipWithNext { newer, older -> ((newer - older) / 86_400_000L).toFloat() }
            .filter { it in 15f..60f }
            .take(7).reversed()
        if (cycleLengths.size >= 2) {
            TrendLineChart(points = cycleLengths, label = trans("avg_cycle"), lang = lang)
        }

        Button(
            onClick = {
                editingRecord = null
                startTs = System.currentTimeMillis(); endTs = 0L; hasEnded = false
                flowStr = "Medium"; notesStr = ""
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(trans("add_period"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                val durationDays = if (record.endTimestamp > record.startTimestamp)
                    ((record.endTimestamp - record.startTimestamp) / 86_400_000L).toInt() + 1 else null
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                viewModel.formatDateOnly(record.startTimestamp) +
                                    if (record.endTimestamp > 0L) " → " + viewModel.formatDateOnly(record.endTimestamp)
                                    else " (${trans("period_ongoing")})",
                                fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${trans("flow_level")}: ${flowLabels[record.flow] ?: record.flow}" +
                                    (durationDays?.let { "  •  ${trans("duration_label")}: $it ${trans("days_unit")}" } ?: ""),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (record.notes.isNotEmpty()) {
                                Text(record.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                startTs = record.startTimestamp
                                endTs = record.endTimestamp
                                hasEnded = record.endTimestamp > 0L
                                flowStr = record.flow
                                notesStr = record.notes
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deletePeriod(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_period") else trans("add_period"), fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    DateTimePickerInline(context = context, timestamp = startTs, onTimestampChange = { startTs = it }, label = trans("period_start"))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = hasEnded,
                            onCheckedChange = {
                                hasEnded = it
                                endTs = if (it) (if (endTs > 0L) endTs else System.currentTimeMillis()) else 0L
                            },
                            colors = CheckboxDefaults.colors(checkedColor = HighlightTeal)
                        )
                        Text(trans("period_end"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (hasEnded) {
                        DateTimePickerInline(context = context, timestamp = endTs, onTimestampChange = { endTs = it }, label = trans("period_end"))
                    }

                    Text(trans("flow_level"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Light", "Medium", "Heavy").forEach { f ->
                            val selected = flowStr == f
                            Card(
                                modifier = Modifier.weight(1f).clickable { flowStr = f },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (selected) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(flowLabels[f] ?: f, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        color = if (selected) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notesStr, onValueChange = { notesStr = it },
                        label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val finalEnd = if (hasEnded) endTs else 0L
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updatePeriod(rec.copy(startTimestamp = startTs, endTimestamp = finalEnd, flow = flowStr, notes = notesStr))
                            } else {
                                viewModel.addPeriod(startTs, finalEnd, flowStr, notesStr)
                            }
                            showDialog = false; editingRecord = null
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MedicationDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.medications.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.MedicationRecord?>(null) }

    var nameStr by remember { mutableStateOf("") }
    var dosageStr by remember { mutableStateOf("") }
    var freqStr by remember { mutableStateOf("") }
    var isActiveState by remember { mutableStateOf(true) }
    var reminderMinutes by remember { mutableStateOf<Int?>(null) }
    val dialogContext = LocalContext.current

    fun formatReminderTime(minutes: Int?): String {
        if (minutes == null) return ""
        val h = minutes / 60
        val m = minutes % 60
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, h)
            set(java.util.Calendar.MINUTE, m)
        }
        return java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    // Adherence trend: doses taken per day over the last 7 days (across all medications)
    val doseRecords by viewModel.medicationDoses.collectAsState()
    val dayMs = 86_400_000L
    val todayStart = (System.currentTimeMillis() / dayMs) * dayMs
    val dailyTakenCounts = (6 downTo 0).map { daysAgo ->
        val dayStart = todayStart - daysAgo * dayMs
        val dayEnd = dayStart + dayMs
        doseRecords.count { it.taken && it.timestamp >= dayStart && it.timestamp < dayEnd }.toFloat()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (dailyTakenCounts.any { it > 0f } && dailyTakenCounts.size >= 2) {
            TrendLineChart(points = dailyTakenCounts, label = trans("adherence_chart_label"), lang = lang)
        }
        Button(
            onClick = {
                editingRecord = null; nameStr = ""; dosageStr = ""; freqStr = ""; isActiveState = true
                reminderMinutes = null
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(record.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(trans("dosage_frequency_label").replace("%1", record.dosage).replace("%2", record.frequency), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(modifier = Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                val activeColor = if (record.isActive) HighlightTeal else WarningYellow
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(activeColor))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (record.isActive) trans("active") else trans("inactive"), fontSize = 11.sp, color = activeColor, fontWeight = FontWeight.Bold)
                                if (record.reminderTimeMinutes != null && record.reminderEnabled) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Default.Alarm, null, tint = HighlightTeal, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(formatReminderTime(record.reminderTimeMinutes), fontSize = 11.sp, color = HighlightTeal)
                                }
                            }
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                nameStr = record.name; dosageStr = record.dosage
                                freqStr = record.frequency; isActiveState = record.isActive
                                reminderMinutes = record.reminderTimeMinutes
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteMedication(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_medication") else trans("add_medication"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(value = nameStr, onValueChange = { nameStr = it }, label = { Text(trans("medication_name")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dosageStr, onValueChange = { dosageStr = it }, label = { Text(trans("dosage_hint")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = freqStr, onValueChange = { freqStr = it }, label = { Text(trans("frequency_hint")) }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = isActiveState, onCheckedChange = { isActiveState = it }, colors = SwitchDefaults.colors(checkedThumbColor = HighlightTeal, checkedTrackColor = HighlightTeal.copy(alpha = 0.4f)))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isActiveState) trans("active") else trans("inactive"), fontSize = 13.sp, color = if (isActiveState) HighlightTeal else WarningYellow)
                    }
                    Text(trans("reminder_time_label"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                val cal = java.util.Calendar.getInstance()
                                reminderMinutes?.let {
                                    cal.set(java.util.Calendar.HOUR_OF_DAY, it / 60)
                                    cal.set(java.util.Calendar.MINUTE, it % 60)
                                }
                                android.app.TimePickerDialog(
                                    dialogContext,
                                    { _, hour, minute -> reminderMinutes = hour * 60 + minute },
                                    cal.get(java.util.Calendar.HOUR_OF_DAY),
                                    cal.get(java.util.Calendar.MINUTE),
                                    false
                                ).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
                        ) {
                            Icon(Icons.Default.Alarm, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (reminderMinutes != null) formatReminderTime(reminderMinutes) else trans("reminder_time_label"), fontSize = 13.sp)
                        }
                        if (reminderMinutes != null) {
                            TextButton(onClick = { reminderMinutes = null }) { Text(trans("cancel")) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateMedication(rec.copy(name = nameStr, dosage = dosageStr, frequency = freqStr, isActive = isActiveState, reminderTimeMinutes = reminderMinutes))
                            } else {
                                viewModel.addMedication(nameStr, dosageStr, freqStr, isActiveState, reminderMinutes)
                            }
                            showDialog = false; editingRecord = null
                            nameStr = ""; dosageStr = ""; freqStr = ""; reminderMinutes = null
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SymptomDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.symptoms.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.SymptomRecord?>(null) }

    var symptomStr by remember { mutableStateOf("") }
    var severityStr by remember { mutableStateOf("Mild") }
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    // Weekly frequency chart: symptom occurrences per week over the last 4 weeks
    val weekMs = 7 * 86_400_000L
    val thisWeekStart = (System.currentTimeMillis() / weekMs) * weekMs
    val weeklyCounts = (3 downTo 0).map { weeksAgo ->
        val start = thisWeekStart - weeksAgo * weekMs
        val end = start + weekMs
        records.count { it.timestamp >= start && it.timestamp < end }.toFloat()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (weeklyCounts.any { it > 0f } && weeklyCounts.size >= 2) {
            TrendLineChart(points = weeklyCounts, label = trans("symptom_frequency_chart_label"), lang = lang)
        }
        Button(
            onClick = {
                editingRecord = null; symptomStr = ""; severityStr = "Mild"; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(record.symptomName, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = record.severity, fontSize = 11.sp,
                                    color = when(record.severity.lowercase()) { "mild" -> HighlightTeal; "moderate" -> WarningYellow; else -> AlertRed },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (record.notes.isNotEmpty()) { Text(record.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text(viewModel.formatDate(record.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                symptomStr = record.symptomName; severityStr = record.severity
                                notesStr = record.notes; customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteSymptom(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_symptom") else trans("record_symptom"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(value = symptomStr, onValueChange = { symptomStr = it }, label = { Text(trans("symptom_desc")) }, modifier = Modifier.fillMaxWidth())
                    Text(trans("severity_status"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Mild", "Moderate", "Severe").forEach { m ->
                            val active = m == severityStr
                            Button(onClick = { severityStr = m }, colors = ButtonDefaults.buttonColors(containerColor = if (active) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)) {
                                Text(m, color = if (active) SlateDarkBg else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                            }
                        }
                    }
                    OutlinedTextField(value = notesStr, onValueChange = { notesStr = it }, label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth())
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateSymptom(rec.copy(symptomName = symptomStr, severity = severityStr, notes = notesStr, timestamp = customTimestamp))
                            } else {
                                viewModel.addSymptom(symptomStr, severityStr, notesStr, customTimestamp)
                            }
                            showDialog = false; editingRecord = null
                            symptomStr = ""; notesStr = ""
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SleepDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.sleepRecords.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.SleepRecord?>(null) }

    var hoursStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        if (records.isNotEmpty()) {
            val chartPoints = records.take(7).reversed().map { it.hours }
            TrendLineChart(points = chartPoints, label = trans("sleep_chart_label"), lang = lang)
        }

        Button(
            onClick = {
                editingRecord = null; hoursStr = ""; notesStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${record.hours} hours slept", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            if (record.notes.isNotEmpty()) { Text(record.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text(viewModel.formatDate(record.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                        Row {
                            IconButton(onClick = {
                                editingRecord = record
                                hoursStr = record.hours.toString(); notesStr = record.notes
                                customTimestamp = record.timestamp
                                showDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                            }
                            IconButton(onClick = { viewModel.deleteSleep(record) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_sleep") else trans("log_sleep"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(value = hoursStr, onValueChange = { hoursStr = it }, label = { Text(trans("hours_slept")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notesStr, onValueChange = { notesStr = it }, label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth())
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val h = hoursStr.toFloatOrNull() ?: 8.0f
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateSleep(rec.copy(hours = h, notes = notesStr, timestamp = customTimestamp))
                            } else {
                                viewModel.addSleep(h, notesStr, customTimestamp)
                            }
                            showDialog = false; editingRecord = null
                            hoursStr = ""; notesStr = ""
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

// Parse "70-100", "< 200", "> 40" style reference strings into (min, max) floats.
fun parseLabRefRange(ref: String): Pair<Float?, Float?> {
    if (ref.isBlank()) return Pair(null, null)
    Regex("""(\d+\.?\d*)\s*[-–]\s*(\d+\.?\d*)""").find(ref)?.let {
        return Pair(it.groupValues[1].toFloat(), it.groupValues[2].toFloat())
    }
    Regex("""<=?\s*(\d+\.?\d*)""").find(ref)?.let { return Pair(null, it.groupValues[1].toFloat()) }
    Regex(""">=?\s*(\d+\.?\d*)""").find(ref)?.let { return Pair(it.groupValues[1].toFloat(), null) }
    return Pair(null, null)
}

@Composable
fun LabGroupChart(
    records: List<LabResultRecord>,
    refMin: Float?,
    refMax: Float?,
    formatDate: (Long) -> String
) {
    val sorted = records.sortedBy { it.timestamp }
    if (sorted.size < 2) return

    val values = sorted.map { it.value }
    val allForBounds = values + listOfNotNull(refMin, refMax)
    val dataMin = allForBounds.minOrNull() ?: 0f
    val dataMax = allForBounds.maxOrNull() ?: 1f
    val pad = (dataMax - dataMin).coerceAtLeast(1f) * 0.12f
    val rMin = dataMin - pad
    val rMax = dataMax + pad
    val span = (rMax - rMin).coerceAtLeast(0.001f)

    val teal = HighlightTeal
    val red = AlertRed
    val bandColor = HighlightTeal.copy(alpha = 0.10f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 5f))

    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val w = size.width
            val h = size.height
            val segW = if (sorted.size > 1) w / (sorted.size - 1) else w

            fun yOf(v: Float) = h - ((v - rMin) / span) * h

            // Reference band
            if (refMin != null && refMax != null) {
                val y1 = yOf(refMax)
                val y2 = yOf(refMin)
                drawRect(color = bandColor, topLeft = Offset(0f, y1.coerceAtMost(y2)), size = Size(w, (y2 - y1).coerceAtLeast(y1 - y2)))
            }
            // Reference lines
            refMax?.let { drawLine(teal.copy(alpha = 0.45f), Offset(0f, yOf(it)), Offset(w, yOf(it)), strokeWidth = 1.dp.toPx(), pathEffect = dash) }
            refMin?.let { drawLine(teal.copy(alpha = 0.45f), Offset(0f, yOf(it)), Offset(w, yOf(it)), strokeWidth = 1.dp.toPx(), pathEffect = dash) }

            // Trend line
            val path = Path()
            sorted.forEachIndexed { i, r ->
                val x = i * segW
                val y = yOf(r.value)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, teal, style = Stroke(width = 2.5.dp.toPx()))

            // Dots — red when out of range
            sorted.forEachIndexed { i, r ->
                val x = i * segW
                val y = yOf(r.value)
                val outOfRange = (refMin != null && r.value < refMin) || (refMax != null && r.value > refMax)
                val dot = if (outOfRange) red else teal
                drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(x, y))
                drawCircle(dot, radius = 3.dp.toPx(), center = Offset(x, y))
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDate(sorted.first().timestamp), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            Text(formatDate(sorted.last().timestamp), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun LabResultDetailView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.labResults.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.LabResultRecord?>(null) }

    var testNameStr by remember { mutableStateOf("") }
    var valueStr by remember { mutableStateOf("") }
    var unitStr by remember { mutableStateOf("mg/dL") }
    var refStr by remember { mutableStateOf("") }
    var customTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current

    // Group by testName (case-insensitive) + unit, sorted chronologically within each group
    val groups = records
        .groupBy { "${it.testName.trim().lowercase(Locale.US)}|${it.unit.trim().lowercase(Locale.US)}" }
        .values
        .map { it.sortedByDescending { r -> r.timestamp } }
        .sortedBy { it.first().testName.lowercase(Locale.US) }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = {
                editingRecord = null; testNameStr = ""; valueStr = ""; unitStr = "mg/dL"; refStr = ""
                customTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(LocalStrings.get("add_record", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            groups.forEach { group ->
                val firstName = group.first().testName
                val firstUnit = group.first().unit
                val refRawText = group.firstOrNull { it.referenceRange.isNotEmpty() }?.referenceRange ?: ""
                val (refMin, refMax) = parseLabRefRange(refRawText)
                val chronological = group.sortedBy { it.timestamp }

                item(key = "${firstName}|${firstUnit}") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            // Group header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(firstName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Text(firstUnit, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (refRawText.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            "Ref: $refRawText",
                                            fontSize = 11.sp,
                                            color = HighlightTeal.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Text(
                                    "${group.size} reading${if (group.size > 1) "s" else ""}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                )
                            }

                            // Trend chart with reference band
                            if (chronological.size >= 2) {
                                LabGroupChart(
                                    records = chronological,
                                    refMin = refMin,
                                    refMax = refMax,
                                    formatDate = viewModel::formatDate
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )

                            // Individual records (newest first)
                            group.forEach { record ->
                                val outOfRange = (refMin != null && record.value < refMin) ||
                                    (refMax != null && record.value > refMax)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "${record.value} ${record.unit}",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = if (outOfRange) AlertRed else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (outOfRange) {
                                                Text(
                                                    "OUT OF RANGE",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AlertRed,
                                                    modifier = Modifier
                                                        .background(AlertRed.copy(alpha = 0.12f), RoundedCornerShape(3.dp))
                                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            viewModel.formatDate(record.timestamp),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingRecord = record
                                            testNameStr = record.testName; valueStr = record.value.toString()
                                            unitStr = record.unit; refStr = record.referenceRange
                                            customTimestamp = record.timestamp
                                            showDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.deleteLabResult(record) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_lab_result") else trans("add_lab_result"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(value = testNameStr, onValueChange = { testNameStr = it }, label = { Text(trans("test_name_hint")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = valueStr, onValueChange = { valueStr = it }, label = { Text(trans("measurement_value")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = unitStr, onValueChange = { unitStr = it }, label = { Text(trans("unit_hint")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = refStr, onValueChange = { refStr = it }, label = { Text(trans("ref_range_hint")) }, modifier = Modifier.fillMaxWidth())
                    DateTimePickerInline(context = context, timestamp = customTimestamp, onTimestampChange = { customTimestamp = it })
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = {
                            val v = valueStr.toFloatOrNull() ?: 100f
                            val rec = editingRecord
                            if (rec != null) {
                                viewModel.updateLabResult(rec.copy(testName = testNameStr, value = v, unit = unitStr, referenceRange = refStr, timestamp = customTimestamp))
                            } else {
                                viewModel.addLabResult(testNameStr, v, unitStr, refStr, customTimestamp)
                            }
                            showDialog = false; editingRecord = null
                            testNameStr = ""; valueStr = ""; unitStr = "mg/dL"; refStr = ""
                        }) {
                            Text(if (editingRecord != null) trans("update") else trans("save"))
                        }
                    }
                }
            }
        }
    }
}

// Single-series trend chart
@Composable
fun TrendLineChart(points: List<Float>, label: String, lang: String = "en") {
    fun trans(key: String) = LocalStrings.get(key, lang)
    if (points.size < 2) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(trans("needs_2_logs_graph"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val maxVal = points.maxOrNull() ?: 1f
    val minVal = points.minOrNull() ?: 0f
    val range = if (maxVal == minVal) 1f else maxVal - minVal

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Text(text = label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        ) {
            val width = size.width
            val height = size.height
            val segmentWidth = width / (points.size - 1)

            val path = Path()
            points.forEachIndexed { i, p ->
                val x = i * segmentWidth
                val y = height - ((p - minVal) / range) * height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            drawPath(path = path, color = HighlightTeal, style = Stroke(width = 3.dp.toPx()))

            points.forEachIndexed { i, p ->
                val x = i * segmentWidth
                val y = height - ((p - minVal) / range) * height
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(x, y))
                drawCircle(color = HighlightTeal, radius = 2.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}

// Dual-series trend chart for records with two related values (e.g. systolic/diastolic BP)
@Composable
fun DualTrendLineChart(
    points1: List<Float>,
    label1: String,
    points2: List<Float>,
    label2: String,
    color1: Color = HighlightTeal,
    color2: Color = AlertRed,
    lang: String = "en"
) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    if (points1.size < 2) {
        Card(
            modifier = Modifier.fillMaxWidth().height(130.dp).padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(trans("needs_2_logs_chart"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val allValues = points1 + points2
    val maxVal = allValues.maxOrNull() ?: 1f
    val minVal = allValues.minOrNull() ?: 0f
    val range = if (maxVal == minVal) 1f else maxVal - minVal

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color1))
                Spacer(modifier = Modifier.width(4.dp))
                Text(label1, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color2))
                Spacer(modifier = Modifier.width(4.dp))
                Text(label2, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color2)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Canvas(modifier = Modifier.fillMaxWidth().height(80.dp)) {
            val width = size.width
            val height = size.height
            val count = maxOf(points1.size, points2.size)
            val segW = if (count > 1) width / (count - 1) else width

            fun drawSeries(pts: List<Float>, seriesColor: Color) {
                if (pts.size < 2) return
                val path = Path()
                pts.forEachIndexed { i, p ->
                    val x = i * segW
                    val y = height - ((p - minVal) / range) * height
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, seriesColor, style = Stroke(width = 3.dp.toPx()))
                pts.forEachIndexed { i, p ->
                    val x = i * segW
                    val y = height - ((p - minVal) / range) * height
                    drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(x, y))
                    drawCircle(seriesColor, radius = 2.dp.toPx(), center = Offset(x, y))
                }
            }

            drawSeries(points1, color1)
            drawSeries(points2, color2)
        }
    }
}

// Bar chart comparing average systolic/diastolic BP across lifestyle-pattern buckets
@Composable
fun BpCorrelationBarChart(
    title: String,
    buckets: List<com.example.ui.BpCorrelationBucket>,
    color1: Color = HighlightTeal,
    color2: Color = AlertRed,
    lang: String = "en"
) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(4.dp))

        if (buckets.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
                Text(trans("not_enough_data"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }

        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color1))
                Spacer(modifier = Modifier.width(4.dp))
                Text(trans("systolic_label"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color2))
                Spacer(modifier = Modifier.width(4.dp))
                Text(trans("diastolic_label"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color2)
            }
        }

        val maxVal = buckets.maxOf { it.avgSystolic }.coerceAtLeast(1f)

        buckets.forEach { bucket ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    "${bucket.label}  (n=${bucket.count})",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                // Systolic bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .fillMaxWidth(fraction = (bucket.avgSystolic / maxVal).coerceIn(0f, 1f))
                            .background(color1, RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${bucket.avgSystolic.toInt()}", fontSize = 10.sp, color = color1)
                }
                Spacer(modifier = Modifier.height(2.dp))
                // Diastolic bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .fillMaxWidth(fraction = (bucket.avgDiastolic / maxVal).coerceIn(0f, 1f))
                            .background(color2, RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${bucket.avgDiastolic.toInt()}", fontSize = 10.sp, color = color2)
                }
            }
        }
    }
}

// ==========================================
// 3. LIFESTYLE SCREEN (Minds Screenshot 4)
// ==========================================
enum class LifeSection { NONE, SMOKING, WATER, EXERCISE, MOOD }

@Composable
fun LifestyleScreen(viewModel: HealthViewModel, lang: String) {
    val records by viewModel.lifestyleRecords.collectAsState()
    var activeSub by remember { mutableStateOf(LifeSection.NONE) }
    
    fun trans(key: String): String = LocalStrings.get(key, lang)

    val waterToday = records.filter { it.type == "water" && isToday(it.timestamp) }.sumOf { it.amount.toDouble() }.toFloat()
    val smokingToday = records.filter { it.type == "smoking" && isToday(it.timestamp) }.sumOf { it.amount.toDouble() }.toInt()
    val activeMinsToday = records.filter { it.type == "exercise" && isToday(it.timestamp) }.sumOf { it.amount.toDouble() }.toInt()

    if (activeSub == LifeSection.NONE) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                LifestyleMenuButton(
                    title = trans("smoking"),
                    subtitle = "Today: $smokingToday pieces",
                    onClick = { activeSub = LifeSection.SMOKING }
                )
            }

            item {
                LifestyleMenuButton(
                    title = trans("water_intake"),
                    subtitle = "Today: ${waterToday.toInt()} ml",
                    onClick = { activeSub = LifeSection.WATER }
                )
            }

            item {
                LifestyleMenuButton(
                    title = trans("exercise"),
                    subtitle = "Today: $activeMinsToday mins",
                    onClick = { activeSub = LifeSection.EXERCISE }
                )
            }

            item {
                val moodList by viewModel.moodRecords.collectAsState()
                val todayMood = moodList.firstOrNull { isToday(it.timestamp) }
                val moodEmoji = when(todayMood?.score) {
                    1 -> "😢"; 2 -> "😕"; 3 -> "😐"; 4 -> "🙂"; 5 -> "😄"
                    else -> null
                }
                LifestyleMenuButton(
                    title = trans("mood"),
                    subtitle = if (moodEmoji != null) "Today: $moodEmoji (${todayMood!!.score}/5)" else "Not logged today",
                    onClick = { activeSub = LifeSection.MOOD }
                )
            }

            // High aesthetic match cyan "+250ml water" pill button!
            item {
                Button(
                    onClick = { viewModel.quickAddWater() },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal),
                    modifier = Modifier
                        .wrapContentWidth()
                        .height(48.dp)
                        .padding(top = 8.dp)
                ) {
                    Text(trans("quick_water"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else if (activeSub == LifeSection.MOOD) {
        MoodDetailView(viewModel = viewModel, lang = lang, onBack = { activeSub = LifeSection.NONE })
    } else {
        // Detailed log list for selected category inside Lifestyle Tracker
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { activeSub = LifeSection.NONE }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = trans("back"), tint = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when(activeSub) {
                        LifeSection.SMOKING -> trans("smoking")
                        LifeSection.WATER -> trans("water_intake")
                        else -> trans("exercise")
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Water goal progress bar
            if (activeSub == LifeSection.WATER) {
                val waterGoal by viewModel.waterGoalMl.collectAsState()
                val waterToday2 = records.filter { it.type == "water" && isToday(it.timestamp) }.sumOf { it.amount.toDouble() }.toFloat()
                val progress = (waterToday2 / waterGoal).coerceIn(0f, 1f)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${waterToday2.toInt()} ml", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HighlightTeal)
                        Text(trans("water_goal_label").replace("%1", waterGoal.toString()), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = HighlightTeal,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text("${(progress * 100).toInt()}% of daily goal", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Input Row
            var numStr by remember { mutableStateOf("") }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = numStr,
                    onValueChange = { numStr = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(trans("log_amount")) },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val v = numStr.toFloatOrNull() ?: 1f
                        val typeStr = when(activeSub) {
                            LifeSection.SMOKING -> "smoking"
                            LifeSection.WATER -> "water"
                            else -> "exercise"
                        }
                        viewModel.addLifestyleEntry(typeStr, v)
                        numStr = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                ) {
                    Text(trans("add_label"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }
            }

            // History List
            val subRecords = records.filter {
                it.type == when(activeSub) {
                    LifeSection.SMOKING -> "smoking"
                    LifeSection.WATER -> "water"
                    else -> "exercise"
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(subRecords) { r ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val amountLabel = when(activeSub) {
                                    LifeSection.SMOKING -> "${r.amount.toInt()} pieces"
                                    LifeSection.WATER -> "${r.amount.toInt()} ml"
                                    else -> "${r.amount.toInt()} mins"
                                }
                                Text(amountLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(viewModel.formatDate(r.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.deleteLifestyle(r) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoodDetailView(viewModel: HealthViewModel, lang: String, onBack: () -> Unit) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val records by viewModel.moodRecords.collectAsState()
    var selectedScore by remember { mutableStateOf(3) }
    var notesStr by remember { mutableStateOf("") }
    val moodEmojis = listOf("😢", "😕", "😐", "🙂", "😄")
    val moodLabels = listOf(
        trans("mood_very_bad"), trans("mood_bad"), trans("mood_neutral"), trans("mood_good"), trans("mood_great")
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = trans("back"), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(trans("mood_log_title"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        }

        val moodPoints = records.take(7).reversed().map { it.score.toFloat() }
        if (moodPoints.size >= 2) {
            TrendLineChart(points = moodPoints, label = trans("mood_log_title"), lang = lang)
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(trans("mood_question"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    moodEmojis.forEachIndexed { index, emoji ->
                        val score = index + 1
                        val isSelected = selectedScore == score
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) HighlightTeal.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { selectedScore = score }
                                .padding(8.dp)
                        ) {
                            Text(emoji, fontSize = 28.sp)
                            Text(score.toString(), fontSize = 10.sp, color = if (isSelected) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text(moodLabels[selectedScore - 1], fontSize = 13.sp, color = HighlightTeal, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                OutlinedTextField(
                    value = notesStr,
                    onValueChange = { notesStr = it },
                    label = { Text(trans("notes_optional")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        viewModel.addMood(selectedScore, notesStr)
                        notesStr = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                ) {
                    Text(trans("log_mood"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(records) { r ->
                val emoji = moodEmojis.getOrElse(r.score - 1) { "😐" }
                val label = moodLabels.getOrElse(r.score - 1) { trans("mood_neutral") }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(emoji, fontSize = 24.sp)
                            Column {
                                Text("$label (${r.score}/5)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (r.notes.isNotEmpty()) Text(r.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(viewModel.formatDate(r.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                        }
                        IconButton(onClick = { viewModel.deleteMood(r) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LifestyleMenuButton(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Open", tint = HighlightTeal)
        }
    }
}

fun isToday(timestamp: Long): Boolean {
    val cal = Calendar.getInstance()
    val todayDay = cal.get(Calendar.DAY_OF_YEAR)
    val todayYear = cal.get(Calendar.YEAR)
    cal.timeInMillis = timestamp
    return cal.get(Calendar.DAY_OF_YEAR) == todayDay && cal.get(Calendar.YEAR) == todayYear
}

// ==========================================
// 4. MORE SCREEN (Minds Screenshot 2)
// ==========================================
enum class MoreSection { NONE, ATTACHMENTS, EMERGENCY, SUMMARY, SEARCH, AI_ASSISTANT, FAMILY, APPOINTMENTS }

@Composable
fun MoreScreen(viewModel: HealthViewModel, lang: String) {
    var activeSub by remember { mutableStateOf(MoreSection.NONE) }
    fun trans(key: String): String = LocalStrings.get(key, lang)

    if (activeSub == MoreSection.NONE) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val sections = listOf(
                Pair("appointments", MoreSection.APPOINTMENTS),
                Pair("attachments", MoreSection.ATTACHMENTS),
                Pair("emergency_info", MoreSection.EMERGENCY),
                Pair("family_members", MoreSection.FAMILY),
                Pair("health_summary", MoreSection.SUMMARY),
                Pair("search", MoreSection.SEARCH),
                Pair("ai_health_assistant", MoreSection.AI_ASSISTANT)
            )

            items(sections) { (stringKey, section) ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clickable { activeSub = section },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(trans(stringKey), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Icon(Icons.Default.ChevronRight, contentDescription = "Chevron", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    } else {
        // Overlay container showing detailed menu item flows
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { activeSub = MoreSection.NONE }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = trans("back"), tint = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(modifier = Modifier.width(8.dp))
                val titleString = when(activeSub) {
                    MoreSection.APPOINTMENTS -> trans("appointments")
                    MoreSection.ATTACHMENTS -> trans("attachments")
                    MoreSection.EMERGENCY -> trans("emergency_info")
                    MoreSection.FAMILY -> trans("family_members")
                    MoreSection.SUMMARY -> trans("health_summary")
                    MoreSection.SEARCH -> trans("search")
                    else -> trans("ai_health_assistant")
                }
                Text(titleString, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            }

            Box(modifier = Modifier.weight(1f)) {
                when(activeSub) {
                    MoreSection.APPOINTMENTS -> AppointmentsView(viewModel, lang)
                    MoreSection.ATTACHMENTS -> DocumentAttachmentsView(viewModel, lang)
                    MoreSection.EMERGENCY -> EmergencyCardView(viewModel, lang)
                    MoreSection.FAMILY -> FamilyMembersView(viewModel, lang)
                    MoreSection.SUMMARY -> HealthSummaryView(viewModel, lang)
                    MoreSection.SEARCH -> SearchJournalView(viewModel, lang)
                    MoreSection.AI_ASSISTANT -> AIHealthAssistantView(viewModel, lang)
                    else -> {}
                }
            }
        }
    }
}

// ------------------------------------------
// SUB-VIEWS FOR MORE SCREEN
// ------------------------------------------

// Appointments & Reminders
@Composable
fun AppointmentsView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val appointments by viewModel.appointments.collectAsState()
    val now = System.currentTimeMillis()

    var showDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<com.example.data.AppointmentRecord?>(null) }
    var titleStr by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("Doctor") }
    var notesStr by remember { mutableStateOf("") }
    var dateTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var showUpcoming by remember { mutableStateOf(true) }

    val context = LocalContext.current
    val types = listOf("Doctor", "Medication", "Lab", "Other")
    val typeLabels = mapOf(
        "Doctor" to trans("appt_doctor"),
        "Medication" to trans("appt_medication"),
        "Lab" to trans("appt_lab"),
        "Other" to trans("appt_other")
    )

    val upcoming = appointments.filter { !it.isCompleted && it.dateTimestamp >= now }.sortedBy { it.dateTimestamp }
    val past = appointments.filter { it.isCompleted || it.dateTimestamp < now }.sortedByDescending { it.dateTimestamp }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = {
                editingRecord = null; titleStr = ""; selectedType = "Doctor"; notesStr = ""
                dateTimestamp = System.currentTimeMillis()
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(trans("add_appointment"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        // Upcoming / Past toggle
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to trans("upcoming_appts"), false to trans("past_appts")).forEach { (isUpcoming, label) ->
                FilterChip(
                    selected = showUpcoming == isUpcoming,
                    onClick = { showUpcoming = isUpcoming },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HighlightTeal,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true, selected = showUpcoming == isUpcoming,
                        selectedBorderColor = HighlightTeal,
                        borderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }
        }

        val displayed = if (showUpcoming) upcoming else past

        if (displayed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(trans("no_appointments"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayed) { appt ->
                    val typeIcon = when (appt.type) {
                        "Medication" -> Icons.Default.MedicalServices
                        "Lab" -> Icons.Default.Science
                        else -> Icons.Default.LocalHospital
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (appt.isCompleted)
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(HighlightTeal.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(typeIcon, null, tint = HighlightTeal, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    appt.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = if (appt.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    typeLabels[appt.type] ?: appt.type,
                                    fontSize = 11.sp,
                                    color = HighlightTeal.copy(alpha = 0.8f)
                                )
                                Text(
                                    viewModel.formatDate(appt.dateTimestamp),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                                if (appt.profileName.isNotEmpty()) {
                                    Text(trans("for_profile_label").replace("%1", appt.profileName), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                }
                                if (appt.notes.isNotEmpty()) {
                                    Text(appt.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                                }
                                if (appt.isCompleted) {
                                    Text(trans("completed_label"), fontSize = 10.sp, color = HighlightTeal, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                IconButton(onClick = { viewModel.toggleAppointmentComplete(appt) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        if (appt.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        null,
                                        tint = if (appt.isCompleted) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    editingRecord = appt
                                    titleStr = appt.title; selectedType = appt.type
                                    notesStr = appt.notes; dateTimestamp = appt.dateTimestamp
                                    showDialog = true
                                }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Edit, null, tint = HighlightTeal, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { viewModel.deleteAppointment(appt) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, null, tint = AlertRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingRecord = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingRecord != null) trans("edit_appointment") else trans("add_appointment"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = titleStr, onValueChange = { titleStr = it },
                        label = { Text(trans("appointment_title_field")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(trans("appointment_type"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { t ->
                            val isSelected = selectedType == t
                            Card(
                                modifier = Modifier.weight(1f).clickable { selectedType = t },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (isSelected) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(typeLabels[t] ?: t, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                        color = if (isSelected) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    DateTimePickerInline(context = context, timestamp = dateTimestamp, onTimestampChange = { dateTimestamp = it })
                    OutlinedTextField(value = notesStr, onValueChange = { notesStr = it }, label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDialog = false; editingRecord = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val rec = editingRecord
                                if (rec != null) {
                                    viewModel.updateAppointment(rec.copy(title = titleStr, type = selectedType, dateTimestamp = dateTimestamp, notes = notesStr))
                                } else {
                                    viewModel.addAppointment(titleStr, selectedType, dateTimestamp, notesStr)
                                }
                                showDialog = false; editingRecord = null
                                titleStr = ""; notesStr = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                        ) {
                            Text(if (editingRecord != null) trans("update") else trans("save"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// Document Attachments
@Composable
fun DocumentAttachmentsView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val context = LocalContext.current
    val list by viewModel.attachments.collectAsState()

    var showDialog by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var attachTitle by remember { mutableStateOf("") }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                // Grant persistent permission if possible or store string
                try {
                    val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                } catch (e: Exception) {}
                selectedUri = uri
                showDialog = true
            }
        }
    )

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                try {
                    val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                } catch (e: Exception) {}
                selectedUri = uri
                showDialog = true
            }
        }
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
            ) {
                Text(LocalStrings.get("select_image", lang), color = SlateDarkBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Button(
                onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
            ) {
                Text(trans("select_pdf"), color = SlateDarkBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        if (list.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(trans("no_attachments_loaded"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(list) { r ->
                    Card(
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            val isPdf = remember(r.fileUri) {
                                r.fileUri.endsWith(".pdf", ignoreCase = true) ||
                                    context.contentResolver.getType(Uri.parse(r.fileUri)) == "application/pdf"
                            }
                            if (isPdf) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = r.title,
                                        tint = AlertRed,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            } else {
                                AsyncImage(
                                    model = r.fileUri,
                                    contentDescription = r.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(Color.Black)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                    Text(viewModel.formatDateOnly(r.timestamp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deleteAttachment(r) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(trans("enter_attachment_details"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = attachTitle,
                        onValueChange = { attachTitle = it },
                        label = { Text(trans("title_description")) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showDialog = false }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                selectedUri?.let { uri ->
                                    val title = if (attachTitle.isEmpty()) "Medical Attachment" else attachTitle
                                    viewModel.addAttachment(title, uri.toString(), "")
                                }
                                showDialog = false
                                attachTitle = ""
                                selectedUri = null
                            }
                        ) {
                            Text(trans("save"))
                        }
                    }
                }
            }
        }
    }
}

// Emergency Details Card Form
@Composable
fun EmergencyCardView(viewModel: HealthViewModel, lang: String) {
    val info by viewModel.emergencyInfo.collectAsState()

    var name by remember { mutableStateOf("") }
    var blood by remember { mutableStateOf("") }
    var conditions by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf("") }
    var cName by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf("") }
    var childrenStr by remember { mutableStateOf("0") }
    var dateOfBirth by remember { mutableStateOf("") }
    val context = LocalContext.current

    LaunchedEffect(info) {
        info?.let {
            name = it.fullName
            blood = it.bloodType
            conditions = it.chronicConditions
            allergies = it.allergies
            cName = it.contactName
            cPhone = it.contactPhone
            notes = it.additionalNotes
            sex = it.sex
            childrenStr = it.numberOfChildren.toString()
            dateOfBirth = it.dateOfBirth
        }
    }

    fun trans(key: String): String = LocalStrings.get(key, lang)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                trans("emergency_card_disclaimer"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = dateOfBirth,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(trans("date_of_birth")) },
                    trailingIcon = { Icon(Icons.Default.DateRange, null, tint = HighlightTeal) },
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable {
                            val cal = java.util.Calendar.getInstance()
                            val parts = dateOfBirth.split("/")
                            if (parts.size == 3) {
                                parts[2].toIntOrNull()?.let { y -> cal.set(java.util.Calendar.YEAR, y) }
                                parts[1].toIntOrNull()?.let { m -> cal.set(java.util.Calendar.MONTH, m - 1) }
                                parts[0].toIntOrNull()?.let { d -> cal.set(java.util.Calendar.DAY_OF_MONTH, d) }
                            }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    dateOfBirth = String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year)
                                },
                                cal.get(java.util.Calendar.YEAR),
                                cal.get(java.util.Calendar.MONTH),
                                cal.get(java.util.Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                )
            }
        }

        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(trans("full_name")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = blood,
                onValueChange = { blood = it },
                label = { Text(trans("blood_type")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text(trans("sex_field_label"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Male", "Female").forEach { option ->
                    val selected = sex == option
                    OutlinedButton(
                        onClick = { sex = option },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) HighlightTeal.copy(alpha = 0.15f) else Color.Transparent,
                            contentColor = if (selected) HighlightTeal else MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(
                            1.5.dp,
                            if (selected) HighlightTeal else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Text(option, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }

        if (sex == "Female") {
            item {
                OutlinedTextField(
                    value = childrenStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) childrenStr = it },
                    label = { Text(trans("number_of_children_field")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            OutlinedTextField(
                value = conditions,
                onValueChange = { conditions = it },
                label = { Text(trans("chronic_conditions")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = allergies,
                onValueChange = { allergies = it },
                label = { Text(trans("allergies")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = cName,
                onValueChange = { cName = it },
                label = { Text(trans("emergency_contact")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = cPhone,
                onValueChange = { cPhone = it },
                label = { Text(trans("emergency_phone")) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(trans("additional_notes")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
        }

        item {
            Button(
                onClick = {
                    viewModel.saveEmergencyCard(
                        name, blood, conditions, allergies, cName, cPhone, notes,
                        sex = sex,
                        numberOfChildren = childrenStr.toIntOrNull() ?: 0,
                        dateOfBirth = dateOfBirth
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
            ) {
                Text(trans("save_changes"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// Health Summary
@Composable
fun HealthSummaryView(viewModel: HealthViewModel, lang: String) {
    val context = LocalContext.current
    val bpList by viewModel.bloodPressureRecords.collectAsState()
    val weightList by viewModel.weightRecords.collectAsState()
    val sleepList by viewModel.sleepRecords.collectAsState()
    val medications by viewModel.medications.collectAsState()

    val bpLatest = bpList.firstOrNull()
    val weightLatest = weightList.firstOrNull()
    val sleepLatest = sleepList.firstOrNull()

    fun trans(key: String): String = LocalStrings.get(key, lang)

    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(trans("diagnostic_summary_title"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HighlightTeal)
                Text(trans("latest_vital_metrics"), fontWeight = FontWeight.Bold, fontSize = 12.sp)

                val notLogged = trans("not_logged")
                Text(
                    text = "• ${trans("bp_summary_prefix")}: ${bpLatest?.let { "${it.systolic}/${it.diastolic} mmHg (HR: ${it.heartRate} bpm)" } ?: notLogged}\n" +
                           "• ${trans("weight_summary_prefix")}: ${weightLatest?.let { "${it.weightKg} kg" } ?: notLogged}\n" +
                           "• ${trans("sleep_summary_prefix")}: ${sleepLatest?.let { "${it.hours} ${trans("hours_unit")}" } ?: notLogged}",
                    fontSize = 14.sp
                )

                Text(trans("registered_drug_dosage"), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                val activeMeds = medications.filter { it.isActive }
                if (activeMeds.isEmpty()) {
                    Text("• " + trans("no_active_meds"), fontSize = 14.sp)
                } else {
                    activeMeds.forEach { m ->
                        Text("• ${m.name}: ${trans("dosage_frequency_label").replace("%1", m.dosage).replace("%2", m.frequency)}", fontSize = 14.sp)
                    }
                }

                Button(
                    onClick = { viewModel.exportProfilePdf(context, lang) },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                ) {
                    Icon(Icons.Default.Print, contentDescription = trans("export_pdf_doctor"), tint = SlateDarkBg)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(trans("export_pdf_doctor"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { viewModel.printPDFReport(context, lang) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
                ) {
                    Icon(Icons.Default.Print, contentDescription = trans("print_save_pdf"), tint = HighlightTeal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(trans("print_save_pdf"), color = HighlightTeal, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { viewModel.shareHTMLReport(context, lang) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
                ) {
                    Icon(Icons.Default.Share, contentDescription = trans("share_html_report"), tint = HighlightTeal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(trans("share_html_report"), color = HighlightTeal, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { viewModel.exportData(context, "CSV") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
                ) {
                    Icon(Icons.Default.GridOn, contentDescription = "Export CSV", tint = HighlightTeal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(trans("export_csv_excel"), color = HighlightTeal, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Search across all items
@Composable
fun SearchJournalView(viewModel: HealthViewModel, lang: String) {
    val q by viewModel.searchQuery.collectAsState()

    val bpList by viewModel.bloodPressureRecords.collectAsState()
    val weightList by viewModel.weightRecords.collectAsState()
    val symptomsList by viewModel.symptoms.collectAsState()
    val medsList by viewModel.medications.collectAsState()
    val labsList by viewModel.labResults.collectAsState()
    val sleepList by viewModel.sleepRecords.collectAsState()
    val heightList by viewModel.heightRecords.collectAsState()
    val periodList by viewModel.periodRecords.collectAsState()
    val moodList by viewModel.moodRecords.collectAsState()
    val appointmentsList by viewModel.appointments.collectAsState()
    val familyList by viewModel.familyMembers.collectAsState()
    val attachmentsList by viewModel.attachments.collectAsState()

    fun trans(key: String): String = LocalStrings.get(key, lang)
    fun matches(vararg fields: String): Boolean {
        val needle = q.lowercase(Locale.ROOT)
        return fields.any { it.lowercase(Locale.ROOT).contains(needle) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = q,
            onValueChange = { viewModel.updateSearchQuery(it) },
            label = { Text(trans("search_hint_full")) },
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = trans("search_hint_full")) }
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (q.trim().isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(trans("search_placeholder_prompt"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filteredBp = bpList.filter { matches(it.notes) }
                if (filteredBp.isNotEmpty()) {
                    item { Text(trans("search_section_bp"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredBp) { r ->
                        SearchMatchRow(title = "${trans("blood_pressure")}: ${r.systolic}/${r.diastolic}", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredWeight = weightList.filter { matches(it.notes) }
                if (filteredWeight.isNotEmpty()) {
                    item { Text(trans("search_section_weight"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredWeight) { r ->
                        SearchMatchRow(title = "${trans("weight")}: ${r.weightKg} kg", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredMeds = medsList.filter { matches(it.name, it.dosage) }
                if (filteredMeds.isNotEmpty()) {
                    item { Text(trans("search_section_medication"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredMeds) { r ->
                        SearchMatchRow(title = r.name, text = trans("dosage_frequency_label").replace("%1", r.dosage).replace("%2", r.frequency), date = "")
                    }
                }

                val filteredSymptoms = symptomsList.filter { matches(it.symptomName, it.notes) }
                if (filteredSymptoms.isNotEmpty()) {
                    item { Text(trans("search_section_symptom"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredSymptoms) { r ->
                        SearchMatchRow(title = "${r.symptomName} (${r.severity})", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredLabs = labsList.filter { matches(it.testName, it.referenceRange) }
                if (filteredLabs.isNotEmpty()) {
                    item { Text(trans("search_section_lab"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredLabs) { r ->
                        SearchMatchRow(title = "${r.testName}: ${r.value} ${r.unit}", text = r.referenceRange, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredSleep = sleepList.filter { matches(it.notes) }
                if (filteredSleep.isNotEmpty()) {
                    item { Text(trans("search_section_sleep"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredSleep) { r ->
                        SearchMatchRow(title = "${trans("sleep")}: ${r.hours} ${trans("hours_unit")}", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredHeight = heightList.filter { matches(it.notes) }
                if (filteredHeight.isNotEmpty()) {
                    item { Text(trans("search_section_height"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredHeight) { r ->
                        SearchMatchRow(title = "${trans("height_track")}: ${r.heightCm} cm", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredPeriod = periodList.filter { matches(it.notes, it.flow) }
                if (filteredPeriod.isNotEmpty()) {
                    item { Text(trans("search_section_period"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredPeriod) { r ->
                        SearchMatchRow(title = trans("period_track"), text = r.notes, date = viewModel.formatDateOnly(r.startTimestamp))
                    }
                }

                val filteredMood = moodList.filter { matches(it.notes) }
                if (filteredMood.isNotEmpty()) {
                    item { Text(trans("search_section_mood"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredMood) { r ->
                        SearchMatchRow(title = "${trans("mood_log_title")}: ${r.score}/5", text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }

                val filteredAppointments = appointmentsList.filter { matches(it.title, it.notes) }
                if (filteredAppointments.isNotEmpty()) {
                    item { Text(trans("search_section_appointment"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredAppointments) { r ->
                        SearchMatchRow(title = r.title, text = r.notes, date = viewModel.formatDate(r.dateTimestamp))
                    }
                }

                val filteredFamily = familyList.filter { matches(it.name, it.relationship, it.notes) }
                if (filteredFamily.isNotEmpty()) {
                    item { Text(trans("search_section_family"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredFamily) { r ->
                        SearchMatchRow(title = r.name, text = r.relationship, date = "")
                    }
                }

                val filteredAttachments = attachmentsList.filter { matches(it.title, it.notes) }
                if (filteredAttachments.isNotEmpty()) {
                    item { Text(trans("search_section_attachment"), fontWeight = FontWeight.Bold, color = HighlightTeal, fontSize = 12.sp) }
                    items(filteredAttachments) { r ->
                        SearchMatchRow(title = r.title, text = r.notes, date = viewModel.formatDate(r.timestamp))
                    }
                }
            }
        }
    }
}

@Composable
fun SearchMatchRow(title: String, text: String, date: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            if (text.isNotEmpty()) {
                Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (date.isNotEmpty()) {
                Text(date, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

// AI Health Assistant View (Supports Gemini, OpenAI, DeepSeek per settings selection!)
@Composable
fun FamilyMembersView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val members by viewModel.familyMembers.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<com.example.data.FamilyMemberProfile?>(null) }
    var nameStr by remember { mutableStateOf("") }
    var relStr by remember { mutableStateOf("") }
    var dobStr by remember { mutableStateOf("") }
    var bloodStr by remember { mutableStateOf("") }
    var sexStr by remember { mutableStateOf("") }
    var conditionsStr by remember { mutableStateOf("") }
    var allergiesStr by remember { mutableStateOf("") }
    var contactNameStr by remember { mutableStateOf("") }
    var contactPhoneStr by remember { mutableStateOf("") }
    var heightStr by remember { mutableStateOf("") }
    var weightStr by remember { mutableStateOf("") }
    var notesStr by remember { mutableStateOf("") }
    val bloodTypes = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")

    fun resetDialog() {
        nameStr = ""; relStr = ""; dobStr = ""; bloodStr = ""; sexStr = ""
        conditionsStr = ""; allergiesStr = ""; contactNameStr = ""; contactPhoneStr = ""
        heightStr = ""; weightStr = ""; notesStr = ""
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = { editingMember = null; resetDialog(); showDialog = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
        ) {
            Text(trans("add") + " " + trans("family_members"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
        }

        if (members.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(trans("no_records"), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(members) { m ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(m.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (m.relationship.isNotEmpty()) {
                                    val relKey = "rel_" + m.relationship.lowercase()
                                    val localized = LocalStrings.get(relKey, lang)
                                    Text(if (localized != relKey) localized else m.relationship, fontSize = 13.sp, color = HighlightTeal)
                                }
                                if (m.sex.isNotEmpty()) Text(trans("sex") + ": " + m.sex, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.dateOfBirth.isNotEmpty()) Text(trans("date_of_birth") + ": " + m.dateOfBirth, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.bloodType.isNotEmpty()) Text(trans("blood_type") + ": " + m.bloodType, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.heightCm > 0f) Text(trans("height_cm") + ": ${m.heightCm.toInt()} cm", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.weightKg > 0f) Text(trans("weight_kg") + ": ${m.weightKg} kg", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (m.chronicConditions.isNotEmpty()) Text(trans("chronic_conditions") + ": " + m.chronicConditions, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f))
                                if (m.allergies.isNotEmpty()) Text(trans("allergies") + ": " + m.allergies, fontSize = 11.sp, color = AlertRed.copy(alpha = 0.85f))
                                if (m.emergencyContactName.isNotEmpty()) Text(trans("emergency_contact") + ": " + m.emergencyContactName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                if (m.emergencyContactPhone.isNotEmpty()) Text(trans("emergency_phone") + ": " + m.emergencyContactPhone, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                if (m.notes.isNotEmpty()) Text(m.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                            Row {
                                IconButton(onClick = {
                                    editingMember = m
                                    nameStr = m.name; relStr = m.relationship; dobStr = m.dateOfBirth
                                    bloodStr = m.bloodType; sexStr = m.sex; conditionsStr = m.chronicConditions
                                    allergiesStr = m.allergies; contactNameStr = m.emergencyContactName
                                    contactPhoneStr = m.emergencyContactPhone
                                    heightStr = if (m.heightCm > 0f) m.heightCm.toInt().toString() else ""
                                    weightStr = if (m.weightKg > 0f) m.weightKg.toString() else ""
                                    notesStr = m.notes
                                    showDialog = true
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = HighlightTeal)
                                }
                                IconButton(onClick = { viewModel.deleteFamilyMember(m) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; editingMember = null }) {
            Card(modifier = Modifier.fillMaxWidth().padding(8.dp), shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(if (editingMember != null) trans("edit_member") else trans("add") + " " + trans("family_members"), fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    OutlinedTextField(value = nameStr, onValueChange = { nameStr = it }, label = { Text(trans("full_name") + " *") }, modifier = Modifier.fillMaxWidth())

                    // Relationship dropdown (stored as stable English key, displayed localized)
                    val relationshipOptions = listOf("Wife", "Husband", "Son", "Daughter", "Father", "Mother", "Brother", "Sister", "Other")
                    fun relLabel(rel: String) = when (rel) {
                        "Wife" -> trans("rel_wife"); "Husband" -> trans("rel_husband")
                        "Son" -> trans("rel_son"); "Daughter" -> trans("rel_daughter")
                        "Father" -> trans("rel_father"); "Mother" -> trans("rel_mother")
                        "Brother" -> trans("rel_brother"); "Sister" -> trans("rel_sister")
                        "Other" -> trans("rel_other"); else -> rel
                    }
                    var relExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = relLabel(relStr),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(trans("relationship")) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        // Transparent click layer — readOnly text fields swallow clicks
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { relExpanded = true }
                        )
                        DropdownMenu(expanded = relExpanded, onDismissRequest = { relExpanded = false }) {
                            relationshipOptions.forEach { rel ->
                                DropdownMenuItem(
                                    text = { Text(relLabel(rel)) },
                                    onClick = { relStr = rel; relExpanded = false }
                                )
                            }
                        }
                    }

                    Text(trans("sex"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(trans("male"), trans("female")).forEach { s ->
                            val sel = sexStr == s
                            Card(
                                modifier = Modifier.weight(1f).clickable { sexStr = s },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (sel) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(s, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Date of birth via calendar picker (stored as DD/MM/YYYY)
                    val dialogContext = LocalContext.current
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = dobStr,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(trans("date_of_birth")) },
                            trailingIcon = { Icon(Icons.Default.DateRange, null, tint = HighlightTeal) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable {
                                    val cal = java.util.Calendar.getInstance()
                                    val parts = dobStr.split("/")
                                    if (parts.size == 3) {
                                        parts[2].toIntOrNull()?.let { y -> cal.set(java.util.Calendar.YEAR, y) }
                                        parts[1].toIntOrNull()?.let { m -> cal.set(java.util.Calendar.MONTH, m - 1) }
                                        parts[0].toIntOrNull()?.let { d -> cal.set(java.util.Calendar.DAY_OF_MONTH, d) }
                                    }
                                    android.app.DatePickerDialog(
                                        dialogContext,
                                        { _, year, month, dayOfMonth ->
                                            dobStr = String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year)
                                        },
                                        cal.get(java.util.Calendar.YEAR),
                                        cal.get(java.util.Calendar.MONTH),
                                        cal.get(java.util.Calendar.DAY_OF_MONTH)
                                    ).show()
                                }
                        )
                    }

                    Text(trans("blood_type_select"), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bloodTypes.take(4).forEach { bt ->
                            val sel = bloodStr == bt
                            Card(modifier = Modifier.weight(1f).clickable { bloodStr = bt }, shape = RoundedCornerShape(6.dp),
                                colors = CardDefaults.cardColors(containerColor = if (sel) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(bt, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bloodTypes.drop(4).forEach { bt ->
                            val sel = bloodStr == bt
                            Card(modifier = Modifier.weight(1f).clickable { bloodStr = bt }, shape = RoundedCornerShape(6.dp),
                                colors = CardDefaults.cardColors(containerColor = if (sel) HighlightTeal else MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(bt, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) SlateDarkBg else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = heightStr, onValueChange = { heightStr = it }, label = { Text(trans("height_cm")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = weightStr, onValueChange = { weightStr = it }, label = { Text(trans("weight_kg")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }

                    OutlinedTextField(value = conditionsStr, onValueChange = { conditionsStr = it }, label = { Text(trans("chronic_conditions")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = allergiesStr, onValueChange = { allergiesStr = it }, label = { Text(trans("allergies")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contactNameStr, onValueChange = { contactNameStr = it }, label = { Text(trans("emergency_contact")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contactPhoneStr, onValueChange = { contactPhoneStr = it }, label = { Text(trans("emergency_phone")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notesStr, onValueChange = { notesStr = it }, label = { Text(trans("notes")) }, modifier = Modifier.fillMaxWidth(), minLines = 2)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showDialog = false; editingMember = null }) { Text(trans("cancel")) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (nameStr.trim().isNotEmpty()) {
                                    val ht = heightStr.toFloatOrNull() ?: 0f
                                    val wt = weightStr.toFloatOrNull() ?: 0f
                                    val existing = editingMember
                                    if (existing != null) {
                                        viewModel.updateFamilyMember(existing.copy(
                                            name = nameStr, relationship = relStr, dateOfBirth = dobStr,
                                            bloodType = bloodStr, notes = notesStr, sex = sexStr,
                                            chronicConditions = conditionsStr, allergies = allergiesStr,
                                            emergencyContactName = contactNameStr, emergencyContactPhone = contactPhoneStr,
                                            heightCm = ht, weightKg = wt
                                        ))
                                    } else {
                                        viewModel.addFamilyMember(
                                            nameStr, relStr, dobStr, bloodStr, notesStr,
                                            sexStr, conditionsStr, allergiesStr, contactNameStr, contactPhoneStr, ht, wt
                                        )
                                    }
                                    showDialog = false; editingMember = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                        ) { Text(if (editingMember != null) trans("save") else trans("add"), color = SlateDarkBg) }
                    }
                }
            }
        }
    }
}

@Composable
fun AIHealthAssistantView(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val response by viewModel.aiResponse.collectAsState()
    val loading by viewModel.aiLoading.collectAsState()
    val weeklyNarrative by viewModel.weeklyNarrative.collectAsState()
    val weeklyLoading by viewModel.weeklyNarrativeLoading.collectAsState()
    val provider by viewModel.aiProvider.collectAsState()

    var userQueryInput by remember { mutableStateOf("") }
    var showWeekly by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        // Prominent, no-setup alternative: share a readable summary to any AI app the user
        // already has installed (ChatGPT, Gemini, etc.) — no API key required.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HighlightTeal.copy(alpha = 0.12f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(trans("share_with_ai_title"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HighlightTeal)
                Text(trans("share_with_ai_description"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = { viewModel.shareWithAI(context, lang) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp), tint = SlateDarkBg)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(trans("share_with_ai_title"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }
                Text(trans("ai_share_explainer"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Weekly summary toggle row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showWeekly = false },
                border = BorderStroke(1.dp, if (!showWeekly) HighlightTeal else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) { Text(trans("ai_tab_chat"), color = if (!showWeekly) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
            OutlinedButton(
                onClick = { showWeekly = true },
                border = BorderStroke(1.dp, if (showWeekly) HighlightTeal else MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) { Text(trans("ai_tab_weekly_summary"), color = if (showWeekly) HighlightTeal else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (showWeekly) {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    if (weeklyLoading) {
                        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = HighlightTeal)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(trans("generating_weekly_summary"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            Text(trans("ai_weekly_health_report"), fontWeight = FontWeight.Black, fontSize = 12.sp, color = HighlightTeal, modifier = Modifier.padding(bottom = 8.dp))
                            if (weeklyNarrative.isEmpty()) {
                                Text(trans("tap_generate_weekly"), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(weeklyNarrative, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { viewModel.generateWeeklyNarrative() },
                enabled = !weeklyLoading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
            ) {
                Text(trans("generate_weekly_summary"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = HighlightTeal)
                    } else {
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            Text(
                                text = if (provider.isNotEmpty()) trans("ai_powered_by").replace("%1", provider) else trans("ai_default_title"),
                                fontWeight = FontWeight.Black, fontSize = 12.sp, color = HighlightTeal,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            if (response.isEmpty()) {
                                Text(
                                    text = trans("ai_sample_prompts_intro"),
                                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(text = response, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = userQueryInput,
                    onValueChange = { userQueryInput = it },
                    label = { Text(trans("ask_health_assistant_placeholder")) },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.queryAIAssistant(userQueryInput); userQueryInput = "" },
                    enabled = userQueryInput.trim().isNotEmpty() && !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                ) { Text(trans("send"), color = SlateDarkBg, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ==========================================
// 5. SETTINGS SCREEN (Minds Screenshot 5)
// ==========================================
@Composable
fun SettingsScreen(viewModel: HealthViewModel, lang: String) {
    fun trans(key: String) = LocalStrings.get(key, lang)
    val context = LocalContext.current
    val currentLang by viewModel.language.collectAsState()
    val themeMode by viewModel.theme.collectAsState()
    val heightVal by viewModel.heightCm.collectAsState()
    
    val providerState by viewModel.aiProvider.collectAsState()
    val modelNameState by viewModel.modelName.collectAsState()
    val apiKeyVal by viewModel.apiKey.collectAsState()

    var heightInput by remember { mutableStateOf(heightVal.toString()) }
    var keyInput by remember { mutableStateOf(apiKeyVal) }
    var modelInput by remember { mutableStateOf(modelNameState) }
    var selectProvider by remember { mutableStateOf(providerState) }
    var showAdvancedAI by remember { mutableStateOf(false) }

    var importStatusMessage by remember { mutableStateOf("") }
    var showImportStatus by remember { mutableStateOf(false) }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importLocalBackup(context, uri) { success, msg ->
                importStatusMessage = if (success) trans("restore_successful") else "${trans("restore_status")}: $msg"
                showImportStatus = true
            }
        }
    }

    val localBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.writeLocalBackupToUri(context, uri) { success, msg ->
                importStatusMessage = if (success) trans("backup_saved") else "${trans("backup_sync")}: $msg"
                showImportStatus = true
            }
        }
    }

    if (showImportStatus) {
        AlertDialog(
            onDismissRequest = { showImportStatus = false },
            title = { Text(trans("restore_status"), color = HighlightTeal, fontWeight = FontWeight.Bold) },
            text = { Text(importStatusMessage, color = Color.White) },
            confirmButton = {
                TextButton(onClick = { showImportStatus = false }) {
                    Text(trans("ok"), color = HighlightTeal, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SlateCardBg
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Theme setting header & selector matching Screenshot 5!
        item {
            Text(trans("theme"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("SYSTEM" to "theme_system", "LIGHT" to "theme_light", "DARK" to "theme_dark").forEach { (mode, labelKey) ->
                    val active = themeMode.uppercase() == mode
                    Button(
                        onClick = { viewModel.updateTheme(mode.lowercase()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(trans(labelKey), color = if (active) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                    }
                }
            }
        }

        // Language toggle buttons matching Screenshot 5!
        item {
            Text(trans("language"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Pair("English", "en").let { (lbl, code) ->
                    val active = currentLang == code
                    Button(
                        onClick = { viewModel.updateLanguage(code) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(lbl, color = if (active) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                    }
                }
                Pair("العربية", "ar").let { (lbl, code) ->
                    val active = currentLang == code
                    Button(
                        modifier = Modifier.widthIn(min = 100.dp),
                        onClick = { viewModel.updateLanguage(code) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(lbl, color = if (active) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                    }
                }
            }
        }

        // App Lock (biometric / PIN)
        item {
            val appLockEnabled by viewModel.appLockEnabled.collectAsState()
            var showSetPinDialog by remember { mutableStateOf(false) }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(trans("app_lock_enable_toggle"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (viewModel.hasAppLockPin()) {
                                    viewModel.setAppLockEnabled(true)
                                } else {
                                    showSetPinDialog = true
                                }
                            } else {
                                viewModel.setAppLockEnabled(false)
                            }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = HighlightTeal, checkedTrackColor = HighlightTeal.copy(alpha = 0.4f))
                    )
                }
            }

            if (showSetPinDialog) {
                SetAppLockPinDialog(
                    viewModel = viewModel,
                    lang = lang,
                    onDone = { success ->
                        showSetPinDialog = false
                        if (success) viewModel.setAppLockEnabled(true)
                    }
                )
            }
        }

        // Height BMI setup row matching Screenshot 5!
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(trans("height_bmi"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = heightInput,
                        onValueChange = { heightInput = it },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    )
                    Button(
                        onClick = {
                            heightInput.toFloatOrNull()?.let { viewModel.saveHeight(it) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(trans("save_height"), color = SlateDarkBg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Advanced: bring-your-own-API-key AI setup, collapsed by default — normal users
        // should use the "Share with AI" button on the AI Assistant screen instead.
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvancedAI = !showAdvancedAI }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(trans("advanced_ai_settings_toggle"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Icon(
                    imageVector = if (showAdvancedAI) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showAdvancedAI) {
            // AI Provider vertical selector matches layout from Screenshot 5!
            item {
                Text(trans("ai_provider"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("OpenAI", "DeepSeek", "Gemini").forEach { prov ->
                        val active = selectProvider == prov
                        Button(
                            onClick = {
                                selectProvider = prov
                                modelInput = when(prov) {
                                    "OpenAI" -> "gpt-4o-mini"
                                    "DeepSeek" -> "deepseek-chat"
                                    else -> "gemini-3.5-flash"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(prov, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Model Name & Secure Text API Input Fields matching Screenshot 5!
            item {
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text(trans("model_name")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(trans("api_key")) },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation()
                )
            }

            item {
                Button(
                    onClick = { viewModel.saveAISettings(selectProvider, modelInput, keyInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(trans("save_api_key"), color = SlateDarkBg, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Export Data Section
        item {
            Text(trans("export_data"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HighlightTeal)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { viewModel.exportData(context, "TXT") }, modifier = Modifier.weight(1f)) { Text("TXT", fontSize = 11.sp) }
                Button(onClick = { viewModel.exportData(context, "CSV") }, modifier = Modifier.weight(1f)) { Text("CSV", fontSize = 11.sp) }
                Button(onClick = { viewModel.exportData(context, "JSON") }, modifier = Modifier.weight(1f)) { Text("JSON", fontSize = 11.sp) }
                Button(onClick = { viewModel.exportProfilePdf(context, lang) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) { Text("PDF", fontSize = 11.sp) }
            }
        }

        // Per-profile export (mother + each child/family member)
        item {
            val familyMembers by viewModel.familyMembers.collectAsState()
            var selectedProfile by remember { mutableStateOf<com.example.data.FamilyMemberProfile?>(null) }

            Text(trans("export_profile"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HighlightTeal)

            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(trans("select_profile"), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))

                    // Profile selector chips
                    val allProfiles = listOf(null) + familyMembers
                    allProfiles.forEach { member ->
                        val label = member?.name ?: trans("my_profile")
                        val isSelected = selectedProfile == member
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) HighlightTeal.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f))
                                .clickable { selectedProfile = member }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                label + if (member?.relationship?.isNotEmpty() == true) " (${member.relationship})" else "",
                                fontSize = 13.sp,
                                color = if (isSelected) HighlightTeal else Color.White
                            )
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, null, tint = HighlightTeal, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    // Export buttons
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.exportProfileData(context, selectedProfile) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(14.dp), tint = SlateDarkBg)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(trans("share_file"), color = SlateDarkBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { viewModel.shareFileViaWhatsApp(context, selectedProfile) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Forum, null, modifier = Modifier.size(14.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(trans("share_whatsapp"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Full ZIP export: selected profile only, or everything with all files
                    Button(
                        onClick = { viewModel.exportFullZip(context, selectedProfile?.id ?: 0) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal.copy(alpha = 0.85f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FolderZip, null, modifier = Modifier.size(14.dp), tint = SlateDarkBg)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(trans("export_zip_full"), color = SlateDarkBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.exportFullZip(context, null) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FolderZip, null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(trans("export_zip_full") + " — " + trans("family_members"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Export for Doctor (local CSV — no internet)
        item {
            Text(trans("export_for_doctor"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HighlightTeal)

            val lastDoctorExportTime by viewModel.lastDoctorExportTime.collectAsState()

            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = trans("doctor_export_desc"),
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                    val neverStr = trans("never")
                    Text(
                        text = "${trans("last_sent")}: ${if (lastDoctorExportTime > 0L) viewModel.formatDate(lastDoctorExportTime) else neverStr}",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.5f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { viewModel.exportForDoctor(context, "last30") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(trans("days_30"), fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { viewModel.exportForDoctor(context, "last90") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(trans("days_90"), fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { viewModel.exportForDoctor(context, "all") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(trans("all_time"), fontSize = 10.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.exportForDoctorJSON(context, "all") },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = SlateDarkBg)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Doctor JSON", color = SlateDarkBg, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                        Button(
                            onClick = { viewModel.exportForDoctor(context, "sinceLast") },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal.copy(alpha = 0.85f))
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = SlateDarkBg)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(trans("send_new_records"), color = SlateDarkBg, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Backup & Restore
        item {
            Text(trans("backup_sync"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HighlightTeal)

            val lastLocalTime by viewModel.lastLocalBackupTime.collectAsState()

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = SlateCardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = "Backup Center",
                            tint = HighlightTeal,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = trans("backup_desc"),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    // Local Backup Section
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = trans("local_backup"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        val localTimeStr = if (lastLocalTime > 0L) viewModel.formatDate(lastLocalTime) else trans("never")
                        Text(
                            text = "${trans("last_backup")}: $localTimeStr",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { localBackupLauncher.launch("MyMedicalJournal_backup_${System.currentTimeMillis()}.json") },
                                colors = ButtonDefaults.buttonColors(containerColor = HighlightTeal),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp), tint = SlateDarkBg)
                                    Text(trans("back_up"), color = SlateDarkBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = { jsonPickerLauncher.launch("application/json") },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                    Text(trans("restore"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // ZIP restore (data + attachment files)
                        val zipPickerLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.GetContent()
                        ) { uri: Uri? ->
                            if (uri != null) {
                                viewModel.importZipBackup(context, uri) { success, msg ->
                                    importStatusMessage = if (success) trans("restore_successful") else "${trans("restore_status")}: $msg"
                                    showImportStatus = true
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { zipPickerLauncher.launch("application/zip") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(trans("import_zip"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // One-time cleanup for records duplicated by old backup imports
                        OutlinedButton(
                            onClick = {
                                viewModel.deduplicateExistingRecords { removed ->
                                    val total = removed.values.sum()
                                    importStatusMessage = if (total > 0) {
                                        trans("duplicates_removed_message").replace("%1", total.toString())
                                    } else {
                                        trans("no_duplicates_found")
                                    }
                                    showImportStatus = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningYellow),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(trans("remove_duplicates"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    // Media ZIP Attachment Export
                    Button(
                        onClick = { viewModel.backupZIP(context) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(trans("export_media_zip"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }



        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun DateTimePickerInline(
    context: android.content.Context,
    timestamp: Long,
    onTimestampChange: (Long) -> Unit,
    label: String = "Record Date & Time"
) {
    val calendar = remember { java.util.Calendar.getInstance() }.apply { timeInMillis = timestamp }
    
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = HighlightTeal,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Date Button
            OutlinedButton(
                onClick = {
                    android.app.DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            calendar.set(java.util.Calendar.YEAR, year)
                            calendar.set(java.util.Calendar.MONTH, month)
                            calendar.set(java.util.Calendar.DAY_OF_MONTH, dayOfMonth)
                            onTimestampChange(calendar.timeInMillis)
                        },
                        calendar.get(java.util.Calendar.YEAR),
                        calendar.get(java.util.Calendar.MONTH),
                        calendar.get(java.util.Calendar.DAY_OF_MONTH)
                    ).show()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
            ) {
                Icon(Icons.Default.DateRange, contentDescription = "Date", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                val dateSdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                Text(dateSdf.format(calendar.time), fontSize = 13.sp)
            }
            
            // Time Button
            OutlinedButton(
                onClick = {
                    android.app.TimePickerDialog(
                        context,
                        { _, hourOfDay, minute ->
                            calendar.set(java.util.Calendar.HOUR_OF_DAY, hourOfDay)
                            calendar.set(java.util.Calendar.MINUTE, minute)
                            onTimestampChange(calendar.timeInMillis)
                        },
                        calendar.get(java.util.Calendar.HOUR_OF_DAY),
                        calendar.get(java.util.Calendar.MINUTE),
                        true
                    ).show()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HighlightTeal)
            ) {
                Icon(Icons.Default.Schedule, contentDescription = "Time", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                val timeSdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                Text(timeSdf.format(calendar.time), fontSize = 13.sp)
            }
        }
    }
}

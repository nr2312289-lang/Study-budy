package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.PlatformConfig
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseAlert
import com.example.ui.viewmodel.StudyViewModel

@Composable
fun AdminScreen(
    isAdmin: Boolean,
    adminUsersState: UiState<List<UserProfile>>,
    platformConfigState: UiState<PlatformConfig?>,
    viewModel: StudyViewModel
) {
    if (!isAdmin) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Text("Administrator Access Required", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                "Only verified administrators authorized in Firestore security rules can access user management and platform configuration.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val users = (adminUsersState as? UiState.Success)?.data.orEmpty()
    val config = (platformConfigState as? UiState.Success)?.data

    var aiLimitInput by remember { mutableStateOf("50") }
    var goalInput by remember { mutableStateOf("60") }
    var bannerInput by remember { mutableStateOf("") }
    var subjectsInput by remember { mutableStateOf("Mathematics, Physics, Computer Science, Biology") }
    var maintenanceMode by remember { mutableStateOf(false) }

    LaunchedEffect(config) {
        if (config != null) {
            aiLimitInput = config.dailyAiLimit.toString()
            goalInput = config.defaultDailyGoalMinutes.toString()
            bannerInput = config.announcementBanner
            subjectsInput = config.featuredSubjects.joinToString(", ")
            maintenanceMode = config.maintenanceMode
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Admin Console", style = MaterialTheme.typography.headlineMedium)
            }
        }

        // Platform Telemetry Summary
        item {
            val totalAiQueries = users.sumOf { it.aiQueriesUsed }
            val totalStudyHours = users.sumOf { it.totalStudyMinutes } / 60
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminMetricCard("Users", "${users.size}", Modifier.weight(1f))
                AdminMetricCard("AI Queries", "$totalAiQueries", Modifier.weight(1f))
                AdminMetricCard("Study Hours", "${totalStudyHours}h", Modifier.weight(1f))
            }
        }

        // Platform Config Editor
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Platform Settings & AI Limits", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = aiLimitInput,
                            onValueChange = { aiLimitInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Daily AI Limit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = goalInput,
                            onValueChange = { goalInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Default Goal (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = bannerInput,
                        onValueChange = { bannerInput = it },
                        label = { Text("Global Announcement Banner") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subjectsInput,
                        onValueChange = { subjectsInput = it },
                        label = { Text("Featured Subjects (comma separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Maintenance Banner Mode", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = maintenanceMode, onCheckedChange = { maintenanceMode = it })
                    }
                    Button(
                        onClick = {
                            val parsedSubjects = subjectsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            viewModel.adminSavePlatformConfig(
                                dailyAiLimit = aiLimitInput.toLongOrNull() ?: 50L,
                                defaultDailyGoalMinutes = goalInput.toLongOrNull() ?: 60L,
                                banner = bannerInput,
                                subjects = parsedSubjects,
                                maintenanceMode = maintenanceMode
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_save_config_button")
                    ) {
                        Text("Save Global Configuration")
                    }
                }
            }
        }

        // Registered Users
        item {
            Text("Registered Accounts (${users.size})", style = MaterialTheme.typography.titleLarge)
        }
        when (adminUsersState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item {
                Text(adminUsersState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                items(users, key = { it.id }) { u ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        u.email ?: u.userId,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (u.accountStatus == "active") EmeraldSuccess.copy(alpha = 0.16f) else RoseAlert.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${u.role} • ${u.accountStatus}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (u.accountStatus == "active") EmeraldSuccess else RoseAlert,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "XP: ${u.xp} • Study: ${u.totalStudyMinutes}m • AI Queries: ${u.aiQueriesUsed}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val nextStatus = if (u.accountStatus == "active") "suspended" else "active"
                                        viewModel.adminUpdateUser(u.userId, u.role, nextStatus)
                                    }
                                ) {
                                    Text(if (u.accountStatus == "active") "Suspend" else "Activate")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val nextRole = if (u.role == "admin") "student" else "admin"
                                        viewModel.adminUpdateUser(u.userId, nextRole, u.accountStatus)
                                    }
                                ) {
                                    Text(if (u.role == "admin") "Demote to Student" else "Make Admin")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

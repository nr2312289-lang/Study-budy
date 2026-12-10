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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LeaderboardEntry
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.StudyRepository
import com.example.ui.theme.AmberStreak
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.StudyViewModel

@Composable
fun GamificationScreen(
    profileState: UiState<UserProfile?>,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    currentUserId: String,
    viewModel: StudyViewModel
) {
    val profile = (profileState as? UiState.Success)?.data
    val leaderboard = (leaderboardState as? UiState.Success)?.data.orEmpty()
    val todayKey = remember { StudyRepository.todayDateKey() }

    val xp = profile?.xp ?: 0L
    val level = profile?.level ?: 1L
    val streak = profile?.currentStreak ?: 0L
    val progress = (xp % 250L).toFloat() / 250f

    val badges = listOf(
        Triple("First Focus", "Complete 1 Pomodoro focus session", (profile?.pomodoroSessions ?: 0L) >= 1L),
        Triple("Note Architect", "Create 3 Smart Notes", (profile?.notesCount ?: 0L) >= 3L),
        Triple("Quiz Challenger", "Complete 2 AI Quizzes", (profile?.quizzesCompleted ?: 0L) >= 2L),
        Triple("AI Explorer", "Ask StudyVerse AI 5 times", (profile?.aiQueriesUsed ?: 0L) >= 5L),
        Triple("5-Day Streak", "Study 5 days in a row", streak >= 5L),
        Triple("Scholar Level 5", "Reach Level 5 (1,000+ XP)", level >= 5L)
    )

    val challenges = listOf(
        Triple("focus_$todayKey", "Complete 1 Focus Session Today (+40 XP)", (profile?.pomodoroSessions ?: 0L) >= 1L),
        Triple("note_$todayKey", "Create a Smart Note (+30 XP)", (profile?.notesCount ?: 0L) >= 1L),
        Triple("quiz_$todayKey", "Finish a Quiz (+50 XP)", (profile?.quizzesCompleted ?: 0L) >= 1L),
        Triple("task_$todayKey", "Complete a Planner Task (+35 XP)", (profile?.completedTasksCount ?: 0L) >= 1L)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Rewards & Leaderboard", style = MaterialTheme.typography.headlineMedium)
        }

        // Level Hero Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Level $level Scholar", style = MaterialTheme.typography.headlineMedium)
                            Text("$xp Total XP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberStreak.copy(alpha = 0.2f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = AmberStreak)
                                Spacer(Modifier.width(6.dp))
                                Text("${streak}d Streak", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(99.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${250 - (xp % 250)} XP needed for Level ${level + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Daily Challenges
        item {
            Text("Daily Challenges", style = MaterialTheme.typography.titleLarge)
        }
        items(challenges.size) { idx ->
            val (key, title, unlocked) = challenges[idx]
            val claimed = key in (profile?.claimedChallenges ?: emptyList())
            val reward = when (idx) {
                0 -> 40L
                1 -> 30L
                2 -> 50L
                else -> 35L
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = if (unlocked) AmberStreak else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                    }
                    Button(
                        onClick = { viewModel.claimChallenge(key, reward) },
                        enabled = unlocked && !claimed,
                        modifier = Modifier.testTag("claim_challenge_$idx")
                    ) {
                        Text(if (claimed) "Claimed" else if (unlocked) "Claim" else "Locked")
                    }
                }
            }
        }

        // Achievement Badges
        item {
            Text("Achievement Badges", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                badges.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (name, desc, earned) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (earned) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                tonalElevation = if (earned) 2.dp else 0.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Icon(
                                        Icons.Default.MilitaryTech,
                                        contentDescription = null,
                                        tint = if (earned) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        desc,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Study Leaderboard
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = AmberStreak)
                Spacer(Modifier.width(8.dp))
                Text("StudyVerse Leaderboard", style = MaterialTheme.typography.titleLarge)
            }
        }
        if (leaderboard.isEmpty()) {
            item {
                Text(
                    "Leaderboard updates automatically as you earn XP.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(leaderboard, key = { _, e -> e.id }) { index, entry ->
                val isMe = entry.userId == currentUserId
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isMe) "${entry.displayName} (You)" else entry.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Lvl ${entry.level} • ${entry.currentStreak}d streak • ${entry.totalStudyMinutes}m focus",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "${entry.xp} XP",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

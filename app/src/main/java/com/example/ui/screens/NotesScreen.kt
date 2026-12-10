package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.PdfAndFileUtils
import com.example.data.model.SmartNote
import com.example.data.model.Subject
import com.example.data.model.UiState
import com.example.ui.viewmodel.StudyViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NotesScreen(
    notesState: UiState<List<SmartNote>>,
    subjectsState: UiState<List<Subject>>,
    viewModel: StudyViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val notes = (notesState as? UiState.Success)?.data.orEmpty()
    val subjects = (subjectsState as? UiState.Success)?.data.orEmpty()
    val subjectNames = remember(subjects, notes) {
        (listOf("All") + subjects.map { it.name } + notes.map { it.subjectName } + listOf("General"))
            .distinct()
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedSubjectFilter by remember { mutableStateOf("All") }
    var editingNote by remember { mutableStateOf<SmartNote?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    if (isCreatingNew || editingNote != null) {
        NoteEditorScreen(
            initialNote = editingNote,
            availableSubjects = subjectNames.filter { it != "All" },
            onSave = { id, title, content, subject, pinned, tags, onSaved ->
                viewModel.saveNote(id, title, content, subject, pinned, tags, onSaved)
            },
            onExportPdf = { note ->
                scope.launch {
                    val res = PdfAndFileUtils.exportNoteToPdfAndShare(context, note)
                    res.onSuccess { file ->
                        PdfAndFileUtils.shareOrOpenFile(context, file, "application/pdf", actionSend = true)
                    }.onFailure { err ->
                        viewModel.showMessage(err.localizedMessage ?: "PDF export failed")
                    }
                }
            },
            onBack = {
                isCreatingNew = false
                editingNote = null
            }
        )
        return
    }

    val filteredNotes = remember(notes, searchQuery, selectedSubjectFilter) {
        notes.filter { note ->
            val matchesSubject = selectedSubjectFilter == "All" ||
                note.subjectName.equals(selectedSubjectFilter, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesSearch = q.isBlank() ||
                note.title.contains(q, ignoreCase = true) ||
                note.content.contains(q, ignoreCase = true) ||
                note.tags.any { it.contains(q, ignoreCase = true) }
            matchesSubject && matchesSearch
        }.sortedWith(
            compareByDescending<SmartNote> { it.pinned }
                .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isCreatingNew = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("create_note_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create smart note")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Smart Notes",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search notes, subjects, or tags...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("notes_search_input")
            )
            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjectNames) { subject ->
                    FilterChip(
                        selected = subject == selectedSubjectFilter,
                        onClick = { selectedSubjectFilter = subject },
                        label = { Text(subject) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (notesState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = notesState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    if (filteredNotes.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No notes found",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Tap + to create a smart note with auto-save and PDF export.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredNotes, key = { it.id }) { note ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingNote = note }
                                        .testTag("note_card_${note.id}")
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(99.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = note.subjectName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = { viewModel.togglePinNote(note.id, !note.pinned) }
                                                ) {
                                                    Icon(
                                                        imageVector = if (note.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                        contentDescription = if (note.pinned) "Unpin note" else "Pin note",
                                                        tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            PdfAndFileUtils.exportNoteToPdfAndShare(context, note)
                                                                .onSuccess { file ->
                                                                    PdfAndFileUtils.shareOrOpenFile(
                                                                        context,
                                                                        file,
                                                                        "application/pdf",
                                                                        actionSend = true
                                                                    )
                                                                }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PictureAsPdf,
                                                        contentDescription = "Export note as PDF"
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.deleteNote(note.id) }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "Delete note",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = note.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = note.content.ifBlank { "Tap to start writing..." },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (note.tags.isNotEmpty()) {
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                note.tags.take(4).forEach { tag ->
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.surfaceVariant
                                                    ) {
                                                        Text(
                                                            text = "#$tag",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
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
            }
        }
    }
}

@Composable
private fun NoteEditorScreen(
    initialNote: SmartNote?,
    availableSubjects: List<String>,
    onSave: (String?, String, String, String, Boolean, List<String>, (String) -> Unit) -> Unit,
    onExportPdf: (SmartNote) -> Unit,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }

    var activeNoteId by remember { mutableStateOf(initialNote?.id) }
    var title by remember { mutableStateOf(initialNote?.title ?: "") }
    var content by remember { mutableStateOf(initialNote?.content ?: "") }
    var subject by remember { mutableStateOf(initialNote?.subjectName ?: availableSubjects.firstOrNull() ?: "General") }
    var pinned by remember { mutableStateOf(initialNote?.pinned ?: false) }
    var tagsText by remember { mutableStateOf(initialNote?.tags?.joinToString(", ") ?: "") }
    var autoSaveStatus by remember { mutableStateOf(if (initialNote == null) "Draft" else "Saved") }

    // Auto-save when editing an existing note
    LaunchedEffect(activeNoteId, title, content, subject, pinned, tagsText) {
        if (activeNoteId != null && title.isNotBlank()) {
            autoSaveStatus = "Saving..."
            delay(1500L)
            val parsedTags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
            onSave(activeNoteId, title, content, subject, pinned, parsedTags) { savedId ->
                activeNoteId = savedId
                autoSaveStatus = "Auto-saved"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("note_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to notes")
                }
                Column {
                    Text(
                        text = if (activeNoteId == null) "New Smart Note" else "Edit Note",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = autoSaveStatus,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row {
                IconButton(onClick = { pinned = !pinned }) {
                    Icon(
                        imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = "Pin note"
                    )
                }
                IconButton(
                    onClick = {
                        val parsedTags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        onExportPdf(
                            SmartNote(
                                id = activeNoteId ?: "",
                                title = title.ifBlank { "Untitled Note" },
                                content = content,
                                subjectName = subject,
                                pinned = pinned,
                                tags = parsedTags
                            )
                        )
                    },
                    modifier = Modifier.testTag("export_note_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Export as PDF")
                }
                Button(
                    onClick = {
                        val parsedTags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        onSave(activeNoteId, title, content, subject, pinned, parsedTags) { savedId ->
                            activeNoteId = savedId
                            autoSaveStatus = "Saved"
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("save_note_button")
                ) {
                    Text("Save")
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(availableSubjects) { sub ->
                FilterChip(
                    selected = sub == subject,
                    onClick = { subject = sub },
                    label = { Text(sub) }
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Note Title") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("note_title_input")
        )

        OutlinedTextField(
            value = tagsText,
            onValueChange = { tagsText = it },
            label = { Text("Tags (comma separated)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("note_tags_input")
        )

        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Study Notes Content") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("note_content_input")
        )
    }
}

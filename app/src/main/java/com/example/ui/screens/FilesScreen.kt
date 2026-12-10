package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PdfAndFileUtils
import com.example.data.model.StudyDocument
import com.example.data.model.Subject
import com.example.data.model.UiState
import com.example.ui.viewmodel.AiAndQuizViewModel
import com.example.ui.viewmodel.AiResponseState
import com.example.ui.viewmodel.StudyViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FilesScreen(
    documentsState: UiState<List<StudyDocument>>,
    subjectsState: UiState<List<Subject>>,
    studyViewModel: StudyViewModel,
    aiQuizViewModel: AiAndQuizViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val docs = (documentsState as? UiState.Success)?.data.orEmpty()
    val subjects = (subjectsState as? UiState.Success)?.data.orEmpty()
    val subjectNames = remember(subjects, docs) {
        (listOf("All") + subjects.map { it.name } + docs.map { it.subjectName } + listOf("General"))
            .distinct()
    }
    val docAiState by aiQuizViewModel.docAiState.collectAsStateWithLifecycle()

    var selectedSubjectFilter by remember { mutableStateOf("All") }
    var pendingPickedUri by remember { mutableStateOf<Uri?>(null) }
    var uploadTitle by remember { mutableStateOf("") }
    var uploadSubject by remember { mutableStateOf("General") }
    var analyzingDoc by remember { mutableStateOf<StudyDocument?>(null) }
    var docQuestion by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingPickedUri = uri
            uploadTitle = ""
            uploadSubject = subjects.firstOrNull()?.name ?: "General"
        }
    }

    val filteredDocs = remember(docs, selectedSubjectFilter) {
        if (selectedSubjectFilter == "All") docs
        else docs.filter { it.subjectName.equals(selectedSubjectFilter, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Study Files & PDFs", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Upload PDFs, view docs & ask Gemini AI",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        filePickerLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("upload_file_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload")
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjectNames) { s ->
                    FilterChip(
                        selected = selectedSubjectFilter == s,
                        onClick = { selectedSubjectFilter = s },
                        label = { Text(s) }
                    )
                }
            }
        }

        if (filteredDocs.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("No documents uploaded yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Upload PDFs, lecture notes, or study sheets to organize by subject and summarize with AI.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredDocs, key = { it.id }) { doc ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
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
                                    text = doc.subjectName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "${(doc.sizeBytes / 1024L).coerceAtLeast(1)} KB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = doc.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = doc.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!doc.aiSummary.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = doc.aiSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    analyzingDoc = doc
                                    docQuestion = ""
                                    aiQuizViewModel.clearDocAiState()
                                    aiQuizViewModel.analyzeDocument(doc, null)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Summarize")
                            }
                            IconButton(
                                onClick = {
                                    val file = File(doc.localPath)
                                    if (file.exists()) {
                                        PdfAndFileUtils.shareOrOpenFile(context, file, doc.mimeType, actionSend = false)
                                    } else {
                                        studyViewModel.showMessage("Local file unavailable on this device.")
                                    }
                                }
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = "View document")
                            }
                            IconButton(
                                onClick = {
                                    val file = File(doc.localPath)
                                    if (file.exists()) {
                                        PdfAndFileUtils.shareOrOpenFile(context, file, doc.mimeType, actionSend = true)
                                    } else {
                                        studyViewModel.showMessage("Local file unavailable on this device.")
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Export or share document")
                            }
                            IconButton(
                                onClick = { studyViewModel.deleteDocument(doc.id) }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete document", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    // Upload confirmation dialog
    if (pendingPickedUri != null) {
        val availableSubjects = subjectNames.filter { it != "All" }
        AlertDialog(
            onDismissRequest = { pendingPickedUri = null },
            title = { Text("Save Study Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uploadTitle,
                        onValueChange = { uploadTitle = it },
                        label = { Text("Document Title (optional)") },
                        singleLine = true
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableSubjects) { s ->
                            FilterChip(selected = uploadSubject == s, onClick = { uploadSubject = s }, label = { Text(s) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val uri = pendingPickedUri!!
                    pendingPickedUri = null
                    scope.launch {
                        PdfAndFileUtils.copyPickedUriToAppStorage(context, uri)
                            .onSuccess { info ->
                                studyViewModel.saveDocument(
                                    title = uploadTitle.ifBlank { info.fileName },
                                    subjectName = uploadSubject,
                                    fileName = info.fileName,
                                    mimeType = info.mimeType,
                                    sizeBytes = info.sizeBytes,
                                    localPath = info.localPath
                                )
                            }
                            .onFailure {
                                studyViewModel.showMessage(it.localizedMessage ?: "Failed to read file")
                            }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pendingPickedUri = null }) { Text("Cancel") } }
        )
    }

    // AI Document Q&A / Summary Modal
    if (analyzingDoc != null) {
        val activeDoc = analyzingDoc!!
        AlertDialog(
            onDismissRequest = { analyzingDoc = null },
            title = { Text("AI Insights: ${activeDoc.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = docQuestion,
                        onValueChange = { docQuestion = it },
                        label = { Text("Ask a question about this document") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            if (docQuestion.isNotBlank()) {
                                aiQuizViewModel.analyzeDocument(activeDoc, docQuestion)
                            }
                        },
                        enabled = docQuestion.isNotBlank() && docAiState !is AiResponseState.Loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Ask Gemini About File")
                    }

                    when (val st = docAiState) {
                        is AiResponseState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Reading document with Gemini...")
                            }
                        }
                        is AiResponseState.Streaming -> Text(st.partialText, style = MaterialTheme.typography.bodyMedium)
                        is AiResponseState.Success -> Text(st.text, style = MaterialTheme.typography.bodyMedium)
                        is AiResponseState.Error -> Text(st.message, color = MaterialTheme.colorScheme.error)
                        else -> {}
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { analyzingDoc = null }) { Text("Close") }
            }
        )
    }
}

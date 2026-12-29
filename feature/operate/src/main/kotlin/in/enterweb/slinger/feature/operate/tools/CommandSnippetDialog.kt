package `in`.enterweb.slinger.feature.operate.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.local.CommandSnippetEntity
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun CommandSnippetDialog(
    onDismiss: () -> Unit,
    onInjectSnippet: (String) -> Unit = {},
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current
    val clipboardManager = LocalClipboardManager.current

    var selectedCategory by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSnippet by remember { mutableStateOf<CommandSnippetEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val categories = listOf("ALL", "CISCO", "FORTIGATE", "LINUX", "WINDOWS", "SQL", "REDIS")

    val filteredSnippets = remember(uiState.commandSnippets, selectedCategory, searchQuery) {
        uiState.commandSnippets.filter { s ->
            val matchesCategory = selectedCategory == "ALL" || s.category.equals(selectedCategory, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                s.title.contains(searchQuery, ignoreCase = true) ||
                s.commandTemplate.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(12.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "GAP-02: SNIPPET & MACRO LIBRARY",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "1-tap parameterized diagnostic injections",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }

                IconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add snippet", tint = colors.accentEmerald)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search macros...", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.borderHairline
                )
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Category Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 9.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.surfaceGlass,
                            selectedLabelColor = colors.accentCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Snippet List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredSnippets, key = { it.id }) { snippet ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                            .border(1.dp, colors.borderHairline.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { selectedSnippet = snippet }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snippet.title,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = snippet.commandTemplate,
                                color = colors.accentCyan,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(snippet.commandTemplate))
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                            }
                            IconButton(
                                onClick = { viewModel.deleteCommandSnippet(snippet.id) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.accentRed, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = colors.textSecondary)
                }
            }
        }
    }

    // Variable Prompt Dialog
    selectedSnippet?.let { snippet ->
        VariablePromptDialog(
            snippet = snippet,
            onDismiss = { selectedSnippet = null },
            onInject = { rendered ->
                onInjectSnippet(rendered)
                selectedSnippet = null
                onDismiss()
            },
            colors = colors
        )
    }

    if (showAddDialog) {
        AddSnippetDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, cat, template, desc ->
                viewModel.saveCommandSnippet(title = title, category = cat, template = template, desc = desc)
                showAddDialog = false
            },
            colors = colors
        )
    }
}

@Composable
private fun VariablePromptDialog(
    snippet: CommandSnippetEntity,
    onDismiss: () -> Unit,
    onInject: (String) -> Unit,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    val variableNames = remember(snippet.commandTemplate) {
        Regex("""\{\{([a-zA-Z0-9_\-]+)\}\}""").findAll(snippet.commandTemplate).map { it.groupValues[1] }.distinct().toList()
    }
    val varValues = remember { mutableStateOf(variableNames.associateWith { "" }.toMutableMap()) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(12.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "INJECT: ${snippet.title}",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = snippet.commandTemplate,
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (variableNames.isEmpty()) {
                Text(
                    text = "No parameters required. Ready to inject directly into active session.",
                    color = colors.accentEmerald,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                variableNames.forEach { v ->
                    OutlinedTextField(
                        value = varValues.value[v] ?: "",
                        onValueChange = { newVal ->
                            val map = varValues.value.toMutableMap()
                            map[v] = newVal
                            varValues.value = map
                        },
                        label = { Text("Parameter: {{$v}}", fontSize = 10.sp) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        singleLine = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        var rendered = snippet.commandTemplate
                        varValues.value.forEach { (k, v) ->
                            rendered = rendered.replace("{{$k}}", v)
                        }
                        onInject(rendered)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Inject Command", fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun AddSnippetDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, category: String, template: String, desc: String) -> Unit,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("CISCO") }
    var template by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(12.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "ADD CUSTOM SNIPPET",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = category,
                onValueChange = { category = it.uppercase() },
                label = { Text("Category (CISCO, LINUX, SQL, etc.)", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = template,
                onValueChange = { template = it },
                label = { Text("Command Template (use {{variable}})", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description (optional)", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        if (title.isNotBlank() && template.isNotBlank()) {
                            onSave(title.trim(), category.trim(), template.trim(), desc.trim())
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                ) {
                    Text("Save Snippet", fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

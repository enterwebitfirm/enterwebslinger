package `in`.enterweb.slinger.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.EntityClipboardParser

data class OmniSearchResult(
    val title: String,
    val category: String,
    val route: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniPalette(
    searchEngine: OmniSearchEngine,
    onResultSelected: (OmniSearchResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    var query by remember { mutableStateOf("") }
    var savedProfiles by remember { mutableStateOf<List<HostProfileEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
        savedProfiles = searchEngine.getSavedProfiles()
    }

    val clipboardManager = LocalClipboardManager.current
    val clipboardText = remember { clipboardManager.getText()?.text ?: "" }
    val clipboardEntities = remember(clipboardText) {
        EntityClipboardParser.parseText(clipboardText)
    }

    val results = remember(query, savedProfiles, clipboardEntities) {
        if (query.isBlank() && clipboardEntities.isNotEmpty()) {
            val clipboardActions = mutableListOf<OmniSearchResult>()
            clipboardEntities.forEach { entity ->
                clipboardActions.add(
                    OmniSearchResult("Quick Action: Target ${entity.rawValue}", "FROM CLIPBOARD", "probe_ping_mtr")
                )
            }
            clipboardActions + searchEngine.search("", savedProfiles)
        } else {
            searchEngine.search(query, savedProfiles)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = colors.accentCyan)
                Text(
                    text = "OMNIPALETTE COMMAND CENTER [Ctrl+K]",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search tools, /slash commands, CIDRs, IPs, profiles...") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (clipboardEntities.isNotEmpty() && query.isBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text(
                        text = "Clipboard detected: ${clipboardEntities.first().rawValue}",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn {
                items(results) { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .clickable {
                                onResultSelected(item)
                                onDismiss()
                            }
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = item.category,
                                    color = colors.accentCyan,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                text = "LAUNCH",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

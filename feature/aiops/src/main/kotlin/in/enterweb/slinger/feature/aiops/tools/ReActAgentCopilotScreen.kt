package `in`.enterweb.slinger.feature.aiops.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.feature.aiops.AiOpsViewModel

@Composable
fun ReActAgentCopilotScreen(
    onNavigateToTranslator: ((String) -> Unit)? = null,
    onNavigateToLogs: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: AiOpsViewModel = hiltViewModel()
) {
    // Primary Gemini-style Autonomous Multi-Tool ReAct Copilot Screen
    AioPsChatScreen(
        onNavigateToTranslator = onNavigateToTranslator,
        onNavigateToLogs = onNavigateToLogs,
        modifier = modifier,
        viewModel = viewModel
    )
}

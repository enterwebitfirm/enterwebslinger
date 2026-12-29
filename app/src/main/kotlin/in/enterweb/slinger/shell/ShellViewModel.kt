package `in`.enterweb.slinger.shell

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.assets.OfflineAssetManager
import `in`.enterweb.slinger.core.data.backup.SlingerBackupManager
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.data.runbook.RunbookExecutor
import `in`.enterweb.slinger.core.data.runbook.RunbookReport
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.designsystem.theme.GlassBlurIntensity
import `in`.enterweb.slinger.core.designsystem.theme.ThemeMode
import `in`.enterweb.slinger.core.designsystem.theme.ThemePreferencesManager
import `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository
import `in`.enterweb.slinger.core.network.routing.NetworkBindingProvider
import `in`.enterweb.slinger.core.sessions.model.EntityContextManager
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShellViewModel @Inject constructor(
    val activeSessionRegistry: ActiveSessionRegistry,
    val entityContextManager: EntityContextManager,
    val omniSearchEngine: OmniSearchEngine,
    val runbookExecutor: RunbookExecutor,
    private val safReportExporter: SafReportExporter,
    val themePreferencesManager: ThemePreferencesManager,
    val authSessionManager: `in`.enterweb.slinger.core.security.AuthSessionManager,
    val workspaceManager: WorkspaceManager,
    val permissionReadinessRepository: PermissionReadinessRepository,
    val slingerBackupManager: SlingerBackupManager,
    val offlineAssetManager: OfflineAssetManager,
    val networkBindingProvider: NetworkBindingProvider,
    val auditLogRepository: `in`.enterweb.slinger.core.data.repository.AuditLogRepository,
    val zeroTrustOverlayEngine: `in`.enterweb.slinger.feature.defend.engine.ZeroTrustOverlayEngine,
    val incidentCaseRepository: `in`.enterweb.slinger.core.data.repository.IncidentCaseRepository,
    val writeGateController: `in`.enterweb.slinger.core.security.WriteGateControllerImpl
) : ViewModel() {

    suspend fun changeMasterPassphrase(currentPassphrase: CharArray, newPassphrase: CharArray): Boolean {
        return authSessionManager.changeMasterPassphrase(currentPassphrase, newPassphrase)
    }

    fun closeSession(sessionId: String) {
        activeSessionRegistry.killSession(sessionId)
    }

    fun selectEntity(entity: NetworkEntity?) {
        entityContextManager.selectEntity(entity)
    }

    fun clearBreadcrumbs() {
        entityContextManager.clearBreadcrumbs()
    }

    fun toggleQuickTheme() {
        themePreferencesManager.toggleQuickTheme()
    }

    fun setThemeMode(mode: ThemeMode) {
        themePreferencesManager.setThemeMode(mode)
    }

    fun setBlurIntensity(intensity: GlassBlurIntensity) {
        themePreferencesManager.setBlurIntensity(intensity)
    }

    fun exportRunbookReport(destinationUri: Uri, format: ExportFormat, report: RunbookReport) {
        viewModelScope.launch {
            try {
                val content = buildString {
                    appendLine("Runbook: ${report.runbookTitle}")
                    appendLine("Overall Status: ${report.overallStatus}")
                    appendLine("Duration: ${report.durationMs}ms")
                    appendLine("Executed Steps (${report.stepResults.size}):")
                    report.stepResults.forEach { step ->
                        appendLine("  [Step ${step.stepIndex}] ${step.toolName}: ${step.status} - ${step.outputSummary} (${step.latencyMs ?: 0}ms)")
                    }
                }
                safReportExporter.exportReport(
                    destinationUri = destinationUri,
                    format = format,
                    title = report.runbookTitle,
                    content = content,
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    e, protocol = "EXPORT", operation = "exportRunbookReport"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("SYSTEM", "ShellViewModel", mapped)
            }
        }
    }
}

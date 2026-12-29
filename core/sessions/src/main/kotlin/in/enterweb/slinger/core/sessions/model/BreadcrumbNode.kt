@file:OptIn(kotlinx.serialization.InternalSerializationApi::class)

package `in`.enterweb.slinger.core.sessions.model

import kotlinx.serialization.Serializable

@Serializable
data class BreadcrumbNode(
    val id: String,
    val timestampEpochMs: Long,
    val toolName: String,
    val entity: NetworkEntity,
    val summary: String
)

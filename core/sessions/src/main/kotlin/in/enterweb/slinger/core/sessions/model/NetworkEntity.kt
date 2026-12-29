@file:OptIn(kotlinx.serialization.InternalSerializationApi::class)

package `in`.enterweb.slinger.core.sessions.model

import kotlinx.serialization.Serializable

@Serializable
sealed interface NetworkEntity {
    val rawValue: String

    @Serializable
    data class Ipv4(override val rawValue: String) : NetworkEntity

    @Serializable
    data class Ipv6(override val rawValue: String) : NetworkEntity

    @Serializable
    data class Cidr(override val rawValue: String) : NetworkEntity

    @Serializable
    data class MacAddress(override val rawValue: String, val vendor: String? = null) : NetworkEntity

    @Serializable
    data class Domain(override val rawValue: String) : NetworkEntity

    @Serializable
    data class Asn(override val rawValue: String) : NetworkEntity

    @Serializable
    data class AdObject(override val rawValue: String, val dn: String) : NetworkEntity

    @Serializable
    data class PcapArtifact(override val rawValue: String, val packetCount: Long) : NetworkEntity
}

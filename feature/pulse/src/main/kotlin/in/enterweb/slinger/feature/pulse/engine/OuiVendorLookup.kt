package `in`.enterweb.slinger.feature.pulse.engine

import `in`.enterweb.slinger.core.data.repository.MacVendorInfo
import `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OuiVendorLookup @Inject constructor(
    private val ouiDatabaseRepository: OuiDatabaseRepository
) {
    constructor() : this(OuiDatabaseRepository())

    fun resolveVendor(macAddress: String?): String? {
        return ouiDatabaseRepository.resolveVendor(macAddress)
    }

    fun decodeMac(rawMac: String): MacVendorInfo {
        return ouiDatabaseRepository.decodeMac(rawMac)
    }

    suspend fun decodeMacAsync(rawMac: String, allowOnlineFallback: Boolean = false): MacVendorInfo {
        return ouiDatabaseRepository.decodeMacAsync(rawMac, allowOnlineFallback)
    }
}

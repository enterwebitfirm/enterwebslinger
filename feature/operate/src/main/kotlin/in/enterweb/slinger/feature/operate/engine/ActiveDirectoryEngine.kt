package `in`.enterweb.slinger.feature.operate.engine

import com.unboundid.asn1.ASN1OctetString
import com.unboundid.ldap.sdk.Filter
import com.unboundid.ldap.sdk.LDAPConnection
import com.unboundid.ldap.sdk.Modification
import com.unboundid.ldap.sdk.ModificationType
import com.unboundid.ldap.sdk.ModifyRequest
import com.unboundid.ldap.sdk.SearchRequest
import com.unboundid.ldap.sdk.SearchResult
import com.unboundid.ldap.sdk.SearchScope
import com.unboundid.ldap.sdk.controls.SimplePagedResultsControl
import com.unboundid.ldap.sdk.extensions.StartTLSExtendedRequest
import com.unboundid.util.ssl.SSLUtil
import `in`.enterweb.slinger.core.data.local.PinnedCertificateDao
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.tls.PinnedCertTrustManager
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AdObjectCategory {
    USER,
    GROUP,
    COMPUTER,
    ORGANIZATIONAL_UNIT,
    UNKNOWN
}

object AdUserAccountControlFlags {
    const val SCRIPT = 0x0001
    const val ACCOUNTDISABLE = 0x0002
    const val HOMEDIR_REQUIRED = 0x0008
    const val LOCKOUT = 0x0010
    const val PASSWD_NOTREQD = 0x0020
    const val PASSWD_CANT_CHANGE = 0x0040
    const val ENCRYPTED_TEXT_PWD_ALLOWED = 0x0080
    const val TEMP_DUPLICATE_ACCOUNT = 0x0100
    const val NORMAL_ACCOUNT = 0x0200
    const val INTERDOMAIN_TRUST_ACCOUNT = 0x0800
    const val WORKSTATION_TRUST_ACCOUNT = 0x1000
    const val SERVER_TRUST_ACCOUNT = 0x2000
    const val DONT_EXPIRE_PASSWORD = 0x10000
    const val MNS_LOGON_ACCOUNT = 0x20000
    const val SMARTCARD_REQUIRED = 0x40000
    const val TRUSTED_FOR_DELEGATION = 0x80000
    const val NOT_DELEGATED = 0x100000
    const val USE_DES_KEY_ONLY = 0x200000
    const val DONT_REQ_PREAUTH = 0x400000
    const val PASSWORD_EXPIRED = 0x800000
    const val TRUSTED_TO_AUTH_FOR_DELEGATION = 0x1000000

    fun decodeFlags(uac: Int): List<String> {
        val flags = mutableListOf<String>()
        if ((uac and ACCOUNTDISABLE) != 0) flags.add("ACCOUNTDISABLE")
        if ((uac and LOCKOUT) != 0) flags.add("LOCKOUT")
        if ((uac and PASSWORD_EXPIRED) != 0) flags.add("PASSWORD_EXPIRED")
        if ((uac and DONT_EXPIRE_PASSWORD) != 0) flags.add("DONT_EXPIRE_PASSWORD")
        if ((uac and NORMAL_ACCOUNT) != 0) flags.add("NORMAL_ACCOUNT")
        if ((uac and WORKSTATION_TRUST_ACCOUNT) != 0) flags.add("WORKSTATION_TRUST_ACCOUNT")
        if ((uac and SERVER_TRUST_ACCOUNT) != 0) flags.add("SERVER_TRUST_ACCOUNT")
        if ((uac and PASSWD_NOTREQD) != 0) flags.add("PASSWD_NOTREQD")
        if ((uac and SMARTCARD_REQUIRED) != 0) flags.add("SMARTCARD_REQUIRED")
        if ((uac and TRUSTED_FOR_DELEGATION) != 0) flags.add("TRUSTED_FOR_DELEGATION")
        if ((uac and DONT_REQ_PREAUTH) != 0) flags.add("DONT_REQ_PREAUTH")
        return flags
    }
}

data class AdOuNode(
    val name: String,
    val distinguishedName: String,
    val description: String? = null
)

data class AdUserObject(
    val samAccountName: String,
    val userPrincipalName: String,
    val displayName: String,
    val mail: String?,
    val isLockedOut: Boolean,
    val isEnabled: Boolean,
    val memberOf: List<String>,
    val lapsPassword: String? = null,
    val bitLockerKey: String? = null,
    val uacFlags: List<String> = emptyList()
)

data class AdDirectoryObject(
    val distinguishedName: String,
    val name: String,
    val category: AdObjectCategory,
    val displayName: String? = null,
    val mail: String? = null,
    val userAccountControl: Int = 512,
    val uacFlags: List<String> = emptyList(),
    val isEnabled: Boolean = true,
    val isLocked: Boolean = false,
    val memberOf: List<String> = emptyList(),
    val lapsPassword: String? = null,
    val bitLockerKey: String? = null,
    val operatingSystem: String? = null,
    val attributes: Map<String, String> = emptyMap()
)

data class AdFsmoRoles(
    val schemaMaster: String,
    val domainNamingMaster: String,
    val pdcEmulator: String,
    val ridMaster: String,
    val infrastructureMaster: String
)

data class AdDomainInfo(
    val defaultNamingContext: String,
    val configurationNamingContext: String,
    val schemaNamingContext: String,
    val domainFunctionalLevel: String,
    val forestFunctionalLevel: String,
    val dcServerName: String,
    val fsmoRoles: AdFsmoRoles
)

data class AdPagedSearchResult(
    val objects: List<AdDirectoryObject>,
    val nextCookie: ASN1OctetString? = null,
    val totalEstimatedCount: Int = 0
)

@Singleton
class ActiveDirectoryEngine @Inject constructor(
    private val writeGateController: WriteGateController,
    private val auditLogRepository: AuditLogRepository,
    private val pinnedCertificateDao: PinnedCertificateDao? = null
) {

    /**
     * Connects to Active Directory Domain Services over LDAPS (636), LDAP+StartTLS (389),
     * or Global Catalog (3268 / 3269).
     */
    suspend fun createLdapConnection(
        host: String,
        port: Int = 636,
        bindDn: String,
        bindPass: String,
        useSsl: Boolean = (port == 636 || port == 3269),
        useStartTls: Boolean = (port == 389 && !useSsl)
    ): LDAPConnection = withContext(Dispatchers.IO) {
        val trustManager = PinnedCertTrustManager("$host:$port", pinnedCertificateDao)
        val sslUtil = SSLUtil(trustManager)

        val connection = if (useSsl) {
            LDAPConnection(sslUtil.createSSLSocketFactory())
        } else {
            LDAPConnection()
        }

        connection.connect(host, port)

        if (useStartTls) {
            val startTlsRequest = StartTLSExtendedRequest(sslUtil.createSSLContext())
            connection.processExtendedOperation(startTlsRequest)
        }

        connection.bind(bindDn, bindPass)

        auditLogRepository.recordEvent(
            category = "ACTIVE_DIRECTORY",
            target = "$host:$port",
            actionSummary = "LDAP Bind ($bindDn)",
            diffOrPayload = "SSL: $useSsl, StartTLS: $useStartTls, Port: $port",
            outcome = "SUCCESS"
        )

        connection
    }

    /**
     * Discovers RootDSE and Forest/Domain Functional Levels and FSMO Role Holders.
     */
    suspend fun discoverDomainInfo(connection: LDAPConnection): AdDomainInfo = withContext(Dispatchers.IO) {
        val rootDse = connection.getRootDSE()
            ?: throw IllegalStateException("Failed to query RootDSE from Active Directory Domain Controller")

        val defaultDn = rootDse.getAttributeValue("defaultNamingContext") ?: ""
        val configDn = rootDse.getAttributeValue("configurationNamingContext") ?: ""
        val schemaDn = rootDse.getAttributeValue("schemaNamingContext") ?: ""
        val dcName = rootDse.getAttributeValue("dsServiceName") ?: "DomainController"

        val domainFunc = decodeFunctionalLevel(rootDse.getAttributeValueAsInteger("domainFunctionality") ?: 0)
        val forestFunc = decodeFunctionalLevel(rootDse.getAttributeValueAsInteger("forestFunctionality") ?: 0)

        val roles = queryFsmoRoles(connection)

        AdDomainInfo(
            defaultNamingContext = defaultDn,
            configurationNamingContext = configDn,
            schemaNamingContext = schemaDn,
            domainFunctionalLevel = domainFunc,
            forestFunctionalLevel = forestFunc,
            dcServerName = dcName,
            fsmoRoles = roles
        )
    }

    private fun decodeFunctionalLevel(level: Int): String {
        return when (level) {
            0 -> "Windows 2000"
            1 -> "Windows Server 2003 Interim"
            2 -> "Windows Server 2003"
            3 -> "Windows Server 2008"
            4 -> "Windows Server 2008 R2"
            5 -> "Windows Server 2012"
            6 -> "Windows Server 2012 R2"
            7 -> "Windows Server 2016 / 2019 / 2022 / 2025"
            else -> "Functional Level $level"
        }
    }

    /**
     * Discovers all 5 FSMO role holders across Schema, Domain Naming, PDC, RID, and Infrastructure.
     */
    suspend fun queryFsmoRoles(connection: LDAPConnection): AdFsmoRoles = withContext(Dispatchers.IO) {
        val rootDse = connection.getRootDSE()
        val schemaDn = rootDse?.getAttributeValue("schemaNamingContext") ?: ""
        val configDn = rootDse?.getAttributeValue("configurationNamingContext") ?: ""
        val defaultDn = rootDse?.getAttributeValue("defaultNamingContext") ?: ""

        val schemaMaster = if (schemaDn.isNotEmpty()) {
            connection.getEntry(schemaDn, "fSMORoleOwner")?.getAttributeValue("fSMORoleOwner") ?: "unknown"
        } else "unknown"

        val domainNamingMaster = if (configDn.isNotEmpty()) {
            connection.getEntry("CN=Partitions,$configDn", "fSMORoleOwner")?.getAttributeValue("fSMORoleOwner") ?: "unknown"
        } else "unknown"

        val pdc = if (defaultDn.isNotEmpty()) {
            connection.getEntry(defaultDn, "fSMORoleOwner")?.getAttributeValue("fSMORoleOwner") ?: "unknown"
        } else "unknown"

        val rid = if (defaultDn.isNotEmpty()) {
            connection.getEntry("CN=RID Manager$,CN=System,$defaultDn", "fSMORoleOwner")?.getAttributeValue("fSMORoleOwner") ?: pdc
        } else "unknown"

        val infra = if (defaultDn.isNotEmpty()) {
            connection.getEntry("CN=Infrastructure,$defaultDn", "fSMORoleOwner")?.getAttributeValue("fSMORoleOwner") ?: pdc
        } else "unknown"

        AdFsmoRoles(
            schemaMaster = schemaMaster,
            domainNamingMaster = domainNamingMaster,
            pdcEmulator = pdc,
            ridMaster = rid,
            infrastructureMaster = infra
        )
    }

    /**
     * Browses Organizational Units (OUs) under a given base DN.
     */
    suspend fun browseOUs(
        connection: LDAPConnection,
        baseDn: String
    ): List<AdOuNode> = withContext(Dispatchers.IO) {
        val searchRequest = SearchRequest(
            baseDn,
            SearchScope.SUB,
            Filter.createEqualityFilter("objectClass", "organizationalUnit"),
            "name", "distinguishedName", "description"
        )
        val result: SearchResult = connection.search(searchRequest)
        result.searchEntries.map { entry ->
            AdOuNode(
                name = entry.getAttributeValue("name") ?: entry.dn,
                distinguishedName = entry.dn,
                description = entry.getAttributeValue("description")
            )
        }
    }

    /**
     * Real paginated LDAP search using SimplePagedResultsControl for Users, Groups, or Computers.
     */
    suspend fun searchObjectsPaged(
        connection: LDAPConnection,
        baseDn: String,
        category: AdObjectCategory = AdObjectCategory.USER,
        query: String = "*",
        pageSize: Int = 50,
        cookie: ASN1OctetString? = null
    ): AdPagedSearchResult = withContext(Dispatchers.IO) {
        val categoryFilter = when (category) {
            AdObjectCategory.USER -> Filter.createEqualityFilter("objectCategory", "person")
            AdObjectCategory.GROUP -> Filter.createEqualityFilter("objectCategory", "group")
            AdObjectCategory.COMPUTER -> Filter.createEqualityFilter("objectCategory", "computer")
            AdObjectCategory.ORGANIZATIONAL_UNIT -> Filter.createEqualityFilter("objectClass", "organizationalUnit")
            AdObjectCategory.UNKNOWN -> Filter.createPresenceFilter("objectClass")
        }

        val nameFilter = if (query == "*" || query.isBlank()) {
            null
        } else {
            Filter.createORFilter(
                Filter.createSubstringFilter("sAMAccountName", null, arrayOf(query), null),
                Filter.createSubstringFilter("displayName", null, arrayOf(query), null),
                Filter.createSubstringFilter("cn", null, arrayOf(query), null)
            )
        }

        val combinedFilter = if (nameFilter != null) {
            Filter.createANDFilter(categoryFilter, nameFilter)
        } else {
            categoryFilter
        }

        val searchRequest = SearchRequest(
            baseDn,
            SearchScope.SUB,
            combinedFilter,
            "sAMAccountName", "userPrincipalName", "displayName", "mail",
            "lockoutTime", "userAccountControl", "memberOf", "operatingSystem",
            "ms-Mcs-AdmPwd", "msLAPS-Password", "msFVE-RecoveryPassword", "description"
        )

        val pagedControl = if (cookie != null) {
            SimplePagedResultsControl(pageSize, cookie)
        } else {
            SimplePagedResultsControl(pageSize)
        }
        searchRequest.addControl(pagedControl)

        val result = connection.search(searchRequest)
        val responsePagedCtrl = SimplePagedResultsControl.get(result)
        val responseCookie = if (responsePagedCtrl != null && responsePagedCtrl.moreResultsToReturn()) {
            responsePagedCtrl.cookie
        } else null

        val objects = result.searchEntries.map { entry ->
            val sam = entry.getAttributeValue("sAMAccountName") ?: entry.getAttributeValue("cn") ?: ""
            val display = entry.getAttributeValue("displayName") ?: sam
            val mail = entry.getAttributeValue("mail")
            val lockout = entry.getAttributeValueAsLong("lockoutTime") ?: 0L
            val uac = entry.getAttributeValueAsInteger("userAccountControl") ?: 512
            val uacFlags = AdUserAccountControlFlags.decodeFlags(uac)
            val isEnabled = (uac and AdUserAccountControlFlags.ACCOUNTDISABLE) == 0
            val memberOf = entry.getAttributeValues("memberOf")?.toList() ?: emptyList()
            val laps = entry.getAttributeValue("ms-Mcs-AdmPwd") ?: entry.getAttributeValue("msLAPS-Password")
            val bitLocker = entry.getAttributeValue("msFVE-RecoveryPassword")
            val os = entry.getAttributeValue("operatingSystem")

            AdDirectoryObject(
                distinguishedName = entry.dn,
                name = sam,
                category = category,
                displayName = display,
                mail = mail,
                userAccountControl = uac,
                uacFlags = uacFlags,
                isEnabled = isEnabled,
                isLocked = lockout > 0L,
                memberOf = memberOf,
                lapsPassword = laps,
                bitLockerKey = bitLocker,
                operatingSystem = os
            )
        }

        AdPagedSearchResult(
            objects = objects,
            nextCookie = responseCookie,
            totalEstimatedCount = result.entryCount
        )
    }

    /**
     * Searches for user accounts under an OU, inspecting lockout, LAPS, and BitLocker recovery keys.
     */
    suspend fun searchUsers(
        connection: LDAPConnection,
        baseDn: String,
        query: String = "*"
    ): List<AdUserObject> = withContext(Dispatchers.IO) {
        val filter = if (query == "*" || query.isBlank()) {
            Filter.createEqualityFilter("objectCategory", "person")
        } else {
            Filter.createANDFilter(
                Filter.createEqualityFilter("objectCategory", "person"),
                Filter.createSubstringFilter("sAMAccountName", null, arrayOf(query), null)
            )
        }

        val searchRequest = SearchRequest(
            baseDn,
            SearchScope.SUB,
            filter,
            "sAMAccountName", "userPrincipalName", "displayName", "mail",
            "lockoutTime", "userAccountControl", "memberOf",
            "ms-Mcs-AdmPwd", "msLAPS-Password", "msFVE-RecoveryPassword"
        )

        val result = connection.search(searchRequest)
        result.searchEntries.map { entry ->
            val sam = entry.getAttributeValue("sAMAccountName") ?: ""
            val upn = entry.getAttributeValue("userPrincipalName") ?: sam
            val display = entry.getAttributeValue("displayName") ?: sam
            val mail = entry.getAttributeValue("mail")
            val lockout = entry.getAttributeValueAsLong("lockoutTime") ?: 0L
            val uac = entry.getAttributeValueAsInteger("userAccountControl") ?: 512
            val uacFlags = AdUserAccountControlFlags.decodeFlags(uac)
            val isEnabled = (uac and AdUserAccountControlFlags.ACCOUNTDISABLE) == 0
            val memberOf = entry.getAttributeValues("memberOf")?.toList() ?: emptyList()
            val laps = entry.getAttributeValue("ms-Mcs-AdmPwd") ?: entry.getAttributeValue("msLAPS-Password")
            val bitLocker = entry.getAttributeValue("msFVE-RecoveryPassword")

            AdUserObject(
                samAccountName = sam,
                userPrincipalName = upn,
                displayName = display,
                mail = mail,
                isLockedOut = lockout > 0L,
                isEnabled = isEnabled,
                memberOf = memberOf,
                lapsPassword = laps,
                bitLockerKey = bitLocker,
                uacFlags = uacFlags
            )
        }
    }

    /**
     * Unlocks a locked Active Directory account (lockoutTime = 0) with Biometric Write-Gate sign-off.
     */
    suspend fun unlockAccount(
        connection: LDAPConnection,
        userDn: String,
        samAccountName: String
    ): Boolean = withContext(Dispatchers.IO) {
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "ad-unlock-${System.currentTimeMillis()}",
                title = "Unlock Active Directory Account",
                targetDescription = "Account: $samAccountName ($userDn)",
                proposedDiff = "- lockoutTime: >0\n+ lockoutTime: 0",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) {
            return@withContext false
        }

        val mod = Modification(ModificationType.REPLACE, "lockoutTime", "0")
        val modifyRequest = ModifyRequest(userDn, mod)
        val res = connection.modify(modifyRequest)
        val isSuccess = res.resultCode.intValue() == 0

        auditLogRepository.recordEvent(
            category = "ACTIVE_DIRECTORY",
            target = userDn,
            actionSummary = "Unlock Account ($samAccountName)",
            diffOrPayload = "lockoutTime = 0",
            outcome = if (isSuccess) "SUCCESS" else "FAILED: ${res.resultCode}"
        )

        isSuccess
    }

    /**
     * Enables or disables an Active Directory account by toggling the ACCOUNTDISABLE bit (0x0002) in userAccountControl.
     */
    suspend fun setUserEnabled(
        connection: LDAPConnection,
        userDn: String,
        samAccountName: String,
        enabled: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val entry = connection.getEntry(userDn, "userAccountControl")
        val currentUac = entry?.getAttributeValueAsInteger("userAccountControl") ?: 512
        val newUac = if (enabled) {
            currentUac and AdUserAccountControlFlags.ACCOUNTDISABLE.inv()
        } else {
            currentUac or AdUserAccountControlFlags.ACCOUNTDISABLE
        }

        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "ad-enable-toggle-${System.currentTimeMillis()}",
                title = if (enabled) "Enable AD Account ($samAccountName)" else "Disable AD Account ($samAccountName)",
                targetDescription = "DN: $userDn",
                proposedDiff = "- userAccountControl: $currentUac\n+ userAccountControl: $newUac",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) {
            return@withContext false
        }

        val mod = Modification(ModificationType.REPLACE, "userAccountControl", newUac.toString())
        val modifyRequest = ModifyRequest(userDn, mod)
        val res = connection.modify(modifyRequest)
        val isSuccess = res.resultCode.intValue() == 0

        auditLogRepository.recordEvent(
            category = "ACTIVE_DIRECTORY",
            target = userDn,
            actionSummary = if (enabled) "Enable Account" else "Disable Account",
            diffOrPayload = "userAccountControl: $currentUac -> $newUac",
            outcome = if (isSuccess) "SUCCESS" else "FAILED: ${res.resultCode}"
        )

        isSuccess
    }

    /**
     * Adds or removes a user DN from a group's 'member' attribute.
     */
    suspend fun modifyGroupMembership(
        connection: LDAPConnection,
        groupDn: String,
        userDn: String,
        add: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val actionName = if (add) "Add to Group" else "Remove from Group"
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "ad-group-mod-${System.currentTimeMillis()}",
                title = "$actionName ($groupDn)",
                targetDescription = "Member: $userDn",
                proposedDiff = if (add) "+ member: $userDn" else "- member: $userDn",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) {
            return@withContext false
        }

        val modType = if (add) ModificationType.ADD else ModificationType.DELETE
        val mod = Modification(modType, "member", userDn)
        val modifyRequest = ModifyRequest(groupDn, mod)
        val res = connection.modify(modifyRequest)
        val isSuccess = res.resultCode.intValue() == 0

        auditLogRepository.recordEvent(
            category = "ACTIVE_DIRECTORY",
            target = groupDn,
            actionSummary = "$actionName: $userDn",
            diffOrPayload = "member: $userDn",
            outcome = if (isSuccess) "SUCCESS" else "FAILED: ${res.resultCode}"
        )

        isSuccess
    }

    /**
     * Encodes password to quoted UTF-16LE byte array for AD unicodePwd attribute.
     */
    fun encodeUnicodePwd(password: String): ByteArray {
        val quoted = "\"$password\""
        return quoted.toByteArray(Charsets.UTF_16LE)
    }

    /**
     * Resets a user's Active Directory password via unicodePwd modification.
     * Enforces LDAPS/StartTLS connection and Biometric Write-Gate confirmation.
     */
    suspend fun resetPassword(
        connection: LDAPConnection,
        userDn: String,
        samAccountName: String,
        newPasswordPlain: String,
        isEncryptedTransport: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        require(isEncryptedTransport) {
            "Active Directory refuses password modification over unencrypted LDAP (389). LDAPS (636) or StartTLS is strictly required."
        }

        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "ad-pwd-reset-${System.currentTimeMillis()}",
                title = "Reset AD Password ($samAccountName)",
                targetDescription = "DN: $userDn",
                proposedDiff = "+ unicodePwd: [PROTECTED UTF-16LE PAYLOAD]",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) {
            return@withContext false
        }

        val pwdBytes = encodeUnicodePwd(newPasswordPlain)
        val mod = Modification(ModificationType.REPLACE, "unicodePwd", pwdBytes)
        val modifyRequest = ModifyRequest(userDn, mod)
        val res = connection.modify(modifyRequest)
        val isSuccess = res.resultCode.intValue() == 0

        auditLogRepository.recordEvent(
            category = "ACTIVE_DIRECTORY",
            target = userDn,
            actionSummary = "Password Reset ($samAccountName)",
            diffOrPayload = "unicodePwd UTF-16LE modification",
            outcome = if (isSuccess) "SUCCESS" else "FAILED: ${res.resultCode}"
        )

        isSuccess
    }

    /**
     * Queries Windows LAPS and BitLocker recovery passwords for a given computer DN.
     */
    suspend fun queryLapsAndBitLocker(
        connection: LDAPConnection,
        computerDn: String
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val entry = connection.getEntry(
            computerDn,
            "ms-Mcs-AdmPwd", "msLAPS-Password", "msFVE-RecoveryPassword"
        )
        val laps = entry?.getAttributeValue("ms-Mcs-AdmPwd") ?: entry?.getAttributeValue("msLAPS-Password")
        val bitLocker = entry?.getAttributeValue("msFVE-RecoveryPassword")
        Pair(laps, bitLocker)
    }

    /**
     * Exports directory objects to RFC 2849 standard LDIF format.
     */
    fun exportToLdif(entries: List<AdDirectoryObject>): String {
        val sb = StringBuilder()
        sb.append("# Active Directory LDIF Export - Enterweb Slinger\n")
        sb.append("# Generated: ${java.time.Instant.now()}\n\n")

        for (entry in entries) {
            sb.append("dn: ${entry.distinguishedName}\n")
            sb.append("changetype: add\n")
            sb.append("cn: ${entry.name}\n")
            if (!entry.displayName.isNullOrEmpty()) sb.append("displayName: ${entry.displayName}\n")
            if (!entry.mail.isNullOrEmpty()) sb.append("mail: ${entry.mail}\n")
            sb.append("userAccountControl: ${entry.userAccountControl}\n")
            for (group in entry.memberOf) {
                sb.append("memberOf: $group\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }
}

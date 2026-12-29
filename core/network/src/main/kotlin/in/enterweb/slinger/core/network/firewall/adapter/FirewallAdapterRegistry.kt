package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class FirewallAdapterRegistry(
    private val adapters: Map<FirewallVendor, FirewallVendorAdapter> = emptyMap()
) {

    @Inject
    constructor(
        sophosAdapter: SophosSfosAdapter,
        fortiGateAdapter: FortiGateFortiOSAdapter,
        paloAltoAdapter: PaloAltoPanOsAdapter,
        ciscoAdapter: CiscoFirewallAdapter,
        opnSenseAdapter: OPNsenseAdapter,
        pfSenseAdapter: PfSenseAdapter,
        mikroTikAdapter: MikroTikAdapter,
        juniperSrxAdapter: JuniperSrxAdapter,
        genericAdapter: GenericSnmpSshAdapter
    ) : this(
        mapOf(
            FirewallVendor.SOPHOS_SFOS to sophosAdapter,
            FirewallVendor.FORTINET_FORTIOS to fortiGateAdapter,
            FirewallVendor.PALO_ALTO_PANOS to paloAltoAdapter,
            FirewallVendor.CISCO_ASA to ciscoAdapter,
            FirewallVendor.CISCO_FTD to ciscoAdapter,
            FirewallVendor.CISCO_IOS_XE to ciscoAdapter,
            FirewallVendor.OPNSENSE to opnSenseAdapter,
            FirewallVendor.PFSENSE to pfSenseAdapter,
            FirewallVendor.MIKROTIK to mikroTikAdapter,
            FirewallVendor.JUNIPER_SRX to juniperSrxAdapter,
            FirewallVendor.GENERIC_SNMP_SSH to genericAdapter
        )
    )

    open fun getAdapter(vendor: FirewallVendor): FirewallVendorAdapter {
        return adapters[vendor]
            ?: adapters[FirewallVendor.GENERIC_SNMP_SSH]
            ?: throw IllegalStateException("No adapter registered for vendor: $vendor")
    }
}

package `in`.enterweb.slinger.core.sessions.model

enum class ToolTarget(val route: String, val title: String) {
    PING("probe_ping_mtr", "Ping"),
    WIN_MTR("probe_ping_mtr", "WinMTR"),
    PORT_SCAN("defend_port_recon", "Port Scan"),
    DNS_WHOIS("probe_dns_sec", "DNS/WHOIS"),
    MAC_LOOKUP("pulse_mac_vendor", "MAC Lookup"),
    SSH("operate_terminal", "SSH"),
    DEEP_INSPECT("operate_deep_inspector", "Deep Inspect"),
    OPEN_WEB_UI("open_web_ui", "Open Web UI"),
    COPY("copy", "Copy")
}

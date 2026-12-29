package `in`.enterweb.slinger.feature.pulse.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import `in`.enterweb.slinger.feature.pulse.engine.ParsedFlowRecord
import `in`.enterweb.slinger.feature.pulse.engine.ParsedSnmpTrap
import `in`.enterweb.slinger.feature.pulse.engine.ParsedSyslogMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.snmp4j.CommandResponder
import org.snmp4j.CommandResponderEvent
import org.snmp4j.Snmp
import org.snmp4j.smi.UdpAddress
import org.snmp4j.transport.DefaultUdpTransportMapping
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CollectorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var snmpReceiver: Snmp? = null
    private var syslogSocket: DatagramSocket? = null
    private var netflowSocket: DatagramSocket? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            started = true
            startSyslogReceiver()
            startSnmpTrapReceiver()
            startNetFlowReceiver()
        }
        return START_NOT_STICKY
    }

    private fun startSyslogReceiver() {
        serviceScope.launch {
            try {
                DatagramSocket(1514).use { socket ->
                    syslogSocket = socket
                    _collectorStatus.update { it.copy(syslogError = null) }
                    val buffer = ByteArray(4096)
                    while (isActive) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val rawText = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        val parsed = parseSyslogMessage(rawText, packet.address.hostAddress ?: "unknown")

                        _syslogMessages.update { list ->
                            (listOf(parsed) + list).take(200)
                        }
                    }
                }
            } catch (e: Exception) {
                if (serviceScope.isActive) {
                    _collectorStatus.update { it.copy(syslogError = "Syslog UDP 1514 error: ${e.message}") }
                }
            }
        }
    }

    private fun startSnmpTrapReceiver() {
        serviceScope.launch {
            try {
                val transport = DefaultUdpTransportMapping(UdpAddress("0.0.0.0/1162"))
                val snmp = Snmp(transport)
                snmpReceiver = snmp

                snmp.addCommandResponder(object : CommandResponder {
                    override fun <A : org.snmp4j.smi.Address?> processPdu(event: CommandResponderEvent<A>?) {
                        if (event?.pdu == null) return
                        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
                        val pdu = event.pdu
                        val vbs = (0 until pdu.size()).map { i ->
                            val vb = pdu.get(i)
                            Pair(vb.oid.toString(), vb.variable.toString())
                        }

                        val trap = ParsedSnmpTrap(
                            timestamp = timeFormat.format(Date()),
                            sourceAddress = event.peerAddress.toString(),
                            trapType = "SNMP Trap (${pdu.type})",
                            enterpriseOid = vbs.firstOrNull()?.first ?: "1.3.6.1.4.1",
                            variableBindings = vbs
                        )

                        _snmpTraps.update { list ->
                            (listOf(trap) + list).take(100)
                        }
                    }
                })

                transport.listen()
                _collectorStatus.update { it.copy(snmpError = null) }
            } catch (e: Exception) {
                if (serviceScope.isActive) {
                    _collectorStatus.update { it.copy(snmpError = "SNMP Trap UDP 1162 error: ${e.message}") }
                }
            }
        }
    }

    private fun startNetFlowReceiver() {
        serviceScope.launch {
            try {
                DatagramSocket(2055).use { socket ->
                    netflowSocket = socket
                    _collectorStatus.update { it.copy(netflowError = null) }
                    val buffer = ByteArray(2048)
                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

                    while (isActive) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val length = packet.length

                        // NetFlow v5 Header is 24 bytes
                        if (length >= 24) {
                            val version = (buffer[0].toInt() and 0xFF shl 8) or (buffer[1].toInt() and 0xFF)
                            val count = (buffer[2].toInt() and 0xFF shl 8) or (buffer[3].toInt() and 0xFF)

                            if (version == 5 && count > 0) {
                                val flowRecords = mutableListOf<ParsedFlowRecord>()
                                val recordSize = 48
                                val now = timeFormat.format(Date())

                                for (i in 0 until minOf(count, (length - 24) / recordSize)) {
                                    val offset = 24 + i * recordSize
                                    val srcIp = "${buffer[offset].toInt() and 0xFF}.${buffer[offset + 1].toInt() and 0xFF}.${buffer[offset + 2].toInt() and 0xFF}.${buffer[offset + 3].toInt() and 0xFF}"
                                    val dstIp = "${buffer[offset + 4].toInt() and 0xFF}.${buffer[offset + 5].toInt() and 0xFF}.${buffer[offset + 6].toInt() and 0xFF}.${buffer[offset + 7].toInt() and 0xFF}"

                                    val srcPort = (buffer[offset + 32].toInt() and 0xFF shl 8) or (buffer[offset + 33].toInt() and 0xFF)
                                    val dstPort = (buffer[offset + 34].toInt() and 0xFF shl 8) or (buffer[offset + 35].toInt() and 0xFF)

                                    val packets = ((buffer[offset + 16].toLong() and 0xFF shl 24) or
                                            (buffer[offset + 17].toLong() and 0xFF shl 16) or
                                            (buffer[offset + 18].toLong() and 0xFF shl 8) or
                                            (buffer[offset + 19].toLong() and 0xFF))

                                    val octets = ((buffer[offset + 20].toLong() and 0xFF shl 24) or
                                            (buffer[offset + 21].toLong() and 0xFF shl 16) or
                                            (buffer[offset + 22].toLong() and 0xFF shl 8) or
                                            (buffer[offset + 23].toLong() and 0xFF))

                                    val protoNum = buffer[offset + 38].toInt() and 0xFF
                                    val protoStr = when (protoNum) {
                                        6 -> "TCP"
                                        17 -> "UDP"
                                        1 -> "ICMP"
                                        else -> "IP-$protoNum"
                                    }

                                    flowRecords.add(
                                        ParsedFlowRecord(
                                            timestamp = now,
                                            sourceIp = srcIp,
                                            destIp = dstIp,
                                            sourcePort = srcPort,
                                            destPort = dstPort,
                                            protocol = protoStr,
                                            bytes = octets,
                                            packets = packets
                                        )
                                    )
                                }

                                _netflowRecords.update { list ->
                                    (flowRecords + list).take(200)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (serviceScope.isActive) {
                    _collectorStatus.update { it.copy(netflowError = "NetFlow UDP 2055 error: ${e.message}") }
                }
            }
        }
    }

    private fun parseSyslogMessage(raw: String, peerAddress: String): ParsedSyslogMessage {
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
        var pri = 13 // user.notice default
        var body = raw

        if (raw.startsWith("<")) {
            val endIdx = raw.indexOf('>')
            if (endIdx in 1..5) {
                pri = raw.substring(1, endIdx).toIntOrNull() ?: 13
                body = raw.substring(endIdx + 1).trim()
            }
        }

        val severityCode = pri % 8
        val facilityCode = pri / 8

        val severityName = when (severityCode) {
            0 -> "EMERGENCY"
            1 -> "ALERT"
            2 -> "CRITICAL"
            3 -> "ERROR"
            4 -> "WARNING"
            5 -> "NOTICE"
            6 -> "INFO"
            else -> "DEBUG"
        }

        val facilityName = when (facilityCode) {
            0 -> "KERN"
            1 -> "USER"
            2 -> "MAIL"
            3 -> "DAEMON"
            4 -> "AUTH"
            5 -> "SYSLOG"
            10 -> "AUTHPRIV"
            in 16..23 -> "LOCAL${facilityCode - 16}"
            else -> "FAC-$facilityCode"
        }

        return ParsedSyslogMessage(
            timestamp = timeFormat.format(Date()),
            facility = facilityName,
            severity = severityName,
            severityCode = severityCode,
            hostname = peerAddress,
            tag = "syslog",
            message = body,
            rawText = raw
        )
    }

    override fun onDestroy() {
        started = false
        serviceScope.cancel()
        try { syslogSocket?.close() } catch (_: Exception) {}
        try { netflowSocket?.close() } catch (_: Exception) {}
        try { snmpReceiver?.close() } catch (_: Exception) {}
        super.onDestroy()
    }

    data class CollectorStatus(
        val syslogError: String? = null,
        val snmpError: String? = null,
        val netflowError: String? = null
    )

    companion object {
        private val _syslogMessages = MutableStateFlow<List<ParsedSyslogMessage>>(emptyList())
        val syslogMessages: StateFlow<List<ParsedSyslogMessage>> = _syslogMessages.asStateFlow()

        private val _snmpTraps = MutableStateFlow<List<ParsedSnmpTrap>>(emptyList())
        val snmpTraps: StateFlow<List<ParsedSnmpTrap>> = _snmpTraps.asStateFlow()

        private val _netflowRecords = MutableStateFlow<List<ParsedFlowRecord>>(emptyList())
        val netflowRecords: StateFlow<List<ParsedFlowRecord>> = _netflowRecords.asStateFlow()

        private val _collectorStatus = MutableStateFlow(CollectorStatus())
        val collectorStatus: StateFlow<CollectorStatus> = _collectorStatus.asStateFlow()
    }
}

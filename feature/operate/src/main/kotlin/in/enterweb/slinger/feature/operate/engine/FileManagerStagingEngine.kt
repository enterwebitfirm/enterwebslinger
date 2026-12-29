package `in`.enterweb.slinger.feature.operate.engine

import android.annotation.SuppressLint
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.sftp.OpenMode
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.network.ssh.SshConfigurationBuilder
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.EnumSet
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.SocketException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedEpochMs: Long,
    val protocol: String
)

enum class TransferStatus {
    QUEUED,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class FileTransferJob(
    val id: String,
    val sourcePath: String,
    val destPath: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val status: TransferStatus,
    val speedBps: Long,
    val errorMessage: String? = null
)

data class StagingServerLog(
    val serverType: String,
    val clientIp: String,
    val message: String,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class WolProfile(
    val id: String,
    val name: String,
    val macAddress: String,
    val broadcastIp: String = "255.255.255.255",
    val port: Int = 9,
    val secureOnPassword: String? = null
)

data class WolDeliveryResult(
    val isSuccess: Boolean,
    val details: String,
    val packetSize: Int = 102,
    val exception: Throwable? = null
)

@Singleton
@SuppressLint("MissingPermission")
class FileManagerStagingEngine @Inject constructor(
    private val activeSessionRegistry: ActiveSessionRegistry,
    private val okHttpClient: OkHttpClient,
    private val hostKeyFingerprintDao: HostKeyFingerprintDao? = null,
    @param:ApplicationContext private val context: Context? = null
) {

    private fun createVerifiedSshClient(): SSHClient {
        return SshConfigurationBuilder.createClient(legacyCompatibility = false).apply {
            addHostKeyVerifier(SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao))
        }
    }

    private val stagingLogs = MutableSharedFlow<StagingServerLog>(extraBufferCapacity = 64)
    val stagingLogsFlow: Flow<StagingServerLog> = stagingLogs.asSharedFlow()

    private val runningServers = ConcurrentHashMap<String, AutoCloseable>()
    private val activeTransfers = MutableStateFlow<List<FileTransferJob>>(emptyList())
    val activeTransfersFlow: Flow<List<FileTransferJob>> = activeTransfers.asStateFlow()

    // =========================================================================
    // OPR-06: Unified File & Shared Folder Manager (SFTP, SMB, FTP, WebDAV, Local)
    // =========================================================================

    /**
     * Lists directory contents over SFTP via SSHJ.
     */
    suspend fun listSftpDirectory(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String = "/"
    ): List<FileEntry> = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (!privateKeyPem.isNullOrEmpty()) {
                val keyProvider = if (!passphrase.isNullOrEmpty()) {
                    client.loadKeys(privateKeyPem, passphrase)
                } else {
                    client.loadKeys(privateKeyPem, null as String?)
                }
                client.authPublickey(user, keyProvider)
            } else if (pass != null) {
                client.authPassword(user, pass)
            }
            client.newSFTPClient().use { sftp ->
                sftp.ls(remotePath).map { res ->
                    FileEntry(
                        name = res.name,
                        path = res.path,
                        isDirectory = res.isDirectory,
                        sizeBytes = res.attributes.size,
                        lastModifiedEpochMs = res.attributes.mtime * 1000L,
                        protocol = "SFTP"
                    )
                }
            }
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Reads remote text file via SFTP for the built-in Config/Text Editor.
     */
    suspend fun readSftpTextFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String
    ): String = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (!privateKeyPem.isNullOrEmpty()) {
                val kp = if (!passphrase.isNullOrEmpty()) client.loadKeys(privateKeyPem, passphrase) else client.loadKeys(privateKeyPem, null as String?)
                client.authPublickey(user, kp)
            } else if (pass != null) {
                client.authPassword(user, pass)
            }
            client.newSFTPClient().use { sftp ->
                sftp.open(remotePath, EnumSet.of(OpenMode.READ)).use { remoteFile ->
                    remoteFile.RemoteFileInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
            }
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Writes remote text file via SFTP for the built-in Config/Text Editor.
     */
    suspend fun writeSftpTextFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String,
        content: String
    ): Boolean = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (!privateKeyPem.isNullOrEmpty()) {
                val kp = if (!passphrase.isNullOrEmpty()) client.loadKeys(privateKeyPem, passphrase) else client.loadKeys(privateKeyPem, null as String?)
                client.authPublickey(user, kp)
            } else if (pass != null) {
                client.authPassword(user, pass)
            }
            client.newSFTPClient().use { sftp ->
                sftp.open(remotePath, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC)).use { remoteFile ->
                    remoteFile.RemoteFileOutputStream().bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Deletes a remote file or directory via SFTP.
     */
    suspend fun deleteSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        remotePath: String,
        isDirectory: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (pass != null) client.authPassword(user, pass)
            client.newSFTPClient().use { sftp ->
                if (isDirectory) sftp.rmdir(remotePath) else sftp.rm(remotePath)
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Renames a remote file or directory via SFTP.
     */
    suspend fun renameSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        oldPath: String,
        newPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (pass != null) client.authPassword(user, pass)
            client.newSFTPClient().use { sftp ->
                sftp.rename(oldPath, newPath)
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Changes remote file permissions (chmod) via SFTP.
     */
    suspend fun chmodSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        remotePath: String,
        permissions: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val client = createVerifiedSshClient()
        try {
            client.connect(host, port)
            if (pass != null) client.authPassword(user, pass)
            client.newSFTPClient().use { sftp ->
                sftp.chmod(remotePath, permissions)
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Lists directory contents over Windows/NAS SMB2/SMB3 via SMBJ.
     */
    suspend fun listSmbDirectory(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        folderPath: String = ""
    ): List<FileEntry> = withContext(Dispatchers.IO) {
        val client = SMBClient()
        try {
            val connection = client.connect(host)
            val authContext = AuthenticationContext(user, pass.toCharArray(), domain)
            val session = connection.authenticate(authContext)
            val share = session.connectShare(shareName) as DiskShare

            val files = share.list(folderPath)
            files.filter { it.fileName != "." && it.fileName != ".." }.map { info ->
                FileEntry(
                    name = info.fileName,
                    path = if (folderPath.isEmpty()) info.fileName else "$folderPath/${info.fileName}",
                    isDirectory = (info.fileAttributes and 0x10L) != 0L,
                    sizeBytes = info.endOfFile,
                    lastModifiedEpochMs = info.changeTime.toEpochMillis(),
                    protocol = "SMB3"
                )
            }
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    /**
     * Reads remote text file via SMB for the built-in Config/Text Editor.
     */
    suspend fun readSmbTextFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String
    ): String = withContext(Dispatchers.IO) {
        val client = SMBClient()
        try {
            val connection = client.connect(host)
            val authContext = AuthenticationContext(user, pass.toCharArray(), domain)
            val session = connection.authenticate(authContext)
            val share = session.connectShare(shareName) as DiskShare
            val file = share.openFile(
                filePath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            file.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    /**
     * Writes remote text file via SMB for the built-in Config/Text Editor.
     */
    suspend fun writeSmbTextFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String,
        content: String
    ): Boolean = withContext(Dispatchers.IO) {
        val client = SMBClient()
        try {
            val connection = client.connect(host)
            val authContext = AuthenticationContext(user, pass.toCharArray(), domain)
            val session = connection.authenticate(authContext)
            val share = session.connectShare(shareName) as DiskShare
            val file = share.openFile(
                filePath,
                EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                null
            )
            file.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    /**
     * Deletes a remote file via SMB.
     */
    suspend fun deleteSmbFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val client = SMBClient()
        try {
            val connection = client.connect(host)
            val authContext = AuthenticationContext(user, pass.toCharArray(), domain)
            val session = connection.authenticate(authContext)
            val share = session.connectShare(shareName) as DiskShare
            share.rm(filePath)
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    /**
     * Lists directory contents over FTP/FTPS via Apache Commons Net.
     */
    suspend fun listFtpDirectory(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String = "/",
        useFtps: Boolean = false,
        implicitTls: Boolean = false
    ): List<FileEntry> = withContext(Dispatchers.IO) {
        val ftp = if (useFtps) FTPSClient(implicitTls) else FTPClient()
        try {
            ftp.connect(host, port)
            ftp.login(user, pass)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val files = ftp.listFiles(remotePath)
            files.map { f ->
                FileEntry(
                    name = f.name,
                    path = if (remotePath.endsWith("/")) "$remotePath${f.name}" else "$remotePath/${f.name}",
                    isDirectory = f.isDirectory,
                    sizeBytes = f.size,
                    lastModifiedEpochMs = f.timestamp?.timeInMillis ?: System.currentTimeMillis(),
                    protocol = if (useFtps) "FTPS" else "FTP"
                )
            }
        } finally {
            try { ftp.logout() } catch (_: Exception) {}
            try { ftp.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Reads remote text file via FTP/FTPS for the built-in Config/Text Editor.
     */
    suspend fun readFtpTextFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        useFtps: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val ftp = if (useFtps) FTPSClient() else FTPClient()
        try {
            ftp.connect(host, port)
            ftp.login(user, pass)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val stream = ftp.retrieveFileStream(remotePath)
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } finally {
            try { ftp.logout() } catch (_: Exception) {}
            try { ftp.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Writes remote text file via FTP/FTPS for the built-in Config/Text Editor.
     */
    suspend fun writeFtpTextFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        content: String,
        useFtps: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val ftp = if (useFtps) FTPSClient() else FTPClient()
        try {
            ftp.connect(host, port)
            ftp.login(user, pass)
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val bais = ByteArrayInputStream(content.toByteArray(Charsets.UTF_8))
            ftp.storeFile(remotePath, bais)
        } catch (_: Exception) {
            false
        } finally {
            try { ftp.logout() } catch (_: Exception) {}
            try { ftp.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Deletes a remote file via FTP/FTPS.
     */
    suspend fun deleteFtpFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        useFtps: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val ftp = if (useFtps) FTPSClient() else FTPClient()
        try {
            ftp.connect(host, port)
            ftp.login(user, pass)
            ftp.deleteFile(remotePath)
        } catch (_: Exception) {
            false
        } finally {
            try { ftp.logout() } catch (_: Exception) {}
            try { ftp.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Lists directory contents via WebDAV HTTP PROPFIND.
     */
    suspend fun listWebDavDirectory(url: String, authHeader: String? = null): List<FileEntry> = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", null)
            .header("Depth", "1")
        if (!authHeader.isNullOrEmpty()) {
            requestBuilder.header("Authorization", authHeader)
        }
        val response = okHttpClient.newCall(requestBuilder.build()).execute()
        val body = response.body?.string() ?: ""

        val entries = mutableListOf<FileEntry>()
        val responseBlocks = body.split("</D:response>", "</d:response>", "</response>")
        for (block in responseBlocks) {
            val href = block.substringAfter("<D:href>", "").substringBefore("</D:href>")
                .ifEmpty { block.substringAfter("<d:href>", "").substringBefore("</d:href>") }
                .ifEmpty { block.substringAfter("<href>", "").substringBefore("</href>") }
            if (href.isEmpty() || href == url || href.trimEnd('/') == url.trimEnd('/')) continue

            val isCol = block.contains("<D:collection/>", ignoreCase = true) || block.contains("<collection/>", ignoreCase = true)
            val name = href.trimEnd('/').substringAfterLast('/')
            val len = block.substringAfter("<D:getcontentlength>", "0").substringBefore("</D:getcontentlength>")
                .toLongOrNull() ?: 0L

            entries.add(
                FileEntry(
                    name = name,
                    path = href,
                    isDirectory = isCol,
                    sizeBytes = len,
                    lastModifiedEpochMs = System.currentTimeMillis(),
                    protocol = "WebDAV"
                )
            )
        }
        entries
    }

    /**
     * Reads remote text file via WebDAV GET.
     */
    suspend fun readWebDavTextFile(url: String, authHeader: String? = null): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
        if (!authHeader.isNullOrEmpty()) req.header("Authorization", authHeader)
        val resp = okHttpClient.newCall(req.build()).execute()
        resp.body?.string() ?: ""
    }

    /**
     * Writes remote text file via WebDAV PUT.
     */
    suspend fun writeWebDavTextFile(url: String, content: String, authHeader: String? = null): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .put(content.toRequestBody("text/plain; charset=utf-8".toMediaType()))
        if (!authHeader.isNullOrEmpty()) req.header("Authorization", authHeader)
        try {
            val resp = okHttpClient.newCall(req.build()).execute()
            resp.isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Deletes a remote file or collection via WebDAV DELETE.
     */
    suspend fun deleteWebDavFile(url: String, authHeader: String? = null): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).delete()
        if (!authHeader.isNullOrEmpty()) req.header("Authorization", authHeader)
        try {
            val resp = okHttpClient.newCall(req.build()).execute()
            resp.isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Creates a new folder via WebDAV MKCOL.
     */
    suspend fun createWebDavFolder(url: String, authHeader: String? = null): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).method("MKCOL", null)
        if (!authHeader.isNullOrEmpty()) req.header("Authorization", authHeader)
        try {
            val resp = okHttpClient.newCall(req.build()).execute()
            resp.isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Lists local files under a directory path.
     */
    suspend fun listLocalFiles(directoryPath: String): List<FileEntry> = withContext(Dispatchers.IO) {
        val dir = File(directoryPath)
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        dir.listFiles()?.map { f ->
            FileEntry(
                name = f.name,
                path = f.absolutePath,
                isDirectory = f.isDirectory,
                sizeBytes = if (f.isFile) f.length() else 0L,
                lastModifiedEpochMs = f.lastModified(),
                protocol = "LOCAL"
            )
        } ?: emptyList()
    }

    /**
     * Reads a local text file.
     */
    suspend fun readLocalTextFile(path: String): String = withContext(Dispatchers.IO) {
        val file = File(path)
        if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else ""
    }

    /**
     * Writes a local text file.
     */
    suspend fun writeLocalTextFile(path: String, content: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Enqueues a background transfer job.
     */
    fun enqueueTransfer(job: FileTransferJob) {
        activeTransfers.value = activeTransfers.value.filterNot { it.id == job.id } + job
    }

    /**
     * Updates an active transfer job status.
     */
    fun updateTransfer(jobId: String, update: (FileTransferJob) -> FileTransferJob) {
        activeTransfers.value = activeTransfers.value.map { if (it.id == jobId) update(it) else it }
    }

    /**
     * Cancels an active transfer job.
     */
    fun cancelTransfer(jobId: String) {
        updateTransfer(jobId) { it.copy(status = TransferStatus.CANCELLED) }
    }

    // =========================================================================
    // OPR-07: Pocket Staging Servers (TFTP 6969, FTP 2121, HTTP 8080, DHCP 1067)
    // =========================================================================

    /**
     * Starts a toggleable local TFTP server on UDP port 6969.
     */
    suspend fun startTftpServer(
        port: Int = 6969,
        filePayloads: Map<String, ByteArray> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val socket = DatagramSocket(port)
        val serverKey = "tftp-$port"
        runningServers[serverKey] = AutoCloseable { socket.close() }

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = serverKey,
                sessionType = SessionType.StagingServer("TFTP", port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        stagingLogs.emit(StagingServerLog("TFTP", "0.0.0.0", "TFTP Server listening on UDP port $port"))

        val buffer = ByteArray(1024)
        while (!socket.isClosed) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                val clientIp = packet.address.hostAddress ?: "unknown"
                val clientPort = packet.port

                // TFTP RRQ Opcode is 1 (2 bytes)
                val opcode = ((buffer[0].toInt() and 0xFF) shl 8) or (buffer[1].toInt() and 0xFF)
                if (opcode == 1) { // RRQ
                    val filename = String(buffer, 2, packet.length - 2).substringBefore(0.toChar())
                    stagingLogs.emit(StagingServerLog("TFTP", clientIp, "RRQ requested: $filename"))

                    val data = filePayloads[filename]
                    if (data != null) {
                        // Send DATA packet (Opcode 3, block 1)
                        val blockNum = 1
                        val chunkLen = minOf(512, data.size)
                        val dataPacket = ByteArray(4 + chunkLen)
                        dataPacket[0] = 0x00
                        dataPacket[1] = 0x03 // DATA
                        dataPacket[2] = (blockNum shr 8).toByte()
                        dataPacket[3] = (blockNum and 0xFF).toByte()
                        System.arraycopy(data, 0, dataPacket, 4, chunkLen)

                        socket.send(DatagramPacket(dataPacket, dataPacket.size, packet.address, clientPort))
                        stagingLogs.emit(StagingServerLog("TFTP", clientIp, "Sent block 1 ($chunkLen bytes) for $filename"))
                    } else {
                        // Send ERROR packet (Opcode 5, error code 1: File not found)
                        val errMsg = "File not found\u0000".toByteArray(Charsets.US_ASCII)
                        val errPacket = ByteArray(4 + errMsg.size)
                        errPacket[1] = 0x05 // ERROR
                        errPacket[3] = 0x01 // Code 1
                        System.arraycopy(errMsg, 0, errPacket, 4, errMsg.size)
                        socket.send(DatagramPacket(errPacket, errPacket.size, packet.address, clientPort))
                        stagingLogs.emit(StagingServerLog("TFTP", clientIp, "File not found: $filename"))
                    }
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    /**
     * Starts a toggleable local HTTP staging server on TCP port 8080.
     */
    suspend fun startHttpStagingServer(
        port: Int = 8080,
        hostedFiles: Map<String, ByteArray> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val serverSocket = ServerSocket(port)
        val serverKey = "http-$port"
        runningServers[serverKey] = AutoCloseable { serverSocket.close() }

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = serverKey,
                sessionType = SessionType.StagingServer("HTTP", port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        stagingLogs.emit(StagingServerLog("HTTP", "0.0.0.0", "HTTP Staging Server listening on TCP port $port"))

        while (!serverSocket.isClosed) {
            try {
                serverSocket.accept().use { client ->
                    val clientIp = client.inetAddress.hostAddress ?: "unknown"
                    val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                    val line = reader.readLine() ?: ""
                    val path = line.substringAfter("GET ", "").substringBefore(" HTTP").trim('/')

                    val payload = hostedFiles[path]
                    val out = client.getOutputStream()
                    if (payload != null) {
                        val header = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nContent-Type: application/octet-stream\r\n\r\n"
                        out.write(header.toByteArray())
                        out.write(payload)
                        out.flush()
                        stagingLogs.emit(StagingServerLog("HTTP", clientIp, "200 OK GET /$path (${payload.size} bytes)"))
                    } else {
                        val body = "Enterweb Slinger Staging: File not found"
                        val header = "HTTP/1.1 404 Not Found\r\nContent-Length: ${body.length}\r\n\r\n$body"
                        out.write(header.toByteArray())
                        out.flush()
                        stagingLogs.emit(StagingServerLog("HTTP", clientIp, "404 Not Found GET /$path"))
                    }
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    /**
     * Starts a toggleable local FTP staging server on TCP port 2121.
     */
    suspend fun startFtpServer(
        port: Int = 2121,
        hostedFiles: Map<String, ByteArray> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val serverSocket = ServerSocket(port)
        val serverKey = "ftp-$port"
        runningServers[serverKey] = AutoCloseable { serverSocket.close() }

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = serverKey,
                sessionType = SessionType.StagingServer("FTP", port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        stagingLogs.emit(StagingServerLog("FTP", "0.0.0.0", "FTP Staging Server listening on TCP port $port"))

        while (!serverSocket.isClosed) {
            try {
                val client = serverSocket.accept()
                val clientIp = client.inetAddress.hostAddress ?: "unknown"
                stagingLogs.emit(StagingServerLog("FTP", clientIp, "Client connected to control channel"))

                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                        val writer = client.getOutputStream()
                        fun sendReply(code: String) {
                            writer.write((code + "\r\n").toByteArray(Charsets.UTF_8))
                            writer.flush()
                        }

                        sendReply("220 Enterweb Slinger Pocket FTP Server ready.")
                        var dataServerSocket: ServerSocket? = null

                        while (!client.isClosed) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            val cmd = trimmed.substringBefore(" ").uppercase()
                            val arg = if (trimmed.contains(" ")) trimmed.substringAfter(" ") else ""

                            when (cmd) {
                                "USER" -> sendReply("331 User name okay, need password.")
                                "PASS" -> sendReply("230 User logged in, proceed.")
                                "SYST" -> sendReply("215 UNIX Type: L8")
                                "FEAT" -> {
                                    sendReply("211-Features:")
                                    sendReply(" UTF8")
                                    sendReply("211 End")
                                }
                                "PWD" -> sendReply("257 \"/\" is current directory.")
                                "TYPE" -> sendReply("200 Type set to I (Binary).")
                                "PASV" -> {
                                    dataServerSocket?.close()
                                    val dss = ServerSocket(0)
                                    dataServerSocket = dss
                                    val localPort = dss.localPort
                                    val p1 = localPort shr 8
                                    val p2 = localPort and 0xFF
                                    sendReply("227 Entering Passive Mode (127,0,0,1,$p1,$p2)")
                                }
                                "LIST", "NLST" -> {
                                    sendReply("150 Here comes the directory listing.")
                                    val dSocket = dataServerSocket?.accept()
                                    dSocket?.use { ds ->
                                        val dOut = ds.getOutputStream()
                                        for ((name, data) in hostedFiles) {
                                            val entry = "-rw-r--r-- 1 admin admin ${data.size} Jan 1 00:00 $name\r\n"
                                            dOut.write(entry.toByteArray(Charsets.UTF_8))
                                        }
                                        dOut.flush()
                                    }
                                    dataServerSocket?.close()
                                    dataServerSocket = null
                                    sendReply("226 Directory send OK.")
                                    stagingLogs.emit(StagingServerLog("FTP", clientIp, "LIST completed (${hostedFiles.size} files)"))
                                }
                                "RETR" -> {
                                    val filename = arg.trimStart('/')
                                    val payload = hostedFiles[filename]
                                    if (payload != null) {
                                        sendReply("150 Opening BINARY mode data connection for $filename (${payload.size} bytes).")
                                        val dSocket = dataServerSocket?.accept()
                                        dSocket?.use { ds ->
                                            ds.getOutputStream().write(payload)
                                            ds.getOutputStream().flush()
                                        }
                                        dataServerSocket?.close()
                                        dataServerSocket = null
                                        sendReply("226 Transfer complete.")
                                        stagingLogs.emit(StagingServerLog("FTP", clientIp, "RETR $filename sent (${payload.size} bytes)"))
                                    } else {
                                        sendReply("550 File not found.")
                                        stagingLogs.emit(StagingServerLog("FTP", clientIp, "RETR 550 File not found: $filename"))
                                    }
                                }
                                "QUIT" -> {
                                    sendReply("221 Service closing control connection.")
                                    break
                                }
                                else -> sendReply("502 Command not implemented.")
                            }
                        }
                        dataServerSocket?.close()
                        client.close()
                    } catch (_: Exception) {
                        try { client.close() } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    /**
     * Starts a toggleable local DHCP micro-server on UDP port 1067.
     */
    suspend fun startDhcpServer(
        port: Int = 1067,
        serverIp: String = "192.168.1.1",
        offeredIp: String = "192.168.1.150"
    ) = withContext(Dispatchers.IO) {
        val socket = DatagramSocket(port)
        val serverKey = "dhcp-$port"
        runningServers[serverKey] = AutoCloseable { socket.close() }

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = serverKey,
                sessionType = SessionType.StagingServer("DHCP", port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        stagingLogs.emit(StagingServerLog("DHCP", "0.0.0.0", "DHCP Staging Server listening on UDP port $port (Offer IP: $offeredIp)"))

        val buffer = ByteArray(1024)
        while (!socket.isClosed) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                val clientIp = packet.address.hostAddress ?: "unknown"

                // DHCP Opcode 1 = BOOTREQUEST
                if (buffer[0].toInt() == 1 && packet.length >= 240) {
                    val xid = ((buffer[4].toInt() and 0xFF) shl 24) or
                              ((buffer[5].toInt() and 0xFF) shl 16) or
                              ((buffer[6].toInt() and 0xFF) shl 8) or
                              (buffer[7].toInt() and 0xFF)

                    val clientMac = (28..33).joinToString(":") { "%02X".format(buffer[it]) }
                    stagingLogs.emit(StagingServerLog("DHCP", clientMac, "DHCPDISCOVER received (xid: 0x${xid.toString(16)})"))

                    // Construct DHCPOFFER
                    val reply = ByteArray(300)
                    reply[0] = 2 // BOOTREPLY
                    reply[1] = 1 // Ethernet
                    reply[2] = 6 // Hardware length
                    reply[3] = 0 // Hop count
                    // Transaction ID
                    reply[4] = buffer[4]; reply[5] = buffer[5]; reply[6] = buffer[6]; reply[7] = buffer[7]

                    // yiaddr = offered IP (e.g. 192.168.1.150)
                    val offerParts = offeredIp.split(".").map { it.toInt().toByte() }
                    reply[16] = offerParts[0]; reply[17] = offerParts[1]; reply[18] = offerParts[2]; reply[19] = offerParts[3]

                    // Copy chaddr (MAC)
                    System.arraycopy(buffer, 28, reply, 28, 16)

                    // Magic Cookie: 99, 130, 83, 99 (0x63, 0x82, 0x53, 0x63)
                    reply[236] = 99.toByte()
                    reply[237] = 130.toByte()
                    reply[238] = 83.toByte()
                    reply[239] = 99.toByte()

                    var optIdx = 240
                    // Option 53: DHCP Message Type = DHCPOFFER (2)
                    reply[optIdx++] = 53; reply[optIdx++] = 1; reply[optIdx++] = 2
                    // Option 1: Subnet Mask (255.255.255.0)
                    reply[optIdx++] = 1; reply[optIdx++] = 4
                    reply[optIdx++] = 255.toByte(); reply[optIdx++] = 255.toByte(); reply[optIdx++] = 255.toByte(); reply[optIdx++] = 0
                    // Option 3: Router / Gateway
                    reply[optIdx++] = 3; reply[optIdx++] = 4
                    val srvParts = serverIp.split(".").map { it.toInt().toByte() }
                    reply[optIdx++] = srvParts[0]; reply[optIdx++] = srvParts[1]; reply[optIdx++] = srvParts[2]; reply[optIdx++] = srvParts[3]
                    // Option 6: DNS Server (8.8.8.8)
                    reply[optIdx++] = 6; reply[optIdx++] = 4
                    reply[optIdx++] = 8; reply[optIdx++] = 8; reply[optIdx++] = 8; reply[optIdx++] = 8
                    // Option 51: Lease Time (86400s)
                    reply[optIdx++] = 51; reply[optIdx++] = 4
                    reply[optIdx++] = 0; reply[optIdx++] = 1; reply[optIdx++] = 81.toByte(); reply[optIdx++] = 128.toByte()
                    // Option 255: End
                    reply[optIdx++] = 255.toByte()

                    val destAddr = InetAddress.getByName("255.255.255.255")
                    socket.send(DatagramPacket(reply, optIdx, destAddr, packet.port))
                    stagingLogs.emit(StagingServerLog("DHCP", clientMac, "DHCPOFFER $offeredIp dispatched"))
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    fun isServerRunning(serverKey: String): Boolean = runningServers.containsKey(serverKey)

    fun getRunningServerKeys(): Set<String> = runningServers.keys.toSet()

    fun stopServer(serverKey: String) {
        runningServers.remove(serverKey)?.close()
        activeSessionRegistry.unregisterSession(serverKey)
    }

    // =========================================================================
    // OPR-08: Wake-on-LAN (WoL) Manager
    // =========================================================================

    fun parseMacAddress(macAddress: String): ByteArray {
        val cleanMac = macAddress.replace(":", "").replace("-", "").replace(".", "").trim()
        require(cleanMac.length == 12) { "Invalid MAC address format: '$macAddress' (expected 12 hexadecimal characters)" }
        require(cleanMac.all { it in "0123456789abcdefABCDEF" }) { "MAC address contains non-hexadecimal characters: '$macAddress'" }

        return ByteArray(6) { i ->
            cleanMac.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    /**
     * Generates a strict 102-byte UDP WoL magic packet (or 108-byte with SecureOn password).
     */
    fun generateWolMagicPacket(macAddress: String, secureOnPasswordHex: String? = null): ByteArray {
        val macBytes = parseMacAddress(macAddress)
        val cleanPass = secureOnPasswordHex?.replace(":", "")?.replace("-", "")?.trim()
        val hasSecureOn = !cleanPass.isNullOrEmpty() && cleanPass.length == 12 && cleanPass.all { it in "0123456789abcdefABCDEF" }
        val packetSize = if (hasSecureOn) 108 else 102
        val packet = ByteArray(packetSize)

        // 6 sync bytes of 0xFF
        for (i in 0..5) {
            packet[i] = 0xFF.toByte()
        }
        // 16 repetitions of 6-byte MAC
        for (i in 1..16) {
            System.arraycopy(macBytes, 0, packet, i * 6, 6)
        }

        // Optional 6-byte SecureOn password
        if (hasSecureOn) {
            val passBytes = ByteArray(6) { i ->
                cleanPass!!.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            System.arraycopy(passBytes, 0, packet, 102, 6)
        }

        return packet
    }

    /**
     * Dispatches a real UDP Wake-on-LAN magic packet on port 7 or 9 across the network.
     * Binds to active Wi-Fi Network via ConnectivityManager, transmits to both directed subnet broadcast
     * and 255.255.255.255, and returns exact delivery confirmation or error.
     */
    suspend fun sendWakeOnLan(profile: WolProfile): WolDeliveryResult = withContext(Dispatchers.IO) {
        try {
            val packetBytes = generateWolMagicPacket(profile.macAddress, profile.secureOnPassword)
            val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

            // Locate active Wi-Fi Network or default active network
            val wifiNetwork = cm?.allNetworks?.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: cm?.activeNetwork

            val linkProperties = wifiNetwork?.let { cm?.getLinkProperties(it) }
            val ifaceName = linkProperties?.interfaceName ?: "wlan0"

            // Compute real directed subnet broadcast IP from LinkProperties
            var directedBroadcast: String? = null
            val ipv4Link = linkProperties?.linkAddresses?.firstOrNull { it.address is Inet4Address }
            if (ipv4Link != null) {
                val ipBytes = ipv4Link.address.address
                val prefix = ipv4Link.prefixLength
                val maskBits = (-1 shl (32 - prefix))
                val bcastBytes = ByteArray(4) { i ->
                    val b = ipBytes[i].toInt() and 0xFF
                    val m = (maskBits shr (24 - i * 8)) and 0xFF
                    ((b and m) or (m.inv() and 0xFF)).toByte()
                }
                directedBroadcast = "${bcastBytes[0].toInt() and 0xFF}.${bcastBytes[1].toInt() and 0xFF}.${bcastBytes[2].toInt() and 0xFF}.${bcastBytes[3].toInt() and 0xFF}"
            }

            val targetIps = listOfNotNull(
                profile.broadcastIp.takeIf { it.isNotBlank() && it != "255.255.255.255" },
                directedBroadcast,
                "255.255.255.255"
            ).distinct()

            val port = if (profile.port > 0) profile.port else 9
            val sentTargets = mutableListOf<String>()

            fun transmitToPort(targetPort: Int) {
                val socket = DatagramSocket()
                try {
                    socket.broadcast = true
                    wifiNetwork?.bindSocket(socket)
                    for (targetIp in targetIps) {
                        val addr = InetAddress.getByName(targetIp)
                        val dgram = DatagramPacket(packetBytes, packetBytes.size, addr, targetPort)
                        socket.send(dgram)
                        sentTargets.add("$targetIp:$targetPort")
                    }
                } finally {
                    try { socket.close() } catch (_: Exception) {}
                }
            }

            try {
                transmitToPort(port)
            } catch (se: SocketException) {
                if (port != 7) {
                    transmitToPort(7)
                } else {
                    throw se
                }
            }

            WolDeliveryResult(
                isSuccess = true,
                details = "Sent ${packetBytes.size}-byte magic packet to ${sentTargets.joinToString(" & ")} via $ifaceName",
                packetSize = packetBytes.size
            )
        } catch (e: Exception) {
            WolDeliveryResult(
                isSuccess = false,
                details = "Failed to dispatch WoL: ${e.javaClass.simpleName} - ${e.message}",
                exception = e
            )
        }
    }
}

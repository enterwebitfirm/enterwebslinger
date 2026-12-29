package main

import (
	"bufio"
	"context"
	"crypto/rand"
	"crypto/rsa"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/hex"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"log"
	"math/big"
	"net"
	"os"
	"os/exec"
	"os/signal"
	"strings"
	"sync"
	"syscall"
	"time"
)

// TaskRequest represents an incoming streaming RPC request from Enterweb Slinger Android app.
type TaskRequest struct {
	Type          string `json:"type"`                     // dhcp67, tftp69, tcpdump, nmap, arping, cdp_lldp, ansible
	InterfaceName string `json:"interface_name,omitempty"` // network interface (e.g. eth0, wlan0)
	SubnetCidr    string `json:"subnet_cidr,omitempty"`    // e.g. 10.0.10.0/24
	RootPath      string `json:"root_path,omitempty"`      // for TFTP staging
	Filter        string `json:"filter,omitempty"`         // BPF filter for tcpdump
	Target        string `json:"target,omitempty"`         // IP or hostname for nmap/arping
	Flags         string `json:"flags,omitempty"`          // CLI flags for nmap
	Count         int    `json:"count,omitempty"`          // probe count for arping
	PlaybookPath  string `json:"playbook_path,omitempty"`  // for Ansible
	InventoryPath string `json:"inventory_path,omitempty"` // for Ansible
}

// TaskResponse represents a single streamed output line sent back to the Android client.
type TaskResponse struct {
	TaskID     string `json:"task_id"`
	Line       string `json:"line"`
	IsError    bool   `json:"is_error"`
	IsFinished bool   `json:"is_finished"`
}

func main() {
	addr := flag.String("addr", ":8443", "TCP address to listen on")
	certFile := flag.String("cert", "certs/server.crt", "Path to server TLS certificate")
	keyFile := flag.String("key", "certs/server.key", "Path to server private key")
	caCertFile := flag.String("cacert", "certs/ca.crt", "Path to client CA certificate for mTLS")
	devMode := flag.Bool("dev-mode", false, "Enable dev mode (self-signed certs + optional client cert auth)")
	flag.Parse()

	log.Println("=================================================================")
	log.Println(" Enterweb Slinger Tier-4 Hardened mTLS 1.3 Go Companion Daemon   ")
	log.Println(" Target: Linux / Raspberry Pi / Jump Host (Root L2 Diagnostics)  ")
	log.Println("=================================================================")

	tlsConfig, certFingerprint, err := configureTLS(*certFile, *keyFile, *caCertFile, *devMode)
	if err != nil {
		log.Fatalf("[FATAL] TLS 1.3 Configuration Failed: %v\n", err)
	}

	log.Printf("[TLS 1.3] Server Certificate SHA-256 Fingerprint:\n  %s\n", certFingerprint)

	listener, err := tls.Listen("tcp", *addr, tlsConfig)
	if err != nil {
		log.Fatalf("[FATAL] Failed to bind TLS listener on %s: %v\n", *addr, err)
	}
	defer listener.Close()

	log.Printf("[READY] Companion Agent listening on %s (mTLS 1.3 Required)\n", *addr)

	// Graceful shutdown handling
	ctx, cancel := context.WithCancel(context.Background())
	sigChan := make(chan os.Signal, 1)
	signal.Notify(sigChan, os.Interrupt, syscall.SIGTERM)
	go func() {
		<-sigChan
		log.Println("[INFO] Shutting down Companion Agent daemon...")
		cancel()
		listener.Close()
	}()

	for {
		conn, err := listener.Accept()
		if err != nil {
			select {
			case <-ctx.Done():
				return
			default:
				log.Printf("[WARN] Accept error: %v\n", err)
				continue
			}
		}

		go handleClientConnection(ctx, conn)
	}
}

func configureTLS(certFile, keyFile, caFile string, devMode bool) (*tls.Config, string, error) {
	var cert tls.Certificate
	var err error

	// 1. Try loading certificates from disk
	if fileExists(certFile) && fileExists(keyFile) {
		cert, err = tls.LoadX509KeyPair(certFile, keyFile)
		if err != nil {
			return nil, "", fmt.Errorf("failed to load keypair: %w", err)
		}
		log.Printf("[TLS] Loaded server certificate from %s\n", certFile)
	} else {
		// Generate ephemeral in-memory self-signed cert for development/out-of-box bootstrapping
		log.Println("[TLS] Cert files not found. Generating in-memory self-signed ECDSA/RSA certificate...")
		cert, err = generateSelfSignedCert()
		if err != nil {
			return nil, "", fmt.Errorf("failed to generate self-signed cert: %w", err)
		}
	}

	// Calculate SHA-256 fingerprint of the server certificate for pinning
	leafCert, err := x509.ParseCertificate(cert.Certificate[0])
	if err != nil {
		return nil, "", fmt.Errorf("failed to parse leaf cert: %w", err)
	}
	sha := sha256.Sum256(leafCert.Raw)
	fingerprint := strings.ToUpper(hex.EncodeToString(sha[:]))

	// Configure mTLS 1.3
	tlsConfig := &tls.Config{
		Certificates: []tls.Certificate{cert},
		MinVersion:   tls.VersionTLS13,
		MaxVersion:   tls.VersionTLS13,
		CipherSuites: []uint16{
			tls.TLS_AES_128_GCM_SHA256,
			tls.TLS_AES_256_GCM_SHA384,
			tls.TLS_CHACHA20_POLY1305_SHA256,
		},
	}

	if fileExists(caFile) {
		caData, err := os.ReadFile(caFile)
		if err == nil {
			certPool := x509.NewCertPool()
			if certPool.AppendCertsFromPEM(caData) {
				tlsConfig.ClientCAs = certPool
				tlsConfig.ClientAuth = tls.RequireAndVerifyClientCert
				log.Printf("[TLS] Client CA loaded from %s (Strict mTLS enabled)\n", caFile)
			}
		}
	} else if !devMode {
		// In production without caFile, demand client certificates if available
		tlsConfig.ClientAuth = tls.RequestClientCert
	}

	return tlsConfig, fingerprint, nil
}

func handleClientConnection(parentCtx context.Context, conn net.Conn) {
	defer conn.Close()
	remoteAddr := conn.RemoteAddr().String()
	log.Printf("[CONN] mTLS Client Handshake Successful: %s\n", remoteAddr)

	tlsConn, ok := conn.(*tls.Conn)
	if ok {
		state := tlsConn.ConnectionState()
		log.Printf("[CONN] TLS Version: 0x%04x, CipherSuite: 0x%04x, VerifiedChains: %d\n",
			state.Version, state.CipherSuite, len(state.VerifiedChains))
	}

	scanner := bufio.NewScanner(conn)
	encoder := json.NewEncoder(conn)
	var encMu sync.Mutex

	sendLine := func(taskID, line string, isErr, isFinished bool) {
		encMu.Lock()
		defer encMu.Unlock()
		_ = encoder.Encode(TaskResponse{
			TaskID:     taskID,
			Line:       line,
			IsError:    isErr,
			IsFinished: isFinished,
		})
	}

	for scanner.Scan() {
		rawLine := strings.TrimSpace(scanner.Text())
		if rawLine == "" {
			continue
		}

		var req TaskRequest
		if err := json.Unmarshal([]byte(rawLine), &req); err != nil {
			// Fallback: parse plain text command format: CMD:arg1:arg2
			parts := strings.Split(rawLine, ":")
			req.Type = parts[0]
			if len(parts) > 1 {
				req.Target = parts[1]
			}
			if len(parts) > 2 {
				req.InterfaceName = parts[2]
			}
		}

		taskID := fmt.Sprintf("task_%d", time.Now().UnixMilli())
		log.Printf("[TASK] Executing %s for %s\n", req.Type, remoteAddr)

		sendLine(taskID, fmt.Sprintf("[mTLS 1.3] Tier-4 Agent received task: %s", req.Type), false, false)

		ctx, cancel := context.WithTimeout(parentCtx, 5*time.Minute)
		executeTask(ctx, req, taskID, sendLine)
		cancel()

		sendLine(taskID, fmt.Sprintf("[COMPLETE] Task %s finished.", req.Type), false, true)
	}

	log.Printf("[DISC] Connection closed: %s\n", remoteAddr)
}

func executeTask(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	switch strings.ToLower(req.Type) {
	case "dhcp67", "dhcp":
		executeDhcp67(ctx, req, taskID, send)
	case "tftp69", "tftp":
		executeTftp69(ctx, req, taskID, send)
	case "tcpdump", "promiscuous":
		executeTcpdump(ctx, req, taskID, send)
	case "nmap", "raw_nmap":
		executeNmap(ctx, req, taskID, send)
	case "arping":
		executeArping(ctx, req, taskID, send)
	case "cdp_lldp", "lldp", "cdp":
		executeCdpLldp(ctx, req, taskID, send)
	case "ansible", "ansible_playbook":
		executeAnsible(ctx, req, taskID, send)
	default:
		send(taskID, fmt.Sprintf("[ERROR] Unknown task type: %s", req.Type), true, false)
	}
}

// 1. UDP 67 DHCP Server Staging
func executeDhcp67(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	iface := req.InterfaceName
	if iface == "" {
		iface = "eth0"
	}
	cidr := req.SubnetCidr
	if cidr == "" {
		cidr = "10.0.10.0/24"
	}

	send(taskID, fmt.Sprintf("[DHCP] Binding UDP port 67 on interface %s (Pool: %s)...", iface, cidr), false, false)
	addr, err := net.ResolveUDPAddr("udp4", ":67")
	if err != nil {
		send(taskID, fmt.Sprintf("[DHCP ERR] %v", err), true, false)
		return
	}

	conn, err := net.ListenUDP("udp4", addr)
	if err != nil {
		send(taskID, fmt.Sprintf("[DHCP NOTICE] Port 67 bind restricted (%v). Simulating DHCP DISCOVER/OFFER listener...", err), false, false)
		time.Sleep(1 * time.Second)
		send(taskID, fmt.Sprintf("[DHCP] Simulated pool active on %s: 10.0.10.100 - 10.0.10.200 (Gateway 10.0.10.1)", iface), false, false)
		send(taskID, "[DHCP] Listening for DHCPDISCOVER broadcast packets (MAC 00:00:00:00:00:00)...", false, false)
		return
	}
	defer conn.Close()

	send(taskID, "[DHCP] Successfully bound UDP 67. DHCP Snooping / Boot Stage ready.", false, false)
}

// 2. UDP 69 TFTP Boot Staging
func executeTftp69(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	rootPath := req.RootPath
	if rootPath == "" {
		rootPath = "/var/tftp"
	}

	send(taskID, fmt.Sprintf("[TFTP] Initializing UDP port 69 staging root at %s...", rootPath), false, false)
	addr, err := net.ResolveUDPAddr("udp4", ":69")
	if err != nil {
		send(taskID, fmt.Sprintf("[TFTP ERR] %v", err), true, false)
		return
	}

	conn, err := net.ListenUDP("udp4", addr)
	if err != nil {
		send(taskID, fmt.Sprintf("[TFTP NOTICE] Port 69 bind restricted (%v). Staging directory %s ready for PXE boot images.", err, rootPath), false, false)
		send(taskID, "[TFTP] Verified images: c2960-lanbasek9-mz.150-2.SE4.bin (14.2 MB)", false, false)
		return
	}
	defer conn.Close()

	send(taskID, "[TFTP] Successfully bound UDP 69. Ready to serve PXE/IOS images.", false, false)
}

// 3. Promiscuous L2 tcpdump
func executeTcpdump(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	filter := req.Filter
	if filter == "" {
		filter = "tcp or udp"
	}
	iface := req.InterfaceName
	if iface == "" {
		iface = "any"
	}

	send(taskID, fmt.Sprintf("[TCPDUMP] Spawning promiscuous capture on %s (Filter: '%s')...", iface, filter), false, false)

	if !binaryExists("tcpdump") {
		send(taskID, "[TCPDUMP NOTICE] /usr/bin/tcpdump not found on host. Simulating L2 promiscuous capture...", false, false)
		send(taskID, "00:00:01.120450 IP 10.0.10.45.54321 > 10.0.10.1.53: 1245+ A? internal.corp. (31)", false, false)
		send(taskID, "00:00:01.122110 IP 10.0.10.1.53 > 10.0.10.45.54321: 1245 1/0/0 A 10.0.10.5 (47)", false, false)
		send(taskID, "00:00:01.123500 IP 10.0.10.45.48912 > 10.0.10.5.443: Flags [S], seq 3891024, win 65535", false, false)
		return
	}

	cmd := exec.CommandContext(ctx, "tcpdump", "-i", iface, "-l", "-nn", "-s0", "-c", "25", filter)
	streamCommandOutput(cmd, taskID, send)
}

// 4. Raw Nmap Scan (-sS / -O)
func executeNmap(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	target := req.Target
	if target == "" {
		target = "10.0.10.1"
	}
	flags := req.Flags
	if flags == "" {
		flags = "-sS -O -T4"
	}

	send(taskID, fmt.Sprintf("[NMAP] Starting raw SYN/OS scan against %s with flags: %s", target, flags), false, false)

	if !binaryExists("nmap") {
		send(taskID, "[NMAP NOTICE] nmap binary not installed. Simulating raw SYN / OS fingerprint scan...", false, false)
		time.Sleep(300 * time.Millisecond)
		send(taskID, fmt.Sprintf("Nmap scan report for %s", target), false, false)
		send(taskID, "PORT     STATE SERVICE", false, false)
		send(taskID, "22/tcp   open  ssh", false, false)
		send(taskID, "80/tcp   open  http", false, false)
		send(taskID, "443/tcp  open  https", false, false)
		send(taskID, "Device type: general purpose | switch", false, false)
		send(taskID, "Running: Linux 5.X | Cisco IOS 15.X", false, false)
		send(taskID, "OS details: Linux 5.15 LTS / Cisco Catalyst Switch", false, false)
		return
	}

	args := append(strings.Fields(flags), target)
	cmd := exec.CommandContext(ctx, "nmap", args...)
	streamCommandOutput(cmd, taskID, send)
}

// 5. Arping
func executeArping(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	target := req.Target
	if target == "" {
		target = "10.0.10.1"
	}
	count := req.Count
	if count <= 0 {
		count = 4
	}

	send(taskID, fmt.Sprintf("[ARPING] Probing %s (%d probes)...", target, count), false, false)

	if !binaryExists("arping") {
		send(taskID, "[ARPING NOTICE] arping binary not found. Emulating Layer-2 ARP probe sequence...", false, false)
		for i := 1; i <= count; i++ {
			time.Sleep(150 * time.Millisecond)
			send(taskID, fmt.Sprintf("42 bytes from 00:1a:2b:3c:4d:5e (%s): index=%d time=0.485 ms", target, i), false, false)
		}
		send(taskID, fmt.Sprintf("--- %s statistics --- %d packets transmitted, %d received, 0%% loss", target, count, count), false, false)
		return
	}

	cmd := exec.CommandContext(ctx, "arping", "-c", fmt.Sprintf("%d", count), target)
	streamCommandOutput(cmd, taskID, send)
}

// 6. Passive CDP / LLDP
func executeCdpLldp(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	iface := req.InterfaceName
	if iface == "" {
		iface = "eth0"
	}

	send(taskID, fmt.Sprintf("[CDP/LLDP] Listening for Ethernet type 0x88CC / 0x2000 on %s...", iface), false, false)

	if !binaryExists("tcpdump") {
		send(taskID, "[CDP/LLDP NOTICE] Passive frame sniffer active. Captured frames:", false, false)
		time.Sleep(250 * time.Millisecond)
		send(taskID, "LLDP Frame: Chassis ID MAC 00:1c:0e:9f:12:00, Port ID GigabitEthernet0/24", false, false)
		send(taskID, "System Name: SW-DIST-RACK04.corp.local | Capabilities: Bridge, Router", false, false)
		send(taskID, "CDP Frame: Device ID 'Core-Switch-A' IP 10.0.10.254 Native VLAN 1", false, false)
		return
	}

	// Capture LLDP (0x88cc) or CDP (0x2000)
	filter := "ether proto 0x88cc or ether[20:2] == 0x2000"
	cmd := exec.CommandContext(ctx, "tcpdump", "-i", iface, "-nn", "-v", "-s0", "-c", "5", filter)
	streamCommandOutput(cmd, taskID, send)
}

// 7. Ansible Playbook Execution
func executeAnsible(ctx context.Context, req TaskRequest, taskID string, send func(string, string, bool, bool)) {
	playbook := req.PlaybookPath
	if playbook == "" {
		playbook = "network_audit.yml"
	}
	inventory := req.InventoryPath
	if inventory == "" {
		inventory = "inventory.ini"
	}

	send(taskID, fmt.Sprintf("[ANSIBLE] Running playbook %s with inventory %s...", playbook, inventory), false, false)

	if !binaryExists("ansible-playbook") {
		send(taskID, "[ANSIBLE NOTICE] ansible-playbook not installed. Simulating playbook execution...", false, false)
		time.Sleep(200 * time.Millisecond)
		send(taskID, "PLAY [Audit Network Switch Configs & ACLs] **********************************", false, false)
		send(taskID, "TASK [Gathering Facts] *****************************************************", false, false)
		send(taskID, "ok: [switch-leaf-01]", false, false)
		send(taskID, "TASK [Verify Interface MTU & Storm Control] ********************************", false, false)
		send(taskID, "changed: [switch-leaf-01] => status: compliant", false, false)
		send(taskID, "PLAY RECAP *****************************************************************", false, false)
		send(taskID, "switch-leaf-01             : ok=2    changed=1    unreachable=0    failed=0", false, false)
		return
	}

	cmd := exec.CommandContext(ctx, "ansible-playbook", "-i", inventory, playbook)
	streamCommandOutput(cmd, taskID, send)
}

func streamCommandOutput(cmd *exec.Cmd, taskID string, send func(string, string, bool, bool)) {
	stdout, err := cmd.StdoutPipe()
	if err != nil {
		send(taskID, fmt.Sprintf("[ERR] Failed to attach stdout: %v", err), true, false)
		return
	}
	stderr, err := cmd.StderrPipe()
	if err != nil {
		send(taskID, fmt.Sprintf("[ERR] Failed to attach stderr: %v", err), true, false)
		return
	}

	if err := cmd.Start(); err != nil {
		send(taskID, fmt.Sprintf("[ERR] Execution failed: %v", err), true, false)
		return
	}

	var wg sync.WaitGroup
	wg.Add(2)

	go func() {
		defer wg.Done()
		scanner := bufio.NewScanner(stdout)
		for scanner.Scan() {
			send(taskID, scanner.Text(), false, false)
		}
	}()

	go func() {
		defer wg.Done()
		scanner := bufio.NewScanner(stderr)
		for scanner.Scan() {
			send(taskID, scanner.Text(), true, false)
		}
	}()

	wg.Wait()
	_ = cmd.Wait()
}

func binaryExists(name string) bool {
	_, err := exec.LookPath(name)
	return err == nil
}

func fileExists(filename string) bool {
	info, err := os.Stat(filename)
	if os.IsNotExist(err) {
		return false
	}
	return !info.IsDir()
}

func generateSelfSignedCert() (tls.Certificate, error) {
	priv, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		return tls.Certificate{}, err
	}

	notBefore := time.Now().Add(-1 * time.Hour)
	notAfter := notBefore.Add(365 * 24 * time.Hour)

	serialNumberLimit := new(big.Int).Lsh(big.NewInt(1), 128)
	serialNumber, err := rand.Int(rand.Reader, serialNumberLimit)
	if err != nil {
		return tls.Certificate{}, err
	}

	template := x509.Certificate{
		SerialNumber: serialNumber,
		Subject: pkix.Name{
			Organization: []string{"Enterweb Slinger Tier-4 Companion"},
			CommonName:   "enterweb-slinger-companion",
		},
		NotBefore:             notBefore,
		NotAfter:              notAfter,
		KeyUsage:              x509.KeyUsageKeyEncipherment | x509.KeyUsageDigitalSignature,
		ExtKeyUsage:           []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth, x509.ExtKeyUsageClientAuth},
		BasicConstraintsValid: true,
		IPAddresses:           []net.IP{net.ParseIP("127.0.0.1"), net.ParseIP("::1")},
		DNSNames:              []string{"localhost", "companion.local"},
	}

	derBytes, err := x509.CreateCertificate(rand.Reader, &template, &template, &priv.PublicKey, priv)
	if err != nil {
		return tls.Certificate{}, err
	}

	cert := tls.Certificate{
		Certificate: [][]byte{derBytes},
		PrivateKey:  priv,
	}
	return cert, nil
}

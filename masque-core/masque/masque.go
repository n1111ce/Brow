package masque

import (
	"context"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"errors"
	"fmt"
	"math/big"
	"net"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"

	"github.com/Diniboy1123/usque/api"
)

const (
	defaultConnectSNI   = "consumer-masque.cloudflareclient.com"
	defaultEndpointH3V4 = "162.159.198.1"
	defaultEndpointH2V4 = "162.159.198.2"
	defaultMTU          = 1280
)

// Account holds a registered & enrolled Cloudflare WARP MASQUE profile.
type Account struct {
	PrivateKey     string `json:"private_key"`
	EndpointV4     string `json:"endpoint_v4"`
	EndpointV6     string `json:"endpoint_v6"`
	EndpointH2V4   string `json:"endpoint_h2_v4"`
	EndpointPubKey string `json:"endpoint_pub_key"`
	ID             string `json:"id"`
	AccessToken    string `json:"access_token"`
	IPv4           string `json:"ipv4"`
	IPv6           string `json:"ipv6"`
}

// fdTunDevice adapts an Android VpnService TUN file descriptor to usque's api.TunnelDevice.
type fdTunDevice struct {
	file   *os.File
	closed atomic.Bool
	rx     atomic.Int64
	tx     atomic.Int64
}

func newFdTunDevice(fd int) (*fdTunDevice, error) {
	// Set non-blocking so Go's runtime netpoller handles Read/Write and Close() unblocks immediately.
	if err := syscall.SetNonblock(fd, true); err != nil {
		return nil, fmt.Errorf("set nonblock on tun fd %d: %w", fd, err)
	}
	f := os.NewFile(uintptr(fd), "brow-masque-tun")
	if f == nil {
		return nil, errors.New("invalid tun file descriptor")
	}
	return &fdTunDevice{file: f}, nil
}

func (d *fdTunDevice) ReadPacket(buf []byte) (int, error) {
	if d.closed.Load() {
		return 0, os.ErrClosed
	}
	n, err := d.file.Read(buf)
	if n > 0 {
		d.tx.Add(int64(n))
	}
	return n, err
}

func (d *fdTunDevice) WritePacket(pkt []byte) error {
	if d.closed.Load() {
		return os.ErrClosed
	}
	n, err := d.file.Write(pkt)
	if n > 0 {
		d.rx.Add(int64(n))
	}
	return err
}

func (d *fdTunDevice) Close() error {
	if d.closed.Swap(true) {
		return nil
	}
	return d.file.Close()
}

type activeSession struct {
	mode    string
	tun     *fdTunDevice
	cancel  context.CancelFunc
	started time.Time
}

var (
	sessMu sync.Mutex
	sess   *activeSession
)

// Register creates a free Cloudflare WARP consumer registration and enrolls a P-256 MASQUE key.
// Returns the profile as JSON.
func Register() (string, error) {
	accountData, err := api.Register("Android", "en_US", "", true)
	if err != nil {
		return "", fmt.Errorf("warp register: %w", err)
	}

	privKey, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return "", fmt.Errorf("generate ecdsa key: %w", err)
	}
	privDer, err := x509.MarshalECPrivateKey(privKey)
	if err != nil {
		return "", fmt.Errorf("marshal private key: %w", err)
	}
	pubDer, err := x509.MarshalPKIXPublicKey(&privKey.PublicKey)
	if err != nil {
		return "", fmt.Errorf("marshal public key: %w", err)
	}

	updated, err := api.EnrollKey(accountData.ID, accountData.Token, pubDer, "Brow-Android")
	if err != nil {
		return "", fmt.Errorf("masque enroll: %w", err)
	}

	endpointV4 := defaultEndpointH3V4
	endpointV6 := ""
	endpointPub := ""
	if len(updated.Config.Peers) > 0 {
		p := updated.Config.Peers[0]
		endpointPub = p.PublicKey
		if v4 := stripPort(p.Endpoint.V4); v4 != "" {
			endpointV4 = v4
		}
		if v6 := stripPort(p.Endpoint.V6); v6 != "" {
			endpointV6 = v6
		}
	}

	ipv4 := updated.Config.Interface.Addresses.V4
	if ipv4 == "" {
		ipv4 = "172.16.0.2"
	}

	acct := Account{
		PrivateKey:     base64.StdEncoding.EncodeToString(privDer),
		EndpointV4:     endpointV4,
		EndpointV6:     endpointV6,
		EndpointH2V4:   defaultEndpointH2V4,
		EndpointPubKey: endpointPub,
		ID:             updated.ID,
		AccessToken:    accountData.Token,
		IPv4:           ipv4,
		IPv6:           updated.Config.Interface.Addresses.V6,
	}

	raw, err := json.Marshal(acct)
	if err != nil {
		return "", fmt.Errorf("marshal account: %w", err)
	}
	return string(raw), nil
}

// StartTunnel starts a Cloudflare WARP MASQUE tunnel over the given Android VpnService TUN fd.
// When useHTTP2 is false, it uses HTTP/3 (QUIC over UDP 443); when true, HTTP/2 (TLS 1.3 over TCP 443).
// Ownership of tunFd transfers to Go (it will be closed on StopTunnel or error).
func StartTunnel(tunFd int, accountJSON string, useHTTP2 bool, sni string) error {
	StopTunnel()

	var acct Account
	if err := json.Unmarshal([]byte(accountJSON), &acct); err != nil {
		_ = syscall.Close(tunFd)
		return fmt.Errorf("parse account: %w", err)
	}

	privKey, err := parsePrivateKey(acct.PrivateKey)
	if err != nil {
		_ = syscall.Close(tunFd)
		return err
	}
	peerPubKey, err := parsePublicKey(acct.EndpointPubKey)
	if err != nil {
		_ = syscall.Close(tunFd)
		return err
	}
	certDer, err := generateSelfSignedCert(privKey)
	if err != nil {
		_ = syscall.Close(tunFd)
		return err
	}

	activeSNI := strings.TrimSpace(sni)
	if activeSNI == "" {
		activeSNI = defaultConnectSNI
	}
	tlsCfg, err := api.PrepareTlsConfig(privKey, peerPubKey, [][]byte{certDer}, activeSNI, false)
	if err != nil {
		_ = syscall.Close(tunFd)
		return fmt.Errorf("prepare tls: %w", err)
	}

	var endpoint net.Addr
	mode := "masque-h3"
	if useHTTP2 {
		mode = "masque-h2"
		ipStr := strings.TrimSpace(acct.EndpointH2V4)
		if ipStr == "" {
			ipStr = defaultEndpointH2V4
		}
		ip := net.ParseIP(ipStr)
		if ip == nil {
			_ = syscall.Close(tunFd)
			return fmt.Errorf("invalid h2 endpoint ip: %s", ipStr)
		}
		endpoint = &net.TCPAddr{IP: ip, Port: 443}
	} else {
		ipStr := strings.TrimSpace(acct.EndpointV4)
		if ipStr == "" {
			ipStr = defaultEndpointH3V4
		}
		ip := net.ParseIP(ipStr)
		if ip == nil {
			_ = syscall.Close(tunFd)
			return fmt.Errorf("invalid h3 endpoint ip: %s", ipStr)
		}
		endpoint = &net.UDPAddr{IP: ip, Port: 443}
	}

	tunDev, err := newFdTunDevice(tunFd)
	if err != nil {
		_ = syscall.Close(tunFd)
		return err
	}

	ctx, cancel := context.WithCancel(context.Background())
	cfg := api.MaintainTunnelConfig{
		TLSConfig:         tlsCfg,
		KeepalivePeriod:   25 * time.Second,
		InitialPacketSize: 1242,
		Endpoint:          endpoint,
		Device:            tunDev,
		MTU:               defaultMTU,
		ReconnectDelay:    2 * time.Second,
		AlwaysReconnect:   true,
		UseHTTP2:          useHTTP2,
	}

	sessMu.Lock()
	sess = &activeSession{
		mode:    mode,
		tun:     tunDev,
		cancel:  cancel,
		started: time.Now(),
	}
	sessMu.Unlock()

	go api.MaintainTunnel(ctx, cfg)
	return nil
}

// StopTunnel stops the active MASQUE tunnel and closes its TUN fd.
func StopTunnel() {
	sessMu.Lock()
	s := sess
	sess = nil
	sessMu.Unlock()
	if s == nil {
		return
	}
	s.cancel()
	_ = s.tun.Close()
}

// GetStatsJSON returns current MASQUE tunnel state and byte counters as JSON.
func GetStatsJSON() string {
	sessMu.Lock()
	s := sess
	sessMu.Unlock()

	out := map[string]any{
		"running": false,
		"mode":    "",
		"rx":      int64(0),
		"tx":      int64(0),
	}
	if s != nil {
		out["running"] = true
		out["mode"] = s.mode
		out["rx"] = s.tun.rx.Load()
		out["tx"] = s.tun.tx.Load()
	}
	b, _ := json.Marshal(out)
	return string(b)
}

func stripPort(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" {
		return ""
	}
	if host, _, err := net.SplitHostPort(s); err == nil {
		return strings.Trim(host, "[]")
	}
	return strings.Trim(s, "[]")
}

func parsePrivateKey(b64 string) (*ecdsa.PrivateKey, error) {
	raw, err := base64.StdEncoding.DecodeString(strings.TrimSpace(b64))
	if err != nil {
		return nil, fmt.Errorf("decode private key: %w", err)
	}
	k, err := x509.ParseECPrivateKey(raw)
	if err != nil {
		return nil, fmt.Errorf("parse private key: %w", err)
	}
	return k, nil
}

func parsePublicKey(pemStr string) (*ecdsa.PublicKey, error) {
	block, _ := pem.Decode([]byte(pemStr))
	if block == nil {
		return nil, errors.New("decode endpoint public key PEM failed")
	}
	pub, err := x509.ParsePKIXPublicKey(block.Bytes)
	if err != nil {
		return nil, fmt.Errorf("parse endpoint public key: %w", err)
	}
	ecPub, ok := pub.(*ecdsa.PublicKey)
	if !ok {
		return nil, errors.New("endpoint public key is not ECDSA")
	}
	return ecPub, nil
}

func generateSelfSignedCert(privKey *ecdsa.PrivateKey) ([]byte, error) {
	serial, err := rand.Int(rand.Reader, new(big.Int).Lsh(big.NewInt(1), 128))
	if err != nil {
		return nil, fmt.Errorf("serial number: %w", err)
	}
	tmpl := &x509.Certificate{
		SerialNumber: serial,
		NotBefore:    time.Now().Add(-1 * time.Hour),
		NotAfter:     time.Now().Add(365 * 24 * time.Hour),
	}
	der, err := x509.CreateCertificate(rand.Reader, tmpl, tmpl, &privKey.PublicKey, privKey)
	if err != nil {
		return nil, fmt.Errorf("create self-signed cert: %w", err)
	}
	return der, nil
}

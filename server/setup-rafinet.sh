#!/usr/bin/env bash
# ==============================================================================
# RafiNet VPS Server Provisioning Script
# Target OS: Ubuntu 22.04 LTS / Ubuntu 24.04 LTS
# Description:
#   Hardens OpenSSH, provisions a restricted tunnel-only user with Ed25519 key,
#   installs Stunnel on port 443 for SSH-over-TLS (SNI & ALPN support),
#   enables Linux TCP BBR congestion control, configures UFW & fail2ban,
#   and outputs a JSON/QR-code profile ready for import into the RafiNet Android app.
# ==============================================================================

set -euo pipefail

# Color codes for clean output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
BOLD='\033[1m'
NC='\033[0m' # No Color

echo -e "${BLUE}${BOLD}======================================================${NC}"
echo -e "${CYAN}${BOLD}         RafiNet VPS Hardening & Setup Script         ${NC}"
echo -e "${BLUE}${BOLD}======================================================${NC}"

# 1. Root check
if [[ $EUID -ne 0 ]]; then
   echo -e "${RED}[ERROR] This script must be run as root or with sudo.${NC}" 
   exit 1
fi

# 2. Check Ubuntu version
if [ -f /etc/os-release ]; then
    . /etc/os-release
    if [[ "$ID" != "ubuntu" ]]; then
        echo -e "${YELLOW}[WARNING] This script is optimized for Ubuntu 22.04/24.04. Detected: $PRETTY_NAME.${NC}"
    fi
fi

# Configuration Variables (Customize as needed)
TUNNEL_USER="tunneluser"
STUNNEL_PORT=443
INTERNAL_SSH_PORT=22
SERVER_IP=$(curl -4 -s --max-time 5 https://api.ipify.org || curl -4 -s --max-time 5 https://ifconfig.me || hostname -I | awk '{print $1}')
SERVER_NAME="RafiNet-VPS-$(echo "$SERVER_IP" | tr '.' '-')"
SNI_DOMAIN="vpn.rafinet.internal"

echo -e "${GREEN}[*] Public IP detected:${NC} ${BOLD}${SERVER_IP}${NC}"
echo -e "${GREEN}[*] Tunnel user:${NC} ${BOLD}${TUNNEL_USER}${NC}"
echo -e "${GREEN}[*] Stunnel TLS Port:${NC} ${BOLD}${STUNNEL_PORT}${NC}"

# 3. Update packages & install dependencies
echo -e "\n${BLUE}[1/7] Updating package index and installing dependencies...${NC}"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq stunnel4 openssh-server openssl ufw fail2ban qrencode curl jq ca-certificates

# 4. Enable Linux TCP BBR Congestion Control & Network Optimization
echo -e "\n${BLUE}[2/7] Enabling Linux TCP BBR and low-latency network optimizations...${NC}"
cat << 'EOF' > /etc/sysctl.d/99-rafinet-bbr.conf
# TCP BBR Congestion Control
net.core.default_qdisc = fq
net.ipv4.tcp_congestion_control = bbr

# TCP buffer tuning for high-throughput mobile connections
net.ipv4.tcp_fastopen = 3
net.ipv4.tcp_keepalive_time = 60
net.ipv4.tcp_keepalive_intvl = 10
net.ipv4.tcp_keepalive_probes = 5
net.ipv4.tcp_fin_timeout = 15
net.core.rmem_max = 16777216
net.core.wmem_max = 16777216
net.ipv4.tcp_rmem = 4096 87380 16777216
net.ipv4.tcp_wmem = 4096 65536 16777216

# Protect against SYN flood attacks
net.ipv4.tcp_syncookies = 1
net.ipv4.tcp_max_syn_backlog = 8192
EOF

sysctl -p /etc/sysctl.d/99-rafinet-bbr.conf > /dev/null 2>&1 || true
echo -e "${GREEN}[✓] TCP BBR congestion control configured.${NC}"

# 5. Create restricted tunnel user with non-login shell
echo -e "\n${BLUE}[3/7] Creating restricted tunnel user: ${TUNNEL_USER}...${NC}"
if ! id "$TUNNEL_USER" &>/dev/null; then
    useradd -m -d "/home/$TUNNEL_USER" -s /usr/sbin/nologin "$TUNNEL_USER"
fi

USER_SSH_DIR="/home/$TUNNEL_USER/.ssh"
mkdir -p "$USER_SSH_DIR"
chmod 700 "$USER_SSH_DIR"

# Generate Ed25519 key pair for client
KEY_FILE="/tmp/rafinet_ed25519"
rm -f "$KEY_FILE" "$KEY_FILE.pub"
ssh-keygen -t ed25519 -f "$KEY_FILE" -N "" -C "rafinet-mobile-client" > /dev/null

CLIENT_PRIVATE_KEY=$(cat "$KEY_FILE")
CLIENT_PUBLIC_KEY=$(cat "$KEY_FILE.pub")

# Put public key into authorized_keys with strict restrictions
# Permits TCP port forwarding while completely forbidding interactive PTY, X11, agent forwarding
echo "no-pty,no-X11-forwarding,no-agent-forwarding,permitopen=\"*:*\" $CLIENT_PUBLIC_KEY" > "$USER_SSH_DIR/authorized_keys"
chmod 600 "$USER_SSH_DIR/authorized_keys"
chown -R "$TUNNEL_USER:$TUNNEL_USER" "/home/$TUNNEL_USER"
rm -f "$KEY_FILE" "$KEY_FILE.pub"
echo -e "${GREEN}[✓] Restricted tunnel user and Ed25519 credentials configured.${NC}"

# 6. Harden OpenSSH Daemon configuration
echo -e "\n${BLUE}[4/7] Hardening OpenSSH Server configuration...${NC}"
mkdir -p /etc/ssh/sshd_config.d/
cat << 'EOF' > /etc/ssh/sshd_config.d/99-rafinet.conf
# RafiNet OpenSSH Hardening
AllowTcpForwarding yes
GatewayPorts no
X11Forwarding no
PermitTunnel no
ClientAliveInterval 30
ClientAliveCountMax 3
TCPKeepAlive yes
Compression delayed

# Authentication controls
PubkeyAuthentication yes
MaxAuthTries 4
MaxSessions 10
EOF

systemctl restart sshd || systemctl restart ssh
echo -e "${GREEN}[✓] OpenSSH daemon hardened and restarted.${NC}"

# 7. Configure Stunnel on port 443 for SSH-over-TLS
echo -e "\n${BLUE}[5/7] Configuring Stunnel (TLS on port 443 -> SSH 127.0.0.1:22)...${NC}"
CERT_DIR="/etc/stunnel"
mkdir -p "$CERT_DIR"

# Generate strong self-signed ECDSA (prime256v1) certificate for TLS wrapper
openssl req -x509 -nodes -newkey ec:<(openssl ecparam -name prime256v1) \
    -keyout "$CERT_DIR/rafinet.key" \
    -out "$CERT_DIR/rafinet.crt" \
    -days 3650 \
    -subj "/CN=${SNI_DOMAIN}/O=RafiNet/C=US" > /dev/null 2>&1

cat "$CERT_DIR/rafinet.key" "$CERT_DIR/rafinet.crt" > "$CERT_DIR/rafinet.pem"
chmod 600 "$CERT_DIR/rafinet.pem" "$CERT_DIR/rafinet.key"

cat << EOF > /etc/stunnel/stunnel.conf
pid = /var/run/stunnel4/stunnel.pid
setuid = stunnel4
setgid = stunnel4

socket = l:TCP_NODELAY=1
socket = r:TCP_NODELAY=1

[ssh-tls]
accept = 0.0.0.0:${STUNNEL_PORT}
connect = 127.0.0.1:${INTERNAL_SSH_PORT}
cert = /etc/stunnel/rafinet.pem
sslVersion = TLSv1.3, TLSv1.2
ciphers = HIGH:!aNULL:!MD5:!RC4
EOF

# Enable Stunnel daemon in /etc/default/stunnel4 if present
if [ -f /etc/default/stunnel4 ]; then
    sed -i 's/ENABLED=0/ENABLED=1/g' /etc/default/stunnel4
fi

systemctl enable stunnel4 > /dev/null 2>&1 || true
systemctl restart stunnel4
echo -e "${GREEN}[✓] Stunnel listening on port 443 with TLS wrapper.${NC}"

# 8. Configure UFW Firewall & Fail2ban
echo -e "\n${BLUE}[6/7] Configuring UFW Firewall and fail2ban...${NC}"
ufw --force reset > /dev/null
ufw default deny incoming > /dev/null
ufw default allow outgoing > /dev/null

# Allow Stunnel 443 and keep SSH port open for administration
ufw allow 443/tcp comment 'RafiNet Stunnel TLS' > /dev/null
ufw allow ${INTERNAL_SSH_PORT}/tcp comment 'SSH Administration' > /dev/null
ufw --force enable > /dev/null

# Configure fail2ban
cat << 'EOF' > /etc/fail2ban/jail.local
[DEFAULT]
bantime = 1h
findtime = 10m
maxretry = 5

[sshd]
enabled = true
port = ssh
EOF

systemctl enable fail2ban > /dev/null 2>&1 || true
systemctl restart fail2ban > /dev/null 2>&1 || true
echo -e "${GREEN}[✓] UFW firewall and fail2ban activated.${NC}"

# 9. Output Client Configuration JSON and QR Code
echo -e "\n${BLUE}[7/7] Generating RafiNet client configuration...${NC}"

# Escape newlines in private key for JSON formatting
ESCAPED_KEY=$(echo "$CLIENT_PRIVATE_KEY" | awk '{printf "%s\\n", $0}')

PROFILE_JSON=$(cat << EOF
{
  "name": "${SERVER_NAME}",
  "host": "${SERVER_IP}",
  "port": ${STUNNEL_PORT},
  "username": "${TUNNEL_USER}",
  "authType": "PRIVATE_KEY",
  "privateKey": "${ESCAPED_KEY}",
  "password": "",
  "passphrase": "",
  "useTls": true,
  "sni": "${SNI_DOMAIN}",
  "customPayload": "",
  "countryCode": "US"
}
EOF
)

# Create stunnel:// URL
BASE64_PAYLOAD=$(echo "$PROFILE_JSON" | base64 -w 0)
STUNNEL_URI="stunnel://${BASE64_PAYLOAD}"

echo -e "\n${GREEN}${BOLD}======================================================${NC}"
echo -e "${GREEN}${BOLD}       RafiNet VPS Setup Complete Successfully!       ${NC}"
echo -e "${GREEN}${BOLD}======================================================${NC}\n"

echo -e "${BOLD}1. Client Profile JSON (Copy and paste into App -> Add Server -> Import):${NC}\n"
echo -e "${CYAN}${PROFILE_JSON}${NC}\n"

echo -e "${BOLD}2. QR Code (Scan in RafiNet app via Add Server -> Scan QR):${NC}\n"
qrencode -t ANSIUTF8 "$STUNNEL_URI"

echo -e "\n${BOLD}Direct URI:${NC}"
echo -e "${YELLOW}${STUNNEL_URI}${NC}\n"
echo -e "${GREEN}Keep this terminal output saved securely! Your Ed25519 private key is displayed above.${NC}"

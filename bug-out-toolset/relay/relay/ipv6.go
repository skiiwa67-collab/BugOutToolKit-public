package relay

import "net"

// GlobalIPv6 self-detects a global-unicast IPv6 on this host from local interface addresses only (section 10.5:
// assume CGNAT, no third-party lookup). Excludes link-local, ULA (fc00::/7), loopback, 6to4/Teredo/documentation.
func GlobalIPv6(addrs []net.Addr) []net.IP {
	var out []net.IP
	_, ula, _ := net.ParseCIDR("fc00::/7")
	_, teredo, _ := net.ParseCIDR("2001::/32")
	_, doc, _ := net.ParseCIDR("2001:db8::/32")
	_, six4, _ := net.ParseCIDR("2002::/16")
	for _, a := range addrs {
		n, ok := a.(*net.IPNet)
		if !ok || n.IP.To4() != nil || n.IP.To16() == nil {
			continue
		}
		ip := n.IP
		if !ip.IsGlobalUnicast() || ula.Contains(ip) || teredo.Contains(ip) || doc.Contains(ip) || six4.Contains(ip) {
			continue
		}
		out = append(out, ip)
	}
	return out
}

func HostGlobalIPv6() []net.IP { a, _ := net.InterfaceAddrs(); return GlobalIPv6(a) }

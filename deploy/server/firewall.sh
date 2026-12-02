#!/usr/bin/env bash
# Host firewall: only SSH, HTTP and HTTPS reach the host. Idempotent, and safe to rerun.
# Published container ports go through FORWARD, not INPUT, so this chain never blocks Docker.
set -euo pipefail

chain=BOULEPLAN-INPUT

apply() {
  local ipt=$1 icmp=$2
  command -v "$ipt" > /dev/null || return 0
  # IPv6 may be disabled in the kernel; IPv4 failing must stay an error.
  [[ $ipt == ip6tables ]] && ! ip6tables -L INPUT -n > /dev/null 2>&1 && return 0
  "$ipt" -N "$chain" 2> /dev/null || true
  "$ipt" -F "$chain"
  "$ipt" -A "$chain" -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT
  "$ipt" -A "$chain" -i lo -j ACCEPT
  "$ipt" -A "$chain" -p "$icmp" -j ACCEPT
  "$ipt" -A "$chain" -p tcp -m multiport --dports 22,80,443 -j ACCEPT
  "$ipt" -A "$chain" -p udp --dport 443 -j ACCEPT
  "$ipt" -A "$chain" -j DROP
  # First in INPUT, ahead of whatever the image shipped (Oracle's ends in REJECT).
  "$ipt" -C INPUT -j "$chain" 2> /dev/null || "$ipt" -I INPUT 1 -j "$chain"
}

apply iptables icmp
apply ip6tables ipv6-icmp

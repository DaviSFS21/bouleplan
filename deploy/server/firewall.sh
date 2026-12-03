#!/usr/bin/env bash
# Host firewall, idempotent and safe to rerun.
#   (no argument)  INPUT: only SSH, HTTP and HTTPS reach the host itself.
#   docker         DOCKER-USER: published container ports are DNATed and go through FORWARD, not INPUT,
#                  so only new connections to the original ports 80/tcp, 443/tcp and 443/udp may enter
#                  from the public interface. Container-to-container and outbound traffic is untouched.
set -euo pipefail

input_chain=BOULEPLAN-INPUT
docker_chain=BOULEPLAN-DOCKER

# Skips ip6tables when IPv6 is off in the kernel; IPv4 failing stays an error.
usable() {
  command -v "$1" > /dev/null || return 1
  [[ $1 == iptables ]] || "$1" -L INPUT -n > /dev/null 2>&1
}

apply_input() {
  local ipt=$1 icmp=$2
  usable "$ipt" || return 0
  "$ipt" -N "$input_chain" 2> /dev/null || true
  "$ipt" -F "$input_chain"
  "$ipt" -A "$input_chain" -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT
  "$ipt" -A "$input_chain" -i lo -j ACCEPT
  "$ipt" -A "$input_chain" -p "$icmp" -j ACCEPT
  "$ipt" -A "$input_chain" -p tcp -m multiport --dports 22,80,443 -j ACCEPT
  "$ipt" -A "$input_chain" -p udp --dport 443 -j ACCEPT
  "$ipt" -A "$input_chain" -j DROP
  # First in INPUT, ahead of whatever the image shipped (Oracle's ends in REJECT).
  "$ipt" -C INPUT -j "$input_chain" 2> /dev/null || "$ipt" -I INPUT 1 -j "$input_chain"
}

# The interface of the default route; right after boot the route can take a moment to appear.
public_interface() {
  local dev
  for _ in $(seq 1 30); do
    dev=$(ip -4 route show default | awk '{for (i = 1; i < NF; i++) if ($i == "dev") { print $(i + 1); exit }}')
    if [[ -n $dev ]]; then echo "$dev"; return 0; fi
    sleep 1
  done
  echo "error: no default route, cannot tell the public interface" >&2
  return 1
}

apply_docker() {
  local pub
  usable iptables || return 0
  pub=$(public_interface)
  # Docker keeps an existing DOCKER-USER chain across restarts and only adds the jump from FORWARD;
  # creating the chain first is safe when this runs before Docker has started.
  iptables -N DOCKER-USER 2> /dev/null || true
  # Declaring the chain in iptables-restore replaces its rules in one atomic step.
  iptables-restore --noflush << RULES
*filter
:$docker_chain - [0:0]
-A $docker_chain -m conntrack --ctstate RELATED,ESTABLISHED -j RETURN
-A $docker_chain ! -i $pub -j RETURN
-A $docker_chain -p tcp -m conntrack --ctorigdstport 80 -j RETURN
-A $docker_chain -p tcp -m conntrack --ctorigdstport 443 -j RETURN
-A $docker_chain -p udp -m conntrack --ctorigdstport 443 -j RETURN
-A $docker_chain -j DROP
COMMIT
RULES
  iptables -C DOCKER-USER -j "$docker_chain" 2> /dev/null || iptables -I DOCKER-USER 1 -j "$docker_chain"
}

case ${1:-input} in
  input)
    apply_input iptables icmp
    apply_input ip6tables ipv6-icmp
    ;;
  docker) apply_docker ;;
  *) echo "usage: firewall.sh [input|docker]" >&2; exit 2 ;;
esac

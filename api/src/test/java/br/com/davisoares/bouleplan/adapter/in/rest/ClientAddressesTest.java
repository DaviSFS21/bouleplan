package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings({
  "PMD.AvoidUsingHardCodedIP",
  "PMD.AvoidDuplicateLiterals",
  "PMD.AvoidInstantiatingObjectsInLoops"
}) // the cases are the addresses
class ClientAddressesTest {

  private final ClientAddresses addresses =
      new ClientAddresses(List.of("127.0.0.1/32", "10.0.0.0/8", "::1", "fd00::/8"));

  @Test
  @DisplayName("without a trusted proxy the header is ignored")
  void ignoresHeaderFromUntrustedPeers() {
    assertThat(addresses.resolve("203.0.113.9", "1.2.3.4")).isEqualTo("203.0.113.9");
    assertThat(addresses.resolve("203.0.113.9", null)).isEqualTo("203.0.113.9");
    assertThat(addresses.resolve("10.1.2.3", null)).isEqualTo("10.1.2.3");
  }

  @Test
  @DisplayName("through a trusted proxy the client is the last hop that is not a proxy")
  void rightmostUntrusted() {
    assertThat(addresses.resolve("10.1.2.3", "198.51.100.7")).isEqualTo("198.51.100.7");
    assertThat(addresses.resolve("127.0.0.1", "6.6.6.6, 198.51.100.7")).isEqualTo("198.51.100.7");
    assertThat(addresses.resolve("127.0.0.1", "198.51.100.7, 10.0.0.9, 10.0.0.8"))
        .isEqualTo("198.51.100.7");
    assertThat(addresses.resolve("::1", "2001:db8::1")).isEqualTo("2001:db8::1");
    assertThat(addresses.resolve("fd00::5", "2001:db8::1, fd00::9")).isEqualTo("2001:db8::1");
  }

  @Test
  @DisplayName("a header made only of proxies gives its first hop; a junk rightmost hop, the peer")
  void fallsBack() {
    assertThat(addresses.resolve("127.0.0.1", "10.0.0.1, 10.0.0.2")).isEqualTo("10.0.0.1");
    assertThat(addresses.resolve("127.0.0.1", "not-an-ip")).isEqualTo("127.0.0.1");
    assertThat(addresses.resolve("127.0.0.1", "198.51.100.7, evil.example")).isEqualTo("127.0.0.1");
    assertThat(addresses.resolve("127.0.0.1", "")).isEqualTo("127.0.0.1");
  }

  @Test
  @DisplayName("a host name is not accepted as a trusted proxy")
  void refusesHostNames() {
    assertThatThrownBy(() -> new ClientAddresses(List.of("proxy.example")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("an IPv4 address never matches an IPv6 range")
  void familiesDoNotMix() {
    ClientAddresses v6Only = new ClientAddresses(List.of("fd00::/8"));

    assertThat(v6Only.resolve("10.0.0.1", "1.2.3.4")).isEqualTo("10.0.0.1");
  }

  @Test
  @DisplayName("a prefix length out of range fails when the configuration is read")
  void refusesBadPrefixLengths() {
    for (String bad : new String[] {"10.0.0.0/33", "::/129", "10.0.0.0/-1", "10.0.0.0/x"}) {
      assertThatThrownBy(() -> new ClientAddresses(List.of(bad)))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test
  @DisplayName("the longest valid prefix lengths are accepted")
  void acceptsEdgeLengths() {
    ClientAddresses all = new ClientAddresses(List.of("0.0.0.0/0", "::1/128"));

    assertThat(all.resolve("203.0.113.9", "1.2.3.4")).isEqualTo("1.2.3.4");
  }

  @Test
  @DisplayName("a single trusted hop is the client; junk left of a valid hop is never read")
  void leftmostAndJunk() {
    assertThat(addresses.resolve("127.0.0.1", "10.1.2.3")).isEqualTo("10.1.2.3");
    assertThat(addresses.resolve("127.0.0.1", "evil.example, 198.51.100.7"))
        .isEqualTo("198.51.100.7");
    assertThat(addresses.resolve("127.0.0.1", "junk,, 198.51.100.7, 10.0.0.2"))
        .isEqualTo("198.51.100.7");
    assertThat(addresses.resolve("127.0.0.1", "198.51.100.7,")).isEqualTo("127.0.0.1");
  }

  @Test
  @DisplayName(
      "only literal addresses count: host names made of hex letters and short forms do not")
  void onlyLiterals() {
    for (String junk :
        new String[] {
          "abc.de",
          "face.cafe",
          "1",
          "1.2.3",
          "1.2.3.4.5",
          "256.1.1.1",
          "01234.1.1.1",
          "1.2.3.-4",
          "+1.2.3.4",
          "1.2.3.4 5"
        }) {
      assertThat(addresses.resolve("127.0.0.1", junk)).as(junk).isEqualTo("127.0.0.1");
    }
    assertThat(addresses.resolve("127.0.0.1", "0.0.0.1, 255.255.255.255"))
        .isEqualTo("255.255.255.255");
    assertThat(addresses.resolve("127.0.0.1", "::ffff:198.51.100.7"))
        .isEqualTo("::ffff:198.51.100.7");
    assertThat(addresses.resolve("127.0.0.1", "fe80::zz")).isEqualTo("127.0.0.1");
  }

  @Test
  @DisplayName("a peer that is not a literal address is never trusted")
  void junkPeer() {
    assertThat(addresses.resolve("face.cafe", "198.51.100.7")).isEqualTo("face.cafe");
  }
}

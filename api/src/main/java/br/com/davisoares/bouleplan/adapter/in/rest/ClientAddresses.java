package br.com.davisoares.bouleplan.adapter.in.rest;

import io.quarkus.runtime.Startup;
import io.vertx.core.http.HttpServerRequest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Finds the client address. {@code X-Forwarded-For} counts only when the connection comes from a
 * trusted proxy, and then the address is the first hop, from the right, that is not a proxy.
 */
@Startup
@Singleton
public class ClientAddresses {

  private static final String FORWARDED_FOR = "X-Forwarded-For";
  private static final int BYTE_BITS = 8;
  private static final int IPV4_OCTETS = 4;
  private static final int MAX_OCTET = 255;

  private final List<Network> trusted;

  private record Network(InetAddress prefix, int bits) {

    boolean contains(byte[] address) {
      byte[] network = prefix.getAddress();
      boolean same = address.length == network.length;
      for (int bit = 0; same && bit < bits; bit++) {
        int mask = 0x80 >> (bit % BYTE_BITS);
        same = (address[bit / BYTE_BITS] & mask) == (network[bit / BYTE_BITS] & mask);
      }
      return same;
    }
  }

  /** Reads the trusted proxies: addresses or CIDR ranges; none configured means loopback only. */
  @Inject
  public ClientAddresses(
      @ConfigProperty(name = "bouleplan.proxy.trusted-addresses")
          Optional<List<String>> trustedAddresses) {
    this(trustedAddresses.orElse(List.of("127.0.0.1/32", "::1/128")));
  }

  ClientAddresses(List<String> trustedAddresses) {
    trusted = trustedAddresses.stream().map(ClientAddresses::network).toList();
  }

  private static Network network(String entry) {
    String[] parts = entry.strip().split("/", 2);
    byte[] prefix = literal(parts[0]).orElseThrow(() -> new IllegalArgumentException(entry));
    int max = prefix.length * BYTE_BITS;
    int bits = parts.length == 2 ? Integer.parseInt(parts[1]) : max;
    if (bits < 0 || bits > max) {
      throw new IllegalArgumentException("Prefix length out of range: " + entry);
    }
    try {
      return new Network(InetAddress.getByAddress(prefix), bits);
    } catch (UnknownHostException e) {
      throw new IllegalArgumentException(entry, e);
    }
  }

  /** The address of the client that made the request. */
  public String of(HttpServerRequest request) {
    List<String> lines = request.headers().getAll(FORWARDED_FOR);
    return resolve(
        request.remoteAddress().host(), lines.isEmpty() ? null : String.join(",", lines));
  }

  String resolve(String peer, String forwardedFor) {
    String client = peer;
    if (forwardedFor != null && isTrusted(peer)) {
      List<String> hops = Arrays.stream(forwardedFor.split(",", -1)).map(String::strip).toList();
      client = hops.get(0);
      // From the right, the first hop that is not a proxy is the client; what lies left of it is
      // whatever the client sent and is never read. A junk hop there cannot be trusted either.
      for (int i = hops.size() - 1; i >= 0; i--) {
        String hop = hops.get(i);
        Optional<byte[]> bytes = literal(hop);
        if (bytes.isEmpty()) {
          client = peer;
          break;
        }
        if (!isTrusted(bytes.get())) {
          client = hop;
          break;
        }
      }
    }
    return client;
  }

  private boolean isTrusted(String address) {
    return literal(address).map(this::isTrusted).orElse(false);
  }

  private boolean isTrusted(byte[] address) {
    return trusted.stream().anyMatch(network -> network.contains(address));
  }

  /** The bytes of a literal IPv4 (four decimal octets) or IPv6 address; never asks DNS. */
  private static Optional<byte[]> literal(String text) {
    return text.indexOf(':') >= 0 ? ipv6(text) : ipv4(text);
  }

  private static Optional<byte[]> ipv4(String text) {
    String[] octets = text.split("\\.", -1);
    Optional<byte[]> bytes = Optional.empty();
    if (octets.length == IPV4_OCTETS) {
      byte[] parsed = new byte[IPV4_OCTETS];
      boolean valid = true;
      for (int i = 0; valid && i < IPV4_OCTETS; i++) {
        valid = isOctet(octets[i]);
        if (valid) {
          parsed[i] = (byte) Integer.parseInt(octets[i]);
        }
      }
      bytes = valid ? Optional.of(parsed) : Optional.empty();
    }
    return bytes;
  }

  private static boolean isOctet(String text) {
    return !text.isEmpty()
        && text.length() <= 3
        && text.chars().allMatch(c -> c >= '0' && c <= '9')
        && Integer.parseInt(text) <= MAX_OCTET;
  }

  private static Optional<byte[]> ipv6(String text) {
    boolean plausible =
        text.chars().allMatch(c -> c == '.' || c == ':' || Character.digit(c, 16) >= 0);
    Optional<byte[]> bytes = Optional.empty();
    if (plausible) {
      try {
        // A text with a colon is parsed as an address and never looked up.
        bytes = Optional.of(InetAddress.getByName(text).getAddress());
      } catch (UnknownHostException e) {
        bytes = Optional.empty();
      }
    }
    return bytes;
  }
}

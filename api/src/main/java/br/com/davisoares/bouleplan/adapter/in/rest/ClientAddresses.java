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
      List<String> hops = Arrays.stream(forwardedFor.split(",")).map(String::strip).toList();
      boolean valid = hops.stream().allMatch(hop -> literal(hop).isPresent());
      client =
          valid
              ? hops.reversed().stream().filter(hop -> !isTrusted(hop)).findFirst().orElse(peer)
              : peer;
    }
    return client;
  }

  private boolean isTrusted(String address) {
    return literal(address)
        .map(bytes -> trusted.stream().anyMatch(network -> network.contains(bytes)))
        .orElse(false);
  }

  /** The bytes of an IP literal; never resolves a host name. */
  private static Optional<byte[]> literal(String text) {
    boolean plausible =
        !text.isEmpty()
            && text.chars().allMatch(c -> c == '.' || c == ':' || Character.digit(c, 16) >= 0);
    Optional<byte[]> bytes = Optional.empty();
    if (plausible) {
      try {
        bytes = Optional.of(InetAddress.getByName(text).getAddress());
      } catch (UnknownHostException e) {
        bytes = Optional.empty();
      }
    }
    return bytes;
  }
}

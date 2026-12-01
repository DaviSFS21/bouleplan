package br.com.davisoares.bouleplan.domain;

/** Small URL text helpers that avoid regular expressions on configuration or request text. */
public final class UrlText {

  private UrlText() {}

  /** The text without its trailing slashes. */
  public static String withoutTrailingSlashes(String url) {
    int end = url.length();
    while (end > 0 && url.charAt(end - 1) == '/') {
      end--;
    }
    return url.substring(0, end);
  }

  /** The text without a leading {@code http://} or {@code https://}. */
  public static String withoutScheme(String url) {
    int separator = url.indexOf("://");
    boolean web =
        "http".equals(url.substring(0, Math.max(separator, 0)))
            || "https".equals(url.substring(0, Math.max(separator, 0)));
    return web ? url.substring(separator + 3) : url;
  }
}

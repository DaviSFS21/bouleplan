package br.com.davisoares.bouleplan.adapter.out.mail;

/** The pt-BR sign-in email, as plain text and as simple HTML with the brand lockup. */
final class SignInEmail {

  static final String SUBJECT = "Seu acesso ao Bouléplan";

  private static final String NOT_ASKED = "Se você não pediu este acesso, ignore esta mensagem.";

  private SignInEmail() {}

  static String text(String link, String code) {
    return String.join(
        "\n",
        "Bouléplan",
        "",
        "Para entrar, abra o link abaixo (ele vale por 15 minutos e só pode ser usado uma vez):",
        "",
        link,
        "",
        "Se o link abrir em outro aplicativo, digite este código na tela de entrada: " + code,
        "",
        NOT_ASKED,
        "");
  }

  // Email clients ignore CSS variables, so the light tokens of the design system are inlined.
  static String html(String link, String code) {
    return String.join(
        "\n",
        "<!doctype html>",
        "<html lang=\"pt-BR\">",
        "<body style=\"margin:0;padding:24px;background:#F3ECDF;color:#352A1E;"
            + "font-family:Georgia,'Times New Roman',serif;\">",
        "<table role=\"presentation\" width=\"100%\" style=\"max-width:480px;margin:0 auto;\">",
        "<tr><td style=\"font-size:28px;font-weight:bold;padding-bottom:16px;\">"
            + "Boul<span style=\"color:#B2552E;\">é</span>plan</td></tr>",
        "<tr><td style=\"font-size:16px;line-height:1.5;\">",
        "<p>Para entrar, use o botão abaixo. Ele vale por 15 minutos e só pode ser usado uma"
            + " vez.</p>",
        "<p><a href=\""
            + escape(link)
            + "\" style=\"display:inline-block;padding:12px 24px;background:#B2552E;"
            + "color:#FFFFFF;text-decoration:none;border-radius:8px;\">Entrar</a></p>",
        "<p>Se o link abrir em outro aplicativo, digite este código na tela de entrada:</p>",
        "<p style=\"font-size:28px;letter-spacing:6px;font-weight:bold;\">" + escape(code) + "</p>",
        "<p style=\"color:#6B5F4F;font-size:14px;\">" + NOT_ASKED + "</p>",
        "</td></tr>",
        "</table>",
        "</body>",
        "</html>",
        "");
  }

  private static String escape(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;");
  }
}

package br.com.davisoares.bouleplan.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignInEmailTest {

  @Test
  @DisplayName("the text has the link, the code and the 15 minute notice in pt-BR")
  void text() {
    String text = SignInEmail.text("https://app.test/entrar/confirmar?token=abc", "123456");

    assertThat(text)
        .contains("https://app.test/entrar/confirmar?token=abc")
        .contains("código na tela de entrada: 123456")
        .contains("15 minutos");
  }

  @Test
  @DisplayName("the HTML escapes what it embeds")
  void htmlEscapes() {
    String html = SignInEmail.html("https://app.test/?a=1&b=\"2\"", "<123>");

    assertThat(html)
        .contains("href=\"https://app.test/?a=1&amp;b=&quot;2&quot;\"")
        .contains("&lt;123&gt;")
        .contains("lang=\"pt-BR\"");
  }
}

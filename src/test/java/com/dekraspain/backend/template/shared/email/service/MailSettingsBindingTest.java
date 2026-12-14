package com.dekraspain.backend.template.shared.email.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * The deployments set the mail settings as environment variables. Binds them the way Spring Boot does at start,
 * to check which names reach the SMTP client.
 */
class MailSettingsBindingTest {

  private static MailProperties bind(Map<String, Object> env) {
    StandardEnvironment environment = new StandardEnvironment();
    MutablePropertySources sources = environment.getPropertySources();
    sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
    sources.addFirst(new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, env));
    return new Binder(ConfigurationPropertySources.get(environment))
      .bind("spring.mail", MailProperties.class)
      .orElseGet(MailProperties::new);
  }

  @Test
  void correctedNamesReachTheSmtpClient() {
    MailProperties mail = bind(
      Map.of(
        "SPRING_MAIL_HOST", "smtp.ionos.de",
        "SPRING_MAIL_PORT", "587",
        "SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH", "true",
        "SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE", "true",
        "SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_REQUIRED", "true",
        "SPRING_MAIL_PROPERTIES_MAIL_SMTP_SSL_TRUST", "smtp.ionos.de",
        "SPRING_MAIL_PROPERTIES_MAIL_DEBUG", "false"
      )
    );

    assertEquals("smtp.ionos.de", mail.getHost());
    assertEquals(587, mail.getPort());
    assertEquals("true", mail.getProperties().get("mail.smtp.auth"));
    assertEquals("true", mail.getProperties().get("mail.smtp.starttls.enable"));
    assertEquals("true", mail.getProperties().get("mail.smtp.starttls.required"));
    assertEquals("smtp.ionos.de", mail.getProperties().get("mail.smtp.ssl.trust"));
    assertEquals("false", mail.getProperties().get("mail.debug"));
  }

  @Test
  void misspelledNamesUsedUntilNowAreIgnored() {
    MailProperties mail = bind(
      Map.of(
        "SPRING_MAIL_HOST", "smtp.ionos.de",
        "SPRING_MAIL_SMPT_AUTH", "true",
        "SPRING_MAIL_SMPT_START_TLS_ENABLE", "true"
      )
    );

    assertEquals("smtp.ionos.de", mail.getHost());
    assertTrue(mail.getProperties().isEmpty(), "SMPT names don't bind, so the client never logs in (530)");
  }
}

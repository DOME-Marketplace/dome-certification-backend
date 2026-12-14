package com.dekraspain.backend.template.shared.email.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Calendar;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Renders the provider e-mails as the tool sends them on DEV2, and writes each one to target/email-previews/
 * for a visual check.
 */
class EmailTemplatesTest {

  private static final String BASE_URL = "https://dome-certification.dome-marketplace-dev2.org";
  private static SpringTemplateEngine engine;

  @BeforeAll
  static void setUp() {
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
  }

  private static Date date(int year, int month, int day) {
    Calendar calendar = Calendar.getInstance(TimeZone.getDefault());
    calendar.clear();
    calendar.set(year, month - 1, day, 12, 0);
    return calendar.getTime();
  }

  private static String render(String template, Map<String, Object> variables) throws Exception {
    EmailService emailService = new EmailService();
    Context context = new Context();
    context.setVariable("baseUrl", BASE_URL);
    context.setVariable("marketplaceUrl", emailService.marketplaceUrl(BASE_URL));
    context.setVariables(variables);
    String html = engine.process(template, context);
    Path previews = Path.of("target", "email-previews");
    Files.createDirectories(previews);
    Files.writeString(previews.resolve(template + ".html"), html);
    return html;
  }

  private static void assertProviderLinks(String html) {
    assertTrue(html.contains(BASE_URL + "/assets/icon/DOME_Icon_White.png"), "logo from this environment");
    assertTrue(html.contains("href=\"https://dome-marketplace-dev2.org\""), "button goes to this environment's Marketplace");
    assertFalse(html.contains("dome-marketplace-sbx.org"), "no SBX address");
    assertFalse(html.contains("/dashboard"), "no link to the certifier dashboard");
  }

  @Test
  void marketplaceUrlIsThisToolsDomain() {
    EmailService emailService = new EmailService();
    assertEquals("https://dome-marketplace.eu", emailService.marketplaceUrl("https://dome-certification.dome-marketplace.eu"));
    assertEquals("https://dome-marketplace-sbx.org", emailService.marketplaceUrl("https://dome-certification.dome-marketplace-sbx.org"));
  }

  @Test
  void inProgress() throws Exception {
    String html = render("email-in_progress", EmailService.productVariables("Quobis Phone", "1.0", null, null));
    assertProviderLinks(html);
    assertTrue(html.contains("Quobis Phone 1.0"));
  }

  @Test
  void validatedShowsTheExpiryDate() throws Exception {
    String html = render("email-validated", EmailService.productVariables("Quobis Phone", "1.0", date(2027, 12, 11), null));
    assertProviderLinks(html);
    assertTrue(html.contains("Quobis Phone 1.0"));
    assertTrue(html.contains("11 December 2027"));
  }

  @Test
  void rejectedShowsTheReason() throws Exception {
    String html = render(
      "email-rejected",
      EmailService.productVariables("Quobis Phone", "1.0", null, "CS-6 is answered N/A; the form needs Yes or No.")
    );
    assertProviderLinks(html);
    assertTrue(html.contains("CS-6 is answered N/A; the form needs Yes or No."));
  }

  @Test
  void rejectedWithoutReasonLeavesTheLineOut() throws Exception {
    String html = render("email-rejected", EmailService.productVariables("Quobis Phone", "1.0", null, null));
    assertFalse(html.contains("Reason:"));
  }

  @Test
  void expiryWarningAndExpired() throws Exception {
    Map<String, Object> variables = EmailService.productVariables("Quobis Phone", "1.0", date(2027, 12, 11), null);
    String warning = render("email-2month-warning", variables);
    assertProviderLinks(warning);
    assertTrue(warning.contains("expires on <strong>11 December 2027</strong>"));
    String expired = render("email-expirated-warning", variables);
    assertProviderLinks(expired);
    assertTrue(expired.contains("expired on <strong>11 December 2027</strong>"));
  }
}

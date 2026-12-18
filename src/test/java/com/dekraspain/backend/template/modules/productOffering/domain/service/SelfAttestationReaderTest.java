package com.dekraspain.backend.template.modules.productOffering.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dekraspain.backend.template.modules.productOffering.domain.model.SelfAttestationSummary;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SelfAttestationReaderTest {

  private static final String SPEC = "urn:ngsi-ld:product-specification:7a21f3c0-0001";

  // All 38 form codes; the 24 mandatory ones "yes", the rest as given.
  private static String answers(String rest) {
    String mandatory = SelfAttestationReader.MANDATORY_CODES.stream()
        .map(c -> "\"" + c + "\": \"yes\"")
        .collect(Collectors.joining(", "));
    return "{" + mandatory + (rest.isEmpty() ? "" : ", " + rest) + "}";
  }

  private static final String OTHERS_NO = "\"CS-20\": \"no\", \"PT-1\": \"no\", \"PT-2\": \"no\","
      + " \"ST-1\": \"no\", \"ST-2\": \"no\", \"ST-3\": \"no\", \"ST-4\": \"no\","
      + " \"EC-1\": \"no\", \"EC-2\": \"no\", \"EC-3\": \"no\", \"EC-4\": \"no\","
      + " \"EC-5\": \"no\", \"EC-6\": \"no\", \"EC-7\": \"no\"";

  private static String form(String answersJson) {
    return "{\"schemaVersion\": \"1.0\", \"selfAttestation\": {"
        + "\"formVersion\": \"2026-04-08\", \"rulesVersion\": \"CD25.03\", \"date\": \"2026-11-20\","
        + "\"signatory\": {\"name\": \"Ana\", \"surname\": \"García\", \"email\": \"ana@provider.example\","
        + " \"capacity\": \"Legal Entity Appointed Representative\"},"
        + "\"company\": {\"legalName\": \"Provider S.L.\", \"vatId\": \"VATES-B12345678\"},"
        + "\"offering\": {\"name\": \"Managed Kubernetes\", \"productSpecificationId\": \"" + SPEC + "\"},"
        + "\"answers\": " + answersJson + ", \"declarationsAccepted\": true},"
        + "\"certificates\": [{\"scheme\": \"ISO 27001\"}], \"futureField\": 42}";
  }

  private static SelfAttestationSummary read(String json) {
    Optional<SelfAttestationSummary> r =
        SelfAttestationReader.read(json.getBytes(StandardCharsets.UTF_8), "7a21f3c0-0001");
    assertTrue(r.isPresent(), "expected a self-attestation");
    return r.get();
  }

  @Test
  void completeFormIsReadWithoutWarnings() {
    SelfAttestationSummary s = read(form(answers(OTHERS_NO)));

    assertEquals(38, s.getAnswers().size());
    assertEquals(List.copyOf(s.getAnswers().keySet()), SelfAttestationReader.FORM_CODES);
    assertEquals("yes", s.getAnswers().get("CS-19"));
    assertEquals("no", s.getAnswers().get("CS-20"));
    assertEquals("Ana García", s.getSignatoryName());
    assertEquals("ana@provider.example", s.getSignatoryEmail());
    assertEquals("2026-11-20", s.getDate());
    assertEquals("VATES-B12345678", s.getCompanyVatId());
    assertEquals("1.0", s.getSchemaVersion());
    assertTrue(s.getDeclarationsAccepted());
    assertTrue(s.getWarnings().isEmpty(), () -> "unexpected warnings: " + s.getWarnings());
  }

  @Test
  void flatFileWithAnswersAtTheTopLevelIsAccepted() {
    String flat = "{\"date\": \"2026-11-20\", \"declarationsAccepted\": true,"
        + " \"signatory\": {\"email\": \"a@b.example\"}, \"answers\": " + answers(OTHERS_NO) + "}";
    SelfAttestationSummary s = read(flat);
    assertEquals(38, s.getAnswers().size());
    assertTrue(s.getWarnings().isEmpty(), () -> "unexpected warnings: " + s.getWarnings());
  }

  @Test
  void codesAndValuesAreNormalised() {
    String loose = "{\"answers\": {\"dp 1\": \"YES\", \"CS_02\": true, \"cs-3\": \"Yes.\", \"PT-1\": \"n\", \"ST-1\": false}}";
    SelfAttestationSummary s = read(loose);
    assertEquals("yes", s.getAnswers().get("DP-1"));
    assertEquals("yes", s.getAnswers().get("CS-2"));
    assertEquals("yes", s.getAnswers().get("CS-3"));
    assertEquals("no", s.getAnswers().get("PT-1"));
    assertEquals("no", s.getAnswers().get("ST-1"));
  }

  @Test
  void arrayOfAnswersIsAccepted() {
    String array = "{\"answers\": [{\"code\": \"DP-1\", \"answer\": \"yes\"}, {\"code\": \"PT-2\", \"value\": \"no\"}]}";
    SelfAttestationSummary s = read(array);
    assertEquals("yes", s.getAnswers().get("DP-1"));
    assertEquals("no", s.getAnswers().get("PT-2"));
  }

  @Test
  void qualifiedAnswerCountsAsNoAndKeepsTheWording() {
    SelfAttestationSummary s = read(form(answers(OTHERS_NO.replace("\"PT-1\": \"no\"",
        "\"PT-1\": \"Depending on the requirements of the Client (Yes)\""))));
    assertEquals("no", s.getAnswers().get("PT-1"));
    assertEquals("Depending on the requirements of the Client (Yes)", s.getRemarks().get("PT-1"));
    assertTrue(s.getWarnings().stream().anyMatch(w -> w.startsWith("PT-1:")));
  }

  @Test
  void missingCodesMandatoryNoAndOtherProblemsBecomeWarnings() {
    String json = "{\"selfAttestation\": {\"answers\": {\"DP-1\": \"no\", \"XX-9\": \"yes\", \"CS-99\": \"yes\"},"
        + " \"offering\": {\"productSpecificationId\": \"urn:ngsi-ld:product-specification:other\"}}}";
    SelfAttestationSummary s = read(json);
    String all = String.join(" | ", s.getWarnings());
    assertTrue(all.contains("Missing answers (counted as no): DP-2"), all);
    assertTrue(all.contains("Mandatory criteria not answered yes: DP-1"), all);
    assertTrue(all.contains("Unreadable criterion code ignored: XX-9"), all);
    assertTrue(all.contains("Codes not on the form (ignored): CS-99"), all);
    assertTrue(all.contains("No signatory e-mail"), all);
    assertTrue(all.contains("No signature date"), all);
    assertTrue(all.contains("Closing declarations not accepted"), all);
    assertTrue(all.contains("Form is for another product specification"), all);
    assertFalse(s.getAnswers().containsKey("CS-99"));
  }

  @Test
  void jsonWithoutAnswersOrInvalidJsonIsNotASelfAttestation() {
    assertTrue(SelfAttestationReader.read("{\"certificates\": []}".getBytes(), SPEC).isEmpty());
    assertTrue(SelfAttestationReader.read("[1, 2]".getBytes(), SPEC).isEmpty());
    assertTrue(SelfAttestationReader.read("%PDF-1.7 binary".getBytes(), SPEC).isEmpty());
  }

  @Test
  void recreatedJsonKeepsItsSourcePdf() {
    String json = "{\"selfAttestation\": {\"answers\": {\"DP-1\": \"yes\"},"
        + " \"source\": {\"type\": \"pdf-recreation\", \"file\": \"Beia_form.pdf\", \"sha256\": \"4d4d64e9\"},"
        + " \"remarks\": {\"CS-6\": \"N/A (all cloud)\"}}}";
    SelfAttestationSummary s = read(json);
    assertEquals("Beia_form.pdf", s.getSourceFile());
    assertEquals("4d4d64e9", s.getSourceSha256());
    assertEquals("N/A (all cloud)", s.getRemarks().get("CS-6"));
  }

  @Test
  void storedFormRoundTrips() {
    SelfAttestationSummary s = read(form(answers(OTHERS_NO)));
    SelfAttestationSummary back = SelfAttestationReader.fromStored(SelfAttestationReader.toStored(s));
    assertEquals(s, back);
    assertNull(SelfAttestationReader.fromStored(null));
    assertNull(SelfAttestationReader.fromStored("not json"));
  }

  @Test
  void candidateByNameOrContentType() {
    assertTrue(SelfAttestationReader.isCandidate("certification-request.json", null));
    assertTrue(SelfAttestationReader.isCandidate("form", "application/json"));
    assertFalse(SelfAttestationReader.isCandidate("form.pdf", "application/pdf"));
  }
}

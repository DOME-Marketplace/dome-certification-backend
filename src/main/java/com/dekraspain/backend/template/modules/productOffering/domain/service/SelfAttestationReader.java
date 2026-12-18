package com.dekraspain.backend.template.modules.productOffering.domain.service;

import com.dekraspain.backend.template.modules.productOffering.domain.model.SelfAttestationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a self-attestation sent as JSON: the Marketplace form ("certification-request.json",
 * answers under "selfAttestation") or a flat file with the answers at the top level. Reads
 * defensively: unknown fields are ignored, codes and answer values are normalised, and anything
 * odd becomes a warning for the certifier rather than an error. A file that isn't a
 * self-attestation returns empty and is kept as an ordinary document.
 */
public final class SelfAttestationReader {

  public static final String DOCUMENT_KIND = "SELF_ATTESTATION_JSON";

  // The 38 criteria of the signed form, in form order.
  public static final List<String> FORM_CODES = List.of(
    "DP-1", "DP-2", "DP-3", "DP-4", "DP-5",
    "CS-1", "CS-2", "CS-3", "CS-4", "CS-5", "CS-6", "CS-7", "CS-8", "CS-9", "CS-10",
    "CS-11", "CS-12", "CS-13", "CS-14", "CS-15", "CS-16", "CS-17", "CS-18", "CS-19", "CS-20",
    "PT-1", "PT-2",
    "ST-1", "ST-2", "ST-3", "ST-4",
    "EC-1", "EC-2", "EC-3", "EC-4", "EC-5", "EC-6", "EC-7"
  );

  // Pre-marked "yes" on the form (green ribbon): a "no" makes the offering ineligible.
  public static final List<String> MANDATORY_CODES = FORM_CODES.subList(0, 24);

  private static final Pattern CODE = Pattern.compile("^(DP|CS|PT|ST|EC)\\s*[-_ ]?\\s*0*(\\d{1,2})$");
  private static final Set<String> YES = Set.of("yes", "y", "true", "si", "sí", "oui", "ja");
  private static final Set<String> NO = Set.of("no", "n", "false", "non", "nein");
  private static final String URN_PREFIX = "urn:ngsi-ld:product-specification:";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private SelfAttestationReader() {}

  /** Worth trying to read: a .json file name or a JSON content type. */
  public static boolean isCandidate(String fileName, String contentType) {
    boolean jsonName = fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".json");
    boolean jsonType = contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json");
    return jsonName || jsonType;
  }

  /**
   * Reads the file. Empty when it isn't JSON or holds no answers.
   *
   * @param expectedSpecId the request's product specification ID, with or without the URN prefix;
   *     a mismatch with the form's offering becomes a warning
   */
  public static Optional<SelfAttestationSummary> read(byte[] content, String expectedSpecId) {
    JsonNode root;
    try {
      root = MAPPER.readTree(content);
    } catch (IOException e) {
      return Optional.empty();
    }
    if (root == null || !root.isObject()) {
      return Optional.empty();
    }
    JsonNode sa = root.path("selfAttestation").isObject() ? root.path("selfAttestation") : root;
    JsonNode answersNode = sa.path("answers");
    if (!answersNode.isObject() && !answersNode.isArray()) {
      return Optional.empty();
    }

    List<String> warnings = new ArrayList<>();
    Map<String, String> remarks = new LinkedHashMap<>();
    Map<String, String> found = new LinkedHashMap<>();
    readAnswers(answersNode, found, remarks, warnings);
    readRemarks(sa.path("remarks"), remarks);

    // Form order first, then any unknown codes as they came.
    Map<String, String> answers = new LinkedHashMap<>();
    List<String> missing = new ArrayList<>();
    for (String code : FORM_CODES) {
      if (found.containsKey(code)) {
        answers.put(code, found.get(code));
      } else {
        missing.add(code);
      }
    }
    List<String> unknown = new ArrayList<>();
    for (Map.Entry<String, String> e : found.entrySet()) {
      if (!FORM_CODES.contains(e.getKey())) {
        unknown.add(e.getKey());
      }
    }
    if (!missing.isEmpty()) {
      warnings.add("Missing answers (counted as no): " + String.join(", ", missing));
    }
    if (!unknown.isEmpty()) {
      warnings.add("Codes not on the form (ignored): " + String.join(", ", unknown));
    }
    List<String> mandatoryNo = new ArrayList<>();
    for (String code : MANDATORY_CODES) {
      if (!"yes".equals(answers.get(code))) {
        mandatoryNo.add(code);
      }
    }
    if (!mandatoryNo.isEmpty()) {
      warnings.add("Mandatory criteria not answered yes: " + String.join(", ", mandatoryNo));
    }

    JsonNode signatory = sa.path("signatory");
    String name = joinNonBlank(text(signatory, "name"), text(signatory, "surname"));
    String email = text(signatory, "email");
    if (email == null) {
      warnings.add("No signatory e-mail");
    }
    String date = text(sa, "date");
    if (date == null) {
      warnings.add("No signature date");
    }

    JsonNode declarations = sa.path("declarationsAccepted");
    Boolean declarationsAccepted = declarations.isBoolean() ? declarations.booleanValue() : null;
    if (!Boolean.TRUE.equals(declarationsAccepted)) {
      warnings.add("Closing declarations not accepted");
    }

    String specId = text(sa.path("offering"), "productSpecificationId");
    if (specId != null && expectedSpecId != null && !stripUrn(specId).equals(stripUrn(expectedSpecId))) {
      warnings.add("Form is for another product specification: " + specId);
    }

    JsonNode source = sa.path("source");
    String schemaVersion = text(root, "schemaVersion");

    return Optional.of(
      SelfAttestationSummary
        .builder()
        .schemaVersion(schemaVersion)
        .formVersion(text(sa, "formVersion"))
        .rulesVersion(text(sa, "rulesVersion"))
        .date(date)
        .signatoryName(name)
        .signatoryEmail(email)
        .signatoryCapacity(text(signatory, "capacity"))
        .companyLegalName(text(sa.path("company"), "legalName"))
        .companyVatId(text(sa.path("company"), "vatId"))
        .offeringName(text(sa.path("offering"), "name"))
        .productSpecificationId(specId)
        .answers(answers)
        .remarks(remarks)
        .declarationsAccepted(declarationsAccepted)
        .sourceFile(text(source, "file"))
        .sourceSha256(text(source, "sha256"))
        .warnings(warnings)
        .build()
    );
  }

  /** Serialised form stored on the compliance profile. */
  public static String toStored(SelfAttestationSummary summary) {
    try {
      return MAPPER.writeValueAsString(summary);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Cannot serialise self-attestation summary", e);
    }
  }

  /** Reads back what {@link #toStored} wrote; null for null, blank or unreadable input. */
  public static SelfAttestationSummary fromStored(String stored) {
    if (stored == null || stored.isBlank()) {
      return null;
    }
    try {
      return MAPPER.readValue(stored, SelfAttestationSummary.class);
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  /** "cs 1", "CS-01", "cs_1" -> "CS-1"; null when it isn't a criterion code. */
  static String normaliseCode(String raw) {
    if (raw == null) {
      return null;
    }
    Matcher m = CODE.matcher(raw.trim().toUpperCase(Locale.ROOT));
    return m.matches() ? m.group(1) + "-" + Integer.parseInt(m.group(2)) : null;
  }

  /** "yes" / "no", or null when the value is neither. */
  static String normaliseAnswer(JsonNode value) {
    if (value == null || value.isNull() || value.isMissingNode()) {
      return null;
    }
    if (value.isBoolean()) {
      return value.booleanValue() ? "yes" : "no";
    }
    String v = value.asText("").trim().toLowerCase(Locale.ROOT);
    if (v.endsWith(".")) {
      v = v.substring(0, v.length() - 1).trim();
    }
    if (YES.contains(v)) {
      return "yes";
    }
    if (NO.contains(v)) {
      return "no";
    }
    return null;
  }

  // Accepts {"DP-1": "yes", ...} or [{"code": "DP-1", "answer": "yes"}, ...].
  private static void readAnswers(
    JsonNode node,
    Map<String, String> found,
    Map<String, String> remarks,
    List<String> warnings
  ) {
    if (node.isObject()) {
      Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
      while (fields.hasNext()) {
        Map.Entry<String, JsonNode> f = fields.next();
        addAnswer(f.getKey(), f.getValue(), found, remarks, warnings);
      }
    } else {
      for (JsonNode item : node) {
        JsonNode value = item.has("answer") ? item.get("answer") : item.path("value");
        addAnswer(item.path("code").asText(null), value, found, remarks, warnings);
      }
    }
  }

  private static void addAnswer(
    String rawCode,
    JsonNode value,
    Map<String, String> found,
    Map<String, String> remarks,
    List<String> warnings
  ) {
    String code = normaliseCode(rawCode);
    if (code == null) {
      if (rawCode != null && !rawCode.isBlank()) {
        warnings.add("Unreadable criterion code ignored: " + rawCode);
      }
      return;
    }
    String answer = normaliseAnswer(value);
    if (answer == null) {
      String original = value == null ? "" : value.asText("");
      remarks.put(code, original);
      warnings.add(code + ": answer \"" + original + "\" is not yes or no (counted as no)");
      answer = "no";
    }
    if (found.containsKey(code) && !found.get(code).equals(answer)) {
      warnings.add(code + ": answered twice with different values (counted as no)");
      answer = "no";
    }
    found.put(code, answer);
  }

  private static void readRemarks(JsonNode node, Map<String, String> remarks) {
    if (!node.isObject()) {
      return;
    }
    Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
    while (fields.hasNext()) {
      Map.Entry<String, JsonNode> f = fields.next();
      String code = normaliseCode(f.getKey());
      if (code != null && f.getValue().isTextual()) {
        remarks.putIfAbsent(code, f.getValue().asText());
      }
    }
  }

  private static String text(JsonNode node, String field) {
    JsonNode v = node == null ? null : node.get(field);
    if (v == null || v.isNull() || !v.isValueNode()) {
      return null;
    }
    String s = v.asText().trim();
    return s.isEmpty() ? null : s;
  }

  private static String joinNonBlank(String a, String b) {
    if (a == null) {
      return b;
    }
    return b == null ? a : a + " " + b;
  }

  private static String stripUrn(String id) {
    String s = id.trim();
    return s.startsWith(URN_PREFIX) ? s.substring(URN_PREFIX.length()) : s;
  }
}

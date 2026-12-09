package com.dekraspain.backend.template.modules.productOffering.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// What the tool read from a self-attestation sent as JSON (the Marketplace form, or a JSON
// recreated from a signed PDF). Stored on the compliance profile and shown to the certifier.
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SelfAttestationSummary {

  private String schemaVersion;
  private String formVersion;
  private String rulesVersion;
  private String date;

  private String signatoryName;
  private String signatoryEmail;
  private String signatoryCapacity;

  private String companyLegalName;
  private String companyVatId;

  private String offeringName;
  private String productSpecificationId;

  // Criterion code (e.g. "CS-20") -> "yes" / "no", in form order.
  @Builder.Default
  private Map<String, String> answers = new LinkedHashMap<>();

  // Original wording for answers that weren't a plain yes/no (recreated JSONs, unreadable values).
  @Builder.Default
  private Map<String, String> remarks = new LinkedHashMap<>();

  private Boolean declarationsAccepted;

  // Set when the JSON was recreated from a signed PDF: the PDF it came from.
  private String sourceFile;
  private String sourceSha256;

  // Problems the certifier should see (missing codes, a "no" on a mandatory criterion, ...).
  @Builder.Default
  private List<String> warnings = new ArrayList<>();
}

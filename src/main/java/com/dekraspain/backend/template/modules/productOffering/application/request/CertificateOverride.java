package com.dekraspain.backend.template.modules.productOffering.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// A criterion the certifier did not accept as covered by a given certificate (e.g. the
// certificate's scope excludes the site or service on offer). Self-attestation answers can't be
// overridden: they are the provider's signed declaration.
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CertificateOverride {

  @Schema(description = "Criterion code", example = "CS-6")
  private String criterionCode;

  @Schema(description = "Compliance profile (document) of the certificate")
  private Long complianceProfileId;

  @Schema(description = "Certificate name as classified", example = "ISO/IEC 27001")
  private String certificate;

  @Schema(description = "Why the certificate's coverage was not accepted (required)")
  private String reason;
}

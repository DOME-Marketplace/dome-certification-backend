package com.dekraspain.backend.template.modules.productOffering.domain.model;

import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CompilanceProfileDTO {

  private Long id;
  private String fileName;
  private String url;
  private String hash;
  private Date uploadedAt;
  private String documentKind;
  private SelfAttestationSummary selfAttestation;
}

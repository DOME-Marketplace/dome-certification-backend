package com.dekraspain.backend.template.modules.productOffering.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "compliance_profile")
public class ComplianceProfileEntity {

  @Id
  @GeneratedValue
  private Long id;

  private String fileName;

  private String url;
  private String hash;

  // When the document was received. Lets certifiers tell apart same-named documents
  // (e.g. an original and a corrected self-attestation) on one request. Null for older rows.
  private Date uploadedAt;

  // Set when the document is a self-attestation sent as JSON (SelfAttestationReader.DOCUMENT_KIND);
  // null for PDFs and other documents, which the certifier classifies by hand.
  private String documentKind;

  // What the tool read from that JSON (SelfAttestationSummary, serialised). Null otherwise.
  @Column(columnDefinition = "TEXT")
  private String selfAttestation;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "product_offering_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private ProductOfferingEntity productOffering;
}

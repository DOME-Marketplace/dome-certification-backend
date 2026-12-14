package com.dekraspain.backend.template.modules.productOffering.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dekraspain.backend.template.modules.productOffering.domain.model.ProductOfferingStates;
import com.dekraspain.backend.template.modules.productOffering.persistence.entity.ProductOfferingEntity;
import com.dekraspain.backend.template.modules.productOffering.persistence.jpa.ComplianceProfileRepository;
import com.dekraspain.backend.template.modules.productOffering.persistence.jpa.ProductOfferingRepository;
import com.dekraspain.backend.template.shared.email.service.EmailService;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

/** The nightly expiry job runs with no logged-in user. */
@ExtendWith(MockitoExtension.class)
class ProductOfferingServiceExpiryTest {

  @Mock
  private ProductOfferingRepository productOfferingRepository;

  @Mock
  private ComplianceProfileRepository complianceProfileRepository;

  @Mock
  private EmailService emailService;

  private ProductOfferingService service;

  @BeforeEach
  void setUp() {
    SecurityContextHolder.clearContext();
    service = new ProductOfferingService(productOfferingRepository, complianceProfileRepository, emailService);
  }

  @Test
  void expiredJobMarksTheRequestExpiredAndEmailsTheProvider() {
    ProductOfferingEntity po = ProductOfferingEntity
      .builder()
      .id_PO("spec-1")
      .service_name("Quobis Phone")
      .service_version("1.0")
      .email_organization("provider@example.com")
      .status(ProductOfferingStates.VALIDATED)
      .expiration_date(new Date(0))
      .build();
    ReflectionTestUtils.setField(po, "id", 7L);
    when(productOfferingRepository.findExpiredProductOfferingIds()).thenReturn(List.of(7L));
    when(productOfferingRepository.findById(7L)).thenReturn(Optional.of(po));

    List<Long> expired = service.checkProductExpiration();

    assertEquals(List.of(7L), expired);
    assertEquals(ProductOfferingStates.EXPIRED, po.getStatus());
    verify(productOfferingRepository).save(po);
    verify(emailService)
      .sendEmailWithTemplateNoContext(
        eq("provider@example.com"),
        eq("The compliance label of Quobis Phone 1.0 has expired"),
        eq("email-expirated-warning"),
        anyMap()
      );
    verify(productOfferingRepository).updateIsExpirationEmailSent(7L);
  }
}

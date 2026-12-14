package com.dekraspain.backend.template.modules.productOffering.persistence.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dekraspain.backend.template.modules.productOffering.domain.model.ProductOfferingStates;
import com.dekraspain.backend.template.modules.productOffering.persistence.entity.ProductOfferingEntity;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

/**
 * Which requests the two nightly expiry jobs pick, against a live Postgres (same setup as
 * CompliancesCriteriaSeedTest).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(
  properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/dome",
    "spring.datasource.username=brunopereira",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
  }
)
class ExpiryQueriesTest {

  @Autowired
  private ProductOfferingRepository repository;

  private static Date inDays(int days) {
    return Date.from(LocalDate.now().plusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant());
  }

  private Long save(String name, ProductOfferingStates status, Date expiration, boolean warned, boolean expiredSent) {
    return repository
      .save(
        ProductOfferingEntity
          .builder()
          .id_PO(name)
          .service_name(name)
          .status(status)
          .expiration_date(expiration)
          .isExpirationWarningEmailSent(warned)
          .isExpirationEmailSent(expiredSent)
          .build()
      )
      .getId();
  }

  private static Set<Long> set(List<Long> ids) {
    return ids.stream().collect(Collectors.toSet());
  }

  @Test
  void warningOnlyForValidatedLabelsExpiringInTheNextTwoMonths() {
    save("validated today, 1 year", ProductOfferingStates.VALIDATED, inDays(365), false, false);
    Long inSevenWeeks = save("expires in 7 weeks", ProductOfferingStates.VALIDATED, inDays(49), false, false);
    save("already warned", ProductOfferingStates.VALIDATED, inDays(30), true, false);
    save("past expiry", ProductOfferingStates.VALIDATED, inDays(-3), false, false);
    save("in progress", ProductOfferingStates.IN_PROGRESS, null, false, false);
    save("rejected", ProductOfferingStates.REJECTED, inDays(30), false, false);

    assertEquals(Set.of(inSevenWeeks), set(repository.findProductOfferingIdsExpiringSoon()));
  }

  @Test
  void expiredOnlyForValidatedLabelsPastTheirDate() {
    Long pastExpiry = save("past expiry", ProductOfferingStates.VALIDATED, inDays(-3), true, false);
    save("already sent", ProductOfferingStates.VALIDATED, inDays(-10), true, true);
    save("still valid", ProductOfferingStates.VALIDATED, inDays(30), false, false);
    save("rejected, old date", ProductOfferingStates.REJECTED, inDays(-30), false, false);

    assertEquals(Set.of(pastExpiry), set(repository.findExpiredProductOfferingIds()));
  }
}

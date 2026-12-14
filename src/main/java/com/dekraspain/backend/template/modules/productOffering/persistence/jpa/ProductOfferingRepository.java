package com.dekraspain.backend.template.modules.productOffering.persistence.jpa;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.dekraspain.backend.template.modules.productOffering.persistence.entity.ProductOfferingEntity;

import jakarta.transaction.Transactional;

@Repository
public interface ProductOfferingRepository
  extends JpaRepository<ProductOfferingEntity, Long> {
  // Only validated requests carry a label that can expire.
  @Query(
    "SELECT po.id FROM ProductOfferingEntity po WHERE po.status = 'VALIDATED' AND po.isExpirationEmailSent = false AND po.expiration_date <= CURRENT_DATE"
  )
  List<Long> findExpiredProductOfferingIds();

  @Query(
    "SELECT po FROM ProductOfferingEntity po WHERE po.id_PO = :idPo ORDER BY po.request_date DESC"
  )
  List<ProductOfferingEntity> findByIdPoNewestFirst(@Param("idPo") String idPo);

  // Validated labels that expire after today and no later than :limit. (It used to compare against two
  // months ago, which matched every validated label the night after validation.)
  @Query(
    "SELECT po.id FROM ProductOfferingEntity po WHERE po.status = 'VALIDATED' AND po.isExpirationWarningEmailSent = false AND po.expiration_date > CURRENT_DATE AND po.expiration_date <= :limit"
  )
  List<Long> findProductOfferingIdsExpiringBefore(@Param("limit") Date limit);

  default List<Long> findProductOfferingIdsExpiringSoon() {
    Calendar calendar = Calendar.getInstance();
    calendar.add(Calendar.MONTH, 2);
    Date twoMonthsFromNow = calendar.getTime();

    return findProductOfferingIdsExpiringBefore(twoMonthsFromNow);
  }

  @Transactional
  @Modifying
  @Query(
    "UPDATE ProductOfferingEntity po SET po.isExpirationEmailSent = true WHERE po.id = :id"
  )
  void updateIsExpirationEmailSent(@Param("id") Long id);

  @Transactional
  @Modifying
  @Query(
    "UPDATE ProductOfferingEntity po SET po.isExpirationWarningEmailSent = true WHERE po.id = :id"
  )
  void updateIsExpirationWarningEmailSent(@Param("id") Long id);

  // Consulta personalizada para filtrar por el id de issuer
  @Query("SELECT p FROM ProductOfferingEntity p WHERE p.issuer.id = :issuerId")
  List<ProductOfferingEntity> findAllByIssuerId(UUID issuerId);

  @Query(
    "SELECT p FROM ProductOfferingEntity p WHERE p.user.id = :userId ORDER BY p.request_date DESC"
  )
  List<ProductOfferingEntity> findAllByUserId(UUID userId);

  @Query("SELECT p FROM ProductOfferingEntity p ORDER BY p.request_date DESC")
  List<ProductOfferingEntity> findAllPO();
}

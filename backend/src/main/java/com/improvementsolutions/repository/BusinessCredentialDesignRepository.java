package com.improvementsolutions.repository;

import com.improvementsolutions.model.BusinessCredentialDesign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BusinessCredentialDesignRepository extends JpaRepository<BusinessCredentialDesign, Long> {

    List<BusinessCredentialDesign> findByBusinessIdOrderBySlotAsc(Long businessId);

    Optional<BusinessCredentialDesign> findByBusinessIdAndSlot(Long businessId, Integer slot);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BusinessCredentialDesign d set d.active = false where d.businessId = :businessId")
    int deactivateAll(@Param("businessId") Long businessId);
}

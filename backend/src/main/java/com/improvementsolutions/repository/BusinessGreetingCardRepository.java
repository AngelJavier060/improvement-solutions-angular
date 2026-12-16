package com.improvementsolutions.repository;

import com.improvementsolutions.model.BusinessGreetingCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusinessGreetingCardRepository extends JpaRepository<BusinessGreetingCard, Long> {

    List<BusinessGreetingCard> findByBusinessIdAndKindOrderBySlotAsc(Long businessId, String kind);

    Optional<BusinessGreetingCard> findByBusinessIdAndKindAndSlot(Long businessId, String kind, Integer slot);
}

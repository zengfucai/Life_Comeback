package com.lifecomeback.repository;

import com.lifecomeback.domain.ConsumptionPreference;
import com.lifecomeback.domain.enums.NeedType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsumptionPreferenceRepository extends JpaRepository<ConsumptionPreference, Long> {

    List<ConsumptionPreference> findByAccountId(Long accountId);

    Optional<ConsumptionPreference> findByAccountIdAndNeedType(Long accountId, NeedType needType);
}
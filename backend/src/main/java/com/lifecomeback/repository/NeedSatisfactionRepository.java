package com.lifecomeback.repository;

import com.lifecomeback.domain.NeedSatisfaction;
import com.lifecomeback.domain.enums.NeedType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NeedSatisfactionRepository extends JpaRepository<NeedSatisfaction, Long> {

    List<NeedSatisfaction> findByAccountId(Long accountId);

    Optional<NeedSatisfaction> findByAccountIdAndNeedType(Long accountId, NeedType needType);

    void deleteByAccountId(Long accountId);
}
package com.lifecomeback.repository;

import com.lifecomeback.domain.ShareHolding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ShareHoldingRepository extends JpaRepository<ShareHolding, Long> {

    List<ShareHolding> findByCompanyId(Long companyId);

    List<ShareHolding> findByCompanyIdOrderBySharesDesc(Long companyId);

    List<ShareHolding> findByAccountId(Long accountId);

    Optional<ShareHolding> findByCompanyIdAndAccountId(Long companyId, Long accountId);

    long countByCompanyId(Long companyId);

    boolean existsByCompanyIdAndAccountIdAndSharesGreaterThan(Long companyId, Long accountId, BigDecimal shares);

    @Query("select coalesce(sum(h.shares), 0) from ShareHolding h where h.companyId = :companyId")
    BigDecimal sumSharesByCompany(@Param("companyId") Long companyId);

    @Query("select coalesce(sum(h.shares), 0) from ShareHolding h")
    BigDecimal sumAllShares();
}

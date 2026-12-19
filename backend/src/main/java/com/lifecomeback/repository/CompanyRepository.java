package com.lifecomeback.repository;

import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.Industry;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    List<Company> findByStatus(CompanyStatus status);

    List<Company> findByIndustryAndStatus(Industry industry, CompanyStatus status);

    List<Company> findByIndustryAndStatusOrderByPriceAsc(Industry industry, CompanyStatus status);

    List<Company> findByOwnerAccountIdAndStatus(Long ownerAccountId, CompanyStatus status);

    List<Company> findByOwnerAccountIdAndStatusAndIndustry(Long ownerAccountId, CompanyStatus status, Industry industry);

    List<Company> findByGroupId(Long groupId);

    long countByIndustryAndStatus(Industry industry, CompanyStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :id")
    Optional<Company> findByIdForUpdate(@Param("id") Long id);

    @Query("select c from Company c where c.status = com.lifecomeback.domain.enums.CompanyStatus.ACTIVE and c.industry = :industry order by c.price asc")
    List<Company> findActiveByIndustryCheapestFirst(@Param("industry") Industry industry);
}

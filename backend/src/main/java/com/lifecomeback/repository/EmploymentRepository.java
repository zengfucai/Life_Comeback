package com.lifecomeback.repository;

import com.lifecomeback.domain.Employment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmploymentRepository extends JpaRepository<Employment, Long> {

    Optional<Employment> findByAccountIdAndActiveTrue(Long accountId);

    List<Employment> findByCompanyIdAndActiveTrue(Long companyId);

    List<Employment> findByCompanyIdAndActiveTrueOrderByDailySalaryAsc(Long companyId);

    List<Employment> findByActiveTrue();

    long countByCompanyIdAndActiveTrue(Long companyId);

    boolean existsByAccountIdAndActiveTrue(Long accountId);

    @Query("select e from Employment e where e.companyId = :companyId and e.active = true")
    List<Employment> findActiveByCompany(@Param("companyId") Long companyId);
}
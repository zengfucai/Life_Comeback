package com.lifecomeback.repository;

import com.lifecomeback.domain.CompanyGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CompanyGroupRepository extends JpaRepository<CompanyGroup, Long> {
    List<CompanyGroup> findByControllerAccountId(Long controllerAccountId);
}

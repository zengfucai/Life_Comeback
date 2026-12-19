package com.lifecomeback.repository;

import com.lifecomeback.domain.Property;
import com.lifecomeback.domain.enums.PropertyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PropertyRepository extends JpaRepository<Property, Long> {

    List<Property> findByStatusOrderByMonthlyRentAsc(PropertyStatus status);

    List<Property> findByStatusOrderByPriceAsc(PropertyStatus status);

    List<Property> findByCompanyId(Long companyId);

    List<Property> findByOwnerAccountId(Long ownerAccountId);

    Optional<Property> findByOccupantAccountIdAndStatusIn(Long occupantAccountId, List<PropertyStatus> statuses);

    Optional<Property> findFirstByCompanyIdAndStatus(Long companyId, PropertyStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Property p where p.id = :id")
    Optional<Property> findByIdForUpdate(@Param("id") Long id);

    @Query("select p from Property p where p.status = com.lifecomeback.domain.enums.PropertyStatus.FOR_RENT order by p.monthlyRent asc")
    List<Property> findForRentCheapestFirst();
}
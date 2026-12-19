package com.lifecomeback.repository;

import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.enums.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<Account> findFirstByType(AccountType type);

    List<Account> findByType(AccountType type);

    List<Account> findByTypeAndAliveTrue(AccountType type);

    List<Account> findByTypeInAndAliveTrue(List<AccountType> types);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(a.balance), 0) from Account a")
    BigDecimal sumAllBalances();

    @Query("select coalesce(sum(a.balance), 0) from Account a where a.type in :types")
    BigDecimal sumBalancesByTypes(@Param("types") List<AccountType> types);

    long countByType(AccountType type);
}
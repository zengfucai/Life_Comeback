package com.lifecomeback.repository;

import com.lifecomeback.domain.LedgerEntry;
import com.lifecomeback.domain.enums.TxType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    @Query("select l from LedgerEntry l where l.fromAccountId = :id or l.toAccountId = :id order by l.id desc")
    List<LedgerEntry> findRecentByAccount(@Param("id") Long accountId, Pageable pageable);

    @Query("select l from LedgerEntry l order by l.id desc")
    List<LedgerEntry> findRecent(Pageable pageable);

    List<LedgerEntry> findByTxId(String txId);

    long countByType(TxType type);

    @Query("select coalesce(sum(l.amount), 0) from LedgerEntry l where l.toAccountId = :id and l.type = :type and l.gameDay between :fromDay and :toDay")
    BigDecimal sumIncomeByTypeInRange(@Param("id") Long id, @Param("type") TxType type,
                                      @Param("fromDay") long fromDay, @Param("toDay") long toDay);
}
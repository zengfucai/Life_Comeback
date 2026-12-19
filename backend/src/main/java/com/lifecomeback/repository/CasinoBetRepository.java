package com.lifecomeback.repository;

import com.lifecomeback.domain.CasinoBet;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CasinoBetRepository extends JpaRepository<CasinoBet, Long> {

    List<CasinoBet> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);

    List<CasinoBet> findByCasinoCompanyIdOrderByIdDesc(Long casinoCompanyId, Pageable pageable);
}
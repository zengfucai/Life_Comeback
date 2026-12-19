package com.lifecomeback.repository;

import com.lifecomeback.domain.WorldState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorldStateRepository extends JpaRepository<WorldState, Long> {
}
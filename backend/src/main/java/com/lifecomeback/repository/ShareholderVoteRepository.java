package com.lifecomeback.repository;

import com.lifecomeback.domain.ShareholderVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ShareholderVoteRepository extends JpaRepository<ShareholderVote, Long> {

    List<ShareholderVote> findByProposalId(Long proposalId);

    Optional<ShareholderVote> findByProposalIdAndAccountId(Long proposalId, Long accountId);

    @Query("select coalesce(sum(v.shares), 0) from ShareholderVote v where v.proposalId = :pid and v.support = true")
    BigDecimal sumSupport(@Param("pid") Long proposalId);

    @Query("select coalesce(sum(v.shares), 0) from ShareholderVote v where v.proposalId = :pid and v.support = false")
    BigDecimal sumOppose(@Param("pid") Long proposalId);
}

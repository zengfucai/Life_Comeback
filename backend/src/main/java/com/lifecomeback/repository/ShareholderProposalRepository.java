package com.lifecomeback.repository;

import com.lifecomeback.domain.ShareholderProposal;
import com.lifecomeback.domain.enums.ProposalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShareholderProposalRepository extends JpaRepository<ShareholderProposal, Long> {
    List<ShareholderProposal> findByCompanyIdOrderByIdDesc(Long companyId);
    List<ShareholderProposal> findByStatus(ProposalStatus status);
    List<ShareholderProposal> findAllByOrderByIdDesc();
}

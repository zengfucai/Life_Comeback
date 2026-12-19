package com.lifecomeback.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lc_proposal_vote", uniqueConstraints = {
        @UniqueConstraint(name = "uk_vote_proposal_account", columnNames = {"proposalId", "accountId"})
})
@Getter
@Setter
@NoArgsConstructor
public class ShareholderVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long proposalId;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal shares = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean support;
}

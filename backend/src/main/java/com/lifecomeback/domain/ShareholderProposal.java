package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.ProposalStatus;
import com.lifecomeback.domain.enums.ProposalType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** 股东会提案：按持股比例表决（同股同权），通过后自动执行 */
@Entity
@Table(name = "lc_proposal", indexes = {
        @Index(name = "idx_proposal_company", columnList = "companyId"),
        @Index(name = "idx_proposal_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class ShareholderProposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long companyId;

    @Column(nullable = false)
    private Long proposerAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ProposalType type;

    /** 数值参数：分红率 / 增发股数 */
    @Column(precision = 19, scale = 2)
    private BigDecimal paramValue;

    /** 文本参数：被合并公司ID / 公司类型枚举 */
    @Column(length = 64)
    private String paramText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ProposalStatus status = ProposalStatus.OPEN;

    @Column(precision = 19, scale = 2)
    private BigDecimal votesFor = BigDecimal.ZERO;

    @Column(precision = 19, scale = 2)
    private BigDecimal votesAgainst = BigDecimal.ZERO;

    private Long createdGameDay;
    private Long closedGameDay;

    /** 执行结果说明 */
    @Column(length = 255)
    private String resultMemo;
}

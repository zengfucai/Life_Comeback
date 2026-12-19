package com.lifecomeback.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** 股权持仓：某账户持有某企业的股份数 */
@Entity
@Table(name = "lc_share_holding", indexes = {
        @Index(name = "idx_holding_company", columnList = "companyId"),
        @Index(name = "idx_holding_account", columnList = "accountId")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_holding_company_account", columnNames = {"companyId", "accountId"})
})
@Getter
@Setter
@NoArgsConstructor
public class ShareHolding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long companyId;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal shares = BigDecimal.ZERO;
}

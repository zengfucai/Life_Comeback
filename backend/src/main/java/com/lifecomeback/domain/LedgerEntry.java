package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.TxType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 可追溯资金账本：每一笔资金转移都有唯一 txId、来源、去向、金额、时间、发生时的账户余额快照。
 * 不可修改、不可删除（只增不改）。
 */
@Entity
@Table(name = "lc_ledger_entry", indexes = {
        @Index(name = "idx_ledger_tx", columnList = "txId"),
        @Index(name = "idx_ledger_from", columnList = "fromAccountId"),
        @Index(name = "idx_ledger_to", columnList = "toAccountId"),
        @Index(name = "idx_ledger_day", columnList = "gameDay")
})
@Getter
@Setter
@NoArgsConstructor
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String txId;

    private Long gameDay;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Long fromAccountId;

    @Column(length = 64)
    private String fromName;

    @Column(nullable = false)
    private Long toAccountId;

    @Column(length = 64)
    private String toName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TxType type;

    @Column(length = 255)
    private String memo;

    @Column(precision = 19, scale = 2)
    private BigDecimal fromBalanceAfter;

    @Column(precision = 19, scale = 2)
    private BigDecimal toBalanceAfter;
}
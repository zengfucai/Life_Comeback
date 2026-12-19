package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.BetOutcome;
import com.lifecomeback.domain.enums.Prediction;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** 赌场下注记录 */
@Entity
@Table(name = "lc_casino_bet", indexes = {
        @Index(name = "idx_bet_casino", columnList = "casinoCompanyId"),
        @Index(name = "idx_bet_account", columnList = "accountId")
})
@Getter
@Setter
@NoArgsConstructor
public class CasinoBet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long casinoCompanyId;

    @Column(nullable = false)
    private Long accountId;

    /** 实际下注金额（筹码面额 × 筹码数 × 杠杆） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal stake;

    @Column(nullable = false)
    private int leverage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Prediction prediction;

    private int dice1;
    private int dice2;
    private int dice3;
    private int diceTotal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BetOutcome outcome;

    /** 赌场实际支付给玩家的金额（含返还本金） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal payout;

    private Long gameDay;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.AccountType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 经济主体账户：真实玩家、NPC、政府（含医院等公共账户）统一使用 Account。
 * 所有货币只存在于某个 Account.balance 中，天然保证货币守恒可审计。
 */
@Entity
@Table(name = "lc_account", indexes = {
        @Index(name = "idx_account_type", columnList = "type"),
        @Index(name = "idx_account_username", columnList = "username", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(length = 128)
    private String passwordHash;

    @Column(nullable = false, length = 64)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    /** 血量 0-100 */
    @Column(nullable = false)
    private int health = 100;

    /** 是否存活/可参与经济活动 */
    @Column(nullable = false)
    private boolean alive = true;

    /** 是否为企业家（拥有企业）：享受特殊消费要求 */
    @Column(nullable = false)
    private boolean entrepreneur = false;

    /** 是否拥有汽车 */
    @Column(nullable = false)
    private boolean ownsCar = false;

    /** 注册时的游戏日 */
    private Long createdGameDay;

    /** 本月累计收入（工资 + 租金收入），用于月度贫富划分与救助 */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyIncome = BigDecimal.ZERO;

    /** 本月已缴税金额（展示用） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyTaxPaid = BigDecimal.ZERO;

    /** 最近一次进入赌场的游戏日（用于按天收取入场费） */
    private Long lastCasinoEntryDay;

    /** 最近一次已结算的生活需求月份（防止重复结算） */
    private Long lastConsumedDay;

    private Instant createdAt = Instant.now();
}
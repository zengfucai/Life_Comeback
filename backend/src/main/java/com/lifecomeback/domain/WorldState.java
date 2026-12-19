package com.lifecomeback.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** 世界全局状态（单行表 id=1） */
@Entity
@Table(name = "lc_world_state")
@Getter
@Setter
@NoArgsConstructor
public class WorldState {

    @Id
    private Long id = 1L;

    /** 当前游戏日，从 1 开始 */
    @Column(nullable = false)
    private long gameDay = 1;

    /** 开服时的世界货币总量（所有账户余额之和），永远不应改变 */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal initialTotalMoney = BigDecimal.ZERO;

    /** 最近一次 tick 的现实时间 */
    private Instant lastTickAt;

    /** 最近一次 tick 的摘要（客户端实时推送用） */
    @Column(length = 512)
    private String lastTickSummary;

    private Instant startedAt = Instant.now();

    /** 当前税率（由财富集中度动态计算，展示用） */
    @Column(precision = 8, scale = 4)
    private BigDecimal currentTaxRate = BigDecimal.ZERO;

    /** 当前财富集中度（基尼系数 0-1） */
    @Column(precision = 8, scale = 4)
    private BigDecimal currentGini = BigDecimal.ZERO;
}
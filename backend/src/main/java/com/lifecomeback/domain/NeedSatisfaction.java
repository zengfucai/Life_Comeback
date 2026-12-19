package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.NeedType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 记录每个角色每项需求最近一次被满足的游戏日，用于月度重算。 */
@Entity
@Table(name = "lc_need_satisfaction", uniqueConstraints = {
        @UniqueConstraint(name = "uk_need_account_type", columnNames = {"accountId", "needType"})
})
@Getter
@Setter
@NoArgsConstructor
public class NeedSatisfaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NeedType needType;

    /** 最近一次被满足的游戏日；当月内 >= 月初则视为本月已满足 */
    private Long lastSatisfiedDay;

    /** 最近一次满足需求的消费场所名称（展示用） */
    @Column(length = 64)
    private String lastVenueName;

    /** 最近一次实际支付金额（展示用） */
    @Column(precision = 19, scale = 2)
    private java.math.BigDecimal lastPaidAmount;
}
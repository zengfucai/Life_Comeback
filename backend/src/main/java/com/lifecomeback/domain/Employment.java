package com.lifecomeback.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lc_employment", indexes = {
        @Index(name = "idx_emp_account_active", columnList = "accountId,active"),
        @Index(name = "idx_emp_company_active", columnList = "companyId,active")
})
@Getter
@Setter
@NoArgsConstructor
public class Employment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false)
    private Long companyId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal dailySalary;

    /** 玩家可设置自动工作：系统自动上班并结算工资（离线同样生效） */
    @Column(nullable = false)
    private boolean autoWork = true;

    @Column(nullable = false)
    private boolean active = true;

    private Long hiredGameDay;

    /** 非自动工作模式下，玩家最近一次手动上班的日期（防止一天领多次工资） */
    private Long lastWorkedDay;
}
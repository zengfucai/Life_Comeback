package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.CompanyType;
import com.lifecomeback.domain.enums.Industry;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lc_company", indexes = {
        @Index(name = "idx_company_industry_status", columnList = "industry,status"),
        @Index(name = "idx_company_owner", columnList = "ownerAccountId")
})
@Getter
@Setter
@NoArgsConstructor
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Industry industry;

    /** 控股股东账户 ID（持股 ≥50% 或最大股东）。企业破产/被合并后为 null */
    @Column(name = "owner_account_id")
    private Long ownerAccountId;

    /** 企业对应的资金账户（AccountType.COMPANY），企业全部资金都在该账户中 */
    @Column(nullable = false, unique = true)
    private Long accountId;

    /** 面向消费者的单价（服装单价 / 餐费 / 公交票价 / 酒吧消费 / 赌场入场费） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    /** 每日工资（每位员工） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal dailySalary = BigDecimal.ZERO;

    /** 最大员工数 */
    @Column(nullable = false)
    private int maxEmployees = 5;

    /** 本月营业收入（用于计税/展示） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyRevenue = BigDecimal.ZERO;

    /** 当日剩余可接待顾客数（每日结算时初始化） */
    @Column(precision = 19, scale = 2)
    private BigDecimal dailyCapacityLeft = BigDecimal.ZERO;

    /** 赌场专属：筹码面额（其他行业不使用） */
    @Column(precision = 19, scale = 2)
    private BigDecimal chipDenomination;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CompanyStatus status = CompanyStatus.ACTIVE;

    /** 是否由玩家持有 */
    @Column(nullable = false)
    private boolean playerOwned = false;

    private Long foundedGameDay;

    // ===================== 股份制 / 公司治理 / 经营报表（v2 新增） =====================

    /** 总股本（股） */
    @Column(precision = 19, scale = 2)
    private BigDecimal totalShares = new BigDecimal("1000");

    /** 每股市价 */
    @Column(precision = 19, scale = 2)
    private BigDecimal sharePrice = BigDecimal.ONE;

    /** 是否已挂牌（挂牌后可公开买卖股份） */
    private Boolean listed = false;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private CompanyType companyType = CompanyType.LIMITED;

    /** CEO 日薪（由控股股东/股东会设定；仅在当日盈利且账户资金高于警戒线时按利润比例发放） */
    @Column(precision = 19, scale = 2)
    private BigDecimal ceoDailySalary = new BigDecimal("300");

    /** 分红率 0~1：每月末把税后利润的该比例按持股比例分给股东 */
    @Column(precision = 8, scale = 4)
    private BigDecimal dividendRate = new BigDecimal("0.3000");

    /** 累计未分配利润（用于留存税） */
    @Column(precision = 19, scale = 2)
    private BigDecimal retainedEarnings = BigDecimal.ZERO;

    /** 本月营业成本（工资、经营费、CEO 薪酬、分红等） */
    @Column(precision = 19, scale = 2)
    private BigDecimal monthlyExpense = BigDecimal.ZERO;

    /** 本月利润 = 本月收入 - 本月成本（实时） */
    @Column(precision = 19, scale = 2)
    private BigDecimal monthlyProfit = BigDecimal.ZERO;

    /** 上月税后利润（用于股票定价与展示） */
    @Column(precision = 19, scale = 2)
    private BigDecimal lastMonthProfit = BigDecimal.ZERO;

    /** 当日营业收入（每日重置） */
    @Column(precision = 19, scale = 2)
    private BigDecimal dailyRevenue = BigDecimal.ZERO;

    /** 当日营业成本（每日重置） */
    @Column(precision = 19, scale = 2)
    private BigDecimal dailyExpense = BigDecimal.ZERO;

    /** 当日接待顾客数（每日重置） */
    private Long dailyCustomers = 0L;

    /** 所属集团 ID（可空） */
    private Long groupId;
}

package com.lifecomeback.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 全部“尚未最终确定”的规则参数都集中在这里，通过 application.yml 的 game.* 配置，
 * 严禁在业务代码中硬编码。后续规则定稿时只需调整配置即可。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "game")
public class GameProperties {

    /** 现实多少秒推进一个游戏日（默认 60 秒 = 1 分钟 = 1 游戏日） */
    private int tickSeconds = 60;
    /** 一个游戏月包含多少天 */
    private int daysPerMonth = 30;
    /** 是否开放 dev 手动推进接口 */
    private boolean devActionsEnabled = false;

    private Seed seed = new Seed();
    private Consumption consumption = new Consumption();
    private Company company = new Company();
    private Tax tax = new Tax();
    private Welfare welfare = new Welfare();
    private Casino casino = new Casino();
    private Auth auth = new Auth();
    private Market market = new Market();
    private Stock stock = new Stock();

    @Getter
    @Setter
    public static class Seed {
        private boolean enabled = true;
        private int npcCount = 120;
        private BigDecimal npcInitialMoney = new BigDecimal("5000");
        private BigDecimal governmentInitialTreasury = new BigDecimal("1000000");
        private BigDecimal playerInitialEndowment = new BigDecimal("5000");
        private int companiesPerIndustry = 2;
        private BigDecimal entrepreneurInitialCapital = new BigDecimal("20000");
        /** 企业家创业启动时额外携带的安家购房预算，用于在开局购置自有住房（企业家必须自有自住） */
        private BigDecimal entrepreneurHousingBudget = new BigDecimal("30000");
        private int propertiesPerRealEstate = 30;
        /** 开局每家企业预留的空缺岗位数（供玩家与新居民应聘，劳动力市场动态竞争） */
        private int staffingVacancyPerCompany = 1;
    }

    @Getter
    @Setter
    public static class Consumption {
        /** 某项需求未完成时产生的医药费 */
        private BigDecimal medicalFee = new BigDecimal("200");
        /** 某项需求未完成时损失的血量百分比（五项各占 20%） */
        private int unsatisfiedHealthLoss = 20;
        /** 当月五项需求全部满足时恢复的血量 */
        private int healthRecoverAllSatisfied = 5;
    }

    @Getter
    @Setter
    public static class Company {
        /** 注册企业手续费（进入政府账户） */
        private BigDecimal registrationFee = new BigDecimal("2000");
        /** 企业每日经营费用（进入政府账户） */
        private BigDecimal baseDailyOperatingFee = new BigDecimal("50");
        /** 每名员工每天最多服务的顾客数 */
        private int customersPerEmployee = 15;
        /** NPC 企业每日调价幅度 */
        private BigDecimal npcPriceAdjustRate = new BigDecimal("0.05");
        private BigDecimal minPrice = new BigDecimal("5");
        private BigDecimal maxPrice = new BigDecimal("2000");
        private int npcMaxEmployees = 12;
        /** 兼容字段：旧版老板固定经营所得倍数，v2 已改为与当日利润挂钩的 CEO 薪酬（保留配置不启用） */
        private BigDecimal ownerIncomeMultiplier = new BigDecimal("2.0");
        /** CEO 薪酬上限：不超过当日利润的该比例 */
        private BigDecimal ceoProfitShareRatio = new BigDecimal("0.30");
        /** CEO 薪酬发放的账户警戒线：账户余额须不低于 员工日薪 × 该天数 */
        private int ceoReserveDays = 7;
        /** 新公司默认 CEO 日薪 */
        private BigDecimal defaultCeoDailySalary = new BigDecimal("300");
        /** 新公司默认分红率 */
        private BigDecimal defaultDividendRate = new BigDecimal("0.30");
        /** 新公司默认总股本 */
        private BigDecimal defaultTotalShares = new BigDecimal("1000");
        /** 新公司默认日薪 */
        private BigDecimal defaultDailySalary = new BigDecimal("300");
    }

    @Getter
    @Setter
    public static class Tax {
        /** 基础税率（旧：营收税，保留兼容） */
        private BigDecimal baseRate = new BigDecimal("0.05");
        /** 财富高度集中时的最高税率（旧，保留兼容） */
        private BigDecimal maxRate = new BigDecimal("0.35");
        /** 企业所得税基础税率（按基尼动态上浮到 maxRate） */
        private BigDecimal corporateBaseRate = new BigDecimal("0.10");
        /** 企业所得税上限税率 */
        private BigDecimal corporateMaxRate = new BigDecimal("0.30");
        /** 个税起征点（月收入） */
        private BigDecimal personalThreshold = new BigDecimal("3000");
        /** 累进个税档位（上限, 税率） */
        private List<Bracket> personalBrackets = new ArrayList<>(List.of(
                new Bracket(new BigDecimal("10000"), new BigDecimal("0.05")),
                new Bracket(new BigDecimal("30000"), new BigDecimal("0.10")),
                new Bracket(new BigDecimal("999999999"), new BigDecimal("0.20"))
        ));
        /** 未分配利润免税额度（超出部分征留存税） */
        private BigDecimal retainedEarningsThreshold = new BigDecimal("30000");
        /** 未分配利润税率 */
        private BigDecimal retainedTaxRate = new BigDecimal("0.05");
        /** 房产持有税年税率（按月征收 = 房价 × 年税率 / 12） */
        private BigDecimal propertyTaxAnnualRate = new BigDecimal("0.01");
    }

    @Getter
    @Setter
    public static class Bracket {
        private BigDecimal upTo = BigDecimal.ZERO;
        private BigDecimal rate = BigDecimal.ZERO;

        public Bracket() {}

        public Bracket(BigDecimal upTo, BigDecimal rate) {
            this.upTo = upTo;
            this.rate = rate;
        }
    }

    @Getter
    @Setter
    public static class Welfare {
        /** 救助覆盖人群比例（按财富+收入综合排名取最低的该比例） */
        private BigDecimal bottomPercent = new BigDecimal("0.30");
        /** 每人每月救助金额 */
        private BigDecimal perCapitaAmount = new BigDecimal("300");
        /** 综合排名中财富排名权重（收入排名权重 = 1 - 该值） */
        private BigDecimal wealthWeight = new BigDecimal("0.60");
    }

    @Getter
    @Setter
    public static class Market {
        /** 需求价格弹性：价格高于同行均价时客流按该系数衰减（0.8 = 溢价 10% 有效成本上升 8%） */
        private BigDecimal priceElasticity = new BigDecimal("0.80");
        /** 低价引流系数：价格低于均价时的客流加成（按弹性的一半计） */
        private BigDecimal discountBoost = new BigDecimal("0.50");
        /** 消费者偏好商家容忍度：偏好商家有效价格不高于最优价 × 该值时才优先选择 */
        private BigDecimal prefTolerance = new BigDecimal("1.25");
    }

    @Getter
    @Setter
    public static class Stock {
        /** 定价：市净率权重 */
        private BigDecimal pbRatio = new BigDecimal("0.80");
        /** 定价：年化市盈率（对正利润） */
        private BigDecimal peRatio = new BigDecimal("8");
        /** 每日股价向合理价回归的比例 */
        private BigDecimal meanReversion = new BigDecimal("0.25");
        /** 每日随机波动幅度（±） */
        private BigDecimal dailyNoise = new BigDecimal("0.03");
        /** 增发折价率（0.9 = 市价 9 折发行） */
        private BigDecimal issueDiscount = new BigDecimal("0.90");
        /** 挂牌手续费 */
        private BigDecimal listingFee = new BigDecimal("3000");
        /** 挂牌最低总股本 */
        private BigDecimal minListingShares = new BigDecimal("1000");
    }

    @Getter
    @Setter
    public static class Casino {
        private BigDecimal defaultChipDenomination = new BigDecimal("100");
        private BigDecimal defaultEntryFee = new BigDecimal("50");
        /** 赢局时赌场除返还本金外额外支付的倍数（1.0 = 1:1 赔付） */
        private BigDecimal payoutRatio = new BigDecimal("1.0");
        private int maxLeverage = 5;
        /** 赌场资不抵债被强制变卖时的估值倍数（× 月收入） */
        private int forcedSaleValuationMultiple = 3;
        /** NPC 每天参与赌博的概率 */
        private BigDecimal npcGambleProbability = new BigDecimal("0.02");
    }

    @Getter
    @Setter
    public static class Auth {
        private int tokenTtlHours = 168;
        private String tokenSecret = "life-comeback-dev-secret-change-me-0123456789";
    }
}

package com.lifecomeback.service;

import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.*;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.economy.WealthMetrics;
import com.lifecomeback.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

/**
 * 核心结算引擎：每推进一个游戏日，按统一规则顺序结算：
 * 1. 初始化企业日接待容量、重置当日营收/成本/客流台账
 * 2. 发放员工工资（不再有固定老板经营所得）
 * 3. 全体居民（玩家 + NPC）五维生活需求消费（价格弹性选店）/ 房租 / 医疗
 * 4. 企业缴纳每日经营费（资金不足则破产清算）
 * 5. CEO 薪酬：只在当日盈利且账户资金高于警戒线时，按当日利润的一定比例发放
 * 6. NPC 独立决策（招聘、求职跳槽、购置资产、赌博、市场调价）
 * 7. 股价更新（净资产 + 盈利 + 波动）
 * 8. 月末：需求重算/医药费 → 股东会未决提案清算 → 财富+收入双重口径基尼 →
 *    企业所得税（按利润）→ 分红 → 未分配利润税 → 累进个税 → 房产持有税 → 双重认定救助 → 统计清零
 * 9. 货币守恒校验
 *
 * 玩家离线后照样执行，世界不依赖玩家在线。
 */
@Service
@RequiredArgsConstructor
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final ConsumptionPreferenceRepository preferenceRepository;
    private final NeedSatisfactionRepository needSatisfactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final WorldStateRepository worldStateRepository;
    private final ShareHoldingRepository shareHoldingRepository;
    private final LedgerService ledgerService;
    private final CompanyService companyService;
    private final PropertyService propertyService;
    private final WorldBootstrapService bootstrapService;
    private final NpcService npcService;
    private final StockService stockService;
    private final GovernanceService governanceService;

    public record TickResult(long gameDay, int month, int dayOfMonth, String gameDate,
                             BigDecimal totalMoney, BigDecimal taxRate, BigDecimal gini,
                             boolean monthlySettled, String summary) {}

    @Transactional
    public TickResult tick() {
        WorldState world = worldStateRepository.findById(1L)
                .orElseThrow(() -> new IllegalStateException("世界尚未初始化"));
        long newDay = world.getGameDay() + 1;
        world.setGameDay(newDay);

        // 1. 企业当日接待容量 = 在职员工数 × 每员工可服务顾客数；重置当日经营台账
        List<Company> activeCompanies = companyRepository.findByStatus(CompanyStatus.ACTIVE);
        for (Company c : activeCompanies) {
            stockService.normalize(c);
            int emp = (int) employmentRepository.countByCompanyIdAndActiveTrue(c.getId());
            c.setDailyCapacityLeft(BigDecimal.valueOf((long) emp * props.getCompany().getCustomersPerEmployee()));
            c.setDailyRevenue(Money.ZERO);
            c.setDailyExpense(Money.ZERO);
            c.setDailyCustomers(0L);
            companyRepository.save(c);
        }

        // 2. 员工工资（老板不再按固定倍数领钱）
        int wagesPaid = payWages(newDay);

        // 3. 生活消费
        int[] consumeStats = dailyConsumption(newDay);

        // 4. 企业经营费
        int bankruptcies = 0;
        Account gov = bootstrapService.government();
        BigDecimal fee = Money.scale(props.getCompany().getBaseDailyOperatingFee());
        for (Company c : companyRepository.findByStatus(CompanyStatus.ACTIVE)) {
            BigDecimal bal = companyService.balanceOf(c);
            if (bal.compareTo(fee) >= 0) {
                ledgerService.transfer(c.getAccountId(), gov.getId(), fee, TxType.OPERATING_FEE,
                        c.getName() + " 每日经营费");
                companyService.recordExpense(c, fee);
            } else {
                companyService.bankruptCompany(c.getId(), "无力支付经营费");
                bankruptcies++;
            }
        }

        // 5. CEO 薪酬：与当日利润挂钩，账户余额低于警戒线不发
        int ceoPaid = payCeoSalaries();

        // 6. NPC 独立决策
        npcService.dailyDecisions(newDay);

        // 7. 每日股价更新
        stockService.updateSharePrices();

        // 8. 月末结算
        MonthlySummary monthly = null;
        if (newDay % props.getDaysPerMonth() == 0) {
            monthly = monthlySettlement(newDay);
        }

        // 9. 货币守恒校验（不通过直接抛异常回滚整个 tick）
        ledgerService.verifyMoneyConserved();

        BigDecimal totalMoney = accountRepository.sumAllBalances();
        String summary = buildSummary(newDay, wagesPaid, consumeStats[0], consumeStats[1], bankruptcies, ceoPaid, monthly);
        world.setLastTickAt(Instant.now());
        world.setLastTickSummary(summary);
        worldStateRepository.save(world);

        log.info("游戏日 {} 结算完成: {}", newDay, summary);
        return new TickResult(newDay, bootstrapService.monthOf(newDay), bootstrapService.dayOfMonth(newDay),
                bootstrapService.gameDateString(newDay), totalMoney, world.getCurrentTaxRate(),
                world.getCurrentGini(), monthly != null, summary);
    }

    // ===================== 2. 工资 =====================

    private int payWages(long day) {
        int paid = 0;
        Set<Long> bankruptCache = new HashSet<>();
        List<Employment> employments = employmentRepository.findByActiveTrue();
        for (Employment e : employments) {
            Company c = companyRepository.findById(e.getCompanyId()).orElse(null);
            if (c == null || c.getStatus() != CompanyStatus.ACTIVE) {
                e.setActive(false);
                employmentRepository.save(e);
                continue;
            }
            if (!e.isAutoWork()) continue; // 手动工作模式由玩家自己点击“上班”领取工资
            if (bankruptCache.contains(c.getId())) continue;
            BigDecimal bal = companyService.balanceOf(c);
            if (bal.compareTo(e.getDailySalary()) >= 0) {
                ledgerService.transfer(c.getAccountId(), e.getAccountId(), e.getDailySalary(), TxType.WAGE,
                        "在 " + c.getName() + " 工作的日薪");
                companyService.recordExpense(c, e.getDailySalary());
                paid++;
            } else {
                bankruptCache.add(c.getId());
                companyService.bankruptCompany(c.getId(), "无力支付工资");
            }
        }
        return paid;
    }

    // ===================== 5. CEO 薪酬 =====================

    /**
     * CEO 薪酬（v2）：不再按 日薪×2 固定领取。
     * 规则：当日利润 = 当日收入 - 当日成本；只有当日利润 > 0、企业账户余额 ≥ 员工日薪 × ceoReserveDays
     * 时，才发放 min(CEO 日薪, 当日利润 × ceoProfitShareRatio)，且 CEO 必须存活。
     * 当日亏损或余额低于警戒线 → 当日薪酬为 0，彻底杜绝掏空公司套利。
     */
    private int payCeoSalaries() {
        int paidCount = 0;
        BigDecimal shareRatio = props.getCompany().getCeoProfitShareRatio();
        int reserveDays = props.getCompany().getCeoReserveDays();
        for (Company c : companyRepository.findByStatus(CompanyStatus.ACTIVE)) {
            stockService.normalize(c);
            Long ownerId = c.getOwnerAccountId();
            if (ownerId == null) continue;
            Account owner = accountRepository.findById(ownerId).orElse(null);
            if (owner == null || !owner.isAlive()) continue;
            BigDecimal ceoDaily = c.getCeoDailySalary();
            if (!Money.isPositive(ceoDaily)) continue;
            BigDecimal dailyProfit = Money.scale(c.getDailyRevenue().subtract(c.getDailyExpense()));
            if (!Money.isPositive(dailyProfit)) continue;
            BigDecimal reserve = Money.scale(c.getDailySalary().multiply(BigDecimal.valueOf(reserveDays)));
            BigDecimal bal = companyService.balanceOf(c);
            if (bal.compareTo(reserve) < 0) continue;
            BigDecimal pay = Money.scale(ceoDaily.min(dailyProfit.multiply(shareRatio)));
            if (!Money.isPositive(pay)) continue;
            if (bal.compareTo(pay) < 0) pay = bal;
            if (!Money.isPositive(pay)) continue;
            ledgerService.transfer(c.getAccountId(), ownerId, pay, TxType.WAGE,
                    c.getName() + " CEO 薪酬（与当日利润挂钩）");
            companyService.recordExpense(c, pay);
            paidCount++;
        }
        return paidCount;
    }

    // ===================== 3. 生活消费 =====================

    private int[] dailyConsumption(long day) {
        int satisfied = 0;
        int unsatisfied = 0;
        List<Account> residents = accountRepository.findByTypeInAndAliveTrue(List.of(AccountType.PLAYER, AccountType.NPC));
        for (Account acc : residents) {
            Map<NeedType, Long> prefs = new HashMap<>();
            for (ConsumptionPreference p : preferenceRepository.findByAccountId(acc.getId())) {
                prefs.put(p.getNeedType(), p.getCompanyId());
            }
            for (NeedType need : NeedType.values()) {
                Venue venue = consumeNeed(acc, need, prefs.get(need), day);
                if (venue != null) {
                    satisfied++;
                    markSatisfied(acc.getId(), need, day, venue.name, venue.paid);
                } else {
                    unsatisfied++;
                }
            }
            acc.setLastConsumedDay(day);
            accountRepository.save(acc);
        }
        return new int[]{satisfied, unsatisfied};
    }

    private record Venue(String name, BigDecimal paid) {}

    private Venue consumeNeed(Account acc, NeedType need, Long prefCompanyId, long day) {
        return switch (need) {
            case HOUSING -> consumeHousing(acc);
            case CLOTHING -> consumeService(acc, List.of(Industry.CLOTHING), prefCompanyId, need);
            case FOOD -> consumeService(acc, List.of(Industry.RESTAURANT), prefCompanyId, need);
            case TRANSPORT -> {
                if (acc.isOwnsCar()) yield new Venue("自有汽车", Money.ZERO);
                yield consumeService(acc, List.of(Industry.BUS), prefCompanyId, need);
            }
            case SPIRITUAL -> {
                if (acc.isEntrepreneur()) {
                    // 企业家的精神文明消费必须前往赌场
                    yield consumeService(acc, List.of(Industry.CASINO), prefCompanyId, need);
                }
                yield consumeService(acc, List.of(Industry.BAR, Industry.CASINO), prefCompanyId, need);
            }
        };
    }

    /**
     * 住房需求：
     * - 企业家：必须拥有自有住房（且自住），否则不满足；
     * - 普通居民：自住自有房产免费满足；租住的按日支付房租；无处可住时自动租入最便宜的可租房源。
     */
    private Venue consumeHousing(Account acc) {
        Optional<Property> occupied = propertyService.occupiedBy(acc.getId());
        if (acc.isEntrepreneur()) {
            if (occupied.isPresent() && occupied.get().getStatus() == PropertyStatus.OWNER_OCCUPIED) {
                return new Venue("自有住房 " + occupied.get().getName(), Money.ZERO);
            }
            return null;
        }
        if (occupied.isPresent()) {
            Property p = occupied.get();
            if (p.getStatus() == PropertyStatus.OWNER_OCCUPIED) {
                return new Venue("自有住房 " + p.getName(), Money.ZERO);
            }
            return payRent(acc, p);
        }
        // 无房户：自动租入最便宜的可租房源
        List<Property> forRent = propertyRepository.findForRentCheapestFirst();
        for (Property p : forRent) {
            if (acc.getId().equals(p.getOwnerAccountId())) continue;
            BigDecimal rent = propertyService.dailyRent(p);
            if (acc.getBalance().compareTo(rent) >= 0) {
                p.setOccupantAccountId(acc.getId());
                p.setStatus(PropertyStatus.RENTED);
                propertyRepository.save(p);
                return payRent(acc, p);
            }
        }
        return null;
    }

    private Venue payRent(Account acc, Property p) {
        BigDecimal rent = propertyService.dailyRent(p);
        if (acc.getBalance().compareTo(rent) < 0) {
            return null;
        }
        Long landlord = propertyService.landlordAccountId(p);
        ledgerService.transfer(acc.getId(), landlord, rent, TxType.RENT, "房租 " + p.getName());
        return new Venue("租赁住房 " + p.getName(), rent);
    }

    /**
     * 服务消费（v2 弹性需求）：
     * - 先计算同行业在营商家的平均价 avg；
     * - 每家商家的「有效价格」= 标价 × 溢价惩罚 / 低价引流折扣；
     * - 顾客在仍有接待容量的商家中选有效价格最低者 → 高于均价的商家客流下降、低价商家吸引客流；
     * - 若顾客设置了偏好商家，且该商家可接待、有效价格不超过最优价 × prefTolerance，则优先选择偏好商家；
     * - 容量不足时无人可接待 → 该需求本日未满足（满员商家的排队溢出由 NPC 调价自动吸收）。
     */
    private Venue consumeService(Account acc, List<Industry> industries, Long prefCompanyId, NeedType need) {
        List<Company> candidates = new ArrayList<>();
        for (Industry ind : industries) {
            candidates.addAll(companyRepository.findActiveByIndustryCheapestFirst(ind));
        }
        if (candidates.isEmpty()) return null;
        for (Company c : candidates) stockService.normalize(c);
        candidates.sort(Comparator.comparing(Company::getPrice));

        BigDecimal avg = BigDecimal.ZERO;
        for (Company c : candidates) avg = avg.add(c.getPrice());
        avg = avg.divide(BigDecimal.valueOf(candidates.size()), 4, RoundingMode.HALF_UP);
        if (!Money.isPositive(avg)) avg = BigDecimal.ONE;

        Map<Long, BigDecimal> effective = new HashMap<>();
        for (Company c : candidates) effective.put(c.getId(), effectivePrice(c.getPrice(), avg));

        candidates.sort(Comparator.comparing(c -> effective.get(c.getId())));
        Company best = null;
        for (Company c : candidates) {
            if (canServe(c, acc)) {
                best = c;
                break;
            }
        }
        if (best == null) return null;

        Company chosen = best;
        if (prefCompanyId != null && !prefCompanyId.equals(best.getId())) {
            Company pref = candidates.stream().filter(c -> c.getId().equals(prefCompanyId)).findFirst().orElse(null);
            if (pref != null && canServe(pref, acc)) {
                BigDecimal prefEff = effective.get(pref.getId());
                BigDecimal bestEff = effective.get(best.getId());
                if (prefEff.compareTo(bestEff.multiply(props.getMarket().getPrefTolerance())) <= 0) {
                    chosen = pref;
                }
            }
        }

        BigDecimal price = chosen.getPrice();
        ledgerService.transfer(acc.getId(), chosen.getAccountId(), price, TxType.CONSUME,
                need.getLabel() + "消费: " + chosen.getName());
        companyService.recordRevenue(chosen, price);
        chosen.setDailyCapacityLeft(chosen.getDailyCapacityLeft().subtract(BigDecimal.ONE));
        chosen.setDailyCustomers((chosen.getDailyCustomers() == null ? 0L : chosen.getDailyCustomers()) + 1);
        companyRepository.save(chosen);
        return new Venue(chosen.getName(), price);
    }

    /** 有效价格：高于同行均价按弹性惩罚，低于均价按折扣系数引流 */
    public BigDecimal effectivePrice(BigDecimal price, BigDecimal avg) {
        BigDecimal elasticity = props.getMarket().getPriceElasticity();
        BigDecimal boost = props.getMarket().getDiscountBoost();
        if (price.compareTo(avg) >= 0) {
            BigDecimal premium = price.divide(avg, 6, RoundingMode.HALF_UP).subtract(BigDecimal.ONE);
            return price.multiply(BigDecimal.ONE.add(premium.multiply(elasticity)));
        } else {
            BigDecimal discount = BigDecimal.ONE.subtract(price.divide(avg, 6, RoundingMode.HALF_UP));
            BigDecimal factor = BigDecimal.ONE.subtract(discount.multiply(boost)).max(new BigDecimal("0.30"));
            return price.multiply(factor).setScale(2, RoundingMode.HALF_UP);
        }
    }

    private boolean canServe(Company c, Account acc) {
        return c.getDailyCapacityLeft() != null
                && c.getDailyCapacityLeft().compareTo(BigDecimal.ONE) >= 0
                && acc.getBalance().compareTo(c.getPrice()) >= 0;
    }

    private void markSatisfied(Long accountId, NeedType need, long day, String venueName, BigDecimal paid) {
        NeedSatisfaction ns = needSatisfactionRepository.findByAccountIdAndNeedType(accountId, need)
                .orElseGet(() -> {
                    NeedSatisfaction n = new NeedSatisfaction();
                    n.setAccountId(accountId);
                    n.setNeedType(need);
                    return n;
                });
        ns.setLastSatisfiedDay(day);
        ns.setLastVenueName(venueName);
        ns.setLastPaidAmount(paid);
        needSatisfactionRepository.save(ns);
    }

    // ===================== 8. 月末结算 =====================

    public record MonthlySummary(BigDecimal gini, BigDecimal taxRate, int welfareRecipients,
                                 BigDecimal welfareTotal, BigDecimal taxTotal, int medicalCount,
                                 int unsatisfiedNeedCount, BigDecimal dividendTotal,
                                 BigDecimal personalTaxTotal, BigDecimal propertyTaxTotal,
                                 BigDecimal retainedTaxTotal) {}

    private MonthlySummary monthlySettlement(long day) {
        long monthStart = bootstrapService.monthStartDay(day);
        Account gov = bootstrapService.government();
        List<Account> residents = accountRepository.findByTypeInAndAliveTrue(List.of(AccountType.PLAYER, AccountType.NPC));

        // 8.1 五项生活需求重算：未完成某项需求损失 20% 血量并产生医药费
        int loss = props.getConsumption().getUnsatisfiedHealthLoss();
        BigDecimal medicalFee = Money.scale(props.getConsumption().getMedicalFee());
        int medicalCount = 0;
        int unsatisfiedNeedCount = 0;
        for (Account acc : residents) {
            boolean allSatisfied = true;
            for (NeedType need : NeedType.values()) {
                NeedSatisfaction ns = needSatisfactionRepository.findByAccountIdAndNeedType(acc.getId(), need).orElse(null);
                boolean sat = ns != null && ns.getLastSatisfiedDay() != null && ns.getLastSatisfiedDay() >= monthStart;
                // 企业家「住」需求以月末当下是否自有自住为准（月中成为企业家的玩家租房不算满足）
                if (sat && need == NeedType.HOUSING && acc.isEntrepreneur()) {
                    sat = propertyService.occupiedBy(acc.getId())
                            .map(p -> p.getStatus() == PropertyStatus.OWNER_OCCUPIED).orElse(false);
                }
                if (!sat) {
                    allSatisfied = false;
                    unsatisfiedNeedCount++;
                    acc.setHealth(Math.max(0, acc.getHealth() - loss));
                    BigDecimal payable = acc.getBalance().min(medicalFee);
                    if (Money.isPositive(payable)) {
                        ledgerService.tryTransfer(acc.getId(), gov.getId(), payable, TxType.MEDICAL,
                                "未满足【" + need.getLabel() + "】需求的医药费");
                        medicalCount++;
                    }
                }
            }
            if (allSatisfied) {
                acc.setHealth(Math.min(100, acc.getHealth() + props.getConsumption().getHealthRecoverAllSatisfied()));
            }
            accountRepository.save(acc);
        }

        // 8.2 股东会：未决提案在月末自动清算（通过则执行，否则否决）
        governanceService.closeOpenProposals();

        // 8.3 财富口径基尼：财富 = 现金 + 自有房产估值 + 持股市值（不再是单一现金余额）
        List<BigDecimal> wealthList = residents.stream().map(stockService::wealthOf).toList();
        BigDecimal gini = WealthMetrics.gini(wealthList);
        BigDecimal corporateTaxRate = WealthMetrics.dynamicTaxRate(gini,
                props.getTax().getCorporateBaseRate(), props.getTax().getCorporateMaxRate());
        WorldState world = worldStateRepository.findById(1L).orElseThrow();
        world.setCurrentGini(gini.setScale(4, RoundingMode.HALF_UP));
        world.setCurrentTaxRate(corporateTaxRate);
        worldStateRepository.save(world);

        // 8.4 企业月末：企业所得税（按利润）→ 现金分红 → 未分配利润税
        BigDecimal taxTotal = Money.ZERO;
        BigDecimal dividendTotal = Money.ZERO;
        BigDecimal retainedTaxTotal = Money.ZERO;
        for (Company c : companyRepository.findByStatus(CompanyStatus.ACTIVE)) {
            stockService.normalize(c);
            BigDecimal profit = c.getMonthlyProfit() == null ? BigDecimal.ZERO : c.getMonthlyProfit();

            // 企业所得税：仅对正利润征收；无限公司减按 90%
            BigDecimal corporateTax = Money.ZERO;
            if (profit.signum() > 0) {
                BigDecimal rate = corporateTaxRate;
                if (c.getCompanyType() == CompanyType.UNLIMITED) {
                    rate = rate.multiply(new BigDecimal("0.90"));
                }
                corporateTax = Money.scale(profit.multiply(rate));
                if (Money.isPositive(corporateTax)) {
                    LedgerEntry e = ledgerService.tryTransfer(c.getAccountId(), gov.getId(), corporateTax,
                            TxType.TAX, c.getName() + " 月度企业所得税");
                    corporateTax = e == null ? Money.ZERO : e.getAmount();
                    taxTotal = Money.scale(taxTotal.add(corporateTax));
                }
            }
            BigDecimal afterTax = Money.scale(profit.subtract(corporateTax));
            c.setLastMonthProfit(afterTax);

            // 现金分红：税后正利润 × 分红率，按持股比例分给全体股东
            BigDecimal dividendPaid = Money.ZERO;
            if (afterTax.signum() > 0 && c.getDividendRate() != null && c.getDividendRate().signum() > 0) {
                BigDecimal planned = Money.scale(afterTax.multiply(c.getDividendRate()));
                BigDecimal bal = companyService.balanceOf(c);
                if (Money.isPositive(planned) && bal.compareTo(planned) >= 0) {
                    List<ShareHolding> holders = shareHoldingRepository.findByCompanyIdOrderBySharesDesc(c.getId())
                            .stream().filter(h -> h.getShares().signum() > 0).toList();
                    BigDecimal distributed = Money.ZERO;
                    for (int i = 0; i < holders.size(); i++) {
                        ShareHolding h = holders.get(i);
                        BigDecimal amt = (i == holders.size() - 1)
                                ? Money.scale(planned.subtract(distributed))
                                : Money.scale(planned.multiply(h.getShares())
                                .divide(c.getTotalShares(), 6, RoundingMode.DOWN));
                        if (!Money.isPositive(amt)) continue;
                        LedgerEntry e = ledgerService.tryTransfer(c.getAccountId(), h.getAccountId(), amt,
                                TxType.DIVIDEND, c.getName() + " 现金分红（持股 " + h.getShares().stripTrailingZeros().toPlainString() + " 股）");
                        if (e != null) {
                            distributed = Money.scale(distributed.add(e.getAmount()));
                        }
                    }
                    dividendPaid = distributed;
                    dividendTotal = Money.scale(dividendTotal.add(dividendPaid));
                }
            }

            // 未分配利润：留存超过免税额度部分征收留存税
            BigDecimal retained = c.getRetainedEarnings().add(afterTax.subtract(dividendPaid)).max(BigDecimal.ZERO);
            BigDecimal threshold = props.getTax().getRetainedEarningsThreshold();
            BigDecimal retainedTax = Money.ZERO;
            if (retained.compareTo(threshold) > 0) {
                BigDecimal excess = retained.subtract(threshold);
                BigDecimal planned = Money.scale(excess.multiply(props.getTax().getRetainedTaxRate()));
                if (Money.isPositive(planned)) {
                    LedgerEntry e = ledgerService.tryTransfer(c.getAccountId(), gov.getId(), planned,
                            TxType.RETAINED_TAX, c.getName() + " 未分配利润税（超出 " + threshold + " 部分）");
                    retainedTax = e == null ? Money.ZERO : e.getAmount();
                    taxTotal = Money.scale(taxTotal.add(retainedTax));
                    retainedTaxTotal = Money.scale(retainedTaxTotal.add(retainedTax));
                }
            }
            c.setRetainedEarnings(Money.scale(retained.subtract(retainedTax).max(BigDecimal.ZERO)));

            // 月度台账清零（lastMonthProfit 保留用于估值/展示）
            c.setMonthlyRevenue(Money.ZERO);
            c.setMonthlyExpense(Money.ZERO);
            c.setMonthlyProfit(Money.ZERO);
            companyRepository.save(c);
        }

        // 8.5 个人所得税（累进）与房产持有税
        BigDecimal personalTaxTotal = Money.ZERO;
        BigDecimal propertyTaxTotal = Money.ZERO;
        for (Account acc : residents) {
            BigDecimal incomeTax = progressivePersonalTax(acc.getMonthlyIncome());
            if (Money.isPositive(incomeTax)) {
                LedgerEntry e = ledgerService.tryTransfer(acc.getId(), gov.getId(), incomeTax,
                        TxType.PERSONAL_TAX, "月度个人所得税（月收入 " + acc.getMonthlyIncome() + "）");
                if (e != null) {
                    personalTaxTotal = Money.scale(personalTaxTotal.add(e.getAmount()));
                    taxTotal = Money.scale(taxTotal.add(e.getAmount()));
                    acc.setMonthlyTaxPaid(Money.scale(acc.getMonthlyTaxPaid().add(e.getAmount())));
                }
            }
        }
        BigDecimal monthlyPropRate = props.getTax().getPropertyTaxAnnualRate().divide(BigDecimal.valueOf(12), 8, RoundingMode.HALF_UP);
        for (Property p : propertyRepository.findAll()) {
            if (p.getOwnerAccountId() == null) continue;
            Account owner = accountRepository.findById(p.getOwnerAccountId()).orElse(null);
            if (owner == null || !owner.isAlive()) continue;
            BigDecimal tax = Money.scale(p.getPrice().multiply(monthlyPropRate));
            if (!Money.isPositive(tax)) continue;
            LedgerEntry e = ledgerService.tryTransfer(owner.getId(), gov.getId(), tax,
                    TxType.PROPERTY_TAX, "房产持有税 " + p.getName());
            if (e != null) {
                propertyTaxTotal = Money.scale(propertyTaxTotal.add(e.getAmount()));
                taxTotal = Money.scale(taxTotal.add(e.getAmount()));
                owner.setMonthlyTaxPaid(Money.scale(owner.getMonthlyTaxPaid().add(e.getAmount())));
            }
        }

        // 8.6 财富再分配：财富 + 收入双重认定的低收入救助
        List<BigDecimal> currentWealth = new ArrayList<>();
        Map<Long, BigDecimal> wealthByAccount = new HashMap<>();
        for (Account a : residents) {
            BigDecimal w = stockService.wealthOf(a);
            wealthByAccount.put(a.getId(), w);
            currentWealth.add(w);
        }
        List<BigDecimal> sortedWealth = new ArrayList<>(currentWealth);
        Collections.sort(sortedWealth);
        BigDecimal medianWealth = sortedWealth.isEmpty() ? BigDecimal.ZERO
                : sortedWealth.get(sortedWealth.size() / 2);

        List<Account> byWealth = new ArrayList<>(residents);
        byWealth.sort(Comparator.comparing(a -> wealthByAccount.get(a.getId())));
        Map<Long, Integer> wealthRank = new HashMap<>();
        for (int i = 0; i < byWealth.size(); i++) wealthRank.put(byWealth.get(i).getId(), i);
        List<Account> byIncome = new ArrayList<>(residents);
        byIncome.sort(Comparator.comparing(Account::getMonthlyIncome));
        Map<Long, Integer> incomeRank = new HashMap<>();
        for (int i = 0; i < byIncome.size(); i++) incomeRank.put(byIncome.get(i).getId(), i);

        BigDecimal ww = props.getWelfare().getWealthWeight();
        BigDecimal iw = BigDecimal.ONE.subtract(ww);
        List<Account> byComposite = new ArrayList<>(residents);
        byComposite.sort(Comparator.comparingDouble(a -> ww.doubleValue() * wealthRank.get(a.getId())
                + iw.doubleValue() * incomeRank.get(a.getId())));

        int bottomCount = Math.max(1, (int) Math.floor(residents.size() * props.getWelfare().getBottomPercent().doubleValue()));
        bottomCount = Math.min(bottomCount, byComposite.size());
        BigDecimal perCapita = Money.scale(props.getWelfare().getPerCapitaAmount());
        int helped = 0;
        BigDecimal welfareTotal = Money.ZERO;
        for (int i = 0; i < bottomCount; i++) {
            Account poor = byComposite.get(i);
            BigDecimal w = wealthByAccount.get(poor.getId());
            // 双重认定：财富必须不高于中位数，且月收入不高于人群中位数
            if (w.compareTo(medianWealth) > 0) continue;
            if (bootstrapService.government().getBalance().compareTo(perCapita) < 0) break;
            LedgerEntry e = ledgerService.tryTransfer(gov.getId(), poor.getId(), perCapita, TxType.WELFARE,
                    "低收入救助金（第 " + bootstrapService.monthOf(day) + " 月，财富+收入双重认定）");
            if (e != null) {
                helped++;
                welfareTotal = Money.scale(welfareTotal.add(e.getAmount()));
            }
        }

        // 8.7 月度统计清零
        for (Account a : accountRepository.findAll()) {
            if (a.getType() == AccountType.GOVERNMENT) continue;
            if (a.getMonthlyIncome().signum() != 0 || a.getMonthlyTaxPaid().signum() != 0) {
                a.setMonthlyIncome(Money.ZERO);
                a.setMonthlyTaxPaid(Money.ZERO);
                accountRepository.save(a);
            }
        }

        MonthlySummary summary = new MonthlySummary(gini.setScale(4, RoundingMode.HALF_UP), corporateTaxRate,
                helped, welfareTotal, taxTotal, medicalCount, unsatisfiedNeedCount, dividendTotal,
                personalTaxTotal, propertyTaxTotal, retainedTaxTotal);
        log.info("月末结算 第{}月: 基尼={}, 企业税率={}, 救助{}人/{}元, 总税{}元(个税{} 房产税{} 留存税{}), 分红{}元, 未满足需求{}项, 医药费{}笔",
                bootstrapService.monthOf(day), summary.gini(), summary.taxRate(), helped, welfareTotal,
                taxTotal, personalTaxTotal, propertyTaxTotal, retainedTaxTotal, dividendTotal,
                unsatisfiedNeedCount, medicalCount);
        return summary;
    }

    /** 累进个人所得税：超过起征点后按档位分段计税 */
    public BigDecimal progressivePersonalTax(BigDecimal monthlyIncome) {
        if (monthlyIncome == null || monthlyIncome.compareTo(props.getTax().getPersonalThreshold()) <= 0) {
            return Money.ZERO;
        }
        BigDecimal lower = props.getTax().getPersonalThreshold();
        BigDecimal tax = BigDecimal.ZERO;
        BigDecimal lastRate = BigDecimal.ZERO;
        for (GameProperties.Bracket b : props.getTax().getPersonalBrackets()) {
            if (monthlyIncome.compareTo(lower) <= 0) break;
            BigDecimal upper = b.getUpTo() == null ? monthlyIncome : b.getUpTo();
            if (upper.compareTo(lower) <= 0) continue;
            BigDecimal slice = monthlyIncome.min(upper).subtract(lower);
            if (slice.signum() > 0) {
                tax = tax.add(slice.multiply(b.getRate()));
            }
            lower = upper;
            lastRate = b.getRate();
        }
        if (monthlyIncome.compareTo(lower) > 0 && lastRate.signum() > 0) {
            tax = tax.add(monthlyIncome.subtract(lower).multiply(lastRate));
        }
        return Money.scale(tax);
    }

    private String buildSummary(long day, int wagesPaid, int satisfied, int unsatisfied, int bankruptcies,
                                int ceoPaid, MonthlySummary monthly) {
        StringBuilder sb = new StringBuilder();
        sb.append("第").append(day).append("日结算：工资发放 ").append(wagesPaid).append(" 笔；需求满足 ")
                .append(satisfied).append(" 项，未满足 ").append(unsatisfied).append(" 项");
        if (ceoPaid > 0) sb.append("；CEO 薪酬 ").append(ceoPaid).append(" 家");
        if (bankruptcies > 0) sb.append("；企业破产 ").append(bankruptcies).append(" 家");
        if (monthly != null) {
            sb.append("；月末清算：基尼系数 ").append(monthly.gini())
                    .append("，企业税率 ").append(monthly.taxRate().multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP)).append("%")
                    .append("，总税收 ").append(monthly.taxTotal())
                    .append("，分红 ").append(monthly.dividendTotal())
                    .append("，救助 ").append(monthly.welfareRecipients()).append(" 人");
        }
        return sb.toString();
    }
}
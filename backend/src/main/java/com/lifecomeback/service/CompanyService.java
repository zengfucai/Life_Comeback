package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.*;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * 企业经营：创建、定价、招聘、解雇、注资、收购转让、购车、破产清算，以及营收/成本台账。
 * 企业的资金一律存放在其专属 COMPANY 类型 Account 中，通过 LedgerService 流转。
 */
@Service
@RequiredArgsConstructor
public class CompanyService {

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final LedgerService ledgerService;
    private final WorldBootstrapService bootstrapService;
    private final StockService stockService;

    private Account account(Long id) {
        return accountRepository.findById(id).orElseThrow(() -> new BusinessException("账户不存在"));
    }

    public BigDecimal balanceOf(Company c) {
        return account(c.getAccountId()).getBalance();
    }

    // ===================== 营收 / 成本台账（用于利润、CEO 薪酬、分红、股票定价） =====================

    /** 记一笔营业收入：同步累计 本月收入 / 当日收入 / 本月利润 */
    @Transactional
    public void recordRevenue(Company c, BigDecimal rawAmount) {
        BigDecimal amount = Money.scale(rawAmount);
        if (!Money.isPositive(amount)) return;
        stockService.normalize(c);
        c.setMonthlyRevenue(Money.scale(c.getMonthlyRevenue().add(amount)));
        c.setDailyRevenue(Money.scale(c.getDailyRevenue().add(amount)));
        c.setMonthlyProfit(Money.scale(c.getMonthlyProfit().add(amount)));
        companyRepository.save(c);
    }

    /** 记一笔营业成本：同步累计 本月成本 / 当日成本 / 本月利润（减少） */
    @Transactional
    public void recordExpense(Company c, BigDecimal rawAmount) {
        BigDecimal amount = Money.scale(rawAmount);
        if (!Money.isPositive(amount)) return;
        stockService.normalize(c);
        c.setMonthlyExpense(Money.scale(c.getMonthlyExpense().add(amount)));
        c.setDailyExpense(Money.scale(c.getDailyExpense().add(amount)));
        c.setMonthlyProfit(Money.scale(c.getMonthlyProfit().subtract(amount)));
        companyRepository.save(c);
    }

    @Transactional
    public Company createCompany(Long ownerId, String name, Industry industry, BigDecimal price,
                                 BigDecimal dailySalary, int maxEmployees, BigDecimal chipDenomination,
                                 BigDecimal initialCapital) {
        return createCompany(ownerId, name, industry, price, dailySalary, maxEmployees, chipDenomination,
                initialCapital, null, null, null, null);
    }

    @Transactional
    public Company createCompany(Long ownerId, String name, Industry industry, BigDecimal price,
                                 BigDecimal dailySalary, int maxEmployees, BigDecimal chipDenomination,
                                 BigDecimal initialCapital, CompanyType companyType,
                                 BigDecimal ceoDailySalary, BigDecimal dividendRate, BigDecimal totalShares) {
        Account owner = account(ownerId);
        if (!owner.isAlive()) throw new BusinessException("角色不可用");
        if (name == null || name.trim().length() < 2 || name.trim().length() > 30) {
            throw new BusinessException("企业名称长度需在 2-30 字之间");
        }
        if (industry == null) throw new BusinessException("请选择行业");
        validatePrice(industry, price);
        validateSalary(dailySalary);
        if (maxEmployees < 1 || maxEmployees > 100) throw new BusinessException("员工上限需在 1-100 之间");

        BigDecimal shares = totalShares == null ? props.getCompany().getDefaultTotalShares() : Money.scale(totalShares);
        if (shares.compareTo(new BigDecimal("100")) < 0 || shares.compareTo(new BigDecimal("1000000000")) > 0) {
            throw new BusinessException("总股本需在 100 ~ 10 亿股之间");
        }
        BigDecimal ceo = ceoDailySalary == null ? props.getCompany().getDefaultCeoDailySalary() : Money.scale(ceoDailySalary);
        validateCeoSalary(ceo);
        BigDecimal divRate = dividendRate == null ? props.getCompany().getDefaultDividendRate() : dividendRate;
        validateDividendRate(divRate);

        BigDecimal fee = Money.scale(props.getCompany().getRegistrationFee());
        if (owner.getBalance().compareTo(fee) < 0) {
            throw new BusinessException("余额不足以支付企业注册手续费 " + fee);
        }
        long day = ledgerService.currentGameDay();

        // 手续费进入政府财政
        Account gov = bootstrapService.government();
        ledgerService.transfer(ownerId, gov.getId(), fee, TxType.COMPANY_REGISTER_FEE, "注册企业手续费");

        Company c = new Company();
        String cname = name.trim();
        c.setName(cname);
        c.setIndustry(industry);
        c.setOwnerAccountId(ownerId);
        c.setStatus(CompanyStatus.ACTIVE);
        c.setPlayerOwned(owner.getType() == AccountType.PLAYER);
        c.setFoundedGameDay(day);
        c.setPrice(Money.scale(price));
        c.setDailySalary(Money.scale(dailySalary));
        c.setMaxEmployees(maxEmployees);
        c.setMonthlyRevenue(Money.ZERO);
        c.setDailyCapacityLeft(Money.ZERO);
        c.setTotalShares(shares);
        c.setSharePrice(BigDecimal.ONE);
        c.setListed(false);
        c.setCompanyType(companyType == null ? CompanyType.LIMITED : companyType);
        c.setCeoDailySalary(ceo);
        c.setDividendRate(divRate.setScale(4, RoundingMode.HALF_UP));
        c.setRetainedEarnings(Money.ZERO);
        c.setMonthlyExpense(Money.ZERO);
        c.setMonthlyProfit(Money.ZERO);
        c.setLastMonthProfit(Money.ZERO);
        c.setDailyRevenue(Money.ZERO);
        c.setDailyExpense(Money.ZERO);
        c.setDailyCustomers(0L);
        if (industry == Industry.CASINO) {
            c.setChipDenomination(Money.scale(chipDenomination == null
                    ? props.getCasino().getDefaultChipDenomination() : chipDenomination));
        }

        Account companyAccount = new Account();
        companyAccount.setUsername("company_" + UUID.randomUUID().toString().substring(0, 8));
        companyAccount.setDisplayName(cname);
        companyAccount.setType(AccountType.COMPANY);
        companyAccount.setBalance(Money.ZERO);
        companyAccount.setCreatedGameDay(day);
        accountRepository.save(companyAccount);
        c.setAccountId(companyAccount.getId());
        companyRepository.save(c);

        if (Money.isPositive(initialCapital)) {
            ledgerService.transfer(ownerId, companyAccount.getId(), initialCapital,
                    TxType.CAPITAL_INJECT, "向企业 " + cname + " 注入资本");
        }
        // 初始股权：创始人 100%
        stockService.createHolding(c.getId(), ownerId, shares);
        BigDecimal book = balanceOf(c).divide(shares, 2, RoundingMode.HALF_UP).max(BigDecimal.ONE);
        c.setSharePrice(book);
        companyRepository.save(c);
        owner.setEntrepreneur(true);
        accountRepository.save(owner);
        return c;
    }

    @Transactional
    public Company updateCompany(Long requesterId, Long companyId, BigDecimal price, BigDecimal dailySalary,
                                 Integer maxEmployees, BigDecimal chipDenomination) {
        return updateCompany(requesterId, companyId, price, dailySalary, maxEmployees, chipDenomination, null, null);
    }

    @Transactional
    public Company updateCompany(Long requesterId, Long companyId, BigDecimal price, BigDecimal dailySalary,
                                 Integer maxEmployees, BigDecimal chipDenomination,
                                 BigDecimal ceoDailySalary, BigDecimal dividendRate) {
        Company c = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException("企业不存在"));
        stockService.normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产");
        if (!stockService.isControlling(requesterId, companyId)) throw new BusinessException("只有控股股东（持股 ≥50%）可以调整经营策略");

        if (price != null) {
            validatePrice(c.getIndustry(), price);
            c.setPrice(Money.scale(price));
        }
        if (dailySalary != null) {
            validateSalary(dailySalary);
            c.setDailySalary(Money.scale(dailySalary));
            // 同步更新在职员工工资
            for (Employment e : employmentRepository.findByCompanyIdAndActiveTrue(companyId)) {
                e.setDailySalary(c.getDailySalary());
            }
        }
        if (maxEmployees != null) {
            if (maxEmployees < 1 || maxEmployees > 100) throw new BusinessException("员工上限需在 1-100 之间");
            long current = employmentRepository.countByCompanyIdAndActiveTrue(companyId);
            if (maxEmployees < current) throw new BusinessException("员工上限不能低于当前在职人数 " + current);
            c.setMaxEmployees(maxEmployees);
        }
        if (c.getIndustry() == Industry.CASINO && chipDenomination != null) {
            if (!Money.isPositive(chipDenomination)) throw new BusinessException("筹码面额必须大于 0");
            c.setChipDenomination(Money.scale(chipDenomination));
        }
        if (ceoDailySalary != null) {
            validateCeoSalary(ceoDailySalary);
            c.setCeoDailySalary(Money.scale(ceoDailySalary));
        }
        if (dividendRate != null) {
            validateDividendRate(dividendRate);
            c.setDividendRate(dividendRate.setScale(4, RoundingMode.HALF_UP));
        }
        return companyRepository.save(c);
    }

    /** 招聘 NPC 员工（系统自动挑选失业 NPC） */
    @Transactional
    public int hire(Long ownerId, Long companyId, int count) {
        if (count < 1 || count > 50) throw new BusinessException("单次招聘数量需在 1-50 之间");
        Company c = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException("企业不存在"));
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产");
        if (!stockService.isControlling(ownerId, companyId)) throw new BusinessException("只有控股股东（持股 ≥50%）可以招聘");

        int hired = 0;
        long day = ledgerService.currentGameDay();
        for (int i = 0; i < count; i++) {
            if (employmentRepository.countByCompanyIdAndActiveTrue(companyId) >= c.getMaxEmployees()) break;
            Account npc = findUnemployedNpc();
            if (npc == null) break;
            bootstrapService.createEmployment(npc.getId(), c, day);
            hired++;
        }
        if (hired == 0) throw new BusinessException("没有可招聘的失业 NPC 或岗位已满");
        // 新招员工当天即可接待顾客：同步增加当日剩余接待容量
        BigDecimal cap = c.getDailyCapacityLeft() == null ? Money.ZERO : c.getDailyCapacityLeft();
        c.setDailyCapacityLeft(cap.add(BigDecimal.valueOf((long) hired * props.getCompany().getCustomersPerEmployee())));
        companyRepository.save(c);
        return hired;
    }

    /** 寻找一名失业的普通 NPC（非企业家、无在职工作） */
    public Account findUnemployedNpc() {
        for (Account npc : accountRepository.findByTypeAndAliveTrue(AccountType.NPC)) {
            if (npc.isEntrepreneur()) continue;
            if (employmentRepository.existsByAccountIdAndActiveTrue(npc.getId())) continue;
            // 优先找没自己开公司的
            if (!companyRepository.findByOwnerAccountIdAndStatus(npc.getId(), CompanyStatus.ACTIVE).isEmpty()) continue;
            return npc;
        }
        return null;
    }

    @Transactional
    public void fire(Long ownerId, Long employmentId) {
        Employment e = employmentRepository.findById(employmentId)
                .orElseThrow(() -> new BusinessException("雇佣记录不存在"));
        Company c = companyRepository.findByIdForUpdate(e.getCompanyId()).orElse(null);
        if (c == null) throw new BusinessException("企业不存在");
        if (!stockService.isControlling(ownerId, e.getCompanyId())) throw new BusinessException("只有控股股东（持股 ≥50%）可以解雇员工");
        if (!e.isActive()) throw new BusinessException("该员工已离职");
        e.setActive(false);
        employmentRepository.save(e);
        BigDecimal cap = c.getDailyCapacityLeft() == null ? Money.ZERO : c.getDailyCapacityLeft();
        BigDecimal dec = BigDecimal.valueOf(props.getCompany().getCustomersPerEmployee());
        c.setDailyCapacityLeft(cap.subtract(dec).max(Money.ZERO));
        companyRepository.save(c);
    }

    @Transactional
    public Company injectCapital(Long ownerId, Long companyId, BigDecimal amount) {
        Company c = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException("企业不存在"));
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产");
        if (!stockService.isControlling(ownerId, companyId)) throw new BusinessException("只有控股股东（持股 ≥50%）可以注资");
        if (!Money.isPositive(amount)) throw new BusinessException("注资金额必须大于 0");
        ledgerService.transfer(ownerId, c.getAccountId(), Money.scale(amount),
                TxType.CAPITAL_INJECT, "向企业 " + c.getName() + " 注资");
        return c;
    }

    /** 收购/受让一家企业：买方支付对价给卖方，企业 100% 股权与所有权转移 */
    @Transactional
    public Company acquireCompany(Long buyerId, Long companyId, BigDecimal price) {
        Company c = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException("企业不存在"));
        stockService.normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产，无法收购");
        Account buyer = account(buyerId);
        if (buyer.getType() != AccountType.PLAYER) throw new BusinessException("只有玩家可以发起收购");
        if (buyerId.equals(c.getOwnerAccountId())) throw new BusinessException("不能收购自己的企业");
        if (price == null || !Money.isPositive(price)) throw new BusinessException("收购价格必须大于 0");
        Long sellerId = c.getOwnerAccountId();
        if (sellerId == null) throw new BusinessException("该企业无持有者");
        if (!stockService.isControlling(sellerId, companyId)) throw new BusinessException("该企业股权分散，控股股东持股不足 50%，请先在股市增持至 50% 或发起股东会吸收合并");
        // 收购价下限：不得低于企业账户余额、近 3 个月营收、注册手续费、总市值四者中的最大值
        BigDecimal marketCap = c.getTotalShares().multiply(c.getSharePrice());
        BigDecimal minPrice = Money.scale(balanceOf(c))
                .max(c.getMonthlyRevenue() == null ? Money.ZERO : Money.scale(c.getMonthlyRevenue().multiply(BigDecimal.valueOf(3))))
                .max(Money.scale(props.getCompany().getRegistrationFee()))
                .max(Money.scale(marketCap));
        if (Money.scale(price).compareTo(minPrice) < 0) {
            throw new BusinessException("收购价不得低于最低收购价 " + minPrice + "（不低于企业账户余额、近 3 个月营收、注册手续费与总市值）");
        }

        ledgerService.transfer(buyerId, sellerId, Money.scale(price), TxType.COMPANY_SALE,
                "收购企业 " + c.getName());
        // 股权 100% 转给买方
        stockService.transferAllSharesTo(companyId, buyerId);
        c = companyRepository.findById(companyId).orElse(c);
        c.setOwnerAccountId(buyerId);
        c.setPlayerOwned(true);
        companyRepository.save(c);
        buyer.setEntrepreneur(true);
        accountRepository.save(buyer);
        stockService.recomputeEntrepreneur(sellerId);
        return c;
    }

    /** 购买汽车（从价格最低的在营汽车 4S 店购买） */
    @Transactional
    public Account buyCar(Long accountId) {
        Account buyer = account(accountId);
        if (buyer.isOwnsCar()) throw new BusinessException("你已经拥有一辆汽车");
        List<Company> dealers = companyRepository.findActiveByIndustryCheapestFirst(Industry.CAR_DEALER);
        if (dealers.isEmpty()) throw new BusinessException("当前没有在营的汽车 4S 店");
        Company dealer = dealers.get(0);
        if (buyer.getBalance().compareTo(dealer.getPrice()) < 0) {
            throw new BusinessException("余额不足，购车需要 " + dealer.getPrice());
        }
        ledgerService.transfer(accountId, dealer.getAccountId(), dealer.getPrice(),
                TxType.CAR_PURCHASE, "在 " + dealer.getName() + " 购买汽车");
        recordRevenue(dealer, dealer.getPrice());
        buyer.setOwnsCar(true);
        return buyer;
    }

    /**
     * 企业破产清算：停业、员工失业、剩余资金优先补偿员工，剩余上缴政府，股权清零。
     * 原所有者若名下已无在营企业，则失去企业家身份。
     */
    @Transactional
    public void bankruptCompany(Long companyId, String reason) {
        Company c = companyRepository.findByIdForUpdate(companyId).orElse(null);
        if (c == null || c.getStatus() == CompanyStatus.BANKRUPT) return;

        List<Employment> employees = employmentRepository.findByCompanyIdAndActiveTrue(companyId);
        BigDecimal remaining = balanceOf(c);

        if (!employees.isEmpty() && Money.isPositive(remaining)) {
            BigDecimal share = Money.scale(remaining.divide(BigDecimal.valueOf(employees.size()), 2,
                    RoundingMode.DOWN));
            if (Money.isPositive(share)) {
                for (Employment e : employees) {
                    ledgerService.tryTransfer(c.getAccountId(), e.getAccountId(), share, TxType.WAGE,
                            c.getName() + " 破产清算补偿");
                }
            }
        }
        // 剩余资金上缴政府
        BigDecimal left = balanceOf(c);
        if (Money.isPositive(left)) {
            Account gov = bootstrapService.government();
            ledgerService.tryTransfer(c.getAccountId(), gov.getId(), left, TxType.OPERATING_FEE,
                    "破产企业剩余资金上缴");
        }

        for (Employment e : employees) {
            e.setActive(false);
            employmentRepository.save(e);
        }

        Long oldOwner = c.getOwnerAccountId();
        // 股权归零
        stockService.clearHoldings(companyId);
        c.setStatus(CompanyStatus.BANKRUPT);
        c.setOwnerAccountId(null);
        c.setListed(false);
        c.setGroupId(null);
        c.setDailyCapacityLeft(Money.ZERO);
        companyRepository.save(c);

        if (oldOwner != null) {
            stockService.recomputeEntrepreneur(oldOwner);
        }
        // 房产仍保留在原公司名下（出租收益归政府接管），不影响居住者
    }

    /** 重新计算账户的企业家身份：控股至少一家在营企业才算是企业家 */
    public void recomputeEntrepreneur(Long accountId) {
        stockService.recomputeEntrepreneur(accountId);
    }

    private void validatePrice(Industry industry, BigDecimal price) {
        if (price == null || !Money.isPositive(price)) throw new BusinessException("价格必须大于 0");
        BigDecimal min = props.getCompany().getMinPrice();
        BigDecimal max = props.getCompany().getMaxPrice();
        if (industry == Industry.REAL_ESTATE || industry == Industry.CAR_DEALER) {
            // 大宗资产价格上限放宽到 100 倍
            max = max.multiply(BigDecimal.valueOf(100));
        }
        if (price.compareTo(min) < 0 || price.compareTo(max) > 0) {
            throw new BusinessException("价格需在 " + min + " ~ " + max + " 之间");
        }
    }

    private void validateSalary(BigDecimal salary) {
        if (salary == null || salary.compareTo(BigDecimal.ONE) < 0) throw new BusinessException("工资必须大于 0");
        if (salary.compareTo(new BigDecimal("100000")) > 0) throw new BusinessException("工资过高");
    }

    private void validateCeoSalary(BigDecimal salary) {
        if (salary == null || salary.compareTo(BigDecimal.ZERO) < 0) throw new BusinessException("CEO 日薪不能为负");
        if (salary.compareTo(new BigDecimal("100000")) > 0) throw new BusinessException("CEO 日薪过高");
    }

    private void validateDividendRate(BigDecimal rate) {
        if (rate == null || rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new BusinessException("分红率需在 0~1 之间");
        }
    }
}
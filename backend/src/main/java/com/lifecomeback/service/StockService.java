package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.*;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 股份制与资本市场：股权持仓、老股买卖、增发融资、挂牌/退市、股价定价、吸收合并、控股权维护。
 * 所有资金流转均走 LedgerService，货币守恒不变；股份另外单独守恒（总股本 = 全体股东持仓之和）。
 */
@Service
@RequiredArgsConstructor
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final GameProperties props;
    private final CompanyRepository companyRepository;
    private final AccountRepository accountRepository;
    private final ShareHoldingRepository holdingRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final LedgerService ledgerService;
    private final WorldBootstrapService bootstrapService;

    private final java.util.Random random = new java.util.Random();

    // ===================== 初始化 / 兼容旧数据 =====================

    /** 补齐 v1 旧企业缺失的股份制字段，并为没有股东的企业建立初始 100% 持仓 */
    @Transactional
    public void ensureAllCompaniesNormalized() {
        for (Company c : companyRepository.findAll()) {
            boolean dirty = normalize(c);
            if (c.getStatus() == CompanyStatus.ACTIVE) {
                BigDecimal held = holdingRepository.sumSharesByCompany(c.getId());
                if (held.compareTo(BigDecimal.ZERO) <= 0 && c.getOwnerAccountId() != null) {
                    createHolding(c.getId(), c.getOwnerAccountId(), c.getTotalShares());
                    BigDecimal book = bookValuePerShare(c);
                    c.setSharePrice(book.max(BigDecimal.ONE).setScale(2, RoundingMode.HALF_UP));
                    dirty = true;
                }
            }
            if (dirty) companyRepository.save(c);
        }
    }

    /** 字段兜底：老库新增列可能为 NULL */
    public boolean normalize(Company c) {
        boolean dirty = false;
        if (c.getTotalShares() == null || c.getTotalShares().compareTo(BigDecimal.ZERO) <= 0) {
            c.setTotalShares(props.getCompany().getDefaultTotalShares());
            dirty = true;
        }
        if (c.getSharePrice() == null || c.getSharePrice().compareTo(BigDecimal.ZERO) <= 0) {
            c.setSharePrice(BigDecimal.ONE);
            dirty = true;
        }
        if (c.getListed() == null) { c.setListed(false); dirty = true; }
        if (c.getCompanyType() == null) { c.setCompanyType(CompanyType.LIMITED); dirty = true; }
        if (c.getCeoDailySalary() == null) { c.setCeoDailySalary(props.getCompany().getDefaultCeoDailySalary()); dirty = true; }
        if (c.getDividendRate() == null) { c.setDividendRate(props.getCompany().getDefaultDividendRate()); dirty = true; }
        if (c.getRetainedEarnings() == null) { c.setRetainedEarnings(BigDecimal.ZERO); dirty = true; }
        if (c.getMonthlyExpense() == null) { c.setMonthlyExpense(BigDecimal.ZERO); dirty = true; }
        if (c.getMonthlyProfit() == null) { c.setMonthlyProfit(BigDecimal.ZERO); dirty = true; }
        if (c.getLastMonthProfit() == null) { c.setLastMonthProfit(BigDecimal.ZERO); dirty = true; }
        if (c.getDailyRevenue() == null) { c.setDailyRevenue(BigDecimal.ZERO); dirty = true; }
        if (c.getDailyExpense() == null) { c.setDailyExpense(BigDecimal.ZERO); dirty = true; }
        if (c.getDailyCustomers() == null) { c.setDailyCustomers(0L); dirty = true; }
        return dirty;
    }

    public void createHolding(Long companyId, Long accountId, BigDecimal shares) {
        ShareHolding h = holdingRepository.findByCompanyIdAndAccountId(companyId, accountId).orElseGet(() -> {
            ShareHolding n = new ShareHolding();
            n.setCompanyId(companyId);
            n.setAccountId(accountId);
            n.setShares(BigDecimal.ZERO);
            return n;
        });
        h.setShares(Money.scale(h.getShares().add(shares)));
        holdingRepository.save(h);
    }

    /** 清空企业全部持仓（破产清算时调用，股份归零） */
    @Transactional
    public void clearHoldings(Long companyId) {
        holdingRepository.deleteAll(holdingRepository.findByCompanyId(companyId));
    }

    /** 把企业 100% 股份转给新老板（收购/强制变卖时调用） */
    @Transactional
    public void transferAllSharesTo(Long companyId, Long newOwnerId) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        holdingRepository.deleteAll(holdingRepository.findByCompanyId(companyId));
        createHolding(companyId, newOwnerId, c.getTotalShares());
        c.setOwnerAccountId(newOwnerId);
        c.setListed(false);
        companyRepository.save(c);
    }

    // ===================== 持仓与查询 =====================

    public BigDecimal sharesOf(Long accountId, Long companyId) {
        return holdingRepository.findByCompanyIdAndAccountId(companyId, accountId)
                .map(ShareHolding::getShares).orElse(BigDecimal.ZERO);
    }

    public BigDecimal ratioOf(Long accountId, Long companyId) {
        Company c = companyRepository.findById(companyId).orElse(null);
        if (c == null) return BigDecimal.ZERO;
        normalize(c);
        BigDecimal s = sharesOf(accountId, companyId);
        if (s.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        return s.divide(c.getTotalShares(), 6, RoundingMode.HALF_UP);
    }

    public boolean isControlling(Long accountId, Long companyId) {
        return accountId != null && ratioOf(accountId, companyId).compareTo(new BigDecimal("0.5")) >= 0;
    }

    /** 每股净资产 = 企业账户余额 / 总股本 */
    public BigDecimal bookValuePerShare(Company c) {
        BigDecimal bal = accountRepository.findById(c.getAccountId()).map(Account::getBalance).orElse(BigDecimal.ZERO);
        BigDecimal shares = c.getTotalShares() == null || c.getTotalShares().signum() <= 0
                ? props.getCompany().getDefaultTotalShares() : c.getTotalShares();
        return bal.divide(shares, 4, RoundingMode.HALF_UP);
    }

    /** 持仓记录清零后按最大股东更新控股股东（ownerAccountId） */
    @Transactional
    public void refreshController(Long companyId) {
        Company c = companyRepository.findByIdForUpdate(companyId).orElse(null);
        if (c == null || c.getStatus() != CompanyStatus.ACTIVE) return;
        List<ShareHolding> holdings = holdingRepository.findByCompanyIdOrderBySharesDesc(companyId);
        Long oldOwner = c.getOwnerAccountId();
        Long top = holdings.stream().filter(h -> h.getShares().signum() > 0)
                .map(ShareHolding::getAccountId).findFirst().orElse(null);
        if (top == null || top.equals(oldOwner)) return;
        // 第一大股东变化即更新 ownerAccountId（谁持股最多谁是被记录的 owner，但只有 ≥50% 才算控股股东）
        if (true) {
            c.setOwnerAccountId(top);
            companyRepository.save(c);
            Account newOwner = accountRepository.findById(top).orElse(null);
            if (newOwner != null) {
                newOwner.setEntrepreneur(true);
                if (newOwner.getType() == AccountType.PLAYER) c.setPlayerOwned(true);
                accountRepository.save(newOwner);
                companyRepository.save(c);
            }
            recomputeEntrepreneur(oldOwner);
        }
    }

    public void recomputeEntrepreneur(Long accountId) {
        if (accountId == null) return;
        Account a = accountRepository.findById(accountId).orElse(null);
        if (a == null) return;
        boolean owns = !companyRepository.findByOwnerAccountIdAndStatus(accountId, CompanyStatus.ACTIVE).isEmpty();
        if (a.isEntrepreneur() != owns) {
            a.setEntrepreneur(owns);
            accountRepository.save(a);
        }
    }

    // ===================== 二级市场买卖 =====================

    /** 玩家按市价从其他股东手中买入股份 */
    @Transactional
    public void buyShares(Long buyerId, Long companyId, BigDecimal rawShares) {
        BigDecimal shares = Money.scale(rawShares);
        if (shares.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("买入股数必须大于 0");
        Account buyer = accountRepository.findById(buyerId).orElseThrow(() -> new BusinessException("账户不存在"));
        if (buyer.getType() != AccountType.PLAYER) throw new BusinessException("只有玩家可以买入股票");
        if (!buyer.isAlive()) throw new BusinessException("角色不可用");
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        if (!Boolean.TRUE.equals(c.getListed())) throw new BusinessException("该企业尚未挂牌，无法公开买卖股份");

        List<ShareHolding> holders = new ArrayList<>(holdingRepository.findByCompanyIdOrderBySharesDesc(companyId));
        holders.removeIf(h -> h.getAccountId().equals(buyerId) || h.getShares().signum() <= 0);
        // 优先从非控股股东（散户 NPC）手中买入，避免一买就把大股东买没了
        holders.sort(Comparator.comparing((ShareHolding h) -> {
            Account a = accountRepository.findById(h.getAccountId()).orElse(null);
            boolean npc = a != null && a.getType() == AccountType.NPC;
            boolean owner = h.getAccountId().equals(c.getOwnerAccountId());
            return (owner ? 2 : 0) + (npc ? 0 : 1);
        }).thenComparing(ShareHolding::getShares, Comparator.reverseOrder()));
        BigDecimal available = holders.stream().map(ShareHolding::getShares).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(shares) < 0) {
            throw new BusinessException("可买入的流通股不足：当前可买 " + available.setScale(2, RoundingMode.DOWN) + " 股");
        }
        BigDecimal price = c.getSharePrice();
        BigDecimal remaining = shares;
        for (ShareHolding sellerHolding : holders) {
            if (remaining.signum() <= 0) break;
            BigDecimal take = sellerHolding.getShares().min(remaining);
            if (take.signum() <= 0) continue;
            BigDecimal cost = Money.scale(take.multiply(price));
            ledgerService.transfer(buyerId, sellerHolding.getAccountId(), cost, TxType.SHARE_TRADE,
                    "买入 " + c.getName() + " 股份 " + take.stripTrailingZeros().toPlainString() + " 股");
            sellerHolding.setShares(Money.scale(sellerHolding.getShares().subtract(take)));
            if (sellerHolding.getShares().signum() <= 0) holdingRepository.delete(sellerHolding);
            else holdingRepository.save(sellerHolding);
            createHolding(companyId, buyerId, take);
            remaining = Money.scale(remaining.subtract(take));
        }
        refreshController(companyId);
    }

    /** 玩家按市价向其他居民卖出股份 */
    @Transactional
    public void sellShares(Long sellerId, Long companyId, BigDecimal rawShares) {
        BigDecimal shares = Money.scale(rawShares);
        if (shares.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("卖出股数必须大于 0");
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        if (!Boolean.TRUE.equals(c.getListed())) throw new BusinessException("该企业尚未挂牌，无法公开买卖股份");
        ShareHolding holding = holdingRepository.findByCompanyIdAndAccountId(companyId, sellerId)
                .orElseThrow(() -> new BusinessException("你没有持有该企业股份"));
        if (holding.getShares().compareTo(shares) < 0) throw new BusinessException("持股不足，当前持有 " + holding.getShares() + " 股");

        BigDecimal price = c.getSharePrice();
        BigDecimal totalValue = Money.scale(shares.multiply(price));
        // 买家：除卖家外的富裕居民（优先 NPC），按资金从高到低依次接盘
        List<Account> buyers = accountRepository.findByTypeInAndAliveTrue(List.of(AccountType.PLAYER, AccountType.NPC))
                .stream()
                .filter(a -> !a.getId().equals(sellerId))
                .filter(a -> a.getBalance().compareTo(price) >= 0)
                .sorted(Comparator.comparing(Account::getBalance).reversed())
                .toList();
        BigDecimal budget = buyers.stream().map(Account::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (budget.compareTo(totalValue) < 0) {
            throw new BusinessException("市场买盘资金不足，无法全部卖出（可减少卖出股数）");
        }
        BigDecimal remaining = shares;
        for (Account buyer : buyers) {
            if (remaining.signum() <= 0) break;
            BigDecimal canBuy = buyer.getBalance().divide(price, 2, RoundingMode.DOWN);
            if (canBuy.compareTo(BigDecimal.ONE) < 0) continue;
            BigDecimal take = canBuy.min(remaining);
            BigDecimal cost = Money.scale(take.multiply(price));
            ledgerService.transfer(buyer.getId(), sellerId, cost, TxType.SHARE_TRADE,
                    "受让 " + c.getName() + " 股份 " + take.stripTrailingZeros().toPlainString() + " 股");
            createHolding(companyId, buyer.getId(), take);
            remaining = Money.scale(remaining.subtract(take));
        }
        holding.setShares(Money.scale(holding.getShares().subtract(shares)));
        if (holding.getShares().signum() <= 0) holdingRepository.delete(holding);
        else holdingRepository.save(holding);
        refreshController(companyId);
    }

    // ===================== 增发 / 挂牌 / 类型 =====================

    /** 增发新股融资：新股价 = 市价 × 折扣，由最富有的合格投资者（NPC）认购，资金进入企业账户 */
    @Transactional
    public Company issueSharesInternal(Long companyId, BigDecimal rawNewShares) {
        BigDecimal newShares = Money.scale(rawNewShares);
        if (newShares.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("增发股数必须大于 0");
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        if (c.getCompanyType() == CompanyType.UNLIMITED) throw new BusinessException("无限公司不能增发股份，请先变更为有限公司或股份公司");
        if (newShares.compareTo(c.getTotalShares().multiply(BigDecimal.valueOf(2))) > 0) {
            throw new BusinessException("单次增发不得超过现有总股本的 200%");
        }
        BigDecimal issuePrice = c.getSharePrice().multiply(props.getStock().getIssueDiscount()).setScale(2, RoundingMode.HALF_UP).max(new BigDecimal("0.50"));
        BigDecimal cost = Money.scale(newShares.multiply(issuePrice));
        Account investor = accountRepository.findByTypeInAndAliveTrue(List.of(AccountType.NPC)).stream()
                .filter(a -> !holdingRepository.existsByCompanyIdAndAccountIdAndSharesGreaterThan(c.getId(), a.getId(), BigDecimal.ZERO))
                .filter(a -> a.getBalance().compareTo(cost) >= 0)
                .max(Comparator.comparing(Account::getBalance)).orElse(null);
        if (investor == null) throw new BusinessException("没有足够资金的投资人认购本次增发（需 " + cost + "）");
        ledgerService.transfer(investor.getId(), c.getAccountId(), cost, TxType.SHARE_ISSUE,
                c.getName() + " 增发 " + newShares.stripTrailingZeros().toPlainString() + " 股");
        c.setTotalShares(Money.scale(c.getTotalShares().add(newShares)));
        companyRepository.save(c);
        createHolding(c.getId(), investor.getId(), newShares);
        return c;
    }

    @Transactional
    public Company setListed(Long requesterId, Long companyId, boolean listed) {
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        if (!isControlling(requesterId, companyId)) throw new BusinessException("只有控股股东（持股 ≥50%）可以决定挂牌/退市");
        if (listed) {
            if (Boolean.TRUE.equals(c.getListed())) throw new BusinessException("该企业已经挂牌");
            if (c.getCompanyType() != CompanyType.JOINT_STOCK) throw new BusinessException("只有股份公司可以挂牌，请先变更为股份公司");
            if (c.getTotalShares().compareTo(props.getStock().getMinListingShares()) < 0) {
                throw new BusinessException("挂牌要求总股本不低于 " + props.getStock().getMinListingShares() + " 股");
            }
            BigDecimal fee = Money.scale(props.getStock().getListingFee());
            if (ledgerBalance(c).compareTo(fee) < 0) throw new BusinessException("企业账户余额不足以支付挂牌费 " + fee);
            ledgerService.transfer(c.getAccountId(), bootstrapService.government().getId(), fee, TxType.LISTING_FEE,
                    c.getName() + " 挂牌费");
            c.setListed(true);
        } else {
            if (!Boolean.TRUE.equals(c.getListed())) throw new BusinessException("该企业尚未挂牌");
            c.setListed(false);
        }
        return companyRepository.save(c);
    }

    @Transactional
    public Company convertType(Long requesterId, Long companyId, CompanyType type) {
        if (type == null) throw new BusinessException("请选择企业类型");
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        if (!isControlling(requesterId, companyId)) throw new BusinessException("只有控股股东（持股 ≥50%）可以变更企业类型");
        if (Boolean.TRUE.equals(c.getListed()) && type != CompanyType.JOINT_STOCK) {
            throw new BusinessException("挂牌公司不能直接变更为非股份公司，请先退市");
        }
        if (c.getCompanyType() == type) throw new BusinessException("企业已经是" + type.getLabel());
        c.setCompanyType(type);
        return companyRepository.save(c);
    }

    /** 吸收合并：合并方（须由申请人控股）现金买断目标公司全部少数股东，承接其资产、员工、房产并注销目标公司 */
    @Transactional
    public Company mergeCompanies(Long requesterId, Long acquirerId, Long targetId) {
        if (acquirerId.equals(targetId)) throw new BusinessException("不能与自己合并");
        Company acquirer = companyRepository.findByIdForUpdate(acquirerId).orElseThrow(() -> new BusinessException("合并方企业不存在"));
        Company target = companyRepository.findByIdForUpdate(targetId).orElseThrow(() -> new BusinessException("被合并企业不存在"));
        normalize(acquirer);
        normalize(target);
        if (acquirer.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("合并方企业不在营");
        if (target.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("目标企业不在营");
        if (!isControlling(requesterId, acquirerId)) throw new BusinessException("只有合并方的控股股东（持股 ≥50%）可以发起吸收合并");

        BigDecimal targetBook = bookValuePerShare(target);
        BigDecimal buyoutPrice = target.getSharePrice().max(targetBook).max(new BigDecimal("0.50"));
        List<ShareHolding> holders = holdingRepository.findByCompanyId(targetId);
        // 先校验合并方资金是否足够买断全部外部股东
        BigDecimal externalCost = BigDecimal.ZERO;
        for (ShareHolding h : holders) {
            if (h.getAccountId().equals(acquirerId) || h.getAccountId().equals(requesterId)) continue;
            externalCost = externalCost.add(Money.scale(h.getShares().multiply(buyoutPrice)));
        }
        BigDecimal acquirerBal = ledgerBalance(acquirer);
        if (acquirerBal.compareTo(externalCost) < 0) {
            throw new BusinessException("合并方账户资金不足以买断目标公司少数股东：需要 " + externalCost + "，当前 " + acquirerBal);
        }
        for (ShareHolding h : holders) {
            if (h.getAccountId().equals(acquirerId) || h.getAccountId().equals(requesterId)) continue;
            BigDecimal cost = Money.scale(h.getShares().multiply(buyoutPrice));
            if (Money.isPositive(cost)) {
                ledgerService.transfer(acquirer.getAccountId(), h.getAccountId(), cost, TxType.MERGER_BUYOUT,
                        "吸收合并 " + target.getName() + " 买断 " + h.getShares().stripTrailingZeros().toPlainString() + " 股");
            }
        }
        // 目标公司账户余额并入合并方
        BigDecimal targetBal = ledgerBalance(target);
        if (Money.isPositive(targetBal)) {
            ledgerService.transfer(target.getAccountId(), acquirer.getAccountId(), targetBal, TxType.GROUP_POOL,
                    target.getName() + " 并入 " + acquirer.getName() + " 的资金");
        }
        // 员工转入合并方
        for (Employment e : employmentRepository.findByCompanyIdAndActiveTrue(targetId)) {
            e.setCompanyId(acquirerId);
            employmentRepository.save(e);
        }
        // 房企名下房产转入合并方
        for (Property p : propertyRepository.findByCompanyId(targetId)) {
            p.setCompanyId(acquirerId);
            propertyRepository.save(p);
        }
        Long oldOwner = target.getOwnerAccountId();
        // 注销目标公司
        holdingRepository.deleteAll(holders);
        target.setStatus(CompanyStatus.MERGED);
        target.setOwnerAccountId(null);
        target.setListed(false);
        target.setDailyCapacityLeft(BigDecimal.ZERO);
        target.setGroupId(null);
        companyRepository.save(target);

        acquirer.setMaxEmployees(Math.min(100, acquirer.getMaxEmployees() + target.getMaxEmployees()));
        companyRepository.save(acquirer);
        recomputeEntrepreneur(oldOwner);
        recomputeEntrepreneur(acquirer.getOwnerAccountId());
        log.info("{} 吸收合并 {} 完成", acquirer.getName(), target.getName());
        return acquirer;
    }

    // ===================== 分红 / 回购价值 =====================

    /** 企业净值（用于总财富核算）：账户余额 + 名下房产估值 */
    public BigDecimal companyAssetValue(Company c) {
        BigDecimal bal = ledgerBalance(c);
        return bal;
    }

    /** 个人总财富 = 现金 + 自有房产估值 + 持股按市价计算的市值 */
    public BigDecimal wealthOf(Account a) {
        BigDecimal wealth = a.getBalance() == null ? BigDecimal.ZERO : a.getBalance();
        for (Property p : propertyRepository.findByOwnerAccountId(a.getId())) {
            wealth = wealth.add(p.getPrice());
        }
        for (ShareHolding h : holdingRepository.findByAccountId(a.getId())) {
            Company c = companyRepository.findById(h.getCompanyId()).orElse(null);
            if (c == null || c.getStatus() != CompanyStatus.ACTIVE) continue;
            normalize(c);
            wealth = wealth.add(h.getShares().multiply(c.getSharePrice()));
        }
        return Money.scale(wealth);
    }

    // ===================== 每日股价更新 =====================

    /** 每个游戏日：股价向「净资产 + 盈利」决定的合理价回归，并叠加小幅随机波动 */
    @Transactional
    public void updateSharePrices() {
        BigDecimal pb = props.getStock().getPbRatio();
        BigDecimal pe = props.getStock().getPeRatio();
        BigDecimal reversion = props.getStock().getMeanReversion();
        double noise = props.getStock().getDailyNoise().doubleValue();

        for (Company c : companyRepository.findByStatus(CompanyStatus.ACTIVE)) {
            normalize(c);
            BigDecimal book = bookValuePerShare(c);
            BigDecimal profit = c.getLastMonthProfit() == null ? BigDecimal.ZERO : c.getLastMonthProfit();
            if (profit.signum() <= 0 && c.getMonthlyProfit() != null && c.getMonthlyProfit().signum() > 0) {
                profit = c.getMonthlyProfit();
            }
            BigDecimal eps = profit.signum() > 0
                    ? profit.divide(c.getTotalShares(), 4, RoundingMode.HALF_UP).max(BigDecimal.ZERO)
                    : BigDecimal.ZERO;
            BigDecimal fair = book.multiply(pb).add(eps.multiply(pe)).max(new BigDecimal("0.50"));
            BigDecimal price = c.getSharePrice();
            BigDecimal next = price.add(fair.subtract(price).multiply(reversion));
            double jitter = (random.nextDouble() * 2 - 1) * noise;
            next = next.multiply(BigDecimal.valueOf(1 + jitter));
            if (next.compareTo(new BigDecimal("0.50")) < 0) next = new BigDecimal("0.50");
            if (next.compareTo(new BigDecimal("100000")) > 0) next = new BigDecimal("100000");
            c.setSharePrice(next.setScale(2, RoundingMode.HALF_UP));
            companyRepository.save(c);
        }
    }

    private BigDecimal ledgerBalance(Company c) {
        return accountRepository.findById(c.getAccountId()).map(Account::getBalance).orElse(BigDecimal.ZERO);
    }
}
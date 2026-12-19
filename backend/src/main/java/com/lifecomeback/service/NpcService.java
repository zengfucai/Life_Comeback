package com.lifecomeback.service;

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
import java.util.List;

/**
 * NPC 自主行为：不是被动背景板。
 * 每天会自动：企业招人、失业者找工作、在职者向更高工资跳槽、
 * 企业家购置汽车与自有住房、偶尔去赌场消费娱乐、NPC 企业根据客流行情调价。
 */
@Service
@RequiredArgsConstructor
public class NpcService {

    private static final Logger log = LoggerFactory.getLogger(NpcService.class);

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final LedgerService ledgerService;
    private final CompanyService companyService;
    private final PropertyService propertyService;
    private final CasinoService casinoService;
    private final WorldBootstrapService bootstrapService;

    private final java.util.Random random = new java.util.Random();

    @Transactional
    public void dailyDecisions(long day) {
        List<Company> activeCompanies = companyRepository.findByStatus(CompanyStatus.ACTIVE);
        List<Account> npcs = accountRepository.findByTypeAndAliveTrue(AccountType.NPC);

        npcCompanyHiring(activeCompanies, day);
        npcJobMarket(npcs, activeCompanies, day);
        npcAssetPurchase(npcs);
        npcGambling(npcs);
        adjustNpcCompanyPrices(activeCompanies);
    }

    /** NPC 企业：有岗位空缺且资金足够发 3 天工资时，每天自动招聘 1 名失业者 */
    private void npcCompanyHiring(List<Company> activeCompanies, long day) {
        for (Company c : activeCompanies) {
            if (c.getOwnerAccountId() == null) continue;
            Account owner = accountRepository.findById(c.getOwnerAccountId()).orElse(null);
            if (owner == null || owner.getType() != AccountType.NPC) continue; // 玩家企业由玩家自己招聘
            long count = employmentRepository.countByCompanyIdAndActiveTrue(c.getId());
            if (count >= c.getMaxEmployees()) continue;
            BigDecimal reserve = c.getDailySalary().multiply(BigDecimal.valueOf(3));
            if (companyService.balanceOf(c).compareTo(reserve) < 0) continue;
            Account unemployed = companyService.findUnemployedNpc();
            if (unemployed != null) {
                bootstrapService.createEmployment(unemployed.getId(), c, day);
            }
        }
    }

    /** NPC 劳动力市场：失业者找最高薪空缺；在职者若别处工资高出 10% 以上则跳槽 */
    private void npcJobMarket(List<Account> npcs, List<Company> activeCompanies, long day) {
        for (Account npc : npcs) {
            if (npc.isEntrepreneur()) continue;
            Employment current = employmentRepository.findByAccountIdAndActiveTrue(npc.getId()).orElse(null);
            BigDecimal threshold = current == null
                    ? BigDecimal.ZERO
                    : current.getDailySalary().multiply(new BigDecimal("1.10"));

            Company best = null;
            for (Company c : activeCompanies) {
                if (c.getStatus() != CompanyStatus.ACTIVE) continue;
                if (npc.getId().equals(c.getOwnerAccountId())) continue;
                if (employmentRepository.countByCompanyIdAndActiveTrue(c.getId()) >= c.getMaxEmployees()) continue;
                if (c.getDailySalary().compareTo(threshold) > 0) {
                    if (best == null || c.getDailySalary().compareTo(best.getDailySalary()) > 0) {
                        best = c;
                    }
                }
            }
            if (best == null) continue;
            if (current != null) {
                current.setActive(false);
                employmentRepository.save(current);
            }
            bootstrapService.createEmployment(npc.getId(), best, day);
        }
    }

    /** NPC 企业家：有钱就买车；没有自有住房就买最便宜的待售房源 */
    private void npcAssetPurchase(List<Account> npcs) {
        for (Account npc : npcs) {
            if (!npc.isEntrepreneur()) continue;
            List<Company> owned = companyRepository.findByOwnerAccountIdAndStatus(npc.getId(), CompanyStatus.ACTIVE);
            if (owned.isEmpty()) {
                companyService.recomputeEntrepreneur(npc.getId());
                continue;
            }
            // 购车
            if (!npc.isOwnsCar()) {
                List<Company> dealers = companyRepository.findActiveByIndustryCheapestFirst(Industry.CAR_DEALER);
                if (!dealers.isEmpty() && npc.getBalance().compareTo(dealers.get(0).getPrice()) >= 0) {
                    relaxTransfer(() -> companyService.buyCar(npc.getId()));
                }
            }
            // 自有住房
            boolean ownsHome = propertyRepository.findByOwnerAccountId(npc.getId()).stream()
                    .anyMatch(p -> p.getStatus() == PropertyStatus.OWNER_OCCUPIED
                            && npc.getId().equals(p.getOccupantAccountId()));
            if (!ownsHome) {
                List<Property> forSale = propertyRepository.findByStatusOrderByPriceAsc(PropertyStatus.FOR_SALE);
                for (Property p : forSale) {
                    if (npc.getBalance().compareTo(p.getPrice()) >= 0) {
                        Property target = p;
                        relaxTransfer(() -> propertyService.buyProperty(npc.getId(), target.getId()));
                        break;
                    }
                }
            }
        }
    }

    /** NPC 偶尔进赌场娱乐：仅用零花钱下最小的注（1 筹码、无杠杆） */
    private void npcGambling(List<Account> npcs) {
        double prob = props.getCasino().getNpcGambleProbability().doubleValue();
        if (prob <= 0) return;
        List<Company> casinos = companyRepository.findActiveByIndustryCheapestFirst(Industry.CASINO);
        if (casinos.isEmpty()) return;
        for (Account npc : npcs) {
            if (random.nextDouble() >= prob) continue;
            Company casino = casinos.get(random.nextInt(casinos.size()));
            BigDecimal chip = casino.getChipDenomination() == null
                    ? props.getCasino().getDefaultChipDenomination() : casino.getChipDenomination();
            BigDecimal need = casino.getPrice().add(chip);
            if (npc.getBalance().compareTo(need.multiply(BigDecimal.valueOf(2))) < 0) continue;
            Prediction pred = random.nextBoolean() ? Prediction.BIG : Prediction.SMALL;
            relaxTransfer(() -> casinoService.bet(npc.getId(), casino.getId(), 1, 1, pred));
        }
    }

    /** NPC 企业按市场行情调价：客流火爆则提价，客流冷清则降价，幅度与上下限来自配置 */
    private void adjustNpcCompanyPrices(List<Company> activeCompanies) {
        BigDecimal rate = props.getCompany().getNpcPriceAdjustRate();
        BigDecimal minPrice = props.getCompany().getMinPrice();
        BigDecimal maxPrice = props.getCompany().getMaxPrice();
        int perEmp = props.getCompany().getCustomersPerEmployee();

        for (Company c : activeCompanies) {
            if (c.getStatus() != CompanyStatus.ACTIVE) continue;
            if (c.getOwnerAccountId() == null) continue;
            Account owner = accountRepository.findById(c.getOwnerAccountId()).orElse(null);
            if (owner == null || owner.getType() != AccountType.NPC) continue;
            if (!c.getIndustry().isConsumerService()) continue;

            long emp = employmentRepository.countByCompanyIdAndActiveTrue(c.getId());
            int capacity = (int) (emp * perEmp);
            if (capacity <= 0) continue;
            BigDecimal left = c.getDailyCapacityLeft() == null ? BigDecimal.ZERO : c.getDailyCapacityLeft();
            double utilization = 1.0 - left.doubleValue() / capacity;

            BigDecimal factor = BigDecimal.ONE;
            if (utilization > 0.8) {
                factor = BigDecimal.ONE.add(rate);
            } else if (utilization < 0.3) {
                factor = BigDecimal.ONE.subtract(rate);
            }
            if (factor.compareTo(BigDecimal.ONE) == 0) continue;

            BigDecimal newPrice = c.getPrice().multiply(factor).setScale(2, RoundingMode.HALF_UP);
            if (newPrice.compareTo(minPrice) < 0) newPrice = minPrice;
            if (newPrice.compareTo(maxPrice) > 0) newPrice = maxPrice;
            if (newPrice.compareTo(c.getPrice()) != 0) {
                c.setPrice(newPrice);
                companyRepository.save(c);
            }
        }
    }

    /** 业务上可忽略的失败（如刚好被别处抢先），不影响当日结算 */
    private void relaxTransfer(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.debug("NPC 行为被跳过: {}", e.getMessage());
        }
    }
}
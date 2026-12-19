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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 世界初始化：政府财政账户、NPC 人口、各行业企业、房产供应。
 * 所有规模参数来自 game.seed.* 配置，不硬编码。
 * 每个企业都拥有独立的 AccountType.COMPANY 资金账户，货币守恒天然成立。
 */
@Service
@RequiredArgsConstructor
public class WorldBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(WorldBootstrapService.class);
    public static final String GOV_USERNAME = "GOVERNMENT";
    public static final String GOV_DISPLAY_NAME = "政府财政账户";
    private static final LocalDate GAME_EPOCH = LocalDate.of(2000, 1, 1);

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final WorldStateRepository worldStateRepository;
    private final ShareHoldingRepository shareHoldingRepository;
    private final LedgerService ledgerService;

    public String gameDateString(long gameDay) {
        return GAME_EPOCH.plusDays(Math.max(0, gameDay - 1)).toString();
    }

    public int monthOf(long gameDay) {
        return (int) ((gameDay - 1) / props.getDaysPerMonth()) + 1;
    }

    public int dayOfMonth(long gameDay) {
        return (int) ((gameDay - 1) % props.getDaysPerMonth()) + 1;
    }

    public long monthStartDay(long gameDay) {
        return (long) (monthOf(gameDay) - 1) * props.getDaysPerMonth() + 1;
    }

    @Transactional
    public boolean seedIfNeeded() {
        if (worldStateRepository.existsById(1L)) {
            return false;
        }
        if (!props.getSeed().isEnabled()) {
            throw new IllegalStateException("世界尚未初始化且 game.seed.enabled=false");
        }

        WorldState world = new WorldState();
        world.setId(1L);
        world.setGameDay(1);
        world.setStartedAt(java.time.Instant.now());
        world.setLastTickSummary("世界刚刚诞生");
        worldStateRepository.save(world);

        // 1. 政府财政账户（初始国库是货币投放的唯一来源，之后只能收支流转）
        Account government = new Account();
        government.setUsername(GOV_USERNAME);
        government.setDisplayName(GOV_DISPLAY_NAME);
        government.setType(AccountType.GOVERNMENT);
        government.setBalance(Money.scale(props.getSeed().getGovernmentInitialTreasury()));
        government.setCreatedGameDay(1L);
        accountRepository.save(government);

        long gameDay = world.getGameDay();

        // 2. NPC 人口：企业家（多领一笔创业启动金，随后注入企业）+ 普通劳动者
        int npcCount = props.getSeed().getNpcCount();
        int industryCount = Industry.values().length;
        int companiesPerIndustry = Math.max(1, props.getSeed().getCompaniesPerIndustry());
        int entrepreneurCount = Math.min(Math.max(1, npcCount / 2), industryCount * companiesPerIndustry);

        List<Account> entrepreneurs = new ArrayList<>();
        for (int i = 0; i < entrepreneurCount; i++) {
            Account npc = newNpc(i + 1, props.getSeed().getNpcInitialMoney()
                    .add(props.getSeed().getEntrepreneurInitialCapital())
                    .add(props.getSeed().getEntrepreneurHousingBudget()), gameDay);
            npc.setEntrepreneur(true);
            accountRepository.save(npc);
            entrepreneurs.add(npc);
        }
        List<Account> workers = new ArrayList<>();
        for (int i = entrepreneurCount; i < npcCount; i++) {
            Account npc = newNpc(i + 1, props.getSeed().getNpcInitialMoney(), gameDay);
            accountRepository.save(npc);
            workers.add(npc);
        }

        // 3. 企业：每个行业 companiesPerIndustry 家，由企业家 NPC 出资设立
        List<Company> allCompanies = new ArrayList<>();
        int entIdx = 0;
        for (Industry industry : Industry.values()) {
            for (int k = 0; k < companiesPerIndustry; k++) {
                Account owner = entrepreneurs.get(entIdx % entrepreneurs.size());
                entIdx++;
                Company c = new Company();
                String cname = industry.getLabel() + "·" + branchName(industry, k);
                c.setName(cname);
                c.setIndustry(industry);
                c.setOwnerAccountId(owner.getId());
                c.setStatus(CompanyStatus.ACTIVE);
                c.setPlayerOwned(false);
                c.setFoundedGameDay(gameDay);
                applyIndustryDefaults(c, industry);

                // 企业资金账户
                Account companyAccount = new Account();
                companyAccount.setUsername("company_" + UUID.randomUUID().toString().substring(0, 8));
                companyAccount.setDisplayName(cname);
                companyAccount.setType(AccountType.COMPANY);
                companyAccount.setBalance(Money.ZERO);
                companyAccount.setCreatedGameDay(gameDay);
                accountRepository.save(companyAccount);
                c.setAccountId(companyAccount.getId());

                companyRepository.save(c);
                // 出资：老板 -> 企业（记录账本）
                ledgerService.transfer(owner.getId(), companyAccount.getId(),
                        props.getSeed().getEntrepreneurInitialCapital(),
                        TxType.CAPITAL_INJECT, "初始出资");
                // 初始股权：创始人 100% 持股，股价 = 每股净资产（不低于 1）
                com.lifecomeback.domain.ShareHolding h = new com.lifecomeback.domain.ShareHolding();
                h.setCompanyId(c.getId());
                h.setAccountId(owner.getId());
                h.setShares(c.getTotalShares());
                shareHoldingRepository.save(h);
                c.setSharePrice(props.getSeed().getEntrepreneurInitialCapital()
                        .divide(c.getTotalShares(), 2, java.math.RoundingMode.HALF_UP).max(BigDecimal.ONE));
                companyRepository.save(c);
                allCompanies.add(c);
            }
        }

        // 4. 雇佣：普通 NPC 劳动者尽量分配到各企业岗位
        int workerIdx = 0;
        for (Company c : allCompanies) {
            // 开局接近满编雇佣（每家企业预留若干空缺岗位给劳动力市场竞争），保证各行业日接待能力足以覆盖全体居民的基础需求
            int target = Math.max(1, c.getMaxEmployees() - Math.max(0, props.getSeed().getStaffingVacancyPerCompany()));
            int hire = Math.min(target, Math.max(0, workers.size() - workerIdx));
            for (int i = 0; i < hire && workerIdx < workers.size(); i++, workerIdx++) {
                createEmployment(workers.get(workerIdx).getId(), c, gameDay);
            }
            // 初始化当日剩余接待容量，避免首次结算前界面一直显示 0
            c.setDailyCapacityLeft(Money.of((long) hire * props.getCompany().getCustomersPerEmployee()));
            companyRepository.save(c);
        }

        // 5. 房产供应：房地产公司名下房源。
        //    - 待售房源数量 = max(propertiesPerRealEstate, npcCount)；
        //    - 待租房源同样按人口规模供给，保证「住」这一需求有足够房源可租（房地产供应属于可扩展参数）。
        Random random = new Random(20260101L);
        int saleSupply = Math.max(0, props.getSeed().getPropertiesPerRealEstate());
        int rentSupply = Math.max(saleSupply, props.getSeed().getNpcCount());
        for (Company c : allCompanies) {
            if (c.getIndustry() != Industry.REAL_ESTATE) continue;
            String prefix = c.getName().replace("房地产·", "");
            for (int i = 0; i < saleSupply; i++) {
                int tier = i % 5;
                Property p = new Property();
                p.setName(prefix + " " + unitName(tier) + "-" + (i + 1));
                p.setCompanyId(c.getId());
                p.setPrice(Money.of(25000 + tier * 8000 + random.nextInt(1000)));
                p.setMonthlyRent(Money.of(600 + tier * 180 + random.nextInt(50)));
                p.setStatus(PropertyStatus.FOR_SALE);
                propertyRepository.save(p);
            }
            for (int i = 0; i < rentSupply; i++) {
                int tier = i % 5;
                Property p = new Property();
                p.setName(prefix + "·" + unitName(tier) + "出租房-" + (i + 1));
                p.setCompanyId(c.getId());
                p.setPrice(Money.of(25000 + tier * 8000 + random.nextInt(1000)));
                p.setMonthlyRent(Money.of(600 + tier * 180 + random.nextInt(50)));
                p.setStatus(PropertyStatus.FOR_RENT);
                propertyRepository.save(p);
            }
        }

        // 5.5 企业家开局安家：用自带购房预算从房地产公司购入最便宜的待售房源（自有自住，资金仍留在体系内）
        seedEntrepreneurHousing(entrepreneurs, allCompanies, gameDay);

        // 6. 记录世界初始货币总量（= 所有账户余额之和）
        BigDecimal total = accountRepository.sumAllBalances();
        world.setInitialTotalMoney(Money.scale(total));
        world.setCurrentTaxRate(props.getTax().getBaseRate());
        worldStateRepository.save(world);

        log.info("世界初始化完成：NPC={}, 企业={}, 房产={}, 初始货币总量={}",
                npcCount, allCompanies.size(), propertyRepository.count(), total);
        return true;
    }

    /**
     * 企业家开局购房：规则要求「企业家必须自有自住」。
     * 每位企业家用创业时携带的安家预算，向在营房地产公司购买一套待售房源；
     * 购房款经由 LedgerService 从企业家账户转入房企账户，货币总量不变。
     */
    private void seedEntrepreneurHousing(List<Account> entrepreneurs, List<Company> companies, long gameDay) {
        List<Property> forSale = new ArrayList<>(propertyRepository.findByStatusOrderByPriceAsc(PropertyStatus.FOR_SALE));
        if (forSale.isEmpty()) return;
        int cursor = 0;
        for (Account owner : entrepreneurs) {
            while (cursor < forSale.size()) {
                Property p = forSale.get(cursor++);
                Company dev = companies.stream().filter(c -> c.getId().equals(p.getCompanyId())).findFirst().orElse(null);
                if (dev == null || dev.getStatus() != CompanyStatus.ACTIVE) continue;
                if (owner.getBalance().compareTo(p.getPrice()) < 0) continue;
                ledgerService.transfer(owner.getId(), dev.getAccountId(), p.getPrice(), TxType.PROPERTY_PURCHASE,
                        "企业家安家购房 " + p.getName());
                p.setOwnerAccountId(owner.getId());
                p.setOccupantAccountId(owner.getId());
                p.setStatus(PropertyStatus.OWNER_OCCUPIED);
                propertyRepository.save(p);
                break;
            }
        }
    }

    public Employment createEmployment(Long accountId, Company company, long gameDay) {
        Employment emp = new Employment();
        emp.setAccountId(accountId);
        emp.setCompanyId(company.getId());
        emp.setDailySalary(company.getDailySalary());
        emp.setAutoWork(true);
        emp.setActive(true);
        emp.setHiredGameDay(gameDay);
        return employmentRepository.save(emp);
    }

    private Account newNpc(int index, BigDecimal money, long gameDay) {
        Account a = new Account();
        a.setUsername(String.format("npc_%04d", index));
        a.setDisplayName("市民" + String.format("%04d", index));
        a.setType(AccountType.NPC);
        a.setBalance(Money.scale(money));
        a.setCreatedGameDay(gameDay);
        return a;
    }

    private void applyIndustryDefaults(Company c, Industry industry) {
        c.setPrice(Money.of(switch (industry) {
            case CLOTHING -> 60;
            case RESTAURANT -> 60;
            case REAL_ESTATE -> 50000;   // 参考房价，实际成交以具体房源价格为准
            case CAR_DEALER -> 20000;
            case BUS -> 25;
            case BAR -> 100;
            case CASINO -> props.getCasino().getDefaultEntryFee().doubleValue();
        }));
        // 日薪：普通员工 300，企业主按 owner-income-multiplier 领取经营所得；与日常五维消费水平相匹配
        c.setDailySalary(Money.of(switch (industry) {
            case REAL_ESTATE, CAR_DEALER -> 300;
            case BUS -> 280;
            default -> 300;
        }));
        c.setMaxEmployees(switch (industry) {
            case RESTAURANT, BUS, CLOTHING -> 8;
            case CASINO -> 5;
            case BAR -> 4;
            case REAL_ESTATE, CAR_DEALER -> 3;
        });
        c.setMonthlyRevenue(Money.ZERO);
        c.setDailyCapacityLeft(Money.ZERO);
        // v2 股份制与经营报表默认值
        c.setTotalShares(props.getCompany().getDefaultTotalShares());
        c.setSharePrice(BigDecimal.ONE);
        c.setListed(false);
        c.setCompanyType(com.lifecomeback.domain.enums.CompanyType.LIMITED);
        c.setCeoDailySalary(props.getCompany().getDefaultCeoDailySalary());
        c.setDividendRate(props.getCompany().getDefaultDividendRate());
        c.setRetainedEarnings(Money.ZERO);
        c.setMonthlyExpense(Money.ZERO);
        c.setMonthlyProfit(Money.ZERO);
        c.setLastMonthProfit(Money.ZERO);
        c.setDailyRevenue(Money.ZERO);
        c.setDailyExpense(Money.ZERO);
        c.setDailyCustomers(0L);
        if (industry == Industry.CASINO) {
            c.setChipDenomination(Money.scale(props.getCasino().getDefaultChipDenomination()));
        }
    }

    private String branchName(Industry industry, int k) {
        String[] names = {"星辉", "鼎盛", "远航", "祥云", "金穗", "华盛"};
        return names[k % names.length] + (k >= names.length ? (k / names.length + 1) + "号" : "");
    }

    private String unitName(int tier) {
        String[] names = {"简居", "安寓", "雅苑", "府邸", "豪庭"};
        return names[Math.floorMod(tier, names.length)];
    }

    /** 政府财政账户 */
    public Account government() {
        return accountRepository.findFirstByType(AccountType.GOVERNMENT)
                .orElseThrow(() -> new IllegalStateException("政府账户不存在"));
    }
}
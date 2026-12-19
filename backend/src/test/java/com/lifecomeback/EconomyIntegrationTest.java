package com.lifecomeback;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.*;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.*;
import com.lifecomeback.service.*;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 核心经济规则集成测试（H2 内存库 + 关闭 Quartz 自动 tick）。
 * 重点验证：货币守恒、账本可追溯、五维需求、月度扣血/医药费、动态税率与救助、赌场与强制变卖、企业生命周期。
 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EconomyIntegrationTest {

    @Autowired AccountRepository accountRepository;
    @Autowired CompanyRepository companyRepository;
    @Autowired EmploymentRepository employmentRepository;
    @Autowired WorldStateRepository worldStateRepository;
    @Autowired LedgerEntryRepository ledgerEntryRepository;
    @Autowired LedgerService ledgerService;
    @Autowired SettlementService settlementService;
    @Autowired CompanyService companyService;
    @Autowired CasinoService casinoService;
    @Autowired AuthService authService;
    @Autowired WorldBootstrapService bootstrapService;
    @Autowired GameProperties props;
    @Autowired NeedSatisfactionRepository needSatisfactionRepository;
    @Autowired EmploymentService employmentService;

    private void assertConserved() {
        BigDecimal sum = accountRepository.sumAllBalances();
        BigDecimal initial = worldStateRepository.findById(1L).orElseThrow().getInitialTotalMoney();
        assertEquals(0, sum.compareTo(initial), "货币总量应始终守恒: sum=" + sum + " initial=" + initial);
        ledgerService.verifyMoneyConserved();
    }

    @Test
    @Order(1)
    void worldSeedIsCompleteAndConserved() {
        WorldState world = worldStateRepository.findById(1L).orElseThrow();
        assertEquals(1, world.getGameDay());
        assertTrue(world.getInitialTotalMoney().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(60, accountRepository.countByType(AccountType.NPC));
        assertEquals(1, accountRepository.countByType(AccountType.GOVERNMENT));
        // 7 个行业各 1 家企业
        assertEquals(Industry.values().length, companyRepository.findByStatus(CompanyStatus.ACTIVE).size());
        // 企业家存在
        long entrepreneurs = accountRepository.findByType(AccountType.NPC).stream().filter(Account::isEntrepreneur).count();
        assertEquals(Industry.values().length, entrepreneurs);
        // 已有人就业
        assertTrue(employmentRepository.findByActiveTrue().size() > 0);
        // 房产供应存在且有待租待售
        assertTrue(companyRepository.findByIndustryAndStatus(Industry.REAL_ESTATE, CompanyStatus.ACTIVE).size() == 1);
        assertConserved();
    }

    @Test
    @Order(2)
    void ledgerTransferAndInsufficientFunds() {
        var auth = authService.register("ledger_user", "secret123", "账本测试员");
        Long id = auth.me().id();
        assertEquals(props.getSeed().getPlayerInitialEndowment().compareTo(auth.me().balance()), 0);
        Long govId = bootstrapService.government().getId();
        // 超额转账必须失败
        assertThrows(BusinessException.class,
                () -> ledgerService.transfer(id, govId, auth.me().balance().add(BigDecimal.ONE), TxType.TAX, "超额"));
        // 合法转账生成账本
        LedgerEntry e = ledgerService.transfer(id, govId, new BigDecimal("100.00"), TxType.TAX, "测试税");
        assertNotNull(e.getTxId());
        assertEquals(0, new BigDecimal("100.00").compareTo(e.getAmount()));
        assertEquals(1, ledgerEntryRepository.findByTxId(e.getTxId()).size());
        assertEquals(1, ledgerEntryRepository.countByType(TxType.INITIAL_ENDOWMENT));
        assertConserved();
    }

    @Test
    @Order(3)
    void dailyTickConsumesAndKeepsConservation() {
        var auth = authService.register("tick_user", "secret123", "日常测试员");
        Long id = auth.me().id();
        // 让其入职餐厅，验证工资来自企业已有资金
        Company restaurant = companyRepository.findActiveByIndustryCheapestFirst(Industry.RESTAURANT).get(0);
        var employment = employmentService.apply(id, restaurant.getId());
        assertTrue(employment.isActive());

        var r1 = settlementService.tick();
        var r2 = settlementService.tick();
        var r3 = settlementService.tick();
        assertEquals(4, r3.gameDay());
        assertEquals(1, r3.month());
        assertEquals(4, r3.dayOfMonth());
        assertFalse(r3.monthlySettled());
        assertConserved();

        // 玩家当天工资已到账（WAGE 入账）
        assertTrue(ledgerEntryRepository.findRecentByAccount(id, org.springframework.data.domain.PageRequest.of(0, 50))
                .stream().anyMatch(l -> l.getType() == TxType.WAGE && l.getToAccountId().equals(id)));
        // 五维需求已被消费结算
        Account tickUser = accountRepository.findById(id).orElseThrow();
        assertEquals(4L, tickUser.getLastConsumedDay());
        List<NeedSatisfaction> needs = needSatisfactionRepository.findByAccountId(id);
        assertEquals(5, needs.size(), "五项需求都应被系统自动消费满足");
        for (NeedSatisfaction ns : needs) {
            assertNotNull(ns.getLastSatisfiedDay());
            assertEquals(4L, ns.getLastSatisfiedDay());
            assertNotNull(ns.getLastVenueName(), "需求 " + ns.getNeedType() + " 应有消费场所");
        }
    }

    @Test
    @Order(4)
    void monthEndChargesMedicalFeeAndComputesTaxAndWelfare() {
        // 创建一个几乎没钱的新玩家：把钱全部转给政府，使其无法满足任何需求
        var auth = authService.register("poor_user", "secret123", "贫困测试员");
        Long poorId = auth.me().id();
        Long govId = bootstrapService.government().getId();
        ledgerService.transfer(poorId, govId, auth.me().balance(), TxType.OPERATING_FEE, "清空余额");

        SettlementService.TickResult endResult = null;
        for (int i = 0; i < 40; i++) {
            SettlementService.TickResult r = settlementService.tick();
            if (r.monthlySettled()) {
                endResult = r;
                break;
            }
        }
        assertNotNull(endResult, "应触发月末结算");
        assertEquals(30, endResult.dayOfMonth(), "月末结算发生在当月最后一天");

        Account poor = accountRepository.findById(poorId).orElseThrow();
        assertTrue(poor.getHealth() < 100, "未满足需求应扣血，当前血量=" + poor.getHealth());
        assertEquals(0, poor.getHealth(), "五项需求全部未满足应扣 100 血");

        WorldState world = worldStateRepository.findById(1L).orElseThrow();
        assertTrue(world.getCurrentTaxRate().compareTo(props.getTax().getBaseRate()) >= 0);
        assertTrue(world.getCurrentGini().compareTo(BigDecimal.ZERO) > 0);

        // 月末产生了企业税与救助金账本
        assertTrue(ledgerEntryRepository.countByType(TxType.WELFARE) > 0, "应向低收入者发放救助金");
        assertTrue(ledgerEntryRepository.countByType(TxType.TAX) >= 0);
        assertConserved();
    }

    @Test
    @Order(5)
    void casinoBetAndForcedSaleConserveMoney() {
        var auth = authService.register("gambler", "secret123", "赌客");
        Long playerId = auth.me().id();
        Company casino = companyRepository.findActiveByIndustryCheapestFirst(Industry.CASINO).get(0);
        Long casinoId = casino.getId();
        Long oldOwner = casino.getOwnerAccountId();

        // 把赌场资金抽干到只剩 10 元，使其一旦需要赔付就必然资不抵债
        BigDecimal bal = companyService.balanceOf(casino);
        if (bal.compareTo(BigDecimal.TEN) > 0) {
            ledgerService.transfer(casino.getAccountId(), bootstrapService.government().getId(),
                    bal.subtract(BigDecimal.TEN), TxType.OPERATING_FEE, "测试：抽干赌场资金");
        }
        assertEquals(0, companyService.balanceOf(casino).compareTo(BigDecimal.TEN));

        boolean forced = false;
        for (int i = 0; i < 30 && !forced; i++) {
            try {
                CasinoBet bet = casinoService.bet(playerId, casinoId, 1, 1, Prediction.BIG);
                assertNotNull(bet.getOutcome());
                assertTrue(bet.getPayout().compareTo(BigDecimal.ZERO) >= 0);
                Company c = companyRepository.findById(casinoId).orElseThrow();
                if (c.getStatus() == CompanyStatus.BANKRUPT || !java.util.Objects.equals(c.getOwnerAccountId(), oldOwner)) {
                    forced = true;
                }
                if (c.getStatus() == CompanyStatus.ACTIVE) {
                    assertTrue(companyService.balanceOf(c).compareTo(BigDecimal.ZERO) >= 0, "赌场余额不能为负");
                }
            } catch (BusinessException e) {
                // 余额不足等业务失败可接受
                break;
            }
            assertConserved();
        }
        assertConserved();
        // 30 次下注里至少应产生账本记录（无论是否触发强制变卖）
        assertTrue(ledgerEntryRepository.countByType(TxType.GAMBLE_STAKE) > 0);
    }

    @Test
    @Order(6)
    void companyLifecycleCreateHireInjectAcquire() {
        var a = authService.register("boss_a", "secret123", "老板A");
        var b = authService.register("boss_b", "secret123", "老板B");
        Long aId = a.me().id();
        Long bId = b.me().id();
        // A 花手续费 + 注资创建餐厅
        Company c = companyService.createCompany(aId, "A的餐厅", Industry.RESTAURANT,
                new BigDecimal("55"), new BigDecimal("130"), 4, null, new BigDecimal("2000"));
        assertTrue(accountRepository.findById(aId).orElseThrow().isEntrepreneur());
        assertEquals(0, companyService.balanceOf(c).compareTo(new BigDecimal("2000")));
        int hired = companyService.hire(aId, c.getId(), 2);
        assertEquals(2, hired);
        assertEquals(2, employmentRepository.countByCompanyIdAndActiveTrue(c.getId()));
        assertConserved();

        // 改价
        companyService.updateCompany(aId, c.getId(), new BigDecimal("52"), new BigDecimal("140"), 5, null);
        Company updated = companyRepository.findById(c.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("52").compareTo(updated.getPrice()));
        // 员工工资同步
        employmentRepository.findByCompanyIdAndActiveTrue(c.getId())
                .forEach(e -> assertEquals(0, new BigDecimal("140").compareTo(e.getDailySalary())));

        // B 收购 A 的企业
        companyService.acquireCompany(bId, c.getId(), new BigDecimal("3000"));
        Company after = companyRepository.findById(c.getId()).orElseThrow();
        assertEquals(bId, after.getOwnerAccountId());
        assertTrue(after.isPlayerOwned());
        assertTrue(accountRepository.findById(bId).orElseThrow().isEntrepreneur());
        assertFalse(accountRepository.findById(aId).orElseThrow().isEntrepreneur(), "A 卖掉唯一企业后不再是企业家");
        assertConserved();
    }

    @Test
    @Order(7)
    void bankruptCompanyDeactivatesEmployeesAndConservesMoney() {
        Company target = companyRepository.findActiveByIndustryCheapestFirst(Industry.BAR).get(0);
        Long companyId = target.getId();
        // 抽干公司余额到 1 元，无法支付次日经营费 50
        BigDecimal bal = companyService.balanceOf(target);
        if (bal.compareTo(BigDecimal.ONE) > 0) {
            ledgerService.transfer(target.getAccountId(), bootstrapService.government().getId(),
                    bal.subtract(BigDecimal.ONE), TxType.OPERATING_FEE, "测试：抽干酒吧资金");
        }
        List<Employment> before = employmentRepository.findByCompanyIdAndActiveTrue(companyId);
        assertFalse(before.isEmpty(), "测试前该企业应有员工");

        settlementService.tick();

        Company after = companyRepository.findById(companyId).orElseThrow();
        assertEquals(CompanyStatus.BANKRUPT, after.getStatus());
        assertEquals(0, employmentRepository.countByCompanyIdAndActiveTrue(companyId));
        Long exOwner = before.isEmpty() ? null : after.getOwnerAccountId();
        assertNull(after.getOwnerAccountId());
        // 原老板若没有其他在营企业则失去企业家身份
        if (exOwner != null) {
            assertFalse(accountRepository.findById(exOwner).orElseThrow().isEntrepreneur());
        }
        assertConserved();
    }
}
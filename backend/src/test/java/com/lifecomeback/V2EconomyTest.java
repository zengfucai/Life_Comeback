package com.lifecomeback;

import com.lifecomeback.common.BusinessException;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** v2 经济系统测试：弹性需求、股份制、CEO 薪酬、分红、税制、集团、吸收合并、股东会 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class V2EconomyTest {

    @Autowired AccountRepository accountRepository;
    @Autowired CompanyRepository companyRepository;
    @Autowired EmploymentRepository employmentRepository;
    @Autowired WorldStateRepository worldStateRepository;
    @Autowired LedgerEntryRepository ledgerEntryRepository;
    @Autowired ShareHoldingRepository holdingRepository;
    @Autowired ShareholderProposalRepository proposalRepository;
    @Autowired ShareholderVoteRepository voteRepository;
    @Autowired LedgerService ledgerService;
    @Autowired SettlementService settlementService;
    @Autowired CompanyService companyService;
    @Autowired AuthService authService;
    @Autowired StockService stockService;
    @Autowired GroupService groupService;
    @Autowired GovernanceService governanceService;
    @Autowired WorldQueryService worldQueryService;
    @Autowired WorldBootstrapService bootstrapService;

    private void fund(Long accountId, String amount) {
        ledgerService.transfer(bootstrapService.government().getId(), accountId, new BigDecimal(amount), TxType.WELFARE, "测试注资");
    }

    private void assertConserved() {
        BigDecimal sum = accountRepository.sumAllBalances();
        BigDecimal initial = worldStateRepository.findById(1L).orElseThrow().getInitialTotalMoney();
        assertEquals(0, sum.compareTo(initial), "货币总量应守恒: sum=" + sum + " initial=" + initial);
        ledgerService.verifyMoneyConserved();
        assertSharesConserved();
    }

    private void assertSharesConserved() {
        for (Company c : companyRepository.findByStatus(CompanyStatus.ACTIVE)) {
            BigDecimal held = holdingRepository.sumSharesByCompany(c.getId());
            assertEquals(0, held.compareTo(c.getTotalShares()),
                    "股份数量守恒失败: " + c.getName() + " total=" + c.getTotalShares() + " held=" + held);
        }
        for (Company c : companyRepository.findAll()) {
            if (c.getStatus() != CompanyStatus.ACTIVE) {
                assertEquals(0, holdingRepository.sumSharesByCompany(c.getId()).compareTo(BigDecimal.ZERO),
                        "非在营企业不应再有持仓: " + c.getName());
            }
        }
    }

    @Test
    @Order(1)
    void effectivePriceReflectsElasticity() {
        BigDecimal avg = new BigDecimal("100");
        BigDecimal high = settlementService.effectivePrice(new BigDecimal("120"), avg);
        BigDecimal low = settlementService.effectivePrice(new BigDecimal("80"), avg);
        BigDecimal equal = settlementService.effectivePrice(new BigDecimal("100"), avg);
        assertTrue(high.compareTo(new BigDecimal("120")) > 0, "高于均价的商家有效价格应上升: " + high);
        assertTrue(low.compareTo(new BigDecimal("80")) < 0, "低于均价的商家有效价格应下降: " + low);
        assertEquals(0, equal.compareTo(avg));
        // 溢价 20% → 有效成本 = 120 × (1 + 0.2×0.8) = 139.20
        assertEquals(0, high.compareTo(new BigDecimal("139.20")));
    }

    @Test
    @Order(2)
    void sharesLifecycleIssueListBuySellAndControl() {
        var u1 = authService.register("v2_owner1", "secret123", "股权老板").me();
        var u2 = authService.register("v2_buyer1", "secret123", "股权买家").me();
        fund(u1.id(), "100000");
        fund(u2.id(), "20000");
        Company c = companyService.createCompany(u1.id(), "股权测试公司", Industry.CLOTHING,
                new BigDecimal("50"), new BigDecimal("100"), 5, null, new BigDecimal("10000"),
                CompanyType.JOINT_STOCK, BigDecimal.ZERO, new BigDecimal("0.40"), new BigDecimal("1000"));
        assertConserved();
        assertEquals(0, stockService.sharesOf(u1.id(), c.getId()).compareTo(new BigDecimal("1000")));
        assertTrue(stockService.isControlling(u1.id(), c.getId()));
        assertEquals(0, c.getSharePrice().compareTo(new BigDecimal("10.00")), "股价应等于每股净资产 10000/1000=10");

        // 未挂牌不得公开买卖
        assertThrows(BusinessException.class, () -> stockService.buyShares(u2.id(), c.getId(), new BigDecimal("100")));

        // 增发 500 股：投资人认购，资金进入企业账户，总股本 1500
        BigDecimal balBefore = companyService.balanceOf(c);
        stockService.issueSharesInternal(c.getId(), new BigDecimal("500"));
        Company afterIssue = companyRepository.findById(c.getId()).orElseThrow();
        assertEquals(0, afterIssue.getTotalShares().compareTo(new BigDecimal("1500")));
        assertEquals(0, afterIssue.getSharePrice().compareTo(new BigDecimal("10.00")), "增发按 9 折发行，市价保持不变直到股价更新");
        assertTrue(companyService.balanceOf(afterIssue).compareTo(balBefore.add(new BigDecimal("4500.00"))) == 0,
                "增发款应全部进入企业账户（500×10×0.9=4500）");
        assertEquals(0, stockService.ratioOf(u1.id(), c.getId()).compareTo(new BigDecimal("0.666667")));
        assertTrue(stockService.isControlling(u1.id(), c.getId()));
        assertConserved();

        // 变更为股份公司后挂牌（手续费 3000）
        stockService.setListed(u1.id(), c.getId(), true);
        assertTrue(companyRepository.findById(c.getId()).orElseThrow().getListed());

        // 买家从 NPC 投资人手中买入 100 股
        stockService.buyShares(u2.id(), c.getId(), new BigDecimal("100"));
        assertEquals(0, stockService.sharesOf(u2.id(), c.getId()).compareTo(new BigDecimal("100")));
        assertConserved();

        // 原老板卖出 400 股，跌破 50% 失去控制权
        stockService.sellShares(u1.id(), c.getId(), new BigDecimal("400"));
        assertEquals(0, stockService.sharesOf(u1.id(), c.getId()).compareTo(new BigDecimal("600")));
        assertFalse(stockService.isControlling(u1.id(), c.getId()), "持股 600/1500=40% 已不足 50%，不再是控股股东");
        assertThrows(BusinessException.class, () -> companyService.updateCompany(u1.id(), c.getId(),
                new BigDecimal("55"), null, null, null), "失去控制权后不能修改经营策略");
        assertConserved();
    }

    @Test
    @Order(3)
    void ceoSalaryOnlyFromProfitAndNeverDrainsCompany() {
        var u = authService.register("v2_ceo1", "secret123", "CEO测试").me();
        fund(u.id(), "20000");
        Company c = companyService.createCompany(u.id(), "无营收公司", Industry.CLOTHING,
                new BigDecimal("100"), new BigDecimal("100"), 1, null, new BigDecimal("5000"),
                CompanyType.LIMITED, new BigDecimal("5000"), new BigDecimal("0.30"), new BigDecimal("1000"));
        BigDecimal balBefore = companyService.balanceOf(c);
        BigDecimal ownerBefore = accountRepository.findById(u.id()).orElseThrow().getBalance();
        settlementService.tick();
        Company after = companyRepository.findById(c.getId()).orElseThrow();
        // 没有员工 → 无营收 → 当日利润为负 → CEO 薪酬为 0，公司资金只被扣了 50 经营费
        assertEquals(0, companyService.balanceOf(after).compareTo(balBefore.subtract(new BigDecimal("50.00"))));
        List<LedgerEntry> ownerLedger = ledgerEntryRepository.findRecentByAccount(u.id(), PageRequest.of(0, 50));
        assertTrue(ownerLedger.stream().noneMatch(l -> l.getType() == TxType.WAGE && l.getMemo() != null && l.getMemo().contains("CEO")),
                "无利润时 CEO 不得从公司领走任何薪酬");
        assertConserved();
    }

    @Test
    @Order(4)
    void governanceGroupAndMerger() {
        var u = authService.register("v2_group1", "secret123", "集团老板").me();
        fund(u.id(), "200000");
        Company a = companyService.createCompany(u.id(), "集团餐厅", Industry.RESTAURANT,
                new BigDecimal("80"), new BigDecimal("100"), 5, null, new BigDecimal("15000"),
                CompanyType.JOINT_STOCK, BigDecimal.ZERO, new BigDecimal("0.30"), new BigDecimal("1000"));
        Company b = companyService.createCompany(u.id(), "集团酒吧", Industry.BAR,
                new BigDecimal("80"), new BigDecimal("100"), 5, null, new BigDecimal("15000"),
                CompanyType.JOINT_STOCK, BigDecimal.ZERO, new BigDecimal("0.30"), new BigDecimal("1000"));

        // 股东会（100% 持股 → 提案自动通过）
        var p1 = governanceService.createProposal(u.id(), a.getId(), ProposalType.DIVIDEND_RATE, new BigDecimal("0.60"), null);
        assertEquals(ProposalStatus.PASSED, p1.getStatus());
        assertEquals(0, companyRepository.findById(a.getId()).orElseThrow().getDividendRate().compareTo(new BigDecimal("0.60")));

        var p2 = governanceService.createProposal(u.id(), a.getId(), ProposalType.CHANGE_TYPE, null, "LIMITED");
        assertEquals(ProposalStatus.PASSED, p2.getStatus());
        assertEquals(CompanyType.LIMITED, companyRepository.findById(a.getId()).orElseThrow().getCompanyType());

        var p3 = governanceService.createProposal(u.id(), a.getId(), ProposalType.CHANGE_TYPE, null, "JOINT_STOCK");
        assertEquals(ProposalStatus.PASSED, p3.getStatus());

        var p4 = governanceService.createProposal(u.id(), a.getId(), ProposalType.LISTING, null, null);
        assertEquals(ProposalStatus.PASSED, p4.getStatus(), "挂牌提案应执行成功: " + p4.getResultMemo());
        assertTrue(companyRepository.findById(a.getId()).orElseThrow().getListed());

        var p5 = governanceService.createProposal(u.id(), a.getId(), ProposalType.SHARE_ISSUE, new BigDecimal("400"), null);
        assertEquals(ProposalStatus.PASSED, p5.getStatus(), "增发提案应执行成功: " + p5.getResultMemo());
        Company aAfterIssue = companyRepository.findById(a.getId()).orElseThrow();
        assertEquals(0, aAfterIssue.getTotalShares().compareTo(new BigDecimal("1400")));
        assertConserved();

        // 成立集团 + 资金池划转
        CompanyGroup g = groupService.formGroup(u.id(), "测试集团", List.of(a.getId(), b.getId()));
        assertNotNull(g.getId());
        BigDecimal aBal = companyService.balanceOf(aAfterIssue);
        BigDecimal bBal = companyService.balanceOf(b);
        groupService.transferWithinGroup(u.id(), g.getId(), a.getId(), b.getId(), new BigDecimal("500"));
        assertEquals(0, companyService.balanceOf(companyRepository.findById(a.getId()).orElseThrow()).compareTo(aBal.subtract(new BigDecimal("500"))));
        assertEquals(0, companyService.balanceOf(companyRepository.findById(b.getId()).orElseThrow()).compareTo(bBal.add(new BigDecimal("500"))));
        assertConserved();

        // 吸收合并：B 现金买断 A 的少数股东（增发产生的 NPC 股东 400 股）
        BigDecimal bBefore = companyService.balanceOf(companyRepository.findById(b.getId()).orElseThrow());
        stockService.mergeCompanies(u.id(), b.getId(), a.getId());
        Company aMerged = companyRepository.findById(a.getId()).orElseThrow();
        Company bMerged = companyRepository.findById(b.getId()).orElseThrow();
        assertEquals(CompanyStatus.MERGED, aMerged.getStatus());
        assertEquals(0, holdingRepository.sumSharesByCompany(a.getId()).compareTo(BigDecimal.ZERO));
        assertTrue(bMerged.getMaxEmployees() > 5, "合并后应承接目标公司员工上限");
        assertTrue(companyService.balanceOf(bMerged).compareTo(bBefore.subtract(new BigDecimal("6000"))) > 0,
                "合并后应承接目标公司剩余资金");
        assertConserved();
    }

    @Test
    @Order(5)
    void monthEndCorporateTaxDividendRetainedTaxPersonalTax() {
        var u = authService.register("v2_tax1", "secret123", "税制测试").me();
        fund(u.id(), "100000");
        Company c = companyService.createCompany(u.id(), "税制餐厅", Industry.RESTAURANT,
                new BigDecimal("30"), new BigDecimal("100"), 5, null, new BigDecimal("20000"),
                CompanyType.LIMITED, new BigDecimal("300"), new BigDecimal("0.50"), new BigDecimal("1000"));
        companyService.hire(u.id(), c.getId(), 2);
        // 人为制造高留存，验证留存税
        Company managed = companyRepository.findById(c.getId()).orElseThrow();
        managed.setRetainedEarnings(new BigDecimal("40000"));
        companyRepository.save(managed);

        // 推进到月末
        WorldState w = worldStateRepository.findById(1L).orElseThrow();
        int guard = 0;
        SettlementService.TickResult r = null;
        while (guard++ < 32) {
            r = settlementService.tick();
            if (r.monthlySettled()) break;
        }
        assertNotNull(r);
        assertTrue(r.monthlySettled(), "应在最多 30 天内到达月末结算");

        Company after = companyRepository.findById(c.getId()).orElseThrow();
        assertTrue(after.getLastMonthProfit().signum() > 0, "餐厅正常经营应有正的税后月利润: " + after.getLastMonthProfit());
        assertTrue(after.getRetainedEarnings().compareTo(new BigDecimal("30000")) > 0, "留存收益应保留并持续对超额部分课税");

        List<LedgerEntry> ownerEntries = ledgerEntryRepository.findRecentByAccount(u.id(), PageRequest.of(0, 200));
        assertTrue(ownerEntries.stream().anyMatch(l -> l.getType() == TxType.DIVIDEND), "股东应收到现金分红");
        assertTrue(ownerEntries.stream().anyMatch(l -> l.getType() == TxType.WAGE && l.getMemo() != null && l.getMemo().contains("CEO")),
                "盈利日应发放与利润挂钩的 CEO 薪酬");
        assertTrue(ownerEntries.stream().anyMatch(l -> l.getType() == TxType.PERSONAL_TAX), "月收入超起征点应缴纳累进个税");
        List<LedgerEntry> global = ledgerEntryRepository.findRecent(PageRequest.of(0, 300));
        assertTrue(global.stream().anyMatch(l -> l.getType() == TxType.TAX), "企业应缴纳利润税");
        assertTrue(global.stream().anyMatch(l -> l.getType() == TxType.RETAINED_TAX), "应征收未分配利润税");
        assertTrue(worldStateRepository.findById(1L).orElseThrow().getCurrentGini().signum() >= 0);
        assertConserved();
    }
}
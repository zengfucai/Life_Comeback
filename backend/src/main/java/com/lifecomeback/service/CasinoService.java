package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.CasinoBet;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.LedgerEntry;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.AccountRepository;
import com.lifecomeback.repository.CasinoBetRepository;
import com.lifecomeback.repository.CompanyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * 赌场：入场费、筹码面额、杠杆、押大押小（3 颗骰子，豹子通杀）。
 * 资金在赌客与赌场之间转移；赌场赔不起时强制变卖并转让所有权。
 */
@Service
@RequiredArgsConstructor
public class CasinoService {

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final CasinoBetRepository casinoBetRepository;
    private final LedgerService ledgerService;
    private final CompanyService companyService;
    private final WorldBootstrapService bootstrapService;
    private final StockService stockService;

    private final java.util.Random random = new java.security.SecureRandom();

    @Transactional
    public CasinoBet bet(Long accountId, Long casinoId, int chips, int leverage, Prediction prediction) {
        if (chips < 1 || chips > 10000) throw new BusinessException("筹码数量需在 1-10000 之间");
        if (leverage < 1 || leverage > props.getCasino().getMaxLeverage()) {
            throw new BusinessException("杠杆倍数需在 1-" + props.getCasino().getMaxLeverage() + " 之间");
        }
        if (prediction == null) throw new BusinessException("请选择押大或押小");

        Account bettor = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        if (bettor.getType() == AccountType.GOVERNMENT || bettor.getType() == AccountType.COMPANY) {
            throw new BusinessException("该账户不能参与下注");
        }
        if (!bettor.isAlive()) throw new BusinessException("角色不可用");

        Company casino = companyRepository.findByIdForUpdate(casinoId)
                .orElseThrow(() -> new BusinessException("赌场不存在"));
        if (casino.getIndustry() != Industry.CASINO || casino.getStatus() != CompanyStatus.ACTIVE) {
            throw new BusinessException("该场所不是营业中的赌场");
        }
        long day = ledgerService.currentGameDay();

        // 入场费：每个游戏日首次进入该日收费一次
        BigDecimal entryFee = casino.getPrice();
        if (bettor.getLastCasinoEntryDay() == null || bettor.getLastCasinoEntryDay() < day) {
            if (Money.isPositive(entryFee)) {
                ledgerService.transfer(accountId, casino.getAccountId(), entryFee, TxType.ENTRY_FEE,
                        "进入赌场 " + casino.getName() + " 的入场费");
                companyService.recordRevenue(casino, entryFee);
            }
            bettor.setLastCasinoEntryDay(day);
        }

        BigDecimal chip = casino.getChipDenomination() != null && Money.isPositive(casino.getChipDenomination())
                ? casino.getChipDenomination() : props.getCasino().getDefaultChipDenomination();
        BigDecimal stake = Money.scale(chip.multiply(BigDecimal.valueOf(chips))
                .multiply(BigDecimal.valueOf(leverage)));
        if (bettor.getBalance().compareTo(stake) < 0) {
            throw new BusinessException("余额不足以支付赌注 " + stake);
        }

        ledgerService.transfer(accountId, casino.getAccountId(), stake, TxType.GAMBLE_STAKE,
                "下注 " + (prediction == Prediction.BIG ? "大" : "小") + " × " + chips + " 筹码 × " + leverage + " 倍杠杆");
        companyService.recordRevenue(casino, stake);

        int d1 = 1 + random.nextInt(6);
        int d2 = 1 + random.nextInt(6);
        int d3 = 1 + random.nextInt(6);
        int total = d1 + d2 + d3;
        boolean triple = (d1 == d2 && d2 == d3);
        boolean win = !triple && ((prediction == Prediction.BIG && total >= 11)
                || (prediction == Prediction.SMALL && total <= 10));

        BetOutcome outcome;
        BigDecimal payout = Money.ZERO;
        if (win) {
            outcome = BetOutcome.WIN;
            BigDecimal profit = Money.scale(stake.multiply(props.getCasino().getPayoutRatio()));
            BigDecimal totalDue = Money.scale(stake.add(profit));
            BigDecimal casinoBalance = companyService.balanceOf(casino);
            if (casinoBalance.compareTo(totalDue) >= 0) {
                ledgerService.transfer(casino.getAccountId(), accountId, totalDue, TxType.GAMBLE_PAYOUT,
                        "赌场 " + casino.getName() + " 赔付");
                payout = totalDue;
                companyService.recordExpense(casino, profit);
            } else {
                payout = forceSellAndPay(casino, bettor, totalDue);
            }
        } else {
            outcome = triple ? BetOutcome.HOUSE_TRIPLE : BetOutcome.LOSE;
        }

        CasinoBet bet = new CasinoBet();
        bet.setCasinoCompanyId(casinoId);
        bet.setAccountId(accountId);
        bet.setStake(stake);
        bet.setLeverage(leverage);
        bet.setPrediction(prediction);
        bet.setDice1(d1);
        bet.setDice2(d2);
        bet.setDice3(d3);
        bet.setDiceTotal(total);
        bet.setOutcome(outcome);
        bet.setPayout(payout);
        bet.setGameDay(day);
        return casinoBetRepository.save(bet);
    }

    /**
     * 赌场资金不足无法赔付：按估值强制变卖并转让所有权。
     * 新买家向原老板支付售价；赌场账户余额 + 原老板个人余额用于补足赔付，仍不足部分形成坏账（不创造货币）。
     *
     * @return 实际支付给赢家的金额
     */
    private BigDecimal forceSellAndPay(Company casino, Account winner, BigDecimal totalDue) {
        BigDecimal paid = Money.ZERO;
        Long oldOwnerId = casino.getOwnerAccountId();

        BigDecimal revenueBasis = casino.getMonthlyRevenue().max(BigDecimal.ZERO);
        BigDecimal chipBasis = (casino.getChipDenomination() == null ? BigDecimal.ZERO : casino.getChipDenomination())
                .multiply(BigDecimal.valueOf(20));
        BigDecimal valuation = Money.scale(revenueBasis.max(chipBasis)
                .multiply(BigDecimal.valueOf(props.getCasino().getForcedSaleValuationMultiple())).max(
                        new BigDecimal("10000")));

        // 寻找最富有的、非原老板、非赢家的活跃玩家/NPC 接盘
        List<Account> candidates = accountRepository
                .findByTypeInAndAliveTrue(List.of(AccountType.PLAYER, AccountType.NPC))
                .stream()
                .filter(a -> !a.getId().equals(winner.getId()))
                .filter(a -> oldOwnerId == null || !a.getId().equals(oldOwnerId))
                .filter(a -> a.getBalance().compareTo(valuation) >= 0)
                .sorted(Comparator.comparing(Account::getBalance).reversed())
                .toList();

        if (!candidates.isEmpty()) {
            Account buyer = candidates.get(0);
            Long sellerReceiver = oldOwnerId != null ? oldOwnerId : bootstrapService.government().getId();
            ledgerService.transfer(buyer.getId(), sellerReceiver, valuation, TxType.CASINO_FORCED_SALE,
                    "强制收购资不抵债的赌场 " + casino.getName());
            stockService.transferAllSharesTo(casino.getId(), buyer.getId());
            casino = companyRepository.findById(casino.getId()).orElse(casino);
            casino.setOwnerAccountId(buyer.getId());
            casino.setPlayerOwned(buyer.getType() == AccountType.PLAYER);
            companyRepository.save(casino);
            buyer.setEntrepreneur(true);
            accountRepository.save(buyer);

            LedgerEntry e1 = ledgerService.tryTransfer(casino.getAccountId(), winner.getId(), totalDue,
                    TxType.GAMBLE_PAYOUT, "赌场 " + casino.getName() + " 赔付（余额）");
            if (e1 != null) paid = Money.scale(paid.add(e1.getAmount()));
            BigDecimal shortfall = Money.scale(totalDue.subtract(paid));
            if (Money.isPositive(shortfall) && oldOwnerId != null) {
                LedgerEntry e2 = ledgerService.tryTransfer(oldOwnerId, winner.getId(), shortfall,
                        TxType.GAMBLE_PAYOUT, "原赌场老板补足赔付");
                if (e2 != null) paid = Money.scale(paid.add(e2.getAmount()));
            }
            if (oldOwnerId != null) companyService.recomputeEntrepreneur(oldOwnerId);
        } else {
            // 无人接盘：赌场赔付现有余额后破产清算，原老板以个人财产补足
            LedgerEntry e1 = ledgerService.tryTransfer(casino.getAccountId(), winner.getId(), totalDue,
                    TxType.GAMBLE_PAYOUT, "赌场 " + casino.getName() + " 赔付（全部余额）");
            if (e1 != null) paid = Money.scale(paid.add(e1.getAmount()));
            BigDecimal shortfall = Money.scale(totalDue.subtract(paid));
            if (Money.isPositive(shortfall) && oldOwnerId != null) {
                LedgerEntry e2 = ledgerService.tryTransfer(oldOwnerId, winner.getId(), shortfall,
                        TxType.GAMBLE_PAYOUT, "原赌场老板补足赔付");
                if (e2 != null) paid = Money.scale(paid.add(e2.getAmount()));
            }
            companyService.bankruptCompany(casino.getId(), "赌场资不抵债，无人接盘");
        }
        return paid;
    }
}
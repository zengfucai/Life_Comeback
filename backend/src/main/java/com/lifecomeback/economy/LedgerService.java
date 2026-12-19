package com.lifecomeback.economy;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.LedgerEntry;
import com.lifecomeback.domain.WorldState;
import com.lifecomeback.domain.enums.TxType;
import com.lifecomeback.repository.AccountRepository;
import com.lifecomeback.repository.LedgerEntryRepository;
import com.lifecomeback.repository.WorldStateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * 全游戏唯一的资金转移入口 —— 货币守恒的守门人。
 *
 * 规则：
 * 1. 任何账户余额变动都必须调用 {@link #transfer}，禁止直接 setBalance。
 * 2. transfer 只做“从 A 扣款、向 B 入账”，不创造、不销毁货币。
 * 3. 每笔转移写入不可变的 LedgerEntry 账本（含交易前后余额快照），可按 txId 追溯。
 * 4. 加锁顺序固定为账户 ID 升序，避免并发转账死锁。
 */
@Service
@RequiredArgsConstructor
public class LedgerService {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final WorldStateRepository worldStateRepository;

    /** 全局转账锁：单进程内串行化资金变动，配合数据库行锁保证绝对守恒 */
    private final Object transferMutex = new Object();

    public Long currentGameDay() {
        return worldStateRepository.findById(1L).map(WorldState::getGameDay).orElse(1L);
    }

    @Transactional
    public LedgerEntry transfer(Long fromAccountId, Long toAccountId, BigDecimal rawAmount,
                                TxType type, String memo) {
        if (fromAccountId == null || toAccountId == null) {
            throw new BusinessException("转账账户不能为空");
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new BusinessException("不能向自己转账");
        }
        BigDecimal amount = Money.scale(rawAmount);
        if (!Money.isPositive(amount)) {
            throw new BusinessException("转账金额必须大于 0");
        }

        Account from;
        Account to;
        // 固定按 ID 升序加锁
        if (fromAccountId < toAccountId) {
            from = lockAccount(fromAccountId);
            to = lockAccount(toAccountId);
        } else {
            to = lockAccount(toAccountId);
            from = lockAccount(fromAccountId);
        }

        if (from.getBalance().compareTo(amount) < 0) {
            throw new BusinessException("账户余额不足：需要 " + amount + "，当前 " + from.getBalance());
        }
        doTransfer(from, to, amount, type, memo);
        return buildAndSaveEntry(from, to, amount, type, memo);
    }

    /**
     * 尝试转账：余额不足时返回 null 而不抛异常（用于按优先级发放工资、赔付等“尽力支付”场景）。
     */
    @Transactional
    public LedgerEntry tryTransfer(Long fromAccountId, Long toAccountId, BigDecimal rawAmount,
                                   TxType type, String memo) {
        if (fromAccountId == null || toAccountId == null || fromAccountId.equals(toAccountId)) {
            return null;
        }
        BigDecimal amount = Money.scale(rawAmount);
        if (!Money.isPositive(amount)) {
            return null;
        }
        Account from;
        Account to;
        if (fromAccountId < toAccountId) {
            from = lockAccount(fromAccountId);
            to = lockAccount(toAccountId);
        } else {
            to = lockAccount(toAccountId);
            from = lockAccount(fromAccountId);
        }
        BigDecimal payable = amount.min(from.getBalance());
        if (!Money.isPositive(payable)) {
            return null;
        }
        doTransfer(from, to, payable, type, memo);
        return buildAndSaveEntry(from, to, payable, type, memo);
    }

    private Account lockAccount(Long id) {
        return accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException("账户不存在: " + id));
    }

    private void doTransfer(Account from, Account to, BigDecimal amount, TxType type, String memo) {
        from.setBalance(Money.scale(from.getBalance().subtract(amount)));
        to.setBalance(Money.scale(to.getBalance().add(amount)));
        // 记录月度收入流水口径：工资与房租计入收款方当月收入
        if (type == TxType.WAGE || type == TxType.RENT || type == TxType.DIVIDEND) {
            to.setMonthlyIncome(Money.scale(to.getMonthlyIncome().add(amount)));
        }
        if (type == TxType.TAX) {
            from.setMonthlyTaxPaid(Money.scale(from.getMonthlyTaxPaid().add(amount)));
        }
        if (from.getBalance().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("货币守恒被破坏：账户出现负余额");
        }
    }

    private LedgerEntry buildAndSaveEntry(Account from, Account to, BigDecimal amount, TxType type, String memo) {
        LedgerEntry e = new LedgerEntry();
        e.setTxId(UUID.randomUUID().toString());
        e.setGameDay(currentGameDay());
        e.setFromAccountId(from.getId());
        e.setFromName(from.getDisplayName());
        e.setToAccountId(to.getId());
        e.setToName(to.getDisplayName());
        e.setAmount(amount);
        e.setType(type);
        e.setMemo(memo);
        e.setFromBalanceAfter(from.getBalance());
        e.setToBalanceAfter(to.getBalance());
        return ledgerEntryRepository.save(e);
    }

    /** 校验货币守恒：所有账户余额之和必须等于开服时的初始货币总量 */
    @Transactional(readOnly = true)
    public void verifyMoneyConserved() {
        BigDecimal sum = accountRepository.sumAllBalances();
        BigDecimal expected = worldStateRepository.findById(1L)
                .map(WorldState::getInitialTotalMoney)
                .orElse(sum);
        if (sum.compareTo(expected) != 0) {
            throw new IllegalStateException(
                    "货币守恒校验失败：当前总额 " + sum + "，初始总额 " + expected);
        }
    }

    public Object getTransferMutex() {
        return transferMutex;
    }
}
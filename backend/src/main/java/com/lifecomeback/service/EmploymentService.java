package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.Employment;
import com.lifecomeback.domain.enums.AccountType;
import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.TxType;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.AccountRepository;
import com.lifecomeback.repository.CompanyRepository;
import com.lifecomeback.repository.EmploymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 劳动力市场：入职、辞职、自动/手动工作 */
@Service
@RequiredArgsConstructor
public class EmploymentService {

    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final LedgerService ledgerService;
    private final WorldBootstrapService bootstrapService;
    private final CompanyService companyService;

    @Transactional
    public Employment apply(Long accountId, Long companyId) {
        Account acc = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        if (acc.getType() != AccountType.PLAYER) throw new BusinessException("只有玩家可以应聘");
        if (!acc.isAlive()) throw new BusinessException("角色不可用");
        if (employmentRepository.existsByAccountIdAndActiveTrue(accountId)) {
            throw new BusinessException("你已有工作，请先辞职或更换工作");
        }
        Company c = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException("企业不存在"));
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产");
        if (accountId.equals(c.getOwnerAccountId())) throw new BusinessException("不能应聘自己的企业");
        if (employmentRepository.countByCompanyIdAndActiveTrue(companyId) >= c.getMaxEmployees()) {
            throw new BusinessException("该企业岗位已满");
        }
        return bootstrapService.createEmployment(accountId, c, ledgerService.currentGameDay());
    }

    @Transactional
    public void quit(Long accountId) {
        Employment e = employmentRepository.findByAccountIdAndActiveTrue(accountId)
                .orElseThrow(() -> new BusinessException("你当前没有工作"));
        e.setActive(false);
        employmentRepository.save(e);
    }

    @Transactional
    public Employment setAutoWork(Long accountId, boolean enabled) {
        Employment e = employmentRepository.findByAccountIdAndActiveTrue(accountId)
                .orElseThrow(() -> new BusinessException("你当前没有工作"));
        e.setAutoWork(enabled);
        return employmentRepository.save(e);
    }

    /** 手动上班（仅 autoWork=false 时需要）：领取当日工资 */
    @Transactional
    public Employment workNow(Long accountId) {
        Employment e = employmentRepository.findByAccountIdAndActiveTrue(accountId)
                .orElseThrow(() -> new BusinessException("你当前没有工作"));
        if (e.isAutoWork()) throw new BusinessException("已开启自动工作，系统会自动上班并发放工资");
        long day = ledgerService.currentGameDay();
        if (e.getLastWorkedDay() != null && e.getLastWorkedDay() == day) {
            throw new BusinessException("今天已经上过班了");
        }
        Company c = companyRepository.findById(e.getCompanyId())
                .orElseThrow(() -> new BusinessException("企业不存在"));
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已破产");
        ledgerService.transfer(c.getAccountId(), accountId, e.getDailySalary(), TxType.WAGE,
                "在 " + c.getName() + " 工作（手动上班）");
        companyService.recordExpense(c, e.getDailySalary());
        e.setLastWorkedDay(day);
        return employmentRepository.save(e);
    }
}
package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.CompanyGroup;
import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.TxType;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.CompanyGroupRepository;
import com.lifecomeback.repository.CompanyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** 集团母公司：把同一控制人控股的多家企业纳入集团，享有统一报表与资金池内部划转 */
@Service
@RequiredArgsConstructor
public class GroupService {

    private final CompanyGroupRepository groupRepository;
    private final CompanyRepository companyRepository;
    private final LedgerService ledgerService;
    private final StockService stockService;

    @Transactional
    public CompanyGroup formGroup(Long requesterId, String name, List<Long> companyIds) {
        if (name == null || name.trim().length() < 2 || name.trim().length() > 30) {
            throw new BusinessException("集团名称长度需在 2-30 字之间");
        }
        if (companyIds == null || companyIds.size() < 2) throw new BusinessException("成立集团至少需要纳入 2 家由你控股的企业");
        List<Long> distinct = companyIds.stream().distinct().toList();
        for (Long cid : distinct) {
            Company c = companyRepository.findById(cid).orElseThrow(() -> new BusinessException("企业不存在: " + cid));
            stockService.normalize(c);
            if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业不在营: " + c.getName());
            if (!stockService.isControlling(requesterId, cid)) {
                throw new BusinessException("你对 " + c.getName() + " 持股不足 50%，无法将其纳入集团");
            }
        }
        CompanyGroup g = new CompanyGroup();
        g.setName(name.trim());
        g.setControllerAccountId(requesterId);
        g.setCreatedGameDay(ledgerService.currentGameDay());
        groupRepository.save(g);
        for (Long cid : distinct) {
            Company c = companyRepository.findById(cid).orElseThrow();
            c.setGroupId(g.getId());
            companyRepository.save(c);
        }
        return g;
    }

    @Transactional
    public CompanyGroup addCompany(Long requesterId, Long groupId, Long companyId) {
        CompanyGroup g = requireController(requesterId, groupId);
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        stockService.normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业不在营");
        if (!stockService.isControlling(requesterId, companyId)) throw new BusinessException("你持股不足 50%，不能纳入该企业");
        if (c.getGroupId() != null && !c.getGroupId().equals(groupId)) throw new BusinessException("该企业已属于其他集团");
        c.setGroupId(g.getId());
        companyRepository.save(c);
        return g;
    }

    @Transactional
    public void removeCompany(Long requesterId, Long groupId, Long companyId) {
        requireController(requesterId, groupId);
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        if (!groupId.equals(c.getGroupId())) throw new BusinessException("该企业不属于本集团");
        c.setGroupId(null);
        companyRepository.save(c);
    }

    @Transactional
    public void dissolveGroup(Long requesterId, Long groupId) {
        requireController(requesterId, groupId);
        for (Company c : companyRepository.findByGroupId(groupId)) {
            c.setGroupId(null);
            companyRepository.save(c);
        }
        groupRepository.deleteById(groupId);
    }

    /** 集团资金池：在集团成员企业之间划转资金（用于支持子公司/统一调配） */
    @Transactional
    public void transferWithinGroup(Long requesterId, Long groupId, Long fromCompanyId, Long toCompanyId, BigDecimal amount) {
        requireController(requesterId, groupId);
        if (fromCompanyId.equals(toCompanyId)) throw new BusinessException("不能划转到同一家企业");
        Company from = companyRepository.findById(fromCompanyId).orElseThrow(() -> new BusinessException("转出企业不存在"));
        Company to = companyRepository.findById(toCompanyId).orElseThrow(() -> new BusinessException("转入企业不存在"));
        if (!groupId.equals(from.getGroupId()) || !groupId.equals(to.getGroupId())) {
            throw new BusinessException("两家企业都必须属于本集团");
        }
        if (from.getStatus() != CompanyStatus.ACTIVE || to.getStatus() != CompanyStatus.ACTIVE) {
            throw new BusinessException("成员企业必须处于在营状态");
        }
        if (!Money.isPositive(amount)) throw new BusinessException("划转金额必须大于 0");
        ledgerService.transfer(from.getAccountId(), to.getAccountId(), Money.scale(amount), TxType.GROUP_POOL,
                "集团资金池：" + from.getName() + " → " + to.getName());
    }

    @Transactional(readOnly = true)
    public CompanyGroup requireExisting(Long groupId) {
        return groupRepository.findById(groupId).orElseThrow(() -> new BusinessException("集团不存在"));
    }

    private CompanyGroup requireController(Long requesterId, Long groupId) {
        CompanyGroup g = groupRepository.findById(groupId).orElseThrow(() -> new BusinessException("集团不存在"));
        if (!g.getControllerAccountId().equals(requesterId)) throw new BusinessException("只有集团实际控制人可以操作");
        return g;
    }
}

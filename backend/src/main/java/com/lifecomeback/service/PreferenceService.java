package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.ConsumptionPreference;
import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.Industry;
import com.lifecomeback.domain.enums.NeedType;
import com.lifecomeback.repository.AccountRepository;
import com.lifecomeback.repository.CompanyRepository;
import com.lifecomeback.repository.ConsumptionPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 玩家预设五维需求的消费场所（每日由系统自动执行；场所倒闭则自动寻找同类替代） */
@Service
@RequiredArgsConstructor
public class PreferenceService {

    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final ConsumptionPreferenceRepository preferenceRepository;

    @Transactional
    public void setPreference(Long accountId, NeedType needType, Long companyId) {
        if (needType == null) throw new BusinessException("请选择需求类型");
        if (needType == NeedType.HOUSING) {
            throw new BusinessException("住房需求请通过「购房 / 租房」解决，无需设置消费场所");
        }
        Account acc = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        ConsumptionPreference pref = preferenceRepository.findByAccountIdAndNeedType(accountId, needType)
                .orElseGet(() -> {
                    ConsumptionPreference p = new ConsumptionPreference();
                    p.setAccountId(accountId);
                    p.setNeedType(needType);
                    return p;
                });
        if (companyId == null) {
            pref.setCompanyId(null);
            preferenceRepository.save(pref);
            return;
        }
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new BusinessException("商家不存在"));
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("该商家已停业");
        List<Industry> allowed = switch (needType) {
            case CLOTHING -> List.of(Industry.CLOTHING);
            case FOOD -> List.of(Industry.RESTAURANT);
            case TRANSPORT -> List.of(Industry.BUS, Industry.CAR_DEALER);
            case SPIRITUAL -> acc.isEntrepreneur() ? List.of(Industry.CASINO) : List.of(Industry.BAR, Industry.CASINO);
            default -> List.of();
        };
        if (!allowed.contains(c.getIndustry())) {
            throw new BusinessException("该商家行业与【" + needType.getLabel() + "】需求不匹配");
        }
        pref.setCompanyId(companyId);
        preferenceRepository.save(pref);
    }
}
package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.Company;
import com.lifecomeback.domain.Property;
import com.lifecomeback.domain.enums.AccountType;
import com.lifecomeback.domain.enums.CompanyStatus;
import com.lifecomeback.domain.enums.PropertyStatus;
import com.lifecomeback.domain.enums.TxType;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.AccountRepository;
import com.lifecomeback.repository.CompanyRepository;
import com.lifecomeback.repository.PropertyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

/** 房地产：购房、租房、房东收款、持有房源 */
@Service
@RequiredArgsConstructor
public class PropertyService {

    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final PropertyRepository propertyRepository;
    private final LedgerService ledgerService;
    private final WorldBootstrapService bootstrapService;
    private final CompanyService companyService;

    public Optional<Property> occupiedBy(Long accountId) {
        return propertyRepository.findByOccupantAccountIdAndStatusIn(accountId,
                java.util.List.of(PropertyStatus.OWNER_OCCUPIED, PropertyStatus.RENTED));
    }

    /** 房产卖方对应的资金账户：个人房东优先，否则归房地产公司，公司已破产则归政府 */
    public Long landlordAccountId(Property p) {
        if (p.getOwnerAccountId() != null) return p.getOwnerAccountId();
        Company c = companyRepository.findById(p.getCompanyId()).orElse(null);
        if (c != null && c.getStatus() == CompanyStatus.ACTIVE) return c.getAccountId();
        return bootstrapService.government().getId();
    }

    @Transactional
    public Property buyProperty(Long accountId, Long propertyId) {
        Property p = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(() -> new BusinessException("房源不存在"));
        if (p.getStatus() != PropertyStatus.FOR_SALE && p.getStatus() != PropertyStatus.FOR_RENT) {
            throw new BusinessException("该房源当前不可购买");
        }
        Account buyer = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        if (buyer.getType() != AccountType.PLAYER && buyer.getType() != AccountType.NPC) {
            throw new BusinessException("该账户不能购房");
        }
        if (accountId.equals(p.getOwnerAccountId())) throw new BusinessException("你已经是该房产的业主");
        if (buyer.getBalance().compareTo(p.getPrice()) < 0) {
            throw new BusinessException("余额不足，购房需要 " + p.getPrice());
        }

        // 释放当前居住的房产
        occupiedBy(accountId).ifPresent(old -> {
            old.setOccupantAccountId(null);
            old.setStatus(PropertyStatus.FOR_RENT);
            propertyRepository.save(old);
        });

        Long sellerAccountId = landlordAccountId(p);
        ledgerService.transfer(accountId, sellerAccountId, p.getPrice(), TxType.PROPERTY_PURCHASE,
                "购买房产 " + p.getName());
        // 若是房地产公司售出，计入其营业收入与当日收入
        Company dev = companyRepository.findById(p.getCompanyId()).orElse(null);
        if (dev != null && p.getOwnerAccountId() == null && dev.getStatus() == CompanyStatus.ACTIVE) {
            companyService.recordRevenue(dev, p.getPrice());
        }

        p.setOwnerAccountId(accountId);
        p.setOccupantAccountId(accountId);
        p.setStatus(PropertyStatus.OWNER_OCCUPIED);
        return propertyRepository.save(p);
    }

    @Transactional
    public Property rentProperty(Long accountId, Long propertyId) {
        Property p = propertyRepository.findByIdForUpdate(propertyId)
                .orElseThrow(() -> new BusinessException("房源不存在"));
        if (p.getStatus() != PropertyStatus.FOR_RENT) throw new BusinessException("该房源当前不可租赁");
        Account renter = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        if (renter.getType() != AccountType.PLAYER && renter.getType() != AccountType.NPC) {
            throw new BusinessException("该账户不能租房");
        }
        if (renter.isEntrepreneur()) throw new BusinessException("企业家必须购买自有房产，不能租房");
        if (occupiedBy(accountId).isPresent()) {
            Property cur = occupiedBy(accountId).get();
            if (cur.getStatus() == PropertyStatus.OWNER_OCCUPIED) throw new BusinessException("你已有自有住房，无需租房");
            cur.setOccupantAccountId(null);
            cur.setStatus(PropertyStatus.FOR_RENT);
            propertyRepository.save(cur);
        }
        p.setOccupantAccountId(accountId);
        p.setStatus(PropertyStatus.RENTED);
        return propertyRepository.save(p);
    }

    /** 退租：搬离当前租赁的住房 */
    @Transactional
    public void leaveRental(Long accountId) {
        Property cur = occupiedBy(accountId)
                .orElseThrow(() -> new BusinessException("你当前没有租住房屋"));
        if (cur.getStatus() == PropertyStatus.OWNER_OCCUPIED) throw new BusinessException("自住房产不能退租");
        cur.setOccupantAccountId(null);
        cur.setStatus(PropertyStatus.FOR_RENT);
        propertyRepository.save(cur);
    }

    /** 每日房租（月租 / 当月天数） */
    public BigDecimal dailyRent(Property p) {
        return p.getMonthlyRent().divide(BigDecimal.valueOf(30), 2, java.math.RoundingMode.HALF_UP);
    }
}
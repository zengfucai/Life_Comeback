package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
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
import java.util.List;

/**
 * 股东会：同股同权。任一股东可提出提案，按持股比例投票；NPC 股东按自身利益自动投票；
 * 赞成票 ≥ 总股本 50% 且多于反对票即通过并自动执行，未通过且未达门槛的提案在月末自动清算。
 */
@Service
@RequiredArgsConstructor
public class GovernanceService {

    private static final Logger log = LoggerFactory.getLogger(GovernanceService.class);

    private final GameProperties props;
    private final ShareholderProposalRepository proposalRepository;
    private final ShareholderVoteRepository voteRepository;
    private final ShareHoldingRepository holdingRepository;
    private final CompanyRepository companyRepository;
    private final AccountRepository accountRepository;
    private final StockService stockService;
    private final LedgerService ledgerService;

    @Transactional
    public ShareholderProposal createProposal(Long requesterId, Long companyId, ProposalType type,
                                              BigDecimal paramValue, String paramText) {
        if (type == null) throw new BusinessException("请选择提案类型");
        Company c = companyRepository.findByIdForUpdate(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        stockService.normalize(c);
        if (c.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("企业已不在营");
        BigDecimal myShares = stockService.sharesOf(requesterId, companyId);
        if (myShares.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("只有股东可以提出提案");

        ShareholderProposal p = new ShareholderProposal();
        p.setCompanyId(companyId);
        p.setProposerAccountId(requesterId);
        p.setType(type);
        p.setCreatedGameDay(ledgerService.currentGameDay());
        p.setStatus(ProposalStatus.OPEN);

        switch (type) {
            case DIVIDEND_RATE -> {
                if (paramValue == null || paramValue.compareTo(BigDecimal.ZERO) < 0 || paramValue.compareTo(BigDecimal.ONE) > 0) {
                    throw new BusinessException("分红率需在 0~1 之间（例如 0.3 表示 30%）");
                }
                p.setParamValue(paramValue.setScale(4, java.math.RoundingMode.HALF_UP));
            }
            case SHARE_ISSUE -> {
                if (paramValue == null || paramValue.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("增发股数必须大于 0");
                if (c.getCompanyType() == CompanyType.UNLIMITED) throw new BusinessException("无限公司不能增发股份");
                p.setParamValue(Money.scale(paramValue));
            }
            case MERGER -> {
                Long targetId;
                try { targetId = Long.parseLong(paramText == null ? "" : paramText.trim()); }
                catch (Exception e) { throw new BusinessException("请填写正确的被合并企业 ID"); }
                Company target = companyRepository.findById(targetId).orElseThrow(() -> new BusinessException("被合并企业不存在"));
                if (targetId.equals(companyId)) throw new BusinessException("不能合并自己");
                if (target.getStatus() != CompanyStatus.ACTIVE) throw new BusinessException("被合并企业不在营");
                p.setParamText(String.valueOf(targetId));
            }
            case CHANGE_TYPE -> {
                try { p.setParamText(CompanyType.valueOf(paramText == null ? "" : paramText.trim()).name()); }
                catch (Exception e) { throw new BusinessException("请选择正确的企业类型（LIMITED/UNLIMITED/JOINT_STOCK）"); }
            }
            case LISTING -> p.setParamText(Boolean.TRUE.equals(c.getListed()) ? "DELIST" : "LIST");
        }
        proposalRepository.save(p);

        // 提案人投赞成票
        castVote(p, requesterId, myShares, true);
        // NPC 股东按规则自动投票（同一企业内所有 NPC 股东）
        for (ShareHolding h : holdingRepository.findByCompanyId(companyId)) {
            if (h.getAccountId().equals(requesterId) || h.getShares().signum() <= 0) continue;
            Account holder = accountRepository.findById(h.getAccountId()).orElse(null);
            if (holder == null || holder.getType() != AccountType.NPC) continue;
            castVote(p, holder.getId(), h.getShares(), npcVote(c, p));
        }
        tallyAndMaybeExecute(p);
        return proposalRepository.findById(p.getId()).orElse(p);
    }

    @Transactional
    public ShareholderProposal vote(Long accountId, Long proposalId, boolean support) {
        ShareholderProposal p = proposalRepository.findById(proposalId).orElseThrow(() -> new BusinessException("提案不存在"));
        if (p.getStatus() != ProposalStatus.OPEN) throw new BusinessException("该提案已结束表决");
        BigDecimal shares = stockService.sharesOf(accountId, p.getCompanyId());
        if (shares.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessException("只有股东可以投票");
        var existing = voteRepository.findByProposalIdAndAccountId(proposalId, accountId);
        if (existing.isPresent()) {
            ShareholderVote v = existing.get();
            v.setSupport(support);
            v.setShares(shares);
            voteRepository.save(v);
        } else {
            castVote(p, accountId, shares, support);
        }
        tallyAndMaybeExecute(p);
        return proposalRepository.findById(p.getId()).orElse(p);
    }

    /** 月末清算所有未决提案（未达到通过门槛的自动否决） */
    @Transactional
    public void closeOpenProposals() {
        for (ShareholderProposal p : proposalRepository.findByStatus(ProposalStatus.OPEN)) {
            tallyAndMaybeExecute(p);
            ShareholderProposal fresh = proposalRepository.findById(p.getId()).orElse(p);
            if (fresh.getStatus() == ProposalStatus.OPEN) {
                fresh.setStatus(ProposalStatus.REJECTED);
                fresh.setClosedGameDay(ledgerService.currentGameDay());
                fresh.setResultMemo("未达到通过门槛（赞成票需 ≥ 总股本 50%）");
                proposalRepository.save(fresh);
            }
        }
    }

    private boolean npcVote(Company c, ShareholderProposal p) {
        return switch (p.getType()) {
            case DIVIDEND_RATE -> p.getParamValue().compareTo(c.getDividendRate()) >= 0;
            case SHARE_ISSUE -> {
                BigDecimal bal = accountRepository.findById(c.getAccountId()).map(Account::getBalance).orElse(BigDecimal.ZERO);
                yield bal.compareTo(new BigDecimal("10000")) < 0; // 缺钱时支持增发
            }
            case MERGER -> true;
            case CHANGE_TYPE -> !CompanyType.UNLIMITED.name().equals(p.getParamText());
            case LISTING -> true;
        };
    }

    private void castVote(ShareholderProposal p, Long accountId, BigDecimal shares, boolean support) {
        ShareholderVote v = voteRepository.findByProposalIdAndAccountId(p.getId(), accountId).orElseGet(ShareholderVote::new);
        v.setProposalId(p.getId());
        v.setAccountId(accountId);
        v.setShares(shares);
        v.setSupport(support);
        voteRepository.save(v);
    }

    private void tallyAndMaybeExecute(ShareholderProposal p) {
        BigDecimal yes = voteRepository.sumSupport(p.getId());
        BigDecimal no = voteRepository.sumOppose(p.getId());
        p.setVotesFor(Money.scale(yes));
        p.setVotesAgainst(Money.scale(no));
        Company c = companyRepository.findById(p.getCompanyId()).orElse(null);
        if (c == null) { p.setStatus(ProposalStatus.REJECTED); proposalRepository.save(p); return; }
        stockService.normalize(c);
        boolean passed = yes.compareTo(c.getTotalShares().multiply(new BigDecimal("0.5"))) >= 0 && yes.compareTo(no) > 0;
        if (passed) {
            execute(p, c);
        } else {
            proposalRepository.save(p);
        }
    }

    private void execute(ShareholderProposal p, Company c) {
        try {
            switch (p.getType()) {
                case DIVIDEND_RATE -> {
                    c.setDividendRate(p.getParamValue());
                    companyRepository.save(c);
                    p.setResultMemo("分红率调整为 " + p.getParamValue().multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%");
                }
                case SHARE_ISSUE -> {
                    stockService.issueSharesInternal(c.getId(), p.getParamValue());
                    p.setResultMemo("增发 " + p.getParamValue().stripTrailingZeros().toPlainString() + " 股完成");
                }
                case MERGER -> {
                    Long targetId = Long.parseLong(p.getParamText());
                    Long actor = c.getOwnerAccountId() != null ? c.getOwnerAccountId() : p.getProposerAccountId();
                    stockService.mergeCompanies(actor, c.getId(), targetId);
                    p.setResultMemo("吸收合并企业 #" + targetId + " 完成");
                }
                case CHANGE_TYPE -> {
                    Long actor = c.getOwnerAccountId() != null ? c.getOwnerAccountId() : p.getProposerAccountId();
                    Company updated = stockService.convertType(actor, c.getId(), CompanyType.valueOf(p.getParamText()));
                    p.setResultMemo("企业类型变更为" + updated.getCompanyType().getLabel());
                }
                case LISTING -> {
                    Long actor = c.getOwnerAccountId() != null ? c.getOwnerAccountId() : p.getProposerAccountId();
                    boolean toList = !Boolean.TRUE.equals(c.getListed());
                    stockService.setListed(actor, c.getId(), toList);
                    p.setResultMemo(toList ? "挂牌上市成功" : "已退市");
                }
            }
            p.setStatus(ProposalStatus.PASSED);
        } catch (RuntimeException e) {
            p.setStatus(ProposalStatus.REJECTED);
            p.setResultMemo("执行失败：" + e.getMessage());
            log.warn("提案 #{} 执行失败: {}", p.getId(), e.getMessage());
        }
        p.setClosedGameDay(ledgerService.currentGameDay());
        proposalRepository.save(p);
    }
}

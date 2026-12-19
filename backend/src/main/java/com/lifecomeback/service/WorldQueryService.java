package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.domain.*;
import com.lifecomeback.domain.enums.*;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 查询视图组装：把领域模型转换成客户端 DTO */
@Service
@RequiredArgsConstructor
public class WorldQueryService {

    private final GameProperties props;
    private final AccountRepository accountRepository;
    private final CompanyRepository companyRepository;
    private final EmploymentRepository employmentRepository;
    private final PropertyRepository propertyRepository;
    private final ConsumptionPreferenceRepository preferenceRepository;
    private final NeedSatisfactionRepository needSatisfactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final CasinoBetRepository casinoBetRepository;
    private final WorldStateRepository worldStateRepository;
    private final ShareHoldingRepository shareHoldingRepository;
    private final CompanyGroupRepository groupRepository;
    private final ShareholderProposalRepository proposalRepository;
    private final ShareholderVoteRepository voteRepository;
    private final WorldBootstrapService bootstrapService;
    private final PropertyService propertyService;
    private final StockService stockService;

    // ---------- Company ----------

    public Dtos.CompanyView toCompanyView(Company c) {
        return toCompanyView(c, null);
    }

    public Dtos.CompanyView toCompanyView(Company c, Long viewerId) {
        stockService.normalize(c);
        Account acc = accountRepository.findById(c.getAccountId()).orElse(null);
        Account owner = c.getOwnerAccountId() == null ? null
                : accountRepository.findById(c.getOwnerAccountId()).orElse(null);
        long empCount = employmentRepository.countByCompanyIdAndActiveTrue(c.getId());
        BigDecimal bal = acc == null ? BigDecimal.ZERO : acc.getBalance();
        BigDecimal rev = c.getMonthlyRevenue() == null ? BigDecimal.ZERO : c.getMonthlyRevenue().multiply(BigDecimal.valueOf(3));
        BigDecimal book = stockService.bookValuePerShare(c);
        BigDecimal marketCap = Money.scale(c.getTotalShares().multiply(c.getSharePrice()));
        BigDecimal fee = Money.scale(props.getCompany().getRegistrationFee());
        BigDecimal minAcquire = bal.max(rev).max(fee).max(marketCap);
        BigDecimal myShares = null;
        BigDecimal myRatio = null;
        boolean controlling = false;
        if (viewerId != null) {
            myShares = stockService.sharesOf(viewerId, c.getId());
            myRatio = myShares.compareTo(BigDecimal.ZERO) > 0 ? stockService.ratioOf(viewerId, c.getId()) : BigDecimal.ZERO;
            controlling = c.getStatus() == CompanyStatus.ACTIVE && myRatio != null && myRatio.compareTo(new BigDecimal("0.5")) >= 0;
        }
        String groupName = c.getGroupId() == null ? null
                : groupRepository.findById(c.getGroupId()).map(CompanyGroup::getName).orElse(null);
        BigDecimal dailyProfit = Money.scale((c.getDailyRevenue() == null ? BigDecimal.ZERO : c.getDailyRevenue())
                .subtract(c.getDailyExpense() == null ? BigDecimal.ZERO : c.getDailyExpense()));
        return new Dtos.CompanyView(c.getId(), c.getName(), c.getIndustry().name(), c.getIndustry().getLabel(),
                c.getOwnerAccountId(), owner == null ? null : owner.getDisplayName(),
                owner == null ? null : owner.getType().name(), c.isPlayerOwned(),
                bal, c.getPrice(), c.getDailySalary(), c.getMaxEmployees(), empCount,
                c.getMonthlyRevenue(), c.getChipDenomination(), c.getDailyCapacityLeft(),
                c.getStatus().name(), c.getFoundedGameDay(), minAcquire,
                c.getTotalShares(), c.getSharePrice(), Boolean.TRUE.equals(c.getListed()),
                c.getCompanyType().name(), c.getCompanyType().getLabel(),
                c.getCeoDailySalary(), c.getDividendRate(), c.getRetainedEarnings(),
                c.getMonthlyExpense(), c.getMonthlyProfit(), c.getLastMonthProfit(),
                c.getDailyRevenue(), c.getDailyExpense(), c.getDailyCustomers() == null ? 0L : c.getDailyCustomers(),
                book, marketCap, c.getGroupId(), groupName, myShares, myRatio, controlling);
    }

    @Transactional(readOnly = true)
    public List<Dtos.CompanyView> listCompanies(Industry industry) {
        return listCompanies(industry, null);
    }

    @Transactional(readOnly = true)
    public List<Dtos.CompanyView> listCompanies(Industry industry, Long viewerId) {
        List<Company> list;
        if (industry != null) {
            list = companyRepository.findByIndustryAndStatus(industry, CompanyStatus.ACTIVE);
        } else {
            list = companyRepository.findByStatus(CompanyStatus.ACTIVE);
        }
        return list.stream()
                .sorted(Comparator.comparing((Company c) -> c.getIndustry().ordinal())
                        .thenComparing(Company::getPrice))
                .map(c -> toCompanyView(c, viewerId))
                .toList();
    }

    /** 股票市场：所有在营企业（挂牌的排前面），附带当前用户的持仓信息 */
    @Transactional(readOnly = true)
    public List<Dtos.CompanyView> stockMarket(Long viewerId) {
        return companyRepository.findByStatus(CompanyStatus.ACTIVE).stream()
                .sorted(Comparator.comparing((Company c) -> !Boolean.TRUE.equals(c.getListed()))
                        .thenComparing(c -> c.getCompanyType() == null ? 0 : 1)
                        .thenComparing(Company::getId))
                .map(c -> toCompanyView(c, viewerId))
                .toList();
    }

    @Transactional(readOnly = true)
    public Dtos.CompanyDetail companyDetail(Long companyId, Long viewerId) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new BusinessException("企业不存在"));
        List<Dtos.EmployeeView> employees = employmentRepository.findByCompanyIdAndActiveTrue(companyId).stream()
                .map(e -> new Dtos.EmployeeView(e.getId(), e.getAccountId(),
                        accountRepository.findById(e.getAccountId()).map(Account::getDisplayName).orElse("?"),
                        e.getDailySalary(), e.isAutoWork(), e.getHiredGameDay()))
                .toList();
        return new Dtos.CompanyDetail(toCompanyView(c, viewerId), employees, holders(companyId));
    }

    @Transactional(readOnly = true)
    public List<Dtos.ShareHoldingView> holders(Long companyId) {
        Company c = companyRepository.findById(companyId).orElse(null);
        BigDecimal total = c == null ? BigDecimal.ONE : c.getTotalShares();
        List<Dtos.ShareHoldingView> result = new ArrayList<>();
        for (ShareHolding h : shareHoldingRepository.findByCompanyIdOrderBySharesDesc(companyId)) {
            if (h.getShares().signum() <= 0) continue;
            Account a = accountRepository.findById(h.getAccountId()).orElse(null);
            BigDecimal ratio = total.signum() > 0 ? h.getShares().divide(total, 4, RoundingMode.HALF_UP) : BigDecimal.ZERO;
            result.add(new Dtos.ShareHoldingView(h.getAccountId(), a == null ? "?" : a.getDisplayName(),
                    a == null ? "?" : a.getType().name(), h.getShares(), ratio));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Dtos.HoldingView> holdingsOf(Long accountId) {
        List<Dtos.HoldingView> list = new ArrayList<>();
        for (ShareHolding h : shareHoldingRepository.findByAccountId(accountId)) {
            if (h.getShares().signum() <= 0) continue;
            Company c = companyRepository.findById(h.getCompanyId()).orElse(null);
            if (c == null || c.getStatus() != CompanyStatus.ACTIVE) continue;
            stockService.normalize(c);
            BigDecimal mv = Money.scale(h.getShares().multiply(c.getSharePrice()));
            list.add(new Dtos.HoldingView(c.getId(), c.getName(), c.getIndustry().name(), c.getIndustry().getLabel(),
                    h.getShares(), c.getSharePrice(), mv, stockService.ratioOf(accountId, c.getId()),
                    accountId.equals(c.getOwnerAccountId()), Boolean.TRUE.equals(c.getListed()),
                    c.getCompanyType().getLabel()));
        }
        return list;
    }

    // ---------- Group ----------

    @Transactional(readOnly = true)
    public List<Dtos.GroupView> listGroups(Long viewerId) {
        return groupRepository.findAll().stream().map(g -> toGroupView(g, viewerId)).toList();
    }

    @Transactional(readOnly = true)
    public Dtos.GroupView toGroupView(CompanyGroup g, Long viewerId) {
        List<Company> companies = companyRepository.findByGroupId(g.getId());
        List<Dtos.CompanyView> views = companies.stream().map(c -> toCompanyView(c, viewerId)).toList();
        BigDecimal totalBalance = BigDecimal.ZERO, totalRevenue = BigDecimal.ZERO, totalProfit = BigDecimal.ZERO,
                totalLastProfit = BigDecimal.ZERO, totalMv = BigDecimal.ZERO;
        for (Dtos.CompanyView v : views) {
            totalBalance = totalBalance.add(v.balance());
            totalRevenue = totalRevenue.add(v.monthlyRevenue() == null ? BigDecimal.ZERO : v.monthlyRevenue());
            totalProfit = totalProfit.add(v.monthlyProfit() == null ? BigDecimal.ZERO : v.monthlyProfit());
            totalLastProfit = totalLastProfit.add(v.lastMonthProfit() == null ? BigDecimal.ZERO : v.lastMonthProfit());
            totalMv = totalMv.add(v.marketCap() == null ? BigDecimal.ZERO : v.marketCap());
        }
        Account controller = accountRepository.findById(g.getControllerAccountId()).orElse(null);
        return new Dtos.GroupView(g.getId(), g.getName(), g.getControllerAccountId(),
                controller == null ? "?" : controller.getDisplayName(),
                viewerId != null && viewerId.equals(g.getControllerAccountId()),
                Money.scale(totalBalance), Money.scale(totalRevenue), Money.scale(totalProfit),
                Money.scale(totalLastProfit), Money.scale(totalMv), views.size(), g.getCreatedGameDay(), views);
    }

    // ---------- Governance ----------

    @Transactional(readOnly = true)
    public List<Dtos.ProposalView> listProposals(Long companyId, Long viewerId) {
        List<ShareholderProposal> list = companyId == null
                ? proposalRepository.findAllByOrderByIdDesc()
                : proposalRepository.findByCompanyIdOrderByIdDesc(companyId);
        return list.stream().map(p -> toProposalView(p, viewerId)).toList();
    }

    @Transactional(readOnly = true)
    public Dtos.ProposalView toProposalView(ShareholderProposal p, Long viewerId) {
        Company c = companyRepository.findById(p.getCompanyId()).orElse(null);
        if (c != null) stockService.normalize(c);
        Account proposer = accountRepository.findById(p.getProposerAccountId()).orElse(null);
        ShareholderVote myVote = viewerId == null ? null
                : voteRepository.findByProposalIdAndAccountId(p.getId(), viewerId).orElse(null);
        BigDecimal myShares = viewerId == null ? BigDecimal.ZERO : stockService.sharesOf(viewerId, p.getCompanyId());
        return new Dtos.ProposalView(p.getId(), p.getCompanyId(), c == null ? "?" : c.getName(),
                p.getProposerAccountId(), proposer == null ? "?" : proposer.getDisplayName(),
                p.getType().name(), p.getType().getLabel(), p.getParamValue(), p.getParamText(),
                p.getStatus().name(), p.getVotesFor(), p.getVotesAgainst(),
                c == null ? BigDecimal.ZERO : c.getTotalShares(),
                p.getCreatedGameDay(), p.getClosedGameDay(), p.getResultMemo(),
                myVote != null, myVote == null ? null : myVote.isSupport(),
                p.getStatus() == ProposalStatus.OPEN && myShares.signum() > 0);
    }

    // ---------- Property ----------

    @Transactional(readOnly = true)
    public Dtos.PropertyView toPropertyView(Property p) {
        Account owner = p.getOwnerAccountId() == null ? null : accountRepository.findById(p.getOwnerAccountId()).orElse(null);
        Account occupant = p.getOccupantAccountId() == null ? null : accountRepository.findById(p.getOccupantAccountId()).orElse(null);
        String company = companyRepository.findById(p.getCompanyId()).map(Company::getName).orElse("已破产开发商");
        String statusLabel = switch (p.getStatus()) {
            case FOR_SALE -> "待售";
            case FOR_RENT -> "待租";
            case OWNER_OCCUPIED -> "业主自住";
            case RENTED -> "已出租";
        };
        return new Dtos.PropertyView(p.getId(), p.getName(), p.getCompanyId(), company,
                p.getOwnerAccountId(), owner == null ? null : owner.getDisplayName(),
                p.getOccupantAccountId(), occupant == null ? null : occupant.getDisplayName(),
                p.getPrice(), p.getMonthlyRent(), propertyService.dailyRent(p),
                p.getStatus().name(), statusLabel);
    }

    @Transactional(readOnly = true)
    public List<Dtos.PropertyView> listProperties(PropertyStatus status) {
        List<Property> list = status == null ? propertyRepository.findAll()
                : propertyRepository.findByStatusOrderByPriceAsc(status);
        return list.stream().map(this::toPropertyView).toList();
    }

    // ---------- Ledger / Bets ----------

    @Transactional(readOnly = true)
    public List<Dtos.LedgerView> recentLedger(Long accountId, int limit) {
        return ledgerEntryRepository.findRecentByAccount(accountId, PageRequest.of(0, clamped(limit)))
                .stream().map(l -> new Dtos.LedgerView(l.getId(), l.getTxId(), l.getGameDay(), l.getCreatedAt(),
                        l.getFromAccountId(), l.getFromName(), l.getToAccountId(), l.getToName(),
                        l.getAmount(), l.getType().name(), l.getMemo(),
                        accountId.equals(l.getToAccountId()) ? "IN" : "OUT"))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Dtos.LedgerView> globalRecentLedger(int limit) {
        return ledgerEntryRepository.findRecent(PageRequest.of(0, clamped(limit))).stream()
                .map(l -> new Dtos.LedgerView(l.getId(), l.getTxId(), l.getGameDay(), l.getCreatedAt(),
                        l.getFromAccountId(), l.getFromName(), l.getToAccountId(), l.getToName(),
                        l.getAmount(), l.getType().name(), l.getMemo(), "GLOBAL"))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Dtos.CasinoBetView> recentBets(Long accountId) {
        return casinoBetRepository.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(0, 20)).stream()
                .map(this::toBetView).toList();
    }

    public Dtos.CasinoBetView toBetView(CasinoBet b) {
        String casinoName = companyRepository.findById(b.getCasinoCompanyId()).map(Company::getName).orElse("?");
        return new Dtos.CasinoBetView(b.getId(), b.getCasinoCompanyId(), casinoName, b.getStake(), b.getLeverage(),
                b.getPrediction().name(), b.getDice1(), b.getDice2(), b.getDice3(), b.getDiceTotal(),
                b.getOutcome().name(), b.getPayout(), b.getGameDay(), b.getCreatedAt());
    }

    // ---------- Me ----------

    @Transactional(readOnly = true)
    public Dtos.MeView getMe(Long accountId) {
        Account acc = accountRepository.findById(accountId).orElseThrow(() -> new BusinessException("账户不存在"));
        WorldState world = worldStateRepository.findById(1L).orElseThrow();
        long day = world.getGameDay();
        long monthStart = bootstrapService.monthStartDay(day);

        // 就业
        Dtos.EmploymentView employmentView = null;
        Employment emp = employmentRepository.findByAccountIdAndActiveTrue(accountId).orElse(null);
        if (emp != null) {
            Company c = companyRepository.findById(emp.getCompanyId()).orElse(null);
            if (c != null) {
                boolean workedToday = emp.getLastWorkedDay() != null && emp.getLastWorkedDay() == day;
                employmentView = new Dtos.EmploymentView(emp.getId(), c.getId(), c.getName(), c.getIndustry().name(),
                        c.getIndustry().getLabel(), emp.getDailySalary(), emp.isAutoWork(), workedToday, emp.getHiredGameDay());
            }
        }

        // 控股企业（ownerAccountId = 我）
        List<Dtos.CompanyView> companies = companyRepository
                .findByOwnerAccountIdAndStatus(accountId, CompanyStatus.ACTIVE).stream()
                .map(c -> toCompanyView(c, accountId)).toList();

        // 住房
        Dtos.PropertyView housing = propertyService.occupiedBy(accountId).map(this::toPropertyView).orElse(null);

        // 五项需求
        List<NeedSatisfaction> nsList = needSatisfactionRepository.findByAccountId(accountId);
        List<ConsumptionPreference> prefs = preferenceRepository.findByAccountId(accountId);
        List<Dtos.NeedView> needs = new ArrayList<>();
        for (NeedType need : NeedType.values()) {
            NeedSatisfaction ns = nsList.stream().filter(n -> n.getNeedType() == need).findFirst().orElse(null);
            boolean satisfied = ns != null && ns.getLastSatisfiedDay() != null && ns.getLastSatisfiedDay() >= monthStart;
            // 企业家必须自有自住：租房/无房都不算「住」需求满足
            if (need == NeedType.HOUSING && acc.isEntrepreneur()) {
                satisfied = housing != null && "OWNER_OCCUPIED".equals(housing.status());
            }
            ConsumptionPreference pref = prefs.stream().filter(p -> p.getNeedType() == need).findFirst().orElse(null);
            Long prefCompanyId = pref == null ? null : pref.getCompanyId();
            String prefCompanyName = prefCompanyId == null ? null
                    : companyRepository.findById(prefCompanyId).map(Company::getName).orElse("已不存在");
            needs.add(new Dtos.NeedView(need.name(), need.getLabel(), satisfied,
                    ns == null ? null : ns.getLastSatisfiedDay(), ns == null ? null : ns.getLastVenueName(),
                    ns == null ? null : ns.getLastPaidAmount(), prefCompanyId, prefCompanyName));
        }

        BigDecimal wealth = stockService.wealthOf(acc);
        List<Dtos.HoldingView> holdings = holdingsOf(accountId);

        return new Dtos.MeView(acc.getId(), acc.getUsername(), acc.getDisplayName(), acc.getType().name(),
                acc.getBalance(), acc.getHealth(), acc.isAlive(), acc.isEntrepreneur(), acc.isOwnsCar(),
                acc.getMonthlyIncome(), day, bootstrapService.monthOf(day), bootstrapService.dayOfMonth(day),
                bootstrapService.gameDateString(day), world.getCurrentTaxRate(), employmentView, companies,
                housing, needs, recentLedger(accountId, 20), recentBets(accountId), wealth, holdings);
    }

    // ---------- World / Leaderboard ----------

    @Transactional(readOnly = true)
    public Dtos.WorldView getWorld() {
        WorldState w = worldStateRepository.findById(1L).orElseThrow(() -> new BusinessException("世界尚未初始化"));
        BigDecimal total = accountRepository.sumAllBalances();
        BigDecimal govBalance = bootstrapService.government().getBalance();
        List<Company> all = companyRepository.findAll();
        long active = all.stream().filter(c -> c.getStatus() == CompanyStatus.ACTIVE).count();
        long forSale = propertyRepository.findByStatusOrderByPriceAsc(PropertyStatus.FOR_SALE).size();
        long forRent = propertyRepository.findByStatusOrderByPriceAsc(PropertyStatus.FOR_RENT).size();
        return new Dtos.WorldView(w.getGameDay(), bootstrapService.monthOf(w.getGameDay()),
                bootstrapService.dayOfMonth(w.getGameDay()), bootstrapService.gameDateString(w.getGameDay()),
                total, w.getInitialTotalMoney(), total.compareTo(w.getInitialTotalMoney()) == 0,
                govBalance, w.getCurrentTaxRate(), w.getCurrentGini(),
                accountRepository.countByType(AccountType.NPC),
                accountRepository.countByType(AccountType.PLAYER),
                all.size(), active, forSale, forRent, props.getTickSeconds(),
                w.getLastTickAt(), w.getLastTickSummary());
    }

    @Transactional(readOnly = true)
    public List<Dtos.LeaderboardEntry> leaderboard(int limit) {
        List<Account> accounts = accountRepository.findByTypeInAndAliveTrue(List.of(AccountType.PLAYER, AccountType.NPC));
        List<Account> sorted = accounts.stream()
                .sorted(Comparator.comparing((Account a) -> stockService.wealthOf(a)).reversed())
                .limit(clamped(limit)).toList();
        List<Dtos.LeaderboardEntry> result = new ArrayList<>();
        int rank = 1;
        for (Account a : sorted) {
            long companies = companyRepository.findByOwnerAccountIdAndStatus(a.getId(), CompanyStatus.ACTIVE).size();
            result.add(new Dtos.LeaderboardEntry(rank++, a.getId(), a.getDisplayName(), a.getType().name(),
                    a.getBalance(), companies, stockService.wealthOf(a)));
        }
        return result;
    }

    private int clamped(int limit) {
        return Math.max(1, Math.min(limit, 200));
    }
}
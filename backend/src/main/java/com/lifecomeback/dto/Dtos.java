package com.lifecomeback.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 面向客户端的只读视图对象（record）集合 */
public final class Dtos {

    private Dtos() {}

    public record AuthResult(String token, MeView me) {}

    public record NeedView(String type, String label, boolean satisfiedThisMonth, Long lastSatisfiedDay,
                           String venueName, BigDecimal lastPaid, Long preferredCompanyId, String preferredCompanyName) {}

    public record EmploymentView(Long employmentId, Long companyId, String companyName, String industry,
                                 String industryLabel, BigDecimal dailySalary, boolean autoWork,
                                 boolean workedToday, Long hiredGameDay) {}

    public record CompanyView(Long id, String name, String industry, String industryLabel,
                              Long ownerAccountId, String ownerName, String ownerType, boolean playerOwned,
                              BigDecimal balance, BigDecimal price, BigDecimal dailySalary,
                              int maxEmployees, long employeeCount, BigDecimal monthlyRevenue,
                              BigDecimal chipDenomination, BigDecimal dailyCapacityLeft,
                              String status, Long foundedGameDay, BigDecimal minAcquirePrice,
                              BigDecimal totalShares, BigDecimal sharePrice, boolean listed,
                              String companyType, String companyTypeLabel,
                              BigDecimal ceoDailySalary, BigDecimal dividendRate, BigDecimal retainedEarnings,
                              BigDecimal monthlyExpense, BigDecimal monthlyProfit, BigDecimal lastMonthProfit,
                              BigDecimal dailyRevenue, BigDecimal dailyExpense, long dailyCustomers,
                              BigDecimal bookValuePerShare, BigDecimal marketCap,
                              Long groupId, String groupName,
                              BigDecimal myShares, BigDecimal myShareRatio, boolean controlling) {}

    public record EmployeeView(Long employmentId, Long accountId, String name, BigDecimal dailySalary,
                               boolean autoWork, Long hiredGameDay) {}

    public record ShareHoldingView(Long accountId, String name, String type, BigDecimal shares, BigDecimal ratio) {}

    public record CompanyDetail(CompanyView company, List<EmployeeView> employees, List<ShareHoldingView> holders) {}

    public record HoldingView(Long companyId, String companyName, String industry, String industryLabel,
                              BigDecimal shares, BigDecimal sharePrice, BigDecimal marketValue,
                              BigDecimal ratio, boolean controlling, boolean listed, String companyTypeLabel) {}

    public record GroupView(Long id, String name, Long controllerAccountId, String controllerName,
                            boolean controlledByMe, BigDecimal totalBalance, BigDecimal totalRevenue,
                            BigDecimal totalMonthlyProfit, BigDecimal totalLastMonthProfit,
                            BigDecimal totalMarketValue, int companyCount, Long createdGameDay,
                            List<CompanyView> companies) {}

    public record ProposalView(Long id, Long companyId, String companyName, Long proposerAccountId, String proposerName,
                               String type, String typeLabel, BigDecimal paramValue, String paramText,
                               String status, BigDecimal votesFor, BigDecimal votesAgainst, BigDecimal totalShares,
                               Long createdGameDay, Long closedGameDay, String resultMemo,
                               boolean myVoted, Boolean mySupported, boolean canVote) {}

    public record PropertyView(Long id, String name, Long companyId, String companyName,
                               Long ownerAccountId, String ownerName, Long occupantAccountId, String occupantName,
                               BigDecimal price, BigDecimal monthlyRent, BigDecimal dailyRent,
                               String status, String statusLabel) {}

    public record LedgerView(Long id, String txId, Long gameDay, Instant createdAt,
                             Long fromAccountId, String fromName, Long toAccountId, String toName,
                             BigDecimal amount, String type, String memo, String direction) {}

    public record CasinoBetView(Long id, Long casinoCompanyId, String casinoName, BigDecimal stake, int leverage,
                                String prediction, int dice1, int dice2, int dice3, int diceTotal,
                                String outcome, BigDecimal payout, Long gameDay, Instant createdAt) {}

    public record MeView(Long id, String username, String displayName, String type, BigDecimal balance,
                         int health, boolean alive, boolean entrepreneur, boolean ownsCar,
                         BigDecimal monthlyIncome, Long gameDay, int month, int dayOfMonth, String gameDate,
                         BigDecimal currentTaxRate, EmploymentView employment, List<CompanyView> companies,
                         PropertyView housing, List<NeedView> needs, List<LedgerView> recentLedger,
                         List<CasinoBetView> recentBets,
                         BigDecimal wealth, List<HoldingView> holdings) {}

    public record WorldView(long gameDay, int month, int dayOfMonth, String gameDate,
                            BigDecimal totalMoney, BigDecimal initialTotalMoney, boolean moneyConserved,
                            BigDecimal governmentBalance, BigDecimal taxRate, BigDecimal gini,
                            long npcCount, long playerCount, long companyCount, long activeCompanyCount,
                            long propertiesForSale, long propertiesForRent, int tickSeconds,
                            Instant lastTickAt, String lastTickSummary) {}

    public record LeaderboardEntry(int rank, Long accountId, String name, String type,
                                   BigDecimal balance, long companyCount, BigDecimal wealth) {}

    public record CompanyBrief(Long id, String name, String industry, String industryLabel, BigDecimal price,
                               BigDecimal dailySalary, String ownerName, boolean playerOwned, String status) {}
}

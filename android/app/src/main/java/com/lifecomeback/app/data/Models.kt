package com.lifecomeback.app.data

/** 与后端 Dtos.java 对应的数据模型 */

data class ApiResponse<T>(val code: Int = -1, val message: String? = null, val data: T? = null)

data class RegisterReq(val username: String, val password: String, val displayName: String)
data class LoginReq(val username: String, val password: String)
data class ConsumptionPrefReq(val needType: String, val companyId: Long?)
data class CreateCompanyReq(
    val name: String, val industry: String, val price: Double, val dailySalary: Double,
    val maxEmployees: Int, val chipDenomination: Double? = null, val initialCapital: Double? = null,
    val companyType: String? = null, val ceoDailySalary: Double? = null,
    val dividendRate: Double? = null, val totalShares: Double? = null
)
data class UpdateCompanyReq(
    val price: Double? = null, val dailySalary: Double? = null,
    val maxEmployees: Int? = null, val chipDenomination: Double? = null,
    val ceoDailySalary: Double? = null, val dividendRate: Double? = null
)
data class HireReq(val count: Int)
data class InjectReq(val amount: Double)
data class AcquireReq(val price: Double)
data class ApplyReq(val companyId: Long)
data class AutoWorkReq(val enabled: Boolean)
data class BetReq(val chips: Int, val leverage: Int, val prediction: String)
data class TradeReq(val shares: Double)
data class ConvertReq(val companyType: String)
data class ProposalReq(val companyId: Long, val type: String, val paramValue: Double? = null, val paramText: String? = null)
data class VoteReq(val support: Boolean)
data class FormGroupReq(val name: String, val companyIds: List<Long>)
data class CompanyIdReq(val companyId: Long)
data class GroupTransferReq(val fromCompanyId: Long, val toCompanyId: Long, val amount: Double)
data class MergeReq(val acquirerId: Long, val targetId: Long)

data class AuthResult(val token: String, val me: MeView)

data class NeedView(
    val type: String, val label: String, val satisfiedThisMonth: Boolean,
    val lastSatisfiedDay: Long?, val venueName: String?, val lastPaid: Double?,
    val preferredCompanyId: Long?, val preferredCompanyName: String?
)

data class EmploymentView(
    val employmentId: Long, val companyId: Long, val companyName: String,
    val industry: String, val industryLabel: String, val dailySalary: Double,
    val autoWork: Boolean, val workedToday: Boolean, val hiredGameDay: Long?
)

data class CompanyView(
    val id: Long, val name: String, val industry: String, val industryLabel: String,
    val ownerAccountId: Long?, val ownerName: String?, val ownerType: String?, val playerOwned: Boolean,
    val balance: Double, val price: Double, val dailySalary: Double,
    val maxEmployees: Int, val employeeCount: Long, val monthlyRevenue: Double,
    val chipDenomination: Double?, val dailyCapacityLeft: Double?,
    val status: String, val foundedGameDay: Long?,
    val minAcquirePrice: Double? = null,
    val totalShares: Double? = null, val sharePrice: Double? = null, val listed: Boolean = false,
    val companyType: String? = null, val companyTypeLabel: String? = null,
    val ceoDailySalary: Double? = null, val dividendRate: Double? = null,
    val retainedEarnings: Double? = null, val monthlyExpense: Double? = null,
    val monthlyProfit: Double? = null, val lastMonthProfit: Double? = null,
    val dailyRevenue: Double? = null, val dailyExpense: Double? = null,
    val dailyCustomers: Long? = null, val bookValuePerShare: Double? = null,
    val marketCap: Double? = null, val groupId: Long? = null, val groupName: String? = null,
    val myShares: Double? = null, val myShareRatio: Double? = null, val controlling: Boolean = false
)

data class EmployeeView(
    val employmentId: Long, val accountId: Long, val name: String,
    val dailySalary: Double, val autoWork: Boolean, val hiredGameDay: Long?
)

data class ShareHoldingView(
    val accountId: Long, val name: String, val type: String,
    val shares: Double, val ratio: Double
)

data class CompanyDetail(
    val company: CompanyView, val employees: List<EmployeeView> = emptyList(),
    val holders: List<ShareHoldingView> = emptyList()
)

data class HoldingView(
    val companyId: Long, val companyName: String, val industry: String, val industryLabel: String,
    val shares: Double, val sharePrice: Double, val marketValue: Double,
    val ratio: Double, val controlling: Boolean, val listed: Boolean, val companyTypeLabel: String?
)

data class GroupView(
    val id: Long, val name: String, val controllerAccountId: Long, val controllerName: String,
    val controlledByMe: Boolean, val totalBalance: Double, val totalRevenue: Double,
    val totalMonthlyProfit: Double, val totalLastMonthProfit: Double, val totalMarketValue: Double,
    val companyCount: Int, val createdGameDay: Long?, val companies: List<CompanyView> = emptyList()
)

data class ProposalView(
    val id: Long, val companyId: Long, val companyName: String,
    val proposerAccountId: Long, val proposerName: String,
    val type: String, val typeLabel: String, val paramValue: Double?, val paramText: String?,
    val status: String, val votesFor: Double, val votesAgainst: Double, val totalShares: Double,
    val createdGameDay: Long?, val closedGameDay: Long?, val resultMemo: String?,
    val myVoted: Boolean = false, val mySupported: Boolean? = null, val canVote: Boolean = false
)

data class PropertyView(
    val id: Long, val name: String, val companyId: Long, val companyName: String,
    val ownerAccountId: Long?, val ownerName: String?, val occupantAccountId: Long?, val occupantName: String?,
    val price: Double, val monthlyRent: Double, val dailyRent: Double,
    val status: String, val statusLabel: String
)

data class LedgerView(
    val id: Long, val txId: String, val gameDay: Long?, val createdAt: String?,
    val fromAccountId: Long, val fromName: String?, val toAccountId: Long, val toName: String?,
    val amount: Double, val type: String, val memo: String?, val direction: String
)

data class CasinoBetView(
    val id: Long, val casinoCompanyId: Long, val casinoName: String?, val stake: Double, val leverage: Int,
    val prediction: String, val dice1: Int, val dice2: Int, val dice3: Int, val diceTotal: Int,
    val outcome: String, val payout: Double, val gameDay: Long?, val createdAt: String?
)

data class MeView(
    val id: Long, val username: String, val displayName: String, val type: String,
    val balance: Double, val health: Int, val alive: Boolean, val entrepreneur: Boolean,
    val ownsCar: Boolean, val monthlyIncome: Double, val gameDay: Long, val month: Int,
    val dayOfMonth: Int, val gameDate: String, val currentTaxRate: Double,
    val employment: EmploymentView?, val companies: List<CompanyView> = emptyList(),
    val housing: PropertyView?, val needs: List<NeedView> = emptyList(),
    val recentLedger: List<LedgerView> = emptyList(), val recentBets: List<CasinoBetView> = emptyList(),
    val wealth: Double? = null, val holdings: List<HoldingView> = emptyList()
)

data class WorldView(
    val gameDay: Long, val month: Int, val dayOfMonth: Int, val gameDate: String,
    val totalMoney: Double, val initialTotalMoney: Double, val moneyConserved: Boolean,
    val governmentBalance: Double, val taxRate: Double, val gini: Double,
    val npcCount: Long, val playerCount: Long, val companyCount: Long, val activeCompanyCount: Long,
    val propertiesForSale: Long, val propertiesForRent: Long, val tickSeconds: Int,
    val lastTickAt: String?, val lastTickSummary: String?
)

data class LeaderboardEntry(
    val rank: Int, val accountId: Long, val name: String, val type: String,
    val balance: Double, val companyCount: Long, val wealth: Double? = null
)

data class TickResult(
    val gameDay: Long, val month: Int, val dayOfMonth: Int, val gameDate: String,
    val totalMoney: Double, val taxRate: Double, val gini: Double,
    val monthlySettled: Boolean, val summary: String?
)
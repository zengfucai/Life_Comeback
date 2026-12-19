package com.lifecomeback.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.lifecomeback.app.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class UiState(
    val token: String? = null,
    val loading: Boolean = false,
    val message: String? = null,
    val wsStatus: String? = null,
    val me: MeView? = null,
    val world: WorldView? = null,
    val companies: List<CompanyView> = emptyList(),
    val stocks: List<CompanyView> = emptyList(),
    val groups: List<GroupView> = emptyList(),
    val proposals: List<ProposalView> = emptyList(),
    val properties: List<PropertyView> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val globalLedger: List<LedgerView> = emptyList(),
    val lastBet: CasinoBetView? = null,
    val companyRev: Int = 0,
    val bizTabRequest: Int? = null
)

class GameViewModel(app: Application) : AndroidViewModel(app) {

    val repo = GameRepository(app)
    private val gson = Gson()

    private val _ui = MutableStateFlow(UiState(token = repo.token))
    val ui: StateFlow<UiState> = _ui

    init {
        if (repo.token != null) {
            refreshAll()
            connectWs()
        }
    }

    fun clearMessage() = _ui.update { it.copy(message = null) }

    private fun parseError(e: Throwable): String {
        if (e is HttpException) {
            val body = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }
            if (!body.isNullOrBlank()) {
                try {
                    val parsed = gson.fromJson(body, ApiResponse::class.java)
                    if (!parsed.message.isNullOrBlank()) return parsed.message!!
                } catch (_: Exception) {
                }
            }
            return "请求失败 (${e.code()})"
        }
        return e.message ?: "网络异常，请检查服务器地址"
    }

    private fun <T> runAction(successMsg: String? = null, onSuccess: (T) -> Unit = {}, call: suspend () -> ApiResponse<T>) {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, message = null) }
            try {
                val resp = call()
                if (resp.code == 0) {
                    if (successMsg != null) _ui.update { it.copy(message = successMsg) }
                    resp.data?.let(onSuccess)
                } else {
                    _ui.update { it.copy(message = resp.message ?: "操作失败") }
                }
            } catch (e: Exception) {
                _ui.update { it.copy(message = parseError(e)) }
            } finally {
                _ui.update { it.copy(loading = false) }
            }
        }
    }

    private fun meAction(successMsg: String? = null, call: suspend () -> ApiResponse<MeView>) {
        runAction(successMsg, { me ->
            _ui.update { it.copy(me = me) }
            refreshWorld()
        }, call)
    }

    // ---------------- Auth ----------------

    fun login(username: String, password: String) =
        runAction<AuthResult>(onSuccess = { onAuthed(it) }) {
            repo.api.login(LoginReq(username, password))
        }

    fun register(username: String, password: String, displayName: String) =
        runAction<AuthResult>(onSuccess = { onAuthed(it) }) {
            repo.api.register(RegisterReq(username, password, displayName))
        }

    private fun onAuthed(result: AuthResult) {
        repo.token = result.token
        _ui.update { it.copy(token = result.token, me = result.me, message = "欢迎来到 Life Comeback，${result.me.displayName}") }
        refreshAll()
        connectWs()
    }

    fun logout() {
        repo.clearToken()
        _ui.value = UiState()
        _ui.update { it.copy(message = "已退出登录") }
    }

    private fun connectWs() {
        repo.connectWebSocket(
            onWorldTick = { world ->
                _ui.update { it.copy(world = world) }
                refreshMeSilent()
            },
            onStatus = { status -> _ui.update { it.copy(wsStatus = status) } }
        )
    }

    // ---------------- Refresh ----------------

    fun refreshAll() {
        viewModelScope.launch {
            try {
                val me = repo.api.me()
                if (me.code == 0) me.data?.let { m -> _ui.update { it.copy(me = m) } }
                else if (me.code == 401) { logout(); return@launch }
            } catch (e: HttpException) {
                if (e.code() == 401) { logout(); return@launch }
            } catch (_: Exception) { }
            refreshWorld()
            refreshCompanies()
            refreshStocks()
            refreshGroups()
            refreshProposals()
            refreshProperties()
            refreshLeaderboard()
            refreshGlobalLedger()
        }
    }

    private fun refreshMeSilent() {
        viewModelScope.launch {
            try {
                val me = repo.api.me()
                if (me.code == 0) me.data?.let { m -> _ui.update { it.copy(me = m) } }
                else if (me.code == 401) logout()
            } catch (e: HttpException) {
                if (e.code() == 401) logout()
            } catch (_: Exception) { }
        }
    }

    fun refreshMe() = refreshMeSilent()

    fun refreshWorld() {
        viewModelScope.launch {
            try {
                val resp = repo.api.world()
                if (resp.code == 0) resp.data?.let { w -> _ui.update { it.copy(world = w) } }
            } catch (_: Exception) { }
        }
    }

    fun refreshCompanies() {
        viewModelScope.launch {
            try {
                val resp = repo.api.companies()
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(companies = list) } }
            } catch (_: Exception) { }
        }
    }

    fun refreshProperties() {
        viewModelScope.launch {
            try {
                val resp = repo.api.properties()
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(properties = list) } }
            } catch (_: Exception) { }
        }
    }

    private fun refreshLeaderboard() {
        viewModelScope.launch {
            try {
                val resp = repo.api.leaderboard(20)
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(leaderboard = list) } }
            } catch (_: Exception) { }
        }
    }

    private fun refreshGlobalLedger() {
        viewModelScope.launch {
            try {
                val resp = repo.api.globalLedger(50)
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(globalLedger = list) } }
            } catch (_: Exception) { }
        }
    }

    fun refreshStocks() {
        viewModelScope.launch {
            try {
                val resp = repo.api.stockMarket()
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(stocks = list) } }
            } catch (_: Exception) { }
        }
    }

    fun refreshGroups() {
        viewModelScope.launch {
            try {
                val resp = repo.api.groups()
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(groups = list) } }
            } catch (_: Exception) { }
        }
    }

    fun refreshProposals() {
        viewModelScope.launch {
            try {
                val resp = repo.api.proposals()
                if (resp.code == 0) resp.data?.let { list -> _ui.update { it.copy(proposals = list) } }
            } catch (_: Exception) { }
        }
    }

    // ---------------- 我的：消费场所 ----------------

    fun setConsumption(needType: String, companyId: Long?) =
        meAction("已更新消费场所") { repo.api.setConsumption(ConsumptionPrefReq(needType, companyId)) }

    // ---------------- 打工 ----------------

    fun applyJob(companyId: Long) = meAction("入职成功") { repo.api.applyJob(ApplyReq(companyId)) }
    fun quitJob() = meAction("已辞职") { repo.api.quitJob() }
    fun setAutoWork(enabled: Boolean) = meAction(if (enabled) "已开启自动工作" else "已关闭自动工作，请每天手动上班") {
        repo.api.setAutoWork(AutoWorkReq(enabled))
    }
    fun workNow() = meAction("上班打卡成功，工资已到账") { repo.api.work() }

    // ---------------- 企业 ----------------

    private fun refreshCompanyState() {
        refreshMeSilent()
        refreshCompanies()
        _ui.update { it.copy(companyRev = it.companyRev + 1) }
    }

    fun consumeBizTabRequest() = _ui.update { it.copy(bizTabRequest = null) }

    fun createCompany(req: CreateCompanyReq) {
        runAction<CompanyView>("企业创建成功，可继续注资并招聘员工", onSuccess = {
            _ui.update { st -> st.copy(bizTabRequest = 1) }
            refreshAll()
            _ui.update { it.copy(companyRev = it.companyRev + 1) }
        }) { repo.api.createCompany(req) }
    }

    fun updateCompany(id: Long, req: UpdateCompanyReq) {
        runAction<CompanyView>("经营策略已更新", onSuccess = { refreshCompanyState() }) { repo.api.updateCompany(id, req) }
    }

    fun hire(id: Long, count: Int) {
        runAction<Int>("招聘成功", onSuccess = { refreshCompanyState() }) { repo.api.hire(id, HireReq(count)) }
    }

    fun fire(employmentId: Long) {
        runAction<Unit>("已解雇", onSuccess = { refreshCompanyState() }) { repo.api.fire(employmentId) }
    }

    fun inject(id: Long, amount: Double) {
        runAction<CompanyView>("注资成功", onSuccess = { refreshAll(); refreshCompanyState() }) { repo.api.inject(id, InjectReq(amount)) }
    }

    fun acquire(id: Long, price: Double) {
        runAction<CompanyView>("收购成功", onSuccess = { refreshAll(); _ui.update { it.copy(companyRev = it.companyRev + 1) } }) { repo.api.acquire(id, AcquireReq(price)) }
    }

    fun loadCompanyDetail(id: Long, onResult: (CompanyDetail?) -> Unit) {
        viewModelScope.launch {
            try {
                val resp = repo.api.companyDetail(id)
                onResult(resp.data)
            } catch (e: Exception) {
                _ui.update { it.copy(message = parseError(e)) }
                onResult(null)
            }
        }
    }

    // ---------------- 股票 / 股权 ----------------

    private fun afterStockChange() {
        refreshAll()
        refreshCompanyState()
    }

    fun buyShares(companyId: Long, shares: Double) = runAction<MeView>("买入成功", onSuccess = {
        _ui.update { it.copy(me = it.me) }
        afterStockChange()
    }) { repo.api.buyShares(companyId, TradeReq(shares)) }

    fun sellShares(companyId: Long, shares: Double) = runAction<MeView>("卖出成功", onSuccess = {
        afterStockChange()
    }) { repo.api.sellShares(companyId, TradeReq(shares)) }

    fun issueShares(companyId: Long, shares: Double) = runAction<CompanyView>("增发成功，认购款已进入企业账户", onSuccess = { afterStockChange() }) {
        repo.api.issueShares(companyId, TradeReq(shares))
    }

    fun listCompany(companyId: Long) = runAction<CompanyView>("挂牌上市成功", onSuccess = { afterStockChange() }) {
        repo.api.listCompany(companyId)
    }

    fun delistCompany(companyId: Long) = runAction<CompanyView>("已退市", onSuccess = { afterStockChange() }) {
        repo.api.delistCompany(companyId)
    }

    fun convertCompany(companyId: Long, type: String) = runAction<CompanyView>("企业类型已变更", onSuccess = { afterStockChange() }) {
        repo.api.convertCompany(companyId, ConvertReq(type))
    }

    // ---------------- 集团 ----------------

    fun formGroup(name: String, companyIds: List<Long>) = runAction<GroupView>("集团成立成功", onSuccess = { refreshAll() }) {
        repo.api.formGroup(FormGroupReq(name, companyIds))
    }

    fun addToGroup(groupId: Long, companyId: Long) = runAction<GroupView>("已纳入集团", onSuccess = { refreshAll() }) {
        repo.api.addToGroup(groupId, CompanyIdReq(companyId))
    }

    fun removeFromGroup(groupId: Long, companyId: Long) = runAction<GroupView>("已移出集团", onSuccess = { refreshAll() }) {
        repo.api.removeFromGroup(groupId, CompanyIdReq(companyId))
    }

    fun groupTransfer(groupId: Long, fromCompanyId: Long, toCompanyId: Long, amount: Double) =
        runAction<GroupView>("集团资金划转成功", onSuccess = { refreshAll() }) {
            repo.api.groupTransfer(groupId, GroupTransferReq(fromCompanyId, toCompanyId, amount))
        }

    fun dissolveGroup(groupId: Long) = runAction<Unit>("集团已解散", onSuccess = { refreshAll() }) {
        repo.api.dissolveGroup(groupId)
    }

    fun mergeCompanies(acquirerId: Long, targetId: Long) = runAction<CompanyView>("吸收合并完成", onSuccess = {
        refreshAll()
        _ui.update { it.copy(companyRev = it.companyRev + 1) }
    }) { repo.api.mergeCompanies(MergeReq(acquirerId, targetId)) }

    // ---------------- 股东会 ----------------

    fun createProposal(companyId: Long, type: String, paramValue: Double?, paramText: String?) =
        runAction<ProposalView>(onSuccess = { p ->
            _ui.update { it.copy(message = "提案已提交：" + proposalStatusLabel(p.status) + (p.resultMemo?.let { m -> " · $m" } ?: "")) }
            refreshAll()
        }) { repo.api.createProposal(ProposalReq(companyId, type, paramValue, paramText)) }

    fun voteProposal(proposalId: Long, support: Boolean) =
        runAction<ProposalView>(onSuccess = { p ->
            _ui.update { it.copy(message = "投票成功：" + proposalStatusLabel(p.status) + (p.resultMemo?.let { m -> " · $m" } ?: "")) }
            refreshAll()
        }) { repo.api.voteProposal(proposalId, VoteReq(support)) }

    // ---------------- 房产与汽车 ----------------

    fun buyProperty(id: Long) = meAction("购房成功") { repo.api.buyProperty(id) }
    fun rentProperty(id: Long) = meAction("租房成功，系统将每日自动支付房租") { repo.api.rentProperty(id) }
    fun leaveRental() = meAction("已退租") { repo.api.leaveRental() }
    fun buyCar() = meAction("购车成功") { repo.api.buyCar() }

    // ---------------- 赌场 ----------------

    fun bet(casinoId: Long, chips: Int, leverage: Int, prediction: String) {
        runAction<CasinoBetView>(
            onSuccess = { bet ->
                val text = when (bet.outcome) {
                    "WIN" -> "🎉 押中了！骰子 ${bet.dice1}+${bet.dice2}+${bet.dice3}=${bet.diceTotal}，赢得 ${bet.payout}"
                    "HOUSE_TRIPLE" -> "豹子通杀！骰子 ${bet.dice1}+${bet.dice2}+${bet.dice3}，庄家通吃"
                    else -> "很遗憾，骰子 ${bet.dice1}+${bet.dice2}+${bet.dice3}=${bet.diceTotal}，输了 ${bet.stake}"
                }
                _ui.update { it.copy(lastBet = bet, message = text) }
                refreshMe()
                refreshWorld()
            }
        ) {
            repo.api.bet(casinoId, BetReq(chips, leverage, prediction))
        }
    }

    // ---------------- 开发用：手动推进一天 ----------------

    fun manualTick() {
        runAction<TickResult>("已推进一个游戏日", onSuccess = { refreshAll() }) { repo.api.tick() }
    }
}
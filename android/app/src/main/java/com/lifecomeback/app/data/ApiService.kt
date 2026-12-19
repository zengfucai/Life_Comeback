package com.lifecomeback.app.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterReq): ApiResponse<AuthResult>

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginReq): ApiResponse<AuthResult>

    @GET("api/me")
    suspend fun me(): ApiResponse<MeView>

    @PUT("api/me/consumption")
    suspend fun setConsumption(@Body body: ConsumptionPrefReq): ApiResponse<MeView>

    @GET("api/companies")
    suspend fun companies(@Query("industry") industry: String? = null): ApiResponse<List<CompanyView>>

    @GET("api/companies/{id}")
    suspend fun companyDetail(@Path("id") id: Long): ApiResponse<CompanyDetail>

    @POST("api/companies")
    suspend fun createCompany(@Body body: CreateCompanyReq): ApiResponse<CompanyView>

    @PUT("api/companies/{id}")
    suspend fun updateCompany(@Path("id") id: Long, @Body body: UpdateCompanyReq): ApiResponse<CompanyView>

    @POST("api/companies/{id}/hire")
    suspend fun hire(@Path("id") id: Long, @Body body: HireReq): ApiResponse<Int>

    @POST("api/companies/{id}/inject")
    suspend fun inject(@Path("id") id: Long, @Body body: InjectReq): ApiResponse<CompanyView>

    @POST("api/companies/{id}/acquire")
    suspend fun acquire(@Path("id") id: Long, @Body body: AcquireReq): ApiResponse<CompanyView>

    // ---------- 股票 / 股权 ----------
    @GET("api/stocks")
    suspend fun stockMarket(): ApiResponse<List<CompanyView>>

    @GET("api/stocks/{companyId}/holders")
    suspend fun holders(@Path("companyId") companyId: Long): ApiResponse<List<ShareHoldingView>>

    @POST("api/stocks/{companyId}/buy")
    suspend fun buyShares(@Path("companyId") companyId: Long, @Body body: TradeReq): ApiResponse<MeView>

    @POST("api/stocks/{companyId}/sell")
    suspend fun sellShares(@Path("companyId") companyId: Long, @Body body: TradeReq): ApiResponse<MeView>

    @POST("api/stocks/{companyId}/issue")
    suspend fun issueShares(@Path("companyId") companyId: Long, @Body body: TradeReq): ApiResponse<CompanyView>

    @POST("api/stocks/{companyId}/list")
    suspend fun listCompany(@Path("companyId") companyId: Long): ApiResponse<CompanyView>

    @POST("api/stocks/{companyId}/delist")
    suspend fun delistCompany(@Path("companyId") companyId: Long): ApiResponse<CompanyView>

    @POST("api/stocks/{companyId}/convert")
    suspend fun convertCompany(@Path("companyId") companyId: Long, @Body body: ConvertReq): ApiResponse<CompanyView>

    // ---------- 集团 ----------
    @GET("api/groups")
    suspend fun groups(): ApiResponse<List<GroupView>>

    @POST("api/groups")
    suspend fun formGroup(@Body body: FormGroupReq): ApiResponse<GroupView>

    @POST("api/groups/{id}/add")
    suspend fun addToGroup(@Path("id") id: Long, @Body body: CompanyIdReq): ApiResponse<GroupView>

    @POST("api/groups/{id}/remove")
    suspend fun removeFromGroup(@Path("id") id: Long, @Body body: CompanyIdReq): ApiResponse<GroupView>

    @POST("api/groups/{id}/transfer")
    suspend fun groupTransfer(@Path("id") id: Long, @Body body: GroupTransferReq): ApiResponse<GroupView>

    @POST("api/groups/{id}/dissolve")
    suspend fun dissolveGroup(@Path("id") id: Long): ApiResponse<Unit>

    @POST("api/groups/merge")
    suspend fun mergeCompanies(@Body body: MergeReq): ApiResponse<CompanyView>

    // ---------- 股东会 ----------
    @GET("api/governance/proposals")
    suspend fun proposals(@Query("companyId") companyId: Long? = null): ApiResponse<List<ProposalView>>

    @POST("api/governance/proposals")
    suspend fun createProposal(@Body body: ProposalReq): ApiResponse<ProposalView>

    @POST("api/governance/proposals/{id}/vote")
    suspend fun voteProposal(@Path("id") id: Long, @Body body: VoteReq): ApiResponse<ProposalView>

    @POST("api/employment/apply")
    suspend fun applyJob(@Body body: ApplyReq): ApiResponse<MeView>

    @POST("api/employment/quit")
    suspend fun quitJob(): ApiResponse<MeView>

    @PUT("api/employment/auto-work")
    suspend fun setAutoWork(@Body body: AutoWorkReq): ApiResponse<MeView>

    @POST("api/employment/work")
    suspend fun work(): ApiResponse<MeView>

    @POST("api/employment/{id}/fire")
    suspend fun fire(@Path("id") id: Long): ApiResponse<Unit>

    @GET("api/properties")
    suspend fun properties(@Query("status") status: String? = null): ApiResponse<List<PropertyView>>

    @POST("api/properties/{id}/buy")
    suspend fun buyProperty(@Path("id") id: Long): ApiResponse<MeView>

    @POST("api/properties/{id}/rent")
    suspend fun rentProperty(@Path("id") id: Long): ApiResponse<MeView>

    @POST("api/properties/leave-rental")
    suspend fun leaveRental(): ApiResponse<MeView>

    @POST("api/assets/car/buy")
    suspend fun buyCar(): ApiResponse<MeView>

    @POST("api/casino/{id}/bet")
    suspend fun bet(@Path("id") id: Long, @Body body: BetReq): ApiResponse<CasinoBetView>

    @GET("api/world")
    suspend fun world(): ApiResponse<WorldView>

    @GET("api/world/leaderboard")
    suspend fun leaderboard(@Query("limit") limit: Int = 20): ApiResponse<List<LeaderboardEntry>>

    @GET("api/world/ledger")
    suspend fun globalLedger(@Query("limit") limit: Int = 50): ApiResponse<List<LedgerView>>

    @POST("api/world/tick")
    suspend fun tick(): ApiResponse<TickResult>
}
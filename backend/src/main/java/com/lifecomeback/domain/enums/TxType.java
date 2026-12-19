package com.lifecomeback.domain.enums;

/** 账本条目类型：任何资金流动都必须归入其中一种。 */
public enum TxType {
    INITIAL_ENDOWMENT,      // 初始 endowment（政府 -> 新玩家）
    WAGE,                   // 工资（企业 -> 员工）
    CONSUME,                // 日常消费（居民 -> 商家）
    RENT,                   // 房租（租客 -> 房东）
    TAX,                    // 企业所得税（企业 -> 政府）
    WELFARE,                // 救助金（政府 -> 低收入者）
    MEDICAL,                // 医药费（居民 -> 政府/医院账户）
    ENTRY_FEE,              // 赌场入场费（赌客 -> 赌场）
    GAMBLE_STAKE,           // 赌注（赌客 -> 赌场）
    GAMBLE_PAYOUT,          // 赌场赔付（赌场 -> 赌客）
    PROPERTY_PURCHASE,      // 购房款（买家 -> 卖家）
    CAR_PURCHASE,           // 购车款（买家 -> 4S店）
    COMPANY_REGISTER_FEE,   // 企业注册手续费（创业者 -> 政府）
    CAPITAL_INJECT,         // 向企业注资（老板 -> 企业）
    COMPANY_SALE,           // 企业转让收购款（买家 -> 卖家）
    OPERATING_FEE,          // 企业经营费（企业 -> 政府）
    CASINO_FORCED_SALE,     // 赌场资不抵债强制变卖款（买家 -> 原老板）
    DIVIDEND,               // 现金分红（企业 -> 股东）
    PERSONAL_TAX,           // 个人所得税（居民 -> 政府）
    PROPERTY_TAX,           // 房产持有税（业主 -> 政府）
    RETAINED_TAX,           // 未分配利润税（企业 -> 政府）
    SHARE_ISSUE,            // 增发股份认购款（投资者 -> 企业）
    SHARE_TRADE,            // 老股转让款（买方 -> 卖方）
    LISTING_FEE,            // 挂牌费（企业 -> 政府）
    GROUP_POOL,             // 集团资金池内部划转（成员企业 -> 成员企业）
    MERGER_BUYOUT           // 吸收合并买断少数股东款（合并方 -> 被并方股东）
}

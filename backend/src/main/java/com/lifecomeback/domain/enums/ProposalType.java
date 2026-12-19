package com.lifecomeback.domain.enums;

/** 股东会提案类型 */
public enum ProposalType {
    DIVIDEND_RATE("调整分红率"),
    SHARE_ISSUE("增发股份"),
    MERGER("吸收合并"),
    CHANGE_TYPE("变更企业类型"),
    LISTING("挂牌/退市");

    private final String label;
    ProposalType(String label) { this.label = label; }
    public String getLabel() { return label; }
}

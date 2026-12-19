package com.lifecomeback.domain.enums;

/** 企业主体类型：影响税负、能否挂牌与增发 */
public enum CompanyType {
    LIMITED("有限公司", "标准企业所得税，不可公开挂牌"),
    UNLIMITED("无限公司", "企业所得税减免 10%，老板承担无限责任"),
    JOINT_STOCK("股份公司", "可挂牌上市、增发融资、股东会表决");

    private final String label;
    private final String description;

    CompanyType(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() { return label; }
    public String getDescription() { return description; }
}

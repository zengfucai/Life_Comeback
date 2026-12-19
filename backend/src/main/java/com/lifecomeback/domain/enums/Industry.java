package com.lifecomeback.domain.enums;

/** 行业。每个行业对应满足的生活需求。 */
public enum Industry {
    CLOTHING("服装店", NeedType.CLOTHING),
    RESTAURANT("餐厅", NeedType.FOOD),
    REAL_ESTATE("房地产", NeedType.HOUSING),
    CAR_DEALER("汽车4S店", NeedType.TRANSPORT),
    BUS("公交公司", NeedType.TRANSPORT),
    BAR("酒吧", NeedType.SPIRITUAL),
    CASINO("赌场", NeedType.SPIRITUAL);

    private final String label;
    private final NeedType needType;

    Industry(String label, NeedType needType) {
        this.label = label;
        this.needType = needType;
    }

    public String getLabel() {
        return label;
    }

    public NeedType getNeedType() {
        return needType;
    }

    /** 是否是“面向日常消费定价”的服务型企业 */
    public boolean isConsumerService() {
        return this != REAL_ESTATE && this != CAR_DEALER;
    }
}
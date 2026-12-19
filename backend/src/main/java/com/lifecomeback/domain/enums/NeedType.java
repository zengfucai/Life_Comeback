package com.lifecomeback.domain.enums;

public enum NeedType {
    CLOTHING("衣"),
    FOOD("食"),
    HOUSING("住"),
    TRANSPORT("行"),
    SPIRITUAL("精神文明");

    private final String label;

    NeedType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
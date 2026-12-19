package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.PropertyStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lc_property", indexes = {
        @Index(name = "idx_prop_company", columnList = "companyId"),
        @Index(name = "idx_prop_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String name;

    /** 开发/持有该房产的企业（未售出时归属企业） */
    @Column(nullable = false)
    private Long companyId;

    /** 个人房东 ID：为空表示由房地产企业持有 */
    private Long ownerAccountId;

    /** 当前居住者 ID */
    private Long occupantAccountId;

    /** 购房总价 */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    /** 月租金（按 30 天折算日租金） */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyRent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PropertyStatus status = PropertyStatus.FOR_SALE;
}
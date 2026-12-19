package com.lifecomeback.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 集团母公司：统一报表与资金池，由控股股东控制 */
@Entity
@Table(name = "lc_company_group")
@Getter
@Setter
@NoArgsConstructor
public class CompanyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String name;

    /** 集团实际控制人账户 ID */
    @Column(nullable = false)
    private Long controllerAccountId;

    private Long createdGameDay;
}

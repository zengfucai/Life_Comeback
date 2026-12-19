package com.lifecomeback.domain;

import com.lifecomeback.domain.enums.NeedType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 玩家预先配置的每项需求的消费场所；系统每日自动执行。 */
@Entity
@Table(name = "lc_consumption_pref", uniqueConstraints = {
        @UniqueConstraint(name = "uk_pref_account_need", columnNames = {"accountId", "needType"})
})
@Getter
@Setter
@NoArgsConstructor
public class ConsumptionPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private NeedType needType;

    /** 指定消费的企业；为空则系统自动选择 */
    private Long companyId;
}
package com.lifecomeback.config;

import com.lifecomeback.service.StockService;
import com.lifecomeback.service.WorldBootstrapService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.util.List;

/** 应用启动时：若世界尚未初始化则按配置播种（政府、NPC 人口、企业、房产） */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** 旧库的枚举列会被 Hibernate 建成数据库 ENUM 类型，新增枚举值后旧定义会拒绝写入；统一迁移为 VARCHAR。 */
    private static final List<String[]> ENUM_COLUMNS = List.of(
            new String[]{"lc_ledger_entry", "type"},
            new String[]{"lc_company", "status"},
            new String[]{"lc_company", "company_type"},
            new String[]{"lc_company", "industry"},
            new String[]{"lc_proposal", "status"},
            new String[]{"lc_proposal", "type"},
            new String[]{"lc_account", "type"},
            new String[]{"lc_casino_bet", "outcome"},
            new String[]{"lc_casino_bet", "prediction"},
            new String[]{"lc_consumption_pref", "need_type"},
            new String[]{"lc_need_satisfaction", "need_type"},
            new String[]{"lc_property", "status"}
    );

    private final WorldBootstrapService bootstrapService;
    private final StockService stockService;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        migrateEnumColumns();
        boolean seeded = bootstrapService.seedIfNeeded();
        log.info(seeded ? "世界首次播种完成" : "世界已存在，跳过播种");
        // 兼容 v1 旧库：补齐股份制字段、为老企业建立初始 100% 股权
        stockService.ensureAllCompaniesNormalized();
    }

    private void migrateEnumColumns() {
        try {
            String product = jdbcTemplate.execute((Connection con) -> con.getMetaData().getDatabaseProductName());
            boolean h2 = product != null && product.toLowerCase().contains("h2");
            boolean mysql = product != null && product.toLowerCase().contains("mysql");
            if (!h2 && !mysql) return;
            for (String[] tc : ENUM_COLUMNS) {
                try {
                    String infoSql = "SELECT data_type FROM INFORMATION_SCHEMA.COLUMNS WHERE table_name = '" + tc[0]
                            + "' AND column_name = '" + tc[1] + "'";
                    List<String> types = jdbcTemplate.queryForList(infoSql, String.class);
                    if (types.isEmpty() || types.get(0) == null) continue;
                    String type = types.get(0).toLowerCase();
                    if (!type.contains("enum")) continue;
                    String ddl = h2
                            ? "ALTER TABLE " + tc[0] + " ALTER COLUMN " + tc[1] + " SET DATA TYPE VARCHAR(32)"
                            : "ALTER TABLE " + tc[0] + " MODIFY COLUMN " + tc[1] + " VARCHAR(32)";
                    jdbcTemplate.execute(ddl);
                    log.info("枚举列已迁移为 VARCHAR: {}.{}", tc[0], tc[1]);
                } catch (Exception e) {
                    log.warn("迁移枚举列 {}.{} 失败: {}", tc[0], tc[1], e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("枚举列迁移检查失败: {}", e.getMessage());
        }
    }
}
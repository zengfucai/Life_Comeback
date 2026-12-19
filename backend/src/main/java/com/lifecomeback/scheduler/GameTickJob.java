package com.lifecomeback.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.service.SettlementService;
import com.lifecomeback.service.WorldQueryService;
import com.lifecomeback.ws.GameWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Quartz 定时任务：按 game.tick-seconds（默认 60 秒 = 1 游戏日）推进游戏时间并结算。
 * 使用 @DisallowConcurrentExecution 防止上一轮结算未完成时重入。
 */
@Component
@DisallowConcurrentExecution
@RequiredArgsConstructor
public class GameTickJob implements Job {

    private static final Logger log = LoggerFactory.getLogger(GameTickJob.class);

    private final SettlementService settlementService;
    private final WorldQueryService worldQueryService;
    private final GameWebSocketHandler webSocketHandler;
    private final ObjectMapper objectMapper;

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        try {
            SettlementService.TickResult result = settlementService.tick();
            Dtos.WorldView world = worldQueryService.getWorld();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "TICK");
            payload.put("gameDay", result.gameDay());
            payload.put("month", result.month());
            payload.put("dayOfMonth", result.dayOfMonth());
            payload.put("gameDate", result.gameDate());
            payload.put("totalMoney", result.totalMoney());
            payload.put("taxRate", result.taxRate());
            payload.put("gini", result.gini());
            payload.put("monthlySettled", result.monthlySettled());
            payload.put("summary", result.summary());
            payload.put("world", world);
            webSocketHandler.broadcast(objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            log.error("游戏日推进失败", e);
            throw new JobExecutionException(e);
        }
    }
}
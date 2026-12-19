package com.lifecomeback.config;

import com.lifecomeback.scheduler.GameTickJob;
import lombok.RequiredArgsConstructor;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class QuartzJobConfig {

    private final GameProperties props;

    @Bean
    public JobDetail gameTickJobDetail() {
        return JobBuilder.newJob(GameTickJob.class)
                .withIdentity("gameTickJob", "game")
                .storeDurably()
                .build();
    }

    @Bean
    public Trigger gameTickTrigger(JobDetail gameTickJobDetail) {
        int seconds = Math.max(1, props.getTickSeconds());
        return TriggerBuilder.newTrigger()
                .forJob(gameTickJobDetail)
                .withIdentity("gameTickTrigger", "game")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withIntervalInSeconds(seconds)
                        .repeatForever()
                        .withMisfireHandlingInstructionNextWithRemainingCount())
                .startAt(new java.util.Date(System.currentTimeMillis() + seconds * 1000L)) // 延迟一个周期启动，避免与启动时的数据迁移/初始化并发抢锁
                .build();
    }
}
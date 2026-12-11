package com.mathprobe.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 异步线程池。
 *
 * <p>AI 报告是流式的：一次生成可能持续十几秒，必须放在独立线程池里跑，避免占满 Tomcat 的工作线程。
 * 队列有界（64），拒绝策略用 Abort，前端会收到"服务繁忙"而不是被静默挂住。</p>
 *
 * @author mathprobe
 */
@Configuration
public class AsyncConfig {

    /**
     * 报告生成线程池。
     *
     * @return 线程池
     */
    @Bean("reportExecutor")
    public Executor reportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("report-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        return executor;
    }
}

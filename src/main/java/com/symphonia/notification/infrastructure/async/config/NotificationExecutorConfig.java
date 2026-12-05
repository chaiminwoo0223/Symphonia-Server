package com.symphonia.notification.infrastructure.async.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// 알림 전용 스레드 풀이다. 발송이 밀려도 요청 스레드와 DB 커넥션을 차지하지 않도록 스레드 수와 대기열을 제한한다.
// 대기열이 가득 차면 요청 스레드가 대신 보내지 않고 버린 뒤 로그를 남긴다.
// defaultCandidate를 끄지 않으면 Spring Boot가 기본 실행기를 만들지 않는다.
@Slf4j
@Configuration
@EnableAsync
public class NotificationExecutorConfig {
    private static final int THREAD_COUNT = 2;
    private static final int QUEUE_CAPACITY = 100;
    private static final int SHUTDOWN_WAIT_SECONDS = 20;

    @Bean(defaultCandidate = false)
    public ThreadPoolTaskExecutor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(THREAD_COUNT);
        executor.setMaxPoolSize(THREAD_COUNT);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix("notification-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
        executor.setRejectedExecutionHandler(
                (_, _) -> log.warn("[Notification] 대기열이 가득 차 알림을 버렸다"));

        return executor;
    }
}

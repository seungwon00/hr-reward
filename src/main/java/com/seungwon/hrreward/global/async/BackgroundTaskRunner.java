package com.seungwon.hrreward.global.async;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

// 사용자 응답과 분리해서 돌릴 작업(메일 발송 등)을 실행한다. 실패는 로그만 남기고 호출한 쪽으로 전파하지 않는다.
// 스레드 풀을 빈으로 노출하지 않는 이유: Executor 빈이 생기면 Spring Boot 기본 applicationTaskExecutor가 만들어지지 않는다.
// app.async.enabled=false(테스트)면 호출한 스레드에서 바로 실행해 결과를 기다리지 않고 검증할 수 있게 한다.
@Slf4j
@Component
public class BackgroundTaskRunner implements DisposableBean {

    private final ThreadPoolTaskExecutor executor;

    public BackgroundTaskRunner(@Value("${app.async.enabled:true}") boolean asyncEnabled) {
        this.executor = asyncEnabled ? createExecutor() : null;
    }

    public void run(String taskName, Runnable task) {
        Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("Background task failed: {}", taskName, e);
            }
        };
        if (executor == null) {
            guarded.run();
            return;
        }
        try {
            executor.execute(guarded);
        } catch (TaskRejectedException e) {
            log.warn("Background task rejected (queue full): {}", taskName);
        }
    }

    @Override
    public void destroy() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    private static ThreadPoolTaskExecutor createExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("background-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        // 종료 시 대기 중인 메일을 최대 10초 동안 마저 보낸다
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }
}

package com.symphonia.common.audit;

import com.symphonia.common.exception.BusinessException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class AuditAspect {
    private final AuditLogRecorder auditLogRecorder;
    private final ActorIdResolver actorIdResolver;

    @Around("@annotation(audited)")
    public Object audit(ProceedingJoinPoint joinPoint, Audited audited) throws Throwable {
        String ip = resolveIp(joinPoint.getArgs());

        try {
            Object result = joinPoint.proceed();
            String actorId = resolveActorId(result).orElseGet(this::resolveActorIdFromContext);

            auditLogRecorder.record(audited.action(), true, ip, actorId, null);

            return result;
        } catch (Throwable throwable) {
            String actorId = resolveActorIdFromContext();

            auditLogRecorder.record(audited.action(), false, ip, actorId, resolveDetail(throwable));

            throw throwable;
        }
    }

    private String resolveIp(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof HasIp hasIp) {
                return hasIp.ip();
            }
        }

        return null;
    }

    // 결과가 새로 발급된 신원(HasActorId)을 담고 있으면 그것이 우선이다.
    // 요청 시점에 이미 인증돼 있던 신원(actorIdResolver)은 로그인/가입/재발급처럼
    // 결과가 곧 신원을 바꾸는 흐름에서는 낡은 값일 수 있어, 결과에 신원이 없을 때만 fallback한다.
    private Optional<String> resolveActorId(Object result) {
        return result instanceof HasActorId hasActorId
                ? Optional.ofNullable(hasActorId.actorId())
                : Optional.empty();
    }

    // 감사 로그는 외부 로그 저장소로 간다. 고정 문구인 BusinessException의 메시지만 남기고, 다른 예외의 메시지에는 입력값이 섞일 수 있어 종류만 남긴다.
    private String resolveDetail(Throwable throwable) {
        return throwable instanceof BusinessException
                ? throwable.getMessage()
                : throwable.getClass().getSimpleName();
    }

    private String resolveActorIdFromContext() {
        return actorIdResolver.resolve().orElse(null);
    }
}

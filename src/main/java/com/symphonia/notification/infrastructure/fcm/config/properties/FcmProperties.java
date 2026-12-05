package com.symphonia.notification.infrastructure.fcm.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

// serviceAccount는 서비스 계정 키 JSON 파일을 base64로 인코딩한 값이다.
@ConfigurationProperties(prefix = "notification.fcm")
public record FcmProperties(String serviceAccount) {}

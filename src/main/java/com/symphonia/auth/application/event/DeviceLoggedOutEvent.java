package com.symphonia.auth.application.event;

// 로그아웃 요청이 기기 토큰을 담은 경우에만 발행한다.
public record DeviceLoggedOutEvent(String deviceToken) {}

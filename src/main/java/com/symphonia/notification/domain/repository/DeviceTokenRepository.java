package com.symphonia.notification.domain.repository;

import java.util.List;

public interface DeviceTokenRepository {
    List<String> findAllByMemberId(Long memberId);

    // 이미 있는 토큰이면 소유 회원을 바꾼다. 한 기기의 알림이 이전에 로그인한 회원에게 가지 않게 하기 위해서다.
    void save(String token, Long memberId);

    void delete(String token);

    void deleteAllByMemberId(Long memberId);
}

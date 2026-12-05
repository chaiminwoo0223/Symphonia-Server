package com.symphonia.notification.domain.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public interface DeviceTokenRepository {
    List<String> findAllByMemberId(Long memberId);

    // 기기 토큰이 하나라도 있는 회원만 돌려준다.
    Set<Long> findMemberIdsHavingToken(List<Long> memberIds);

    // 이미 있는 토큰이면 소유 회원을 바꾼다. 한 기기의 알림이 이전에 로그인한 회원에게 가지 않게 하기 위해서다.
    void save(String token, Long memberId, LocalDateTime registeredAt);

    // 마지막으로 등록한 시각이 최근인 토큰을 keepCount개 남기고 지운다.
    void deleteAllExceptRecent(Long memberId, int keepCount);

    void delete(String token);

    void deleteAllByMemberId(Long memberId);
}

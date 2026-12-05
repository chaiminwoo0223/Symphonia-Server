package com.symphonia.notification.infrastructure.jpa;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceTokenJpaRepository extends JpaRepository<DeviceTokenJpaEntity, String> {
    List<DeviceTokenJpaEntity> findAllByMemberId(Long memberId);

    @Query(
            "SELECT DISTINCT deviceToken.memberId FROM DeviceTokenJpaEntity deviceToken"
                    + " WHERE deviceToken.memberId IN :memberIds")
    Set<Long> findMemberIdsHavingToken(@Param("memberIds") List<Long> memberIds);

    // 앱은 로그인과 토큰 갱신 때마다 등록하므로 같은 토큰의 요청이 겹칠 수 있다. 한 문장으로 넣거나 바꿔 충돌 없이 처리한다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value =
                    """
                    INSERT INTO device_token (token, member_id, registered_at)
                    VALUES (:token, :memberId, :registeredAt)
                    ON CONFLICT (token) DO UPDATE
                    SET member_id = EXCLUDED.member_id, registered_at = EXCLUDED.registered_at
                    """,
            nativeQuery = true)
    void upsert(
            @Param("token") String token,
            @Param("memberId") Long memberId,
            @Param("registeredAt") LocalDateTime registeredAt);

    // 남길 토큰의 목록이 아니라 기준 시각과 비교한다. 그래야 삭제가 잠금을 기다리는 사이에 다시 등록된 토큰은
    // 바뀐 등록 시각으로 다시 판정돼 남는다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value =
                    """
                    DELETE FROM device_token
                    WHERE member_id = :memberId
                      AND registered_at < (
                          SELECT registered_at FROM device_token
                          WHERE member_id = :memberId
                          ORDER BY registered_at DESC
                          OFFSET :keepCount - 1 LIMIT 1)
                    """,
            nativeQuery = true)
    void deleteAllExceptRecent(@Param("memberId") Long memberId, @Param("keepCount") int keepCount);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DeviceTokenJpaEntity deviceToken WHERE deviceToken.token = :token")
    void deleteByToken(@Param("token") String token);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DeviceTokenJpaEntity deviceToken WHERE deviceToken.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}

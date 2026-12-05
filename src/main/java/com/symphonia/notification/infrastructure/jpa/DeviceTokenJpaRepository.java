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

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value =
                    """
                    DELETE FROM device_token
                    WHERE member_id = :memberId
                      AND token NOT IN (
                          SELECT token FROM device_token
                          WHERE member_id = :memberId
                          ORDER BY registered_at DESC, token
                          LIMIT :keepCount)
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

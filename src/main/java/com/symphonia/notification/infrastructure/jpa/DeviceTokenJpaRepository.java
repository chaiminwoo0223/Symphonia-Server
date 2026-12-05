package com.symphonia.notification.infrastructure.jpa;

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
                    INSERT INTO device_token (token, member_id)
                    VALUES (:token, :memberId)
                    ON CONFLICT (token) DO UPDATE SET member_id = EXCLUDED.member_id
                    """,
            nativeQuery = true)
    void upsert(@Param("token") String token, @Param("memberId") Long memberId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DeviceTokenJpaEntity deviceToken WHERE deviceToken.token = :token")
    void deleteByToken(@Param("token") String token);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DeviceTokenJpaEntity deviceToken WHERE deviceToken.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}

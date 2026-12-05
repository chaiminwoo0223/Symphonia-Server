package com.symphonia.notification.infrastructure.jpa;

import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DeviceTokenRepositoryImpl implements DeviceTokenRepository {
    private final DeviceTokenJpaRepository deviceTokenJpaRepository;

    @Override
    public List<String> findAllByMemberId(Long memberId) {
        return deviceTokenJpaRepository.findAllByMemberId(memberId).stream()
                .map(DeviceTokenJpaEntity::getToken)
                .toList();
    }

    @Override
    public Set<Long> findMemberIdsHavingToken(List<Long> memberIds) {
        return deviceTokenJpaRepository.findMemberIdsHavingToken(memberIds);
    }

    @Override
    public void save(String token, Long memberId, LocalDateTime registeredAt) {
        deviceTokenJpaRepository.upsert(token, memberId, registeredAt);
    }

    @Override
    public void deleteAllExceptRecent(Long memberId, int keepCount) {
        deviceTokenJpaRepository.deleteAllExceptRecent(memberId, keepCount);
    }

    @Override
    public void delete(String token) {
        deviceTokenJpaRepository.deleteByToken(token);
    }

    @Override
    public void deleteAllByMemberId(Long memberId) {
        deviceTokenJpaRepository.deleteAllByMemberId(memberId);
    }
}

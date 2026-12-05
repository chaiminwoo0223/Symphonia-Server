package com.symphonia.notification.infrastructure.jpa;

import com.symphonia.notification.domain.repository.DeviceTokenRepository;
import java.util.List;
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
    public void save(String token, Long memberId) {
        deviceTokenJpaRepository.upsert(token, memberId);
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

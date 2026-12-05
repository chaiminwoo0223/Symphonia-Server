package com.symphonia.notification.infrastructure.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.symphonia.RepositoryTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@DisplayName("DeviceTokenRepositoryImpl 테스트")
@Import(DeviceTokenRepositoryImpl.class)
class DeviceTokenRepositoryImplTest extends RepositoryTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long OTHER_MEMBER_ID = 2L;
    private static final String DEVICE_TOKEN = "device-token";
    private static final String OTHER_DEVICE_TOKEN = "other-device-token";
    private static final LocalDateTime REGISTERED_AT = LocalDateTime.of(2026, 12, 6, 12, 0);

    @Autowired private DeviceTokenRepositoryImpl deviceTokenRepository;
    @Autowired private DeviceTokenJpaRepository deviceTokenJpaRepository;

    @Nested
    @DisplayName("save 메서드는")
    class Save {

        @Test
        @DisplayName("다른 회원이 같은 토큰을 저장하면 소유 회원을 바꾼다")
        void shouldReplaceOwnerWhenTokenAlreadyExists() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);

            // when
            deviceTokenRepository.save(DEVICE_TOKEN, OTHER_MEMBER_ID, REGISTERED_AT);

            // then
            assertThat(deviceTokenJpaRepository.findAll())
                    .extracting(DeviceTokenJpaEntity::getToken, DeviceTokenJpaEntity::getMemberId)
                    .containsExactly(tuple(DEVICE_TOKEN, OTHER_MEMBER_ID));
        }
    }

    @Nested
    @DisplayName("deleteAllExceptRecent 메서드는")
    class DeleteAllExceptRecent {

        @Test
        @DisplayName("그 회원의 토큰만 최근에 등록한 순서로 남긴다")
        void shouldKeepOnlyRecentTokensOfMember() {
            // given
            deviceTokenRepository.save("old", MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save("middle", MEMBER_ID, REGISTERED_AT.plusSeconds(1));
            deviceTokenRepository.save("new", MEMBER_ID, REGISTERED_AT.plusSeconds(2));
            deviceTokenRepository.save(OTHER_DEVICE_TOKEN, OTHER_MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save("old", MEMBER_ID, REGISTERED_AT.plusSeconds(3));

            // when
            deviceTokenRepository.deleteAllExceptRecent(MEMBER_ID, 2);

            // then
            assertThat(deviceTokenJpaRepository.findAll())
                    .extracting(DeviceTokenJpaEntity::getToken)
                    .containsExactlyInAnyOrder("old", "new", OTHER_DEVICE_TOKEN);
        }

        @Test
        @DisplayName("남길 수보다 적으면 지우지 않는다")
        void shouldKeepAllTokensWhenFewerThanKeepCount() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);

            // when
            deviceTokenRepository.deleteAllExceptRecent(MEMBER_ID, 2);

            // then
            assertThat(deviceTokenJpaRepository.findAll())
                    .extracting(DeviceTokenJpaEntity::getToken)
                    .containsExactly(DEVICE_TOKEN);
        }
    }

    @Nested
    @DisplayName("findAllByMemberId 메서드는")
    class FindAllByMemberId {

        @Test
        @DisplayName("그 회원의 토큰만 반환한다")
        void shouldReturnOnlyTokensOfMember() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save(OTHER_DEVICE_TOKEN, OTHER_MEMBER_ID, REGISTERED_AT);

            // when
            List<String> result = deviceTokenRepository.findAllByMemberId(MEMBER_ID);

            // then
            assertThat(result).containsExactly(DEVICE_TOKEN);
        }
    }

    @Nested
    @DisplayName("findMemberIdsHavingToken 메서드는")
    class FindMemberIdsHavingToken {

        @Test
        @DisplayName("토큰이 있는 회원만 한 번씩 반환한다")
        void shouldReturnOnlyMembersHavingToken() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save(OTHER_DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);

            // when
            Set<Long> result =
                    deviceTokenRepository.findMemberIdsHavingToken(
                            List.of(MEMBER_ID, OTHER_MEMBER_ID));

            // then
            assertThat(result).containsExactly(MEMBER_ID);
        }

        @Test
        @DisplayName("회원이 없으면 빈 집합을 반환한다")
        void shouldReturnEmptyWhenNoMemberIds() {
            // when
            Set<Long> result = deviceTokenRepository.findMemberIdsHavingToken(List.of());

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("delete 메서드는")
    class Delete {

        @Test
        @DisplayName("지정한 토큰만 지운다")
        void shouldDeleteOnlyGivenToken() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save(OTHER_DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);

            // when
            deviceTokenRepository.delete(DEVICE_TOKEN);

            // then
            assertThat(deviceTokenJpaRepository.findAll())
                    .extracting(DeviceTokenJpaEntity::getToken)
                    .containsExactly(OTHER_DEVICE_TOKEN);
        }
    }

    @Nested
    @DisplayName("deleteAllByMemberId 메서드는")
    class DeleteAllByMemberId {

        @Test
        @DisplayName("그 회원의 토큰만 모두 지운다")
        void shouldDeleteOnlyTokensOfMember() {
            // given
            deviceTokenRepository.save(DEVICE_TOKEN, MEMBER_ID, REGISTERED_AT);
            deviceTokenRepository.save(OTHER_DEVICE_TOKEN, OTHER_MEMBER_ID, REGISTERED_AT);

            // when
            deviceTokenRepository.deleteAllByMemberId(MEMBER_ID);

            // then
            assertThat(deviceTokenJpaRepository.findAll())
                    .extracting(DeviceTokenJpaEntity::getToken)
                    .containsExactly(OTHER_DEVICE_TOKEN);
        }
    }
}

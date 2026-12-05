package com.symphonia.notification.application.service;

import com.symphonia.common.annotation.CommandService;
import com.symphonia.notification.application.dto.command.ClosingReminderCommand;
import com.symphonia.notification.application.usecase.ClaimClosingReminderUseCase;
import com.symphonia.notification.application.usecase.CompleteClosingReminderUseCase;
import com.symphonia.notification.application.usecase.DeleteClosingRemindersUseCase;
import com.symphonia.notification.application.usecase.ReleaseClosingReminderUseCase;
import com.symphonia.notification.domain.repository.ClosingReminderRepository;
import com.symphonia.notification.domain.vo.ClosingReminderKey;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;

@CommandService
@RequiredArgsConstructor
public class ClosingReminderCommandService
        implements ClaimClosingReminderUseCase,
                CompleteClosingReminderUseCase,
                ReleaseClosingReminderUseCase,
                DeleteClosingRemindersUseCase {
    private final ClosingReminderRepository closingReminderRepository;
    private final Clock clock;

    @Override
    public boolean claim(ClosingReminderCommand command) {
        return closingReminderRepository.claimIfAbsent(toKey(command), LocalDateTime.now(clock));
    }

    @Override
    public void complete(ClosingReminderCommand command) {
        closingReminderRepository.markSent(toKey(command), LocalDateTime.now(clock));
    }

    @Override
    public void release(ClosingReminderCommand command) {
        closingReminderRepository.release(toKey(command));
    }

    @Override
    public void deleteAllOfGathering(Long gatheringId) {
        closingReminderRepository.deleteAllByGatheringId(gatheringId);
    }

    private ClosingReminderKey toKey(ClosingReminderCommand command) {
        return new ClosingReminderKey(
                command.gatheringId(), command.recordingClosesAt(), command.type());
    }
}

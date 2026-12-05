package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.result.ClosingRemindersResult;

public interface GetDueClosingRemindersUseCase {
    ClosingRemindersResult getDue();
}

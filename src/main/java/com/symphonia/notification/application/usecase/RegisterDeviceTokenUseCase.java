package com.symphonia.notification.application.usecase;

import com.symphonia.notification.application.dto.command.RegisterDeviceTokenCommand;

public interface RegisterDeviceTokenUseCase {
    void register(RegisterDeviceTokenCommand command);
}

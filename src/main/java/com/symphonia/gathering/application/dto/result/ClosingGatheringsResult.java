package com.symphonia.gathering.application.dto.result;

import com.symphonia.gathering.domain.vo.ClosingGathering;
import java.time.LocalDateTime;
import java.util.List;

public record ClosingGatheringsResult(List<Gathering> gatherings) {
    public static ClosingGatheringsResult from(List<ClosingGathering> closingGatherings) {
        return new ClosingGatheringsResult(
                closingGatherings.stream().map(Gathering::from).toList());
    }

    public record Gathering(
            Long gatheringId,
            Long hostMemberId,
            String name,
            LocalDateTime recordingClosesAt,
            boolean recordingExtended,
            boolean settlementRecorded) {
        private static Gathering from(ClosingGathering closingGathering) {
            return new Gathering(
                    closingGathering.gatheringId(),
                    closingGathering.hostMemberId(),
                    closingGathering.name(),
                    closingGathering.getRecordingClosesAt(),
                    closingGathering.recordingExtended(),
                    closingGathering.settlementRecorded());
        }
    }
}

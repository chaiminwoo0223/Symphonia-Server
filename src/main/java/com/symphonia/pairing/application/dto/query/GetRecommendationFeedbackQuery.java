package com.symphonia.pairing.application.dto.query;

import com.symphonia.pairing.domain.vo.MoodType;
import com.symphonia.pairing.domain.vo.RelationshipType;

public record GetRecommendationFeedbackQuery(
        RelationshipType relationshipType,
        MoodType moodType,
        // 로그인하지 않은 요청이면 null이다.
        Long memberId) {}

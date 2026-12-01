package solvit.teachmon.domain.leave_seat.presentation.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record FixedLeaveSeatDeleteRequest(
        @NotEmpty(message = "고정 이석 일괄 삭제에서 ids(고정 이석 ID)는 최소 1개 이상이어야 합니다.")
        List<
                @NotNull(message = "고정 이석 일괄 삭제에서 ids(고정 이석 ID)에 null 이 포함될 수 없습니다.")
                @Positive(message = "고정 이석 일괄 삭제에서 ids(고정 이석 ID)는 양수여야 합니다.")
                Long> ids
) {}

package solvit.teachmon.domain.student_schedule.domain.repository;

import java.util.List;

public interface ScheduleQueryDslRepository {
    void deleteTopSchedulesByStudentScheduleIds(List<Long> studentScheduleIds);

    /** 스케줄을 참조하는 모든 타입의 상세 스케줄을 일괄 삭제한다. 스케줄 자체는 삭제하지 않는다. */
    void deleteDetailsByScheduleIds(List<Long> scheduleIds);
}
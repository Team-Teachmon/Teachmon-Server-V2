package solvit.teachmon.domain.student_schedule.domain.repository;

import com.querydsl.jpa.impl.JPAQueryFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import solvit.teachmon.domain.student_schedule.domain.entity.QScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QAdditionalSelfStudyScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QAfterSchoolScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QAwayScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QExitScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QLeaveSeatScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.QSelfStudyScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class ScheduleQueryDslRepositoryImpl implements ScheduleQueryDslRepository {
    private static final int DELETE_CHUNK_SIZE = 1000;

    private final JPAQueryFactory queryFactory;

    @Override
    public void deleteTopSchedulesByStudentScheduleIds(List<Long> studentScheduleIds) {
        QScheduleEntity schedule = QScheduleEntity.scheduleEntity;
        QScheduleEntity subSchedule = new QScheduleEntity("subSchedule");

        // 각 studentScheduleId별로 가장 높은 stackOrder를 가진 Schedule들의 ID 조회 (방과후 타입인 경우만)
        List<Long> scheduleIdsToDelete = queryFactory
                .select(schedule.id)
                .from(schedule)
                .where(
                        schedule.studentSchedule.id.in(studentScheduleIds)
                                .and(schedule.stackOrder.eq(
                                        queryFactory.select(subSchedule.stackOrder.max())
                                                .from(subSchedule)
                                                .where(subSchedule.studentSchedule.id.eq(schedule.studentSchedule.id))
                                ))
                                .and(schedule.type.in(ScheduleType.AFTER_SCHOOL))
                )
                .fetch();

        // 조회된 Schedule들을 일괄 삭제
        if (!scheduleIdsToDelete.isEmpty()) {
            // 먼저 after_school_schedule 테이블의 참조 레코드들을 삭제
            QAfterSchoolScheduleEntity afterSchoolSchedule = QAfterSchoolScheduleEntity.afterSchoolScheduleEntity;
            queryFactory
                    .delete(afterSchoolSchedule)
                    .where(afterSchoolSchedule.schedule.id.in(scheduleIdsToDelete))
                    .execute();
            
            // 그 다음 schedule 테이블의 레코드들을 삭제
            queryFactory
                    .delete(schedule)
                    .where(schedule.id.in(scheduleIdsToDelete))
                    .execute();
        }
    }

    @Override
    public void deleteDetailsByScheduleIds(List<Long> scheduleIds) {
        QSelfStudyScheduleEntity selfStudy = QSelfStudyScheduleEntity.selfStudyScheduleEntity;
        QAdditionalSelfStudyScheduleEntity additionalSelfStudy = QAdditionalSelfStudyScheduleEntity.additionalSelfStudyScheduleEntity;
        QAfterSchoolScheduleEntity afterSchool = QAfterSchoolScheduleEntity.afterSchoolScheduleEntity;
        QLeaveSeatScheduleEntity leaveSeat = QLeaveSeatScheduleEntity.leaveSeatScheduleEntity;
        QExitScheduleEntity exit = QExitScheduleEntity.exitScheduleEntity;
        QAwayScheduleEntity away = QAwayScheduleEntity.awayScheduleEntity;

        // 상세 스케줄은 스케줄과 PK 를 공유하므로 id 로 바로 삭제한다
        for (int from = 0; from < scheduleIds.size(); from += DELETE_CHUNK_SIZE) {
            List<Long> ids = scheduleIds.subList(from, Math.min(from + DELETE_CHUNK_SIZE, scheduleIds.size()));
            queryFactory.delete(selfStudy).where(selfStudy.id.in(ids)).execute();
            queryFactory.delete(additionalSelfStudy).where(additionalSelfStudy.id.in(ids)).execute();
            queryFactory.delete(afterSchool).where(afterSchool.id.in(ids)).execute();
            queryFactory.delete(leaveSeat).where(leaveSeat.id.in(ids)).execute();
            queryFactory.delete(exit).where(exit.id.in(ids)).execute();
            queryFactory.delete(away).where(away.id.in(ids)).execute();
        }
    }
}

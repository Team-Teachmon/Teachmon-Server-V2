package solvit.teachmon.domain.student_schedule.domain.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;
import solvit.teachmon.global.entity.BaseEntity;

import java.util.List;

/**
 * 타입별 상세 스케줄({@code entity.schedules} 패키지)은 이 엔티티의 PK 를 공유하며 단방향으로 참조한다.
 * 역방향 @OneToOne(mappedBy) 은 LAZY 가 동작하지 않아 스케줄 1건마다 추가 쿼리가 나가므로 두지 않는다.
 * 따라서 스케줄을 직접 삭제하기 전에는
 * {@link solvit.teachmon.domain.student_schedule.domain.repository.ScheduleRepository#deleteDetailsByScheduleIds} 로
 * 상세 스케줄을 먼저 삭제해야 한다.
 */
@Getter
@Entity
@Table(name = "schedule")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ScheduleEntity extends BaseEntity {
    public final static List<ScheduleType> ALLOWED_CHANGE_TYPES = List.of(
            ScheduleType.EXIT,
            ScheduleType.AWAY
    );

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_schedule_id")
    private StudentScheduleEntity studentSchedule;

    @Column(name = "stack_order", nullable = false)
    private Integer stackOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private ScheduleType type;

    @Builder
    private ScheduleEntity(StudentScheduleEntity studentSchedule, Integer stackOrder, ScheduleType type) {
        this.studentSchedule = studentSchedule;
        this.stackOrder = stackOrder;
        this.type = type;
    }

    public static ScheduleEntity createNewStudentSchedule(StudentScheduleEntity studentSchedule, Integer nowStackOrder, ScheduleType type) {
        return ScheduleEntity.builder()
                .studentSchedule(studentSchedule)
                .stackOrder(nowStackOrder + 1)
                .type(type)
                .build();
    }
}

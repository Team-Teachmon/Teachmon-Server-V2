package solvit.teachmon.domain.after_school.application.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import solvit.teachmon.domain.after_school.domain.entity.AfterSchoolEntity;
import solvit.teachmon.domain.after_school.domain.entity.AfterSchoolStudentEntity;
import solvit.teachmon.domain.after_school.presentation.dto.request.AfterSchoolReinforcementRequestDto;
import solvit.teachmon.domain.management.student.domain.entity.StudentEntity;
import solvit.teachmon.domain.place.domain.entity.PlaceEntity;
import solvit.teachmon.domain.student_schedule.application.dto.StudentScheduleDto;
import solvit.teachmon.domain.student_schedule.domain.entity.ScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.StudentScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;
import solvit.teachmon.domain.student_schedule.domain.repository.ScheduleFixture;
import solvit.teachmon.domain.student_schedule.domain.repository.StudentScheduleRepository;
import solvit.teachmon.domain.student_schedule.domain.repository.schedules.AfterSchoolScheduleRepository;
import solvit.teachmon.global.enums.SchoolPeriod;
import solvit.teachmon.global.enums.WeekDay;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("방과후 보강 학생 스케줄 재사용 테스트")
class AfterSchoolReinforcementScheduleReuseTest {
    private static final SchoolPeriod PERIOD = SchoolPeriod.EIGHT_AND_NINE_PERIOD;

    @Autowired private EntityManager em;
    @Autowired private AfterSchoolService afterSchoolService;
    @Autowired private StudentScheduleRepository studentScheduleRepository;
    @Autowired private AfterSchoolScheduleRepository afterSchoolScheduleRepository;

    // 이번 주에 해당하는 보강만 즉시 스케줄이 생성된다
    private final LocalDate today = LocalDate.now();
    private StudentEntity withSchedule;
    private StudentEntity withoutSchedule;
    private StudentScheduleEntity existing;
    private PlaceEntity changePlace;

    @BeforeEach
    void setUp() {
        ScheduleFixture fixture = new ScheduleFixture(em, today);
        PlaceEntity classroom = fixture.place(1, "교실");
        changePlace = fixture.place(2, "보강실");
        withSchedule = fixture.student(today.getYear(), 1, 1, 1);
        withoutSchedule = fixture.student(today.getYear(), 1, 1, 2);
        existing = fixture.studentSchedule(withSchedule, today, PERIOD);
        fixture.schedule(existing, 1, ScheduleType.SELF_STUDY, classroom);

        AfterSchoolEntity afterSchool = fixture.afterSchool(classroom, WeekDay.MON, SchoolPeriod.TEN_AND_ELEVEN_PERIOD);
        for (StudentEntity student : List.of(withSchedule, withoutSchedule)) {
            fixture.save(AfterSchoolStudentEntity.builder().afterSchool(afterSchool).student(student).build());
        }
        em.flush();
        em.clear();

        afterSchoolService.createReinforcement(
                new AfterSchoolReinforcementRequestDto(today, afterSchool.getId(), PERIOD, changePlace.getId()));
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("이미 있는 학생 스케줄은 재사용하고 그 위에 보강 스케줄을 쌓는다")
    void reusesExistingStudentSchedule() {
        List<StudentScheduleEntity> found = findSchedulesOf(withSchedule);

        assertThat(found).extracting(StudentScheduleEntity::getId).containsExactly(existing.getId());
        assertThat(found.getFirst().getSchedules())
                .extracting(ScheduleEntity::getStackOrder, ScheduleEntity::getType)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(1, ScheduleType.SELF_STUDY),
                        org.assertj.core.groups.Tuple.tuple(2, ScheduleType.AFTER_SCHOOL_REINFORCEMENT));
    }

    @Test
    @DisplayName("학생 스케줄이 없는 학생만 새로 생성한다")
    void createsStudentScheduleOnlyWhenMissing() {
        List<StudentScheduleEntity> found = findSchedulesOf(withoutSchedule);

        assertThat(found).hasSize(1);
        assertThat(found.getFirst().getSchedules())
                .extracting(ScheduleEntity::getType).containsExactly(ScheduleType.AFTER_SCHOOL_REINFORCEMENT);
    }

    @Test
    @DisplayName("보강 장소로 조회하면 모든 학생이 한 번씩 조회된다")
    void studentsAreVisibleAtReinforcementPlace() {
        assertThat(afterSchoolScheduleRepository
                .getReinforcementStudentScheduleByPlaceAndDayAndPeriod(changePlace.getId(), today, PERIOD))
                .extracting(StudentScheduleDto::studentId)
                .containsExactlyInAnyOrder(withSchedule.getId(), withoutSchedule.getId());
    }

    private List<StudentScheduleEntity> findSchedulesOf(StudentEntity student) {
        return studentScheduleRepository.findAllByStudentsAndDayAndPeriod(List.of(student), today, PERIOD);
    }
}

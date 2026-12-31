package solvit.teachmon.domain.student_schedule.domain.repository;

import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import solvit.teachmon.domain.leave_seat.application.facade.LeaveSeatFacadeService;
import solvit.teachmon.domain.leave_seat.domain.entity.LeaveSeatEntity;
import solvit.teachmon.domain.leave_seat.presentation.dto.request.LeaveSeatCreateRequest;
import solvit.teachmon.domain.management.student.application.service.ManagementStudentService;
import solvit.teachmon.domain.management.student.domain.entity.StudentEntity;
import solvit.teachmon.domain.place.domain.entity.PlaceEntity;
import solvit.teachmon.domain.self_study.application.facade.SelfStudyFacadeService;
import solvit.teachmon.domain.student_schedule.application.service.StudentScheduleSettingService;
import solvit.teachmon.domain.student_schedule.domain.entity.ScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.StudentScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;
import solvit.teachmon.domain.user.domain.repository.TeacherRepository;
import solvit.teachmon.global.enums.SchoolPeriod;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType.*;

/** 스케줄을 지우는 모든 경로에서 상세 스케줄까지 함께 지워지는지 실제 DB(FK 포함)로 확인한다. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("스케줄 삭제 동작 테스트")
class ScheduleDeletionTest {
    private static final List<String> DETAILS = List.of(
            "SelfStudyScheduleEntity", "AdditionalSelfStudyScheduleEntity", "AfterSchoolScheduleEntity",
            "LeaveSeatScheduleEntity", "ExitScheduleEntity", "AwayScheduleEntity");
    private static final List<ScheduleType> TYPES = List.of(
            SELF_STUDY, ADDITIONAL_SELF_STUDY, AFTER_SCHOOL, AFTER_SCHOOL_REINFORCEMENT, LEAVE_SEAT, EXIT, AWAY);
    private static final SchoolPeriod PERIOD = SchoolPeriod.SEVEN_PERIOD;

    @Autowired private EntityManager em;
    @Autowired private StudentScheduleSettingService settingService;
    @Autowired private SelfStudyFacadeService selfStudyFacadeService;
    @Autowired private ManagementStudentService managementStudentService;
    @Autowired private LeaveSeatFacadeService leaveSeatFacadeService;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private ScheduleRepository scheduleRepository;

    private final LocalDate monday = LocalDate.now().plusWeeks(2).with(DayOfWeek.MONDAY);
    private ScheduleFixture fixture;
    private PlaceEntity place;
    private StudentEntity student;
    private StudentEntity other;

    @BeforeEach
    void setUp() {
        fixture = new ScheduleFixture(em, monday);
        place = fixture.place(1, "장소");
        student = fixture.student(monday.getYear(), 1, 1, 1);
        other = fixture.student(monday.getYear(), 1, 1, 2);
    }

    @Test
    @DisplayName("주간 스케줄 초기화는 해당 기간의 스케줄과 상세 스케줄만 삭제한다")
    void createNewStudentScheduleDeletesDetails() {
        List<Long> deleted = allTypes(student, monday.plusDays(1));
        List<Long> kept = allTypes(student, monday.minusDays(1));
        flushAndClear();

        settingService.createNewStudentSchedule(monday);
        flushAndClear();

        assertDeleted(deleted);
        assertKept(kept);
        // 학생 2명 * 평일 * 방과 후 3개 교시만 새로 남고, 이전 학생 스케줄은 없어야 한다
        assertThat(em.createQuery("select count(s), count(distinct concat(s.student.id, '/', s.day, '/', s.period)) " +
                        "from StudentScheduleEntity s where s.day >= :day", Object[].class)
                .setParameter("day", monday).getSingleResult()).satisfies(r -> assertThat(r[0]).isEqualTo(r[1]));
    }

    @Test
    @DisplayName("타입별 스케줄 재설정은 기존 스케줄과 상세 스케줄을 삭제한다")
    void settingAllTypeScheduleDeletesDetails() {
        List<Long> deleted = allTypes(student, monday.plusDays(1));
        List<Long> kept = allTypes(student, monday.minusDays(1));
        flushAndClear();

        settingService.settingAllTypeSchedule(monday);
        flushAndClear();

        assertDeleted(deleted);
        assertKept(kept);
    }

    @Test
    @DisplayName("자습 재설정처럼 한 트랜잭션에서 자습 삭제와 스케줄 재생성을 함께 해도 동작한다")
    void setSelfStudyInOneTransaction() {
        List<Long> deleted = allTypes(student, LocalDate.now());
        flushAndClear();

        selfStudyFacadeService.setSelfStudy(fixture.branch.getYear(), 1, 3, List.of());
        flushAndClear();

        assertDeleted(deleted);
    }

    @Test
    @DisplayName("학생을 삭제하면 그 학생의 스케줄과 상세 스케줄만 삭제된다")
    void deleteStudentDeletesDetails() {
        List<Long> deleted = allTypes(student, monday);
        List<Long> kept = allTypes(other, monday);
        flushAndClear();

        managementStudentService.deleteStudent(student.getId());
        flushAndClear();

        assertDeleted(deleted);
        assertKept(kept);
        assertThat(em.find(StudentEntity.class, student.getId())).isNull();
    }

    @Test
    @DisplayName("교사를 삭제하면 교사가 만든 이석/이탈/조퇴의 스케줄도 삭제된다")
    void deleteTeacherDeletesSchedules() {
        StudentScheduleEntity owner = fixture.studentSchedule(student, monday, PERIOD);
        List<Long> deleted = new ArrayList<>();
        for (ScheduleType type : List.of(LEAVE_SEAT, EXIT, AWAY)) {
            deleted.add(fixture.schedule(owner, deleted.size() + 2, type, place).getId());
        }
        List<Long> kept = List.of(fixture.schedule(owner, 1, SELF_STUDY, place).getId());
        flushAndClear();

        teacherRepository.deleteById(fixture.teacher.getId());
        flushAndClear();

        assertDeleted(deleted);
        assertKept(kept);
    }

    @Test
    @DisplayName("이석을 삭제하면 이석 스케줄만 삭제된다")
    void deleteLeaveSeatDeletesSchedules() {
        StudentScheduleEntity owner = fixture.studentSchedule(student, monday, PERIOD);
        List<Long> kept = List.of(fixture.schedule(owner, 1, SELF_STUDY, place).getId());
        List<Long> deleted = List.of(fixture.schedule(owner, 2, LEAVE_SEAT, place).getId());
        flushAndClear();

        Long leaveSeatId = em.createQuery("select l from LeaveSeatEntity l", LeaveSeatEntity.class).getSingleResult().getId();
        em.clear();
        leaveSeatFacadeService.deleteLeaveSeat(leaveSeatId);
        flushAndClear();

        assertDeleted(deleted);
        assertKept(kept);
    }

    @Test
    @DisplayName("같은 장소/날짜/교시 이석에 다시 등록해도 학생은 중복 저장되지 않는다")
    void createLeaveSeatDoesNotDuplicateStudents() {
        flushAndClear();
        LeaveSeatCreateRequest first = new LeaveSeatCreateRequest(monday, PERIOD, place.getId(), "상담", List.of(student.getId()));
        LeaveSeatCreateRequest second = new LeaveSeatCreateRequest(monday, PERIOD, place.getId(), "상담", List.of(student.getId(), other.getId()));

        leaveSeatFacadeService.createLeaveSeat(first, fixture.teacher);
        leaveSeatFacadeService.createLeaveSeat(second, fixture.teacher);
        flushAndClear();

        assertThat(em.createQuery("select s.student.id from LeaveSeatStudentEntity s", Long.class).getResultList())
                .containsExactlyInAnyOrder(student.getId(), other.getId());
    }

    @Test
    @DisplayName("스케줄 목록을 조회할 때 상세 스케줄을 건건이 추가 조회하지 않는다")
    void loadingSchedulesDoesNotCauseNPlusOne() {
        allTypes(student, monday);
        allTypes(other, monday);
        flushAndClear();

        Statistics statistics = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            List<ScheduleEntity> found = scheduleRepository.findAllByDateRange(monday, monday);
            assertThat(found).hasSize(TYPES.size() * 2);
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private List<Long> allTypes(StudentEntity target, LocalDate day) {
        // 이석/보강은 과거 날짜로 만들 수 없으므로 픽스처 날짜는 항상 오늘 이후다
        StudentScheduleEntity owner = fixture.studentSchedule(target, day, PERIOD);
        List<Long> ids = new ArrayList<>();
        for (ScheduleType type : TYPES) {
            ids.add(fixture.schedule(owner, ids.size() + 1, type, place).getId());
        }
        return ids;
    }

    private void assertDeleted(List<Long> scheduleIds) {
        assertThat(count("ScheduleEntity", scheduleIds)).isZero();
        for (String detail : DETAILS) {
            assertThat(count(detail, scheduleIds)).as(detail).isZero();
        }
    }

    private void assertKept(List<Long> scheduleIds) {
        assertThat(count("ScheduleEntity", scheduleIds)).isEqualTo(scheduleIds.size());
        assertThat(DETAILS.stream().mapToLong(detail -> count(detail, scheduleIds)).sum()).isEqualTo(scheduleIds.size());
    }

    private long count(String entity, List<Long> ids) {
        return em.createQuery("select count(e) from " + entity + " e where e.id in :ids", Long.class)
                .setParameter("ids", ids).getSingleResult();
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}

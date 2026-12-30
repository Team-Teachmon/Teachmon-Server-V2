package solvit.teachmon.domain.student_schedule.domain.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import solvit.teachmon.domain.after_school.domain.entity.AfterSchoolReinforcementEntity;
import solvit.teachmon.domain.management.student.domain.entity.StudentEntity;
import solvit.teachmon.domain.place.domain.entity.PlaceEntity;
import solvit.teachmon.domain.student_schedule.application.dto.StudentScheduleDto;
import solvit.teachmon.domain.student_schedule.domain.entity.ScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.StudentScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;
import solvit.teachmon.domain.student_schedule.domain.repository.schedules.*;
import solvit.teachmon.global.enums.SchoolPeriod;
import solvit.teachmon.global.enums.WeekDay;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType.*;

/**
 * "stack_order 가 가장 높은 스케줄" 조회 쿼리의 결과를, 같은 규칙을 자바로 계산한 기대값과 비교한다.
 * 쿼리 형태를 바꾸더라도 조회 결과는 달라지면 안 된다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("최신 스케줄 조회 쿼리 테스트")
class LatestScheduleQueryTest {
    private static final List<ScheduleType> STORED_TYPES = List.of(
            SELF_STUDY, AFTER_SCHOOL, LEAVE_SEAT, ADDITIONAL_SELF_STUDY, EXIT, AWAY, AFTER_SCHOOL_REINFORCEMENT);
    private static final List<ScheduleType> PLACE_TYPES = List.of(
            SELF_STUDY, AFTER_SCHOOL, LEAVE_SEAT, ADDITIONAL_SELF_STUDY, AFTER_SCHOOL_REINFORCEMENT);
    private static final List<SchoolPeriod> PERIODS = List.of(SchoolPeriod.SEVEN_PERIOD, SchoolPeriod.EIGHT_AND_NINE_PERIOD);

    @Autowired private EntityManager em;
    @Autowired private StudentScheduleRepository studentScheduleRepository;
    @Autowired private LeaveSeatScheduleRepository leaveSeatScheduleRepository;
    @Autowired private SelfStudyScheduleRepository selfStudyScheduleRepository;
    @Autowired private AfterSchoolScheduleRepository afterSchoolScheduleRepository;
    @Autowired private AdditionalSelfStudyScheduleRepository additionalSelfStudyScheduleRepository;

    private record Row(ScheduleEntity schedule, ScheduleType type, int order, PlaceEntity place) {
        boolean isOut() {
            return type == EXIT || type == AWAY;
        }
    }

    private final Map<StudentScheduleEntity, List<Row>> data = new LinkedHashMap<>();
    private final List<PlaceEntity> places = new ArrayList<>();
    private final LocalDate monday = LocalDate.now().plusWeeks(2).with(DayOfWeek.MONDAY);
    private final List<LocalDate> days = List.of(monday, monday.plusDays(1));

    @BeforeEach
    void setUp() {
        ScheduleFixture fixture = new ScheduleFixture(em, monday);
        for (int i = 0; i < 3; i++) {
            places.add(fixture.place(i + 1, "장소" + i));
        }
        for (PlaceEntity place : places) {
            for (LocalDate day : days) {
                for (SchoolPeriod period : PERIODS) {
                    fixture.save(AfterSchoolReinforcementEntity.builder()
                            .afterSchool(fixture.afterSchool(place, WeekDay.MON, period)).place(place)
                            .changeDay(day).changePeriod(period).build());
                }
            }
        }

        Random random = new Random(20250101L);
        for (int i = 0; i < 60; i++) {
            StudentEntity student = fixture.student(monday.getYear(), i % 2 + 1, i % 4 + 1, i % 30 + 1);
            for (LocalDate day : days) {
                for (SchoolPeriod period : PERIODS) {
                    if (random.nextInt(10) == 0) continue; // 학생 스케줄 자체가 없는 경우
                    StudentScheduleEntity owner = fixture.studentSchedule(student, day, period);
                    List<Row> rows = new ArrayList<>();
                    int order = 0;
                    int size = random.nextInt(5); // 0이면 스케줄이 없는 학생 스케줄
                    for (int j = 0; j < size; j++) {
                        // 가끔 stack_order 가 같은 스케줄과, 중간이 빈 stack_order 를 만든다
                        order += j > 0 && random.nextInt(8) == 0 ? 0 : 1 + random.nextInt(2);
                        ScheduleType type = STORED_TYPES.get(random.nextInt(STORED_TYPES.size()));
                        PlaceEntity place = places.get(random.nextInt(places.size()));
                        rows.add(new Row(fixture.schedule(owner, order, type, place), type, order, place));
                    }
                    data.put(owner, rows);
                }
            }
        }
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("학년/날짜/교시로 조회하면 학생별 최신 스케줄 타입을 반환한다")
    void findByGradeAndPeriodGroupByClass() {
        forEachSlot((day, period) -> {
            Map<Integer, List<StudentScheduleDto>> found =
                    studentScheduleRepository.findByGradeAndPeriodGroupByClass(1, day, period);

            List<String> actual = found.entrySet().stream()
                    .flatMap(e -> e.getValue().stream().map(d -> e.getKey() + ":" + d.scheduleId() + ":" + d.state()))
                    .toList();
            List<String> expected = slot(day, period)
                    .filter(e -> e.getKey().getStudent().getGrade() == 1)
                    .flatMap(e -> topTypes(e.getValue()).stream()
                            .map(t -> e.getKey().getStudent().getClassNumber() + ":" + e.getKey().getId() + ":" + t))
                    .toList();
            assertSame(actual, expected);
        });
    }

    @Test
    @DisplayName("검색어/날짜로 조회하면 교시별 최신 스케줄 타입을 반환한다")
    void findByQueryAndDayGroupByStudent() {
        for (LocalDate day : days) {
            List<String> actual = studentScheduleRepository.findByQueryAndDayGroupByStudent("학생1", day).entrySet().stream()
                    .flatMap(e -> e.getValue().stream()
                            .map(d -> e.getKey().getId() + ":" + d.scheduleId() + ":" + d.period() + ":" + d.type()))
                    .toList();
            List<String> expected = data.entrySet().stream()
                    .filter(e -> e.getKey().getDay().equals(day) && e.getKey().getStudent().getGrade() == 1)
                    .flatMap(e -> topTypes(e.getValue()).stream().map(t -> e.getKey().getStudent().getId() + ":"
                            + e.getKey().getId() + ":" + e.getKey().getPeriod() + ":" + t))
                    .toList();
            assertSame(actual, expected);
        }
    }

    @Test
    @DisplayName("타입 목록으로 조회하면 최신 스케줄이 그 타입인 것만 반환한다")
    void findAllByDayAndPeriodAndTypeIn() {
        List<ScheduleType> types = List.of(SELF_STUDY, LEAVE_SEAT, EXIT);
        forEachSlot((day, period) -> assertSame(
                ids(studentScheduleRepository.findAllByDayAndPeriodAndTypeIn(day, period, types)),
                slot(day, period).flatMap(e -> tops(e.getValue()).stream())
                        .filter(r -> types.contains(r.type()))
                        .map(r -> r.type() + ":" + r.schedule().getId()).toList()));
    }

    @Test
    @DisplayName("장소 기반 조회는 최신이 이탈/조퇴면 그 아래의 장소 스케줄을 반환한다")
    void findPlaceBasedSchedules() {
        for (List<ScheduleType> types : List.of(PLACE_TYPES, List.of(SELF_STUDY, EXIT), List.of(LEAVE_SEAT))) {
            forEachSlot((day, period) -> assertSame(
                    ids(studentScheduleRepository.findPlaceBasedSchedulesByDayAndPeriodAndTypeIn(day, period, types)),
                    slot(day, period).flatMap(e -> e.getValue().stream()
                                    .filter(r -> types.contains(r.type()))
                                    .filter(r -> tops(e.getValue()).contains(r)
                                            || tops(e.getValue()).stream().anyMatch(Row::isOut)
                                            && topsWithoutOut(e.getValue()).contains(r)))
                            .map(r -> r.type() + ":" + r.schedule().getId()).toList()));
        }
    }

    @Test
    @DisplayName("장소별 학생 조회는 타입별로 최신 스케줄 규칙을 따른다")
    void getStudentScheduleByPlace() {
        Map<ScheduleType, PlaceQuery> queries = Map.of(
                LEAVE_SEAT, leaveSeatScheduleRepository::getStudentScheduleByPlaceAndDayAndPeriod,
                SELF_STUDY, selfStudyScheduleRepository::getStudentScheduleByPlaceAndDayAndPeriod,
                ADDITIONAL_SELF_STUDY, additionalSelfStudyScheduleRepository::getStudentScheduleByPlaceAndDayAndPeriod,
                AFTER_SCHOOL, afterSchoolScheduleRepository::getStudentScheduleByPlaceAndDayAndPeriod,
                AFTER_SCHOOL_REINFORCEMENT, afterSchoolScheduleRepository::getReinforcementStudentScheduleByPlaceAndDayAndPeriod);

        queries.forEach((type, query) -> {
            List<String> all = new ArrayList<>();
            for (PlaceEntity place : places) {
                forEachSlot((day, period) -> {
                    List<String> actual = query.find(place.getId(), day, period).stream()
                            .map(d -> d.scheduleId() + ":" + d.studentId() + ":" + d.state()).toList();
                    assertSame(actual, expectedByPlace(type, place, day, period));
                    all.addAll(actual);
                });
            }
            // 비교 대상이 비어 있는 채로 통과하지 않도록 확인한다
            assertThat(all).as("%s 조회 결과", type).isNotEmpty();
            assertThat(all).anyMatch(row -> row.endsWith("EXIT") || row.endsWith("AWAY"));
        });
    }

    private List<String> expectedByPlace(ScheduleType type, PlaceEntity place, LocalDate day, SchoolPeriod period) {
        return slot(day, period).flatMap(e -> e.getValue().stream()
                .filter(r -> r.type() == type && r.place().getId().equals(place.getId()))
                .flatMap(r -> tops(e.getValue()).stream()
                        .filter(top -> top.equals(r) || top.isOut() && topsWithoutOut(e.getValue()).contains(r))
                        .map(top -> e.getKey().getId() + ":" + e.getKey().getStudent().getId() + ":" + top.type()))).toList();
    }

    private static List<Row> tops(List<Row> rows) {
        int max = rows.stream().mapToInt(Row::order).max().orElse(-1);
        return rows.stream().filter(r -> r.order() == max).toList();
    }

    private static List<Row> topsWithoutOut(List<Row> rows) {
        return tops(rows.stream().filter(r -> !r.isOut()).toList());
    }

    private static List<String> topTypes(List<Row> rows) {
        return rows.isEmpty() ? List.of("null") : tops(rows).stream().map(r -> r.type().name()).toList();
    }

    private static List<String> ids(Map<ScheduleType, List<ScheduleEntity>> found) {
        return found.entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(s -> e.getKey() + ":" + s.getId())).toList();
    }

    private Stream<Map.Entry<StudentScheduleEntity, List<Row>>> slot(LocalDate day, SchoolPeriod period) {
        return data.entrySet().stream()
                .filter(e -> e.getKey().getDay().equals(day) && e.getKey().getPeriod() == period);
    }

    private void forEachSlot(SlotConsumer consumer) {
        days.forEach(day -> PERIODS.forEach(period -> consumer.accept(day, period)));
    }

    private static void assertSame(List<String> actual, List<String> expected) {
        assertThat(actual.stream().sorted().collect(Collectors.toList()))
                .isEqualTo(expected.stream().sorted().collect(Collectors.toList()));
    }

    private interface SlotConsumer {
        void accept(LocalDate day, SchoolPeriod period);
    }

    private interface PlaceQuery {
        List<StudentScheduleDto> find(Long placeId, LocalDate day, SchoolPeriod period);
    }
}

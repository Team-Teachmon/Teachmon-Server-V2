package solvit.teachmon.domain.student_schedule.domain.repository;

import jakarta.persistence.EntityManager;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;
import solvit.teachmon.domain.after_school.domain.entity.AfterSchoolEntity;
import solvit.teachmon.domain.branch.domain.entity.BranchEntity;
import solvit.teachmon.domain.leave_seat.domain.entity.LeaveSeatEntity;
import solvit.teachmon.domain.management.student.domain.entity.StudentEntity;
import solvit.teachmon.domain.place.domain.entity.PlaceEntity;
import solvit.teachmon.domain.self_study.domain.entity.AdditionalSelfStudyEntity;
import solvit.teachmon.domain.self_study.domain.entity.SelfStudyEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.AwayEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.ExitEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.ScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.StudentScheduleEntity;
import solvit.teachmon.domain.student_schedule.domain.entity.schedules.*;
import solvit.teachmon.domain.student_schedule.domain.enums.ScheduleType;
import solvit.teachmon.domain.user.domain.entity.TeacherEntity;
import solvit.teachmon.domain.user.domain.enums.OAuth2Type;
import solvit.teachmon.global.enums.SchoolPeriod;
import solvit.teachmon.global.enums.WeekDay;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 실제 DB 에 타입별 스케줄과 상세 스케줄을 저장하는 테스트 픽스처 */
public class ScheduleFixture {
    private final EntityManager em;
    private final Map<String, LeaveSeatEntity> leaveSeats = new HashMap<>();
    private final Map<Long, AfterSchoolEntity> afterSchools = new HashMap<>();

    public final TeacherEntity teacher;
    public final BranchEntity branch;

    public ScheduleFixture(EntityManager em, LocalDate baseDate) {
        this.em = em;
        this.teacher = save(TeacherEntity.builder()
                .name("담당교사").mail(UUID.randomUUID() + "@test.com")
                .providerId(UUID.randomUUID().toString()).oAuth2Type(OAuth2Type.GOOGLE).build());
        this.branch = save(BranchEntity.builder()
                .startDay(baseDate.minusDays(30)).endDay(baseDate.plusDays(60))
                .afterSchoolEndDay(baseDate.plusDays(50))
                .year(baseDate.getYear()).branch(1).build());
    }

    public <T> T save(T entity) {
        em.persist(entity);
        return entity;
    }

    public PlaceEntity place(int floor, String name) {
        Constructor<PlaceEntity> constructor = BeanUtils.getResolvableConstructor(PlaceEntity.class);
        PlaceEntity place = BeanUtils.instantiateClass(constructor);
        ReflectionTestUtils.setField(place, "floor", floor);
        ReflectionTestUtils.setField(place, "name", name);
        return save(place);
    }

    public StudentEntity student(int year, int grade, int classNumber, int number) {
        return save(StudentEntity.builder()
                .year(year).grade(grade).classNumber(classNumber).number(number)
                .name("학생" + grade + classNumber + number).build());
    }

    public StudentScheduleEntity studentSchedule(StudentEntity student, LocalDate day, SchoolPeriod period) {
        return save(StudentScheduleEntity.builder().student(student).day(day).period(period).build());
    }

    public AfterSchoolEntity afterSchool(PlaceEntity place, WeekDay weekDay, SchoolPeriod period) {
        return afterSchools.computeIfAbsent(place.getId(), ignored -> save(AfterSchoolEntity.builder()
                .teacher(teacher).branch(branch).place(place).weekDay(weekDay).period(period)
                .year(branch.getYear()).name("방과후" + place.getName()).grade(1).build()));
    }

    /** 스케줄과 그 타입에 해당하는 상세 스케줄을 함께 저장한다 */
    public ScheduleEntity schedule(StudentScheduleEntity owner, int stackOrder, ScheduleType type, PlaceEntity place) {
        ScheduleEntity schedule = save(ScheduleEntity.builder()
                .studentSchedule(owner).stackOrder(stackOrder).type(type).build());
        LocalDate day = owner.getDay();
        SchoolPeriod period = owner.getPeriod();

        switch (type) {
            case SELF_STUDY -> save(SelfStudyScheduleEntity.builder().schedule(schedule).place(place)
                    .selfStudy(save(SelfStudyEntity.builder().branch(branch).weekDay(WeekDay.MON)
                            .period(period).grade(3).build())).build());
            case ADDITIONAL_SELF_STUDY -> save(AdditionalSelfStudyScheduleEntity.builder().schedule(schedule).place(place)
                    .additionalSelfStudy(save(AdditionalSelfStudyEntity.builder().day(day)
                            .period(period).grade(3).build())).build());
            case AFTER_SCHOOL, AFTER_SCHOOL_REINFORCEMENT -> save(AfterSchoolScheduleEntity.builder().schedule(schedule)
                    .afterSchool(afterSchool(place, WeekDay.MON, period)).build());
            case LEAVE_SEAT -> save(LeaveSeatScheduleEntity.builder().schedule(schedule)
                    .leaveSeat(leaveSeats.computeIfAbsent(place.getId() + "/" + day + "/" + period,
                            ignored -> save(LeaveSeatEntity.builder().teacher(teacher).place(place)
                                    .day(day).period(period).cause("상담").build()))).build());
            case EXIT -> save(ExitScheduleEntity.builder().schedule(schedule)
                    .exit(save(ExitEntity.builder().student(owner.getStudent()).teacher(teacher)
                            .day(day).period(period).build())).build());
            case AWAY -> save(AwayScheduleEntity.builder().schedule(schedule)
                    .away(save(AwayEntity.builder().student(owner.getStudent()).teacher(teacher)
                            .day(day).period(period).build())).build());
            default -> throw new IllegalArgumentException("지원하지 않는 타입: " + type);
        }
        return schedule;
    }
}

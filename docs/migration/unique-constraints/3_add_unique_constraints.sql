-- 1_check_duplicates.sql 결과가 0건일 때만 실행한다.
-- 같은 컬럼의 일반 인덱스는 유니크 인덱스가 대체하므로 제거한다.
ALTER TABLE student_schedule
    ADD CONSTRAINT uk_student_schedule_day_period_student UNIQUE (`day`, period, student_id),
    DROP INDEX idx_student_schedule_day_period_student;

ALTER TABLE leave_seat_student
    ADD CONSTRAINT uk_leave_seat_student_leave_seat_student UNIQUE (leave_seat_id, student_id);

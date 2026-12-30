-- MySQL 8.0 이상. 실행 전 DB 백업 필수, 쓰기가 없는 시간에 실행한다.
-- 중복된 student_schedule 은 가장 먼저 생성된 행(MIN(id))으로 합친다.
-- 합쳐지는 schedule 은 버리지 않고 생성 시각 순서로 stack_order 를 다시 매긴다.
-- mig_* 테이블은 작업용이자 원본 백업이다. 확인이 끝난 뒤 직접 DROP 한다.

CREATE TABLE mig_student_schedule AS
SELECT ss.*, d.keep_id
FROM student_schedule ss
JOIN (
    SELECT `day`, period, student_id, MIN(id) AS keep_id
    FROM student_schedule
    GROUP BY `day`, period, student_id
    HAVING COUNT(*) > 1
) d ON d.`day` = ss.`day` AND d.period = ss.period AND d.student_id = ss.student_id;

CREATE TABLE mig_schedule AS
SELECT s.id, s.student_schedule_id AS old_student_schedule_id, s.stack_order AS old_stack_order, m.keep_id,
       ROW_NUMBER() OVER (PARTITION BY m.keep_id ORDER BY s.created_at, s.stack_order, s.id) AS new_stack_order
FROM schedule s
JOIN mig_student_schedule m ON m.id = s.student_schedule_id;

CREATE UNIQUE INDEX uk_mig_schedule_id ON mig_schedule (id);

CREATE TABLE mig_leave_seat_student AS
SELECT l.*
FROM leave_seat_student l
JOIN (
    SELECT leave_seat_id, student_id, MIN(id) AS keep_id
    FROM leave_seat_student
    GROUP BY leave_seat_id, student_id
    HAVING COUNT(*) > 1
) d ON d.leave_seat_id = l.leave_seat_id AND d.student_id = l.student_id AND l.id <> d.keep_id;

START TRANSACTION;

UPDATE schedule
SET stack_order = (SELECT m.new_stack_order FROM mig_schedule m WHERE m.id = schedule.id),
    student_schedule_id = (SELECT m.keep_id FROM mig_schedule m WHERE m.id = schedule.id)
WHERE id IN (SELECT id FROM mig_schedule);

DELETE FROM student_schedule
WHERE id IN (SELECT id FROM mig_student_schedule WHERE id <> keep_id);

DELETE FROM leave_seat_student
WHERE id IN (SELECT id FROM mig_leave_seat_student);

COMMIT;

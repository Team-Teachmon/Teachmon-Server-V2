-- 읽기 전용. 정리 전에는 규모 확인, 정리 후에는 두 쿼리 모두 0건이어야 한다.
SELECT `day`, period, student_id, COUNT(*) AS cnt
FROM student_schedule
GROUP BY `day`, period, student_id
HAVING COUNT(*) > 1;

SELECT leave_seat_id, student_id, COUNT(*) AS cnt
FROM leave_seat_student
GROUP BY leave_seat_id, student_id
HAVING COUNT(*) > 1;

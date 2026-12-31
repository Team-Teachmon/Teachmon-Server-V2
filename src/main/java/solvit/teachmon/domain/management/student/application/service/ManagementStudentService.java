package solvit.teachmon.domain.management.student.application.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import solvit.teachmon.domain.management.student.application.mapper.StudentMapper;
import solvit.teachmon.domain.management.student.domain.entity.StudentEntity;
import solvit.teachmon.domain.management.student.exception.StudentNotFoundException;
import solvit.teachmon.domain.management.student.domain.repository.StudentRepository;
import solvit.teachmon.domain.student_schedule.domain.repository.ScheduleRepository;
import solvit.teachmon.domain.management.student.presentation.dto.request.StudentRequest;

@Service
@RequiredArgsConstructor
public class ManagementStudentService {
    private final StudentRepository studentRepository;
    private final ScheduleRepository scheduleRepository;
    private final StudentMapper studentMapper;

    @Transactional
    public void createStudent(StudentRequest request) {
        StudentEntity student = studentMapper.toEntity(request);

        studentRepository.save(student);
    }

    @Transactional
    public void updateStudent(Long studentId, StudentRequest request) {
        StudentEntity student = studentRepository.findById(studentId)
                .orElseThrow(StudentNotFoundException::new);

        student.changeInfo(request.grade(), request.classNumber(), request.number(), request.name());
    }

    @Transactional
    public void deleteStudent(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new StudentNotFoundException();
        }
        // 상세 스케줄은 스케줄을 참조하므로 먼저 삭제한다 (나머지는 학생의 CASCADE 로 삭제됨)
        scheduleRepository.deleteDetailsByScheduleIds(scheduleRepository.findIdsByStudentId(studentId));
        studentRepository.deleteById(studentId);
    }
}

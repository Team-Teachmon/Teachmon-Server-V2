# 유니크 제약 추가 (2차 배포)

인덱스 추가와 중복 생성 방지 코드가 포함된 **1차 배포가 운영에 반영된 뒤** 진행한다.

1. DB 를 백업하고, 쓰기가 없는 시간에 시작한다. (주간 배치: 일요일 00:00)
2. `1_check_duplicates.sql` 로 중복 규모를 확인한다.
3. `2_cleanup_duplicates.sql` 을 스테이징(운영 복제본)에서 먼저 실행해 본 뒤 운영에 실행한다.
4. `1_check_duplicates.sql` 결과가 0건인지 다시 확인한다.
5. `3_add_unique_constraints.sql` 을 실행한다.
6. `git apply docs/migration/unique-constraints/entity.patch` 를 적용한 코드를 배포한다.
7. 확인이 끝나면 백업용 `mig_*` 테이블을 삭제한다.

운영은 `ddl-auto: update` 라서 엔티티를 먼저 배포하면 Hibernate 가 제약 추가를 시도하고,
중복 데이터가 있으면 제약이 생기지 않은 채 넘어갈 수 있다. 반드시 5번을 6번보다 먼저 한다.
또 5번 이후 1차 배포 코드가 재시작되면 일반 인덱스가 다시 생기므로 6번을 바로 이어서 한다.

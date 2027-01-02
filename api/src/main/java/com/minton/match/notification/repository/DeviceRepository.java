package com.minton.match.notification.repository;

import com.minton.match.notification.domain.Device;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceRepository extends JpaRepository<Device, Long> {

    Optional<Device> findByInstallationId(String installationId);

    /** 오래 갱신되지 않은 것이 앞에 온다. 기기 수 한도를 넘었을 때 지울 차례다. */
    List<Device> findAllByMemberIdOrderByUpdatedAtAsc(Long memberId);

    /**
     * 설치 ID로 지운다. <b>조건으로 한 번에 지운다.</b>
     *
     * <p>Spring Data가 이름으로 만들어 주는 {@code deleteBy...}는 <b>행을 읽은 뒤 하나씩 지운다.</b> 그래서 둘이 같은
     * 기기를 동시에 지우면 한쪽이 읽어 둔 행을 다른 쪽이 먼저 지워 {@code ObjectOptimisticLockingFailureException}이
     * 나고, 요청이 {@code 500}이 된다. 조건으로 한 번에 지우면 <b>0건이어도 괜찮다</b>
     * (2027-01-02에 공통 세션이 찾음).
     *
     * @return 지운 행 수. 0이어도 성공이다
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from Device d where d.installationId = :installationId")
    int deleteByInstallationId(@Param("installationId") String installationId);

    /**
     * 로그아웃하면 그 회원의 기기를 모두 지운다. 위와 같은 이유로 조건 한 번에 지운다.
     *
     * <p>이것이 읽고 나서 지우는 방식이었을 때, <b>로그아웃 두 번이 겹치면 하나가 통째로 되돌려져</b> 갱신 토큰이
     * 계속 쓰였다.
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from Device d where d.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);

    /**
     * 기기 수 한도를 넘었을 때 오래된 것부터 지운다. 번호로 한 번에 지워야 겹쳐도 깨지지 않는다.
     *
     * <p>세 쿼리 모두 {@code flushAutomatically}만 켜고 {@code clearAutomatically}는 켜지 않는다.
     * <b>비우면 아직 쓰이지 않은 변경이 버려진다</b> — 로그아웃이 회원의 `마지막 로그아웃 시각`을 바꾼 뒤
     * 기기를 지우는데, 그때 비우면 그 변경이 사라져 <b>로그아웃한 티가 나지 않는다</b>
     * (2027-01-02에 테스트로 찾음). 먼저 쓰고 나서 지우면 된다.
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from Device d where d.id in :ids")
    int deleteAllByIdIn(@Param("ids") List<Long> ids);
}

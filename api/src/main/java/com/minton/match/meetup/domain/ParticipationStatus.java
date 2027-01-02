package com.minton.match.meetup.domain;

/**
 * 참가의 상태 (S08, S10).
 *
 * <p>{@link #CANCELED_BY_HOST}와 {@link #REMOVED_BY_HOST}를 혼동하지 않는다. 앞은 <b>모두가 함께</b> 끝난 것이고,
 * 뒤는 <b>한 사람만</b> 끝난 것이다. 둘 다 늦은 취소와 노쇼 기록에는 남지 않는다.
 *
 * <p>값을 더했으므로 <b>운영 배포 전에 컬럼의 enum 목록을 SQL로 바꿔야 한다</b>
 * ([ADR 0004](../../../../../../../../docs/architecture/adr/0004-database.md)). 로컬과 테스트는 테이블을 새로
 * 만들어서 드러나지 않는다.
 */
public enum ParticipationStatus {

    /** 참가 중이다. 이 상태만 구간 정원을 차지한다. */
    JOINED,

    /** 본인이 취소했다 (S10). */
    CANCELED,

    /** 주최자가 글을 취소했다 (D41). */
    CANCELED_BY_HOST,

    /** 주최자가 이 사람을 내보냈다 (C11, N4). 그 글에 다시 신청할 수 없다 (N5). */
    REMOVED_BY_HOST;

    public boolean isJoined() {
        return this == JOINED;
    }
}

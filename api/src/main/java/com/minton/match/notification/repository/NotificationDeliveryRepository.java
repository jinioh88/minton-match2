package com.minton.match.notification.repository;

import com.minton.match.notification.domain.NotificationDelivery;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    /** 이 알림이 이미 간 기기들. 다시 보낼 때 건너뛴다. */
    @Query("select d.deviceId from NotificationDelivery d where d.notificationId = :notificationId")
    List<Long> findDeviceIds(@Param("notificationId") Long notificationId);

    /** 이 알림들에 딸린 보낸 기록을 지운다 (N14). 알림보다 먼저 지워야 한다. */
    @Modifying(flushAutomatically = true)
    @Query("delete from NotificationDelivery d where d.notificationId in :notificationIds")
    int deleteAllOfNotifications(@Param("notificationIds") List<Long> notificationIds);
}

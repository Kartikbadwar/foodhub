package com.food.order.repository;

import com.food.order.entity.CustomerOrder;
import com.food.order.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    Page<CustomerOrder> findByUserId(Long userId, Pageable pageable);

    Page<CustomerOrder> findByRestaurantOwnerId(Long ownerId, Pageable pageable);

    /** SELECT ... FOR UPDATE: events, cancellations and the expiry job queue up instead of racing. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findByIdForUpdate(@Param("id") Long id);

    @Query("select o.id from CustomerOrder o where o.status = :status and o.paymentDeadline < :now")
    List<Long> findExpiredIds(@Param("status") OrderStatus status, @Param("now") Instant now);
}

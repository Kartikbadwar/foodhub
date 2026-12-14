package com.food.payment.repository;

import com.food.payment.entity.Payable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PayableRepository extends JpaRepository<Payable, Long> {

    /** SELECT ... FOR UPDATE so a payment and a cancellation for the same order are processed one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payable p where p.orderId = :orderId")
    Optional<Payable> findByIdForUpdate(@Param("orderId") Long orderId);
}

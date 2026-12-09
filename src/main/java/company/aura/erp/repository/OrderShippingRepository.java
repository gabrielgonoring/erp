package company.aura.erp.repository;

import company.aura.erp.entity.OrderShippingEntity;
import company.aura.erp.enums.OrderShippingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OrderShippingRepository extends JpaRepository<OrderShippingEntity, Long> {

    Optional<OrderShippingEntity> findFirstByOrderIdAndStatus(Long orderId, OrderShippingStatus status);

    void deleteByOrderId(Long orderId);

    @Modifying
    @Query("UPDATE OrderShippingEntity os SET os.status = :status WHERE os.orderId = :orderId")
    void updateStatusByOrderId(@Param("orderId") Long orderId, @Param("status") OrderShippingStatus status);
}

package com.wickedgoth.shopstream.order;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<OrderEntity, String> {
    @Query("select distinct orderEntity from OrderEntity orderEntity left join fetch orderEntity.items where orderEntity.id = :id")
    Optional<OrderEntity> findByIdWithItems(@Param("id") String id);
}

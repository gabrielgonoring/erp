package company.aura.erp.service;

import company.aura.erp.dto.order.OrderCloseRequest;
import company.aura.erp.dto.order.OrderCreateRequest;
import company.aura.erp.dto.order.OrderShippingRequest;
import company.aura.erp.entity.OrderEntity;
import company.aura.erp.entity.OrderShippingEntity;
import company.aura.erp.enums.OrderShippingStatus;
import company.aura.erp.repository.OrderShippingRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderShippingServiceTest {

    @Mock
    private OrderShippingRepository orderShippingRepository;

    @InjectMocks
    private OrderShippingService orderShippingService;

    @Test
    @DisplayName("saveInitialShipping — Deve criar OrderShippingEntity usando OrderShippingMapper com valores padrão")
    void shouldCreateInitialShippingWithMapperDefaults() {
        OrderEntity order = OrderEntity.builder().id(10L).build();
        OrderCreateRequest createRequest = OrderCreateRequest.builder()
                .shipping(OrderShippingRequest.builder()
                        .carrierId(5L)
                        .vehiclePlate("ABC1D23")
                        .build())
                .build();

        when(orderShippingRepository.save(any(OrderShippingEntity.class))).thenAnswer(inv -> {
            OrderShippingEntity entity = inv.getArgument(0);
            entity.setId(1L);
            return entity;
        });

        OrderShippingEntity saved = orderShippingService.saveInitialShipping(createRequest, order);

        assertNotNull(saved);
        assertEquals(10L, saved.getOrderId());
        assertEquals(5L, saved.getCarrierId());
        assertEquals(9, saved.getFreightMode());
        assertEquals("ABC1D23", saved.getVehiclePlate());
        assertEquals(1, saved.getPackageQuantity());
        assertEquals("CAIXA", saved.getPackageSpecies());
        assertEquals(BigDecimal.ZERO, saved.getGrossWeightKg());
        assertEquals(BigDecimal.ZERO, saved.getNetWeightKg());
        assertEquals(OrderShippingStatus.ACTIVE, saved.getStatus());
        verify(orderShippingRepository).save(any(OrderShippingEntity.class));
    }

    @Test
    @DisplayName("updateShipping — Deve criar nova OrderShippingEntity usando mapper quando não houver registro ativo")
    void shouldCreateNewShippingEntityInUpdateWhenNotFound() {
        OrderShippingRequest request = OrderShippingRequest.builder()
                .freightMode(1)
                .carrierId(7L)
                .packageQuantity(3)
                .packageSpecies("PALLET")
                .grossWeightKg(new BigDecimal("15.500"))
                .netWeightKg(new BigDecimal("14.000"))
                .trackingCode("TRK-123")
                .build();

        when(orderShippingRepository.findFirstByOrderIdAndStatus(20L, OrderShippingStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(orderShippingRepository.save(any(OrderShippingEntity.class))).thenAnswer(inv -> {
            OrderShippingEntity entity = inv.getArgument(0);
            entity.setId(2L);
            return entity;
        });

        OrderShippingEntity saved = orderShippingService.updateShipping(20L, request);

        ArgumentCaptor<OrderShippingEntity> captor = ArgumentCaptor.forClass(OrderShippingEntity.class);
        verify(orderShippingRepository).save(captor.capture());
        OrderShippingEntity persisted = captor.getValue();

        assertNotNull(saved);
        assertEquals(20L, persisted.getOrderId());
        assertEquals(OrderShippingStatus.ACTIVE, persisted.getStatus());
        assertEquals(1, persisted.getFreightMode());
        assertEquals(7L, persisted.getCarrierId());
        assertEquals(3, persisted.getPackageQuantity());
        assertEquals("PALLET", persisted.getPackageSpecies());
        assertEquals(new BigDecimal("15.500"), persisted.getGrossWeightKg());
        assertEquals(new BigDecimal("14.000"), persisted.getNetWeightKg());
        assertEquals("TRK-123", persisted.getTrackingCode());
    }

    @Test
    @DisplayName("upsertShippingOnClose — Deve criar nova OrderShippingEntity usando mapper quando não houver registro ativo")
    void shouldCreateNewShippingEntityOnCloseWhenNotFound() {
        OrderCloseRequest closeRequest = OrderCloseRequest.builder()
                .shipping(OrderShippingRequest.builder()
                        .freightMode(0)
                        .carrierId(8L)
                        .packageQuantity(2)
                        .packageSpecies("CAIXA")
                        .grossWeightKg(new BigDecimal("10.000"))
                        .netWeightKg(new BigDecimal("9.000"))
                        .build())
                .build();

        when(orderShippingRepository.findFirstByOrderIdAndStatus(30L, OrderShippingStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(orderShippingRepository.save(any(OrderShippingEntity.class))).thenAnswer(inv -> {
            OrderShippingEntity entity = inv.getArgument(0);
            entity.setId(3L);
            return entity;
        });

        OrderShippingEntity saved = orderShippingService.upsertShippingOnClose(30L, closeRequest);

        assertNotNull(saved);
        assertEquals(30L, saved.getOrderId());
        assertEquals(OrderShippingStatus.ACTIVE, saved.getStatus());
        assertEquals(0, saved.getFreightMode());
        assertEquals(8L, saved.getCarrierId());
        assertEquals(2, saved.getPackageQuantity());
        assertEquals("CAIXA", saved.getPackageSpecies());
        verify(orderShippingRepository).save(any(OrderShippingEntity.class));
    }
}

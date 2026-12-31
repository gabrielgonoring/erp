package company.aura.erp.service;

import company.aura.erp.dto.quote.QuoteItemRequest;
import company.aura.erp.entity.CatalogItemEntity;
import company.aura.erp.entity.CollaboratorEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.CollaboratorStatus;
import company.aura.erp.repository.CatalogItemRepository;
import company.aura.erp.repository.CollaboratorRepository;
import company.aura.erp.repository.QuoteItemRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuoteItemServiceTest {

    @Mock
    private QuoteItemRepository quoteItemRepository;

    @Mock
    private CatalogItemRepository catalogItemRepository;

    @Mock
    private CollaboratorRepository collaboratorRepository;

    @InjectMocks
    private QuoteItemService quoteItemService;

    @Test
    @DisplayName("Deve criar item usando preço do catálogo e aplicando piso zero quando desconto excede total")
    void shouldCreateItemUsingCatalogPriceAndZeroFloor() {
        QuoteEntity quote = QuoteEntity.builder().id(10L).companyId(1L).build();
        CatalogItemEntity catalogItem = CatalogItemEntity.builder()
                .id(5L)
                .companyId(1L)
                .type(CatalogItemType.PHYSICAL)
                .unitPrice(new BigDecimal("50.00"))
                .build();

        QuoteItemRequest request = QuoteItemRequest.builder()
                .catalogItemId(5L)
                .description("Produto Teste")
                .quantity(new BigDecimal("2"))
                .discountAmount(new BigDecimal("150.00"))
                .professionalId(7L)
                .build();

        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(5L, 1L, "DELETED"))
                .thenReturn(Optional.of(catalogItem));
        when(collaboratorRepository.findByIdAndCompanyId(7L, 1L))
                .thenReturn(Optional.of(CollaboratorEntity.builder().id(7L).companyId(1L).status(CollaboratorStatus.ACTIVE.name()).build()));
        when(quoteItemRepository.save(any(QuoteItemEntity.class)))
                .thenAnswer(inv -> {
                    QuoteItemEntity entity = inv.getArgument(0);
                    entity.setId(99L);
                    return entity;
                });

        QuoteItemEntity saved = quoteItemService.createItem(request, quote);

        assertEquals(99L, saved.getId());
        assertEquals(CatalogItemType.PHYSICAL, saved.getItemType());
        assertEquals(new BigDecimal("50.00"), saved.getUnitPrice());
        assertEquals(new BigDecimal("0.00"), saved.getTotalPrice());
    }

    @Test
    @DisplayName("Deve lançar 404 quando item do catálogo não existir na empresa")
    void shouldThrowNotFoundWhenCatalogItemDoesNotExist() {
        QuoteEntity quote = QuoteEntity.builder().id(10L).companyId(1L).build();
        QuoteItemRequest request = QuoteItemRequest.builder()
                .catalogItemId(999L)
                .description("Inexistente")
                .quantity(BigDecimal.ONE)
                .build();

        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(999L, 1L, "DELETED"))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quoteItemService.createItem(request, quote));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(quoteItemRepository, never()).save(any());
    }
}

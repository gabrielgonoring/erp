package company.aura.erp.service;

import company.aura.erp.dto.partner.PartnerCreateRequest;
import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.dto.partner.PartnerSearchResponse;
import company.aura.erp.dto.partner.PartnerSummaryResponse;
import company.aura.erp.dto.partner.PartnerUpdateRequest;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.enums.PartnerStatus;
import company.aura.erp.enums.PersonType;
import company.aura.erp.repository.CompanyRepository;
import company.aura.erp.repository.PartnerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PartnerServiceTest {

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private CompanyRepository companyRepository;

    @InjectMocks
    private PartnerService partnerService;

    private PartnerEntity activePartner;

    @BeforeEach
    void setUp() {
        activePartner = PartnerEntity.builder()
                .id(1L)
                .companyId(10L)
                .partnerIdentifier("USER-PARTNER-001")
                .name("Empresa Parceira")
                .document("12345678000199")
                .personType(PersonType.PJ)
                .isCustomer(true)
                .isSupplier(false)
                .isCarrier(false)
                .email("contato@parceira.com")
                .street("Rua das Flores")
                .number("100")
                .neighborhood("Centro")
                .ibgeCityCode("3550308")
                .city("São Paulo")
                .state("SP")
                .zipCode("01001000")
                .status(PartnerStatus.ACTIVE.name())
                .build();
    }

    @Test
    @DisplayName("Deve salvar parceiro com partner_identifier e campos opcionais nulos")
    void shouldSavePartnerWithPartnerIdentifierAndOptionalFieldsNull() {
        PartnerCreateRequest request = new PartnerCreateRequest(
                "USER-12345",
                true,
                false,
                false,
                PersonType.PF,
                null, // document opcional
                "Cliente Sem Endereço",
                null,
                null,
                null, // email opcional
                null,
                null, // street opcional
                null, // number opcional
                null,
                null, // neighborhood opcional
                null, // ibgeCityCode opcional
                null, // city opcional
                null, // state opcional
                null, // zipCode opcional
                null,
                null
        );

        when(partnerRepository.save(any(PartnerEntity.class))).thenAnswer(invocation -> {
            PartnerEntity entity = invocation.getArgument(0);
            entity.setId(50L);
            return entity;
        });

        PartnerResponse response = partnerService.save(request, 10L);

        assertNotNull(response);
        assertEquals(50L, response.id());
        assertEquals("USER-12345", response.partnerIdentifier());
        assertNull(response.document());
        assertNull(response.email());
        assertNull(response.street());
        assertNull(response.city());
        verify(partnerRepository).save(any(PartnerEntity.class));
    }

    @Test
    @DisplayName("Deve atualizar parceiro incluindo partner_identifier")
    void shouldUpdatePartnerWithPartnerIdentifier() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(activePartner));
        when(partnerRepository.save(any(PartnerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PartnerUpdateRequest updateRequest = new PartnerUpdateRequest(
                "USER-UPDATED-999",
                true,
                false,
                false,
                null,
                "Nome Atualizado",
                9,
                null,
                null,
                "1199999999",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "1058",
                "Brasil"
        );

        PartnerResponse response = partnerService.update(1L, updateRequest, 10L);

        assertNotNull(response);
        assertEquals("USER-UPDATED-999", response.partnerIdentifier());
        assertEquals("Nome Atualizado", response.name());
        assertNull(response.document());
        assertNull(response.email());
        verify(partnerRepository).save(activePartner);
    }

    @Test
    void shouldDeletePartnerByChangingStatusToDeleted() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(activePartner));
        when(partnerRepository.save(any(PartnerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        partnerService.delete(1L, 10L);

        assertEquals(PartnerStatus.DELETED.name(), activePartner.getStatus());
        verify(partnerRepository).save(activePartner);
    }

    @Test
    void shouldThrowNotFoundWhenDeletingNonExistentPartner() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(99L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () ->
                partnerService.delete(99L, 10L)
        );

        verify(partnerRepository, never()).save(any());
    }

    @Test
    void shouldThrowNotFoundWhenDeletingPartnerOfAnotherCompany() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 999L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () ->
                partnerService.delete(1L, 999L)
        );

        verify(partnerRepository, never()).save(any());
    }

    @Test
    void shouldFindPartnerByIdWhenActive() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(activePartner));

        PartnerResponse response = partnerService.findById(1L, 10L);

        assertNotNull(response);
        assertEquals(1L, response.id());
        assertEquals("USER-PARTNER-001", response.partnerIdentifier());
        assertEquals("Empresa Parceira", response.name());
        assertFalse(response.isCarrier());
    }

    @Test
    void shouldThrowNotFoundWhenUpdatingDeletedPartner() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        PartnerUpdateRequest updateRequest = new PartnerUpdateRequest(
                true, false, false, "12345678000199", "Nome Atualizado",
                9, null, "email@teste.com", "1199999999",
                "Rua X", "12", null, "Bairro", "3550308", "São Paulo", "SP", "01001000", "1058", "Brasil"
        );

        assertThrows(ResponseStatusException.class, () ->
                partnerService.update(1L, updateRequest, 10L)
        );
    }

    @Test
    void shouldListSummarizedPartnersCallingRepository() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<PartnerEntity> partnerPage = new PageImpl<>(List.of(activePartner));

        when(partnerRepository.searchByCompanyIdAndTerm(eq(10L), eq("São Paulo"), isNull(), isNull(), isNull(), eq(pageable)))
                .thenReturn(partnerPage);

        Page<PartnerSummaryResponse> result = partnerService.listSummarized("São Paulo", 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals("São Paulo", result.getContent().get(0).city());
    }

    @Test
    void shouldListSummarizedPartnersWithFiltersCallingRepository() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<PartnerEntity> partnerPage = new PageImpl<>(List.of(activePartner));

        when(partnerRepository.searchByCompanyIdAndTerm(eq(10L), eq("São Paulo"), eq(true), eq(false), eq(false), eq(pageable)))
                .thenReturn(partnerPage);

        Page<PartnerSummaryResponse> result = partnerService.listSummarized("São Paulo", true, false, false, 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals("São Paulo", result.getContent().get(0).city());
        verify(partnerRepository).searchByCompanyIdAndTerm(10L, "São Paulo", true, false, false, pageable);
    }

    @Test
    void shouldSearchPartnersTrimmingSearchTermAndPassingRoleFilters() {
        Pageable pageable = PageRequest.of(0, 20);
        PartnerSearchResponse item = new PartnerSearchResponse(
                1L, "USER-PARTNER-001", "Empresa Parceira", "12345678000199"
        );
        Page<PartnerSearchResponse> page = new PageImpl<>(List.of(item), pageable, 1);

        when(partnerRepository.searchSimplified(10L, "Parceira", true, false, true, pageable)).thenReturn(page);

        Page<PartnerSearchResponse> result = partnerService.search("  Parceira  ", true, false, true, 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals(item, result.getContent().get(0));
        verify(partnerRepository).searchSimplified(10L, "Parceira", true, false, true, pageable);
        verify(partnerRepository, never()).findActiveSimplifiedByCompanyId(any(), any(), any(), any(), any());
    }

    @Test
    void shouldSearchPartnersCallingUnfilteredQueryWhenSearchIsBlank() {
        Pageable pageable = PageRequest.of(0, 20);
        PartnerSearchResponse item = new PartnerSearchResponse(
                1L, "USER-PARTNER-001", "Empresa Parceira", "12345678000199"
        );
        Page<PartnerSearchResponse> page = new PageImpl<>(List.of(item), pageable, 1);

        when(partnerRepository.findActiveSimplifiedByCompanyId(10L, null, true, null, pageable)).thenReturn(page);

        Page<PartnerSearchResponse> result = partnerService.search("   ", null, true, null, 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(partnerRepository).findActiveSimplifiedByCompanyId(10L, null, true, null, pageable);
        verify(partnerRepository, never()).searchSimplified(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("ensureRole — Deve marcar isSupplier=true preservando isCustomer=true quando parceiro era apenas cliente")
    void shouldEnsureSupplierRolePreservingCustomerRole() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(activePartner));

        partnerService.ensureRole(1L, 10L, false, true);

        assertTrue(activePartner.getIsCustomer());
        assertTrue(activePartner.getIsSupplier());
        verify(partnerRepository).save(activePartner);
    }

    @Test
    @DisplayName("ensureRole — Deve marcar isCustomer=true preservando isSupplier=true quando parceiro era apenas fornecedor")
    void shouldEnsureCustomerRolePreservingSupplierRole() {
        PartnerEntity supplierOnly = PartnerEntity.builder()
                .id(2L)
                .companyId(10L)
                .name("Fornecedor SA")
                .isCustomer(false)
                .isSupplier(true)
                .status(PartnerStatus.ACTIVE.name())
                .build();

        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(2L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(supplierOnly));

        partnerService.ensureRole(2L, 10L, true, false);

        assertTrue(supplierOnly.getIsCustomer());
        assertTrue(supplierOnly.getIsSupplier());
        verify(partnerRepository).save(supplierOnly);
    }

    @Test
    @DisplayName("ensureRole — Não deve salvar quando o parceiro já possuir o papel solicitado")
    void shouldNotSaveWhenPartnerAlreadyHasRequestedRole() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(activePartner));

        partnerService.ensureRole(1L, 10L, true, false);

        verify(partnerRepository, never()).save(any());
    }

    @Test
    @DisplayName("ensureRole — Deve lançar NOT_FOUND quando parceiro não existir")
    void shouldThrowNotFoundOnEnsureRoleWhenPartnerMissing() {
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(99L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                partnerService.ensureRole(99L, 10L, false, true)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(partnerRepository, never()).save(any());
    }
}

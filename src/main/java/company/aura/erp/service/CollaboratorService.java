package company.aura.erp.service;

import company.aura.erp.dto.collaborator.*;
import company.aura.erp.entity.CollaboratorEntity;
import company.aura.erp.enums.*;
import company.aura.erp.mapper.CollaboratorMapper;
import company.aura.erp.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class CollaboratorService {

    private final CollaboratorRepository collaboratorRepository;
    private final UserService userService;

    @Transactional
    public CollaboratorResponse create(CollaboratorCreateRequest request, Long companyId) {
        log.info("create() - START - companyId={}, name={}, email={}, userId={}", companyId,request.getName(),request.getEmail(),request.getUserId());

        if (companyId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O usuário logado não possui uma empresa vinculada.");
        }

        validateUser(request.getUserId(), companyId);

        CollaboratorEntity collaborator = CollaboratorMapper.toEntity(request, companyId);
        CollaboratorEntity saved = collaboratorRepository.save(collaborator);
        CollaboratorResponse response = toResponse(saved);

        log.info("create() = END - collaboratorId={}, name={}, companyId={}", response.getId(), response.getName(), companyId);
        return response;
    }

    @Transactional
    public CollaboratorResponse update(Long id, CollaboratorUpdateRequest request, Long companyId) {
        log.info("update() - START - id={}, companyId={}, name={}", id, companyId, request.getName());

        CollaboratorEntity collaborator = getCollaborator(id, companyId);

        if (request.getUserId() != null) {
            validateUser(request.getUserId(), companyId);
        }

        collaborator.setName(request.getName());
        collaborator.setUserId(request.getUserId());
        collaborator.setCpf(request.getCpf());
        collaborator.setEmail(request.getEmail());
        collaborator.setPhone(request.getPhone());

        collaborator.setStreet(request.getStreet());
        collaborator.setNumber(request.getNumber());
        collaborator.setComplement(request.getComplement());
        collaborator.setNeighborhood(request.getNeighborhood());
        collaborator.setCity(request.getCity());
        collaborator.setState(request.getState());
        collaborator.setZipCode(request.getZipCode());
        collaborator.setIbgeCityCode(request.getIbgeCityCode());

        collaborator.setRg(request.getRg());
        collaborator.setBirthDate(request.getBirthDate());
        collaborator.setAdmissionDate(request.getAdmissionDate());
        collaborator.setResignationDate(request.getResignationDate());
        collaborator.setJobTitle(request.getJobTitle());
        collaborator.setPisPasep(request.getPisPasep());

        CollaboratorEntity updated = collaboratorRepository.save(collaborator);
        CollaboratorResponse response = toResponse(updated);

        log.info("update() = END - id={}, name={}, companyId={}", response.getId(), response.getName(), companyId);
        return response;
    }

    private CollaboratorEntity getCollaborator(Long id, Long companyId) {
        return collaboratorRepository.findByIdAndCompanyIdAndStatusNot(id, companyId, CollaboratorStatus.DELETED.name())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Colaborador não encontrado com ID: " + id));
    }

    @Transactional
    public void delete(Long id, Long companyId) {
        log.info("delete() - START - id={}, companyId={}", id, companyId);

        CollaboratorEntity collaborator = getCollaborator(id, companyId);

        collaborator.setStatus(CollaboratorStatus.DELETED.name());
        collaboratorRepository.save(collaborator);

        log.info("delete() = END - id={}, status={}", id, collaborator.getStatus());
    }

    public Page<CollaboratorSummaryResponse> listPaginated(String search, String status, Long companyId, Pageable pageable) {
        log.info("listPaginated() - START - companyId={}, search={}, status={}, pageable={}", companyId, search, status, pageable);

        Page<CollaboratorSummaryResponse> page = collaboratorRepository.searchByCompanyIdAndTerm(companyId, search, status, pageable)
                .map(CollaboratorMapper::toSummaryResponse);

        log.info("listPaginated() = END - companyId={}, totalElements={}, totalPages={}", companyId, page.getTotalElements(), page.getTotalPages());
        return page;
    }

    @Transactional(readOnly = true)
    public CollaboratorResponse findById(Long id, Long companyId) {
        log.info("findById() - START - id={}, companyId={}", id, companyId);

        CollaboratorEntity collaborator = getCollaborator(id, companyId);

        CollaboratorResponse response = toResponse(collaborator);

        log.info("findById() = END - id={}, collaborator: {}", id, response);
        return response;
    }

    public CollaboratorResponse toResponse(CollaboratorEntity entity) {
        return CollaboratorMapper.toResponse(entity);
    }


    private void validateUser(Long userId, Long companyId) {
        log.info("validateUser() - START - userId={}, companyId={}", userId, companyId);
        userService.validateUserActive(userId, companyId);
        log.info("validateUser() = END - userId={}", userId);
    }
}

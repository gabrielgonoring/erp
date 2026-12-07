package company.aura.erp.service;

import company.aura.erp.dto.catalog.CatalogItemResponse;
import company.aura.erp.dto.collaborator.CollaboratorResponse;
import company.aura.erp.dto.commission.*;
import company.aura.erp.dto.payable.PayableRequest;
import company.aura.erp.dto.payable.PayableResponse;
import company.aura.erp.entity.*;
import company.aura.erp.enums.*;
import company.aura.erp.event.PayablePaidEvent;
import company.aura.erp.mapper.CommissionEntryMapper;
import company.aura.erp.mapper.CommissionStatementMapper;
import company.aura.erp.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommissionService {

    private final CommissionRuleRepository commissionRuleRepository;
    private final CommissionStatementRepository commissionStatementRepository;
    private final CommissionEntryRepository commissionEntryRepository;
    private final CollaboratorService collaboratorService;
    private final CatalogItemService catalogItemService;
    private final CatalogCategoryService categoryService;
    private final PayableService payableService;

    private static final List<CommissionEntryStatus> CANCELED_STATUS = List.of(CommissionEntryStatus.CANCELED, CommissionEntryStatus.DELETED);

    @Transactional
    public List<CommissionEntryResponse> generateEntriesForOrder(OrderEntity order, List<OrderItemEntity> items) {
        if (order == null || order.getStatus() != OrderStatus.COMPLETED || items == null || items.isEmpty()) {
            return Collections.emptyList();
        }

        List<CommissionSourceItem> sourceItems = items.stream()
                .filter(item -> item.getProfessionalId() != null)
                .map(item -> buildCommissionSourceItem(order, item))
                .toList();

        return generateEntries(order.getCompanyId(), sourceItems);
    }

    private static CommissionSourceItem buildCommissionSourceItem(OrderEntity orderEntity, OrderItemEntity item) {
        return new CommissionSourceItem(
                item.getId(),
                orderEntity.getCompanyId(),
                item.getProfessionalId(),
                item.getCatalogItemId(),
                item.getDescription(),
                item.getTotalPrice(),
                CommissionSourceType.ORDER_ITEM,
                orderEntity.getId(),
                orderEntity.getCompletedAt() != null ? orderEntity.getCompletedAt() : LocalDateTime.now()
        );
    }

    private List<CommissionEntryResponse> generateEntries(Long companyId, List<CommissionSourceItem> sourceItems) {
        if (sourceItems.isEmpty()) {
            return Collections.emptyList();
        }

        List<CommissionRuleEntity> activeRules = commissionRuleRepository.findByCompanyIdAndStatus(companyId, CommissionRuleStatus.ACTIVE);

        List<CommissionEntryEntity> created = new ArrayList<>();

        for (CommissionSourceItem item : sourceItems) {
            if (commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(companyId, item.sourceType(), item.itemId())) {
                continue;
            }

            CommissionEntryEntity entry = buildEntry(item, activeRules);

            if (entry != null) {
                created.add(commissionEntryRepository.save(entry));
            }
        }
        return created.stream().map(CommissionEntryMapper::fromEntity).toList();
    }

    @Transactional(readOnly = true)
    public Page<CommissionEntryResponse> listEntries(
            String search,
            Long collaboratorId,
            Long statementId,
            List<CommissionEntryStatus> statuses,
            CommissionSourceType sourceType,
            LocalDate startDate,
            LocalDate endDate,
            Long companyId,
            Pageable pageable
    ) {
        log.info("listEntries() - START - companyId={}, collaboratorId={}, statementId={}, statuses={}", companyId, collaboratorId, statementId, statuses);

        boolean hasDateRange = (startDate != null && endDate != null);
        boolean hasStartDateOnly = (startDate != null && endDate == null);
        boolean hasEndDateOnly = (startDate == null && endDate != null);

        if (hasDateRange && startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data inicial não pode ser posterior à data final.");
        }

        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;
        String searchTerm = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        boolean hasStatuses = (statuses != null && !statuses.isEmpty());

        return commissionEntryRepository.searchEntries(
                companyId,
                searchTerm,
                collaboratorId,
                statementId,
                hasStatuses,
                statuses,
                sourceType,
                hasDateRange,
                hasStartDateOnly,
                hasEndDateOnly,
                startDateTime,
                endDateTime,
                pageable
        ).map(CommissionEntryMapper::fromEntity);
    }

    @Transactional(readOnly = true)
    public CommissionEntryResponse findEntryById(Long entryId, Long companyId) {
        CommissionEntryEntity entry = findEntryByIdOrThrow(entryId, companyId);
        return CommissionEntryMapper.fromEntity(entry);
    }

    @Transactional
    public CommissionEntryResponse createEntry(CommissionEntryCreateRequest request, Long companyId) {
        log.info("createEntry() - START - companyId={}, collaboratorId={}, sourceType={}",
                companyId, request.getCollaboratorId(), request.getSourceType());

        CollaboratorResponse collaborator = findCollaborator(request.getCollaboratorId(), companyId);

        CommissionSourceType effectiveSourceType = request.getSourceType() != null
                ? request.getSourceType()
                : CommissionSourceType.MANUAL;

        validateSourceFields(effectiveSourceType, request.getSourceDocumentId(), request.getSourceItemId());

        if (request.getSourceItemId() != null
                && commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(companyId, effectiveSourceType, request.getSourceItemId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe lançamento de comissão cadastrado para a origem informada.");
        }

        Long resolvedCategoryId = resolveCategoryId(request.getCategoryId(), request.getCatalogItemId(), companyId);

        CommissionRuleEntity rule = findRuleIfPresent(request.getRuleId(), companyId);

        CommissionRuleSource resolvedRuleSource = request.getRuleSource() != null
                ? request.getRuleSource()
                : (rule != null ? resolveRuleSource(rule) : CommissionRuleSource.MANUAL);

        BigDecimal baseAmount = request.getBaseAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal appliedPercentage = request.getAppliedPercentage().setScale(2, RoundingMode.HALF_UP);
        BigDecimal commissionAmount = calculateCommissionAmount(baseAmount, appliedPercentage, request.getCommissionAmount());

        CommissionEntryEntity entry = CommissionEntryEntity.builder()
                .companyId(companyId)
                .collaboratorId(collaborator.getId())
                .collaboratorName(collaborator.getName())
                .sourceType(effectiveSourceType)
                .sourceDocumentId(request.getSourceDocumentId())
                .sourceItemId(request.getSourceItemId())
                .catalogItemId(request.getCatalogItemId())
                .categoryId(resolvedCategoryId)
                .itemDescription(request.getItemDescription().trim())
                .baseAmount(baseAmount)
                .appliedPercentage(appliedPercentage)
                .commissionAmount(commissionAmount)
                .ruleId(request.getRuleId())
                .ruleSource(resolvedRuleSource)
                .status(CommissionEntryStatus.PENDING)
                .occurredAt(request.getOccurredAt())
                .build();

        CommissionEntryEntity saved = commissionEntryRepository.save(entry);
        CommissionEntryResponse response = CommissionEntryMapper.fromEntity(saved);

        log.info("createEntry() - END - entryId={}, companyId={}, commissionAmount={}",
                response.getId(), companyId, response.getCommissionAmount());
        return response;
    }

    @Transactional
    public CommissionEntryResponse updateEntry(Long entryId, CommissionEntryUpdateRequest request, Long companyId) {
        log.info("updateEntry() - START - entryId={}, companyId={}", entryId, companyId);

        CommissionEntryEntity entry = findEntryByIdOrThrow(entryId, companyId);

        validateEntryEditable(entry);

        CollaboratorResponse collaborator = findCollaborator(request.getCollaboratorId(), companyId);

        CommissionSourceType effectiveSourceType = request.getSourceType() != null ? request.getSourceType() : entry.getSourceType();
        Long effectiveSourceDocumentId = request.getSourceDocumentId() != null ? request.getSourceDocumentId() : entry.getSourceDocumentId();
        Long effectiveSourceItemId = request.getSourceItemId() != null ? request.getSourceItemId() : entry.getSourceItemId();

        validateSourceFields(effectiveSourceType, effectiveSourceDocumentId, effectiveSourceItemId);

        if (effectiveSourceItemId != null
                && commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemIdAndIdNot(companyId, effectiveSourceType, effectiveSourceItemId, entryId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe lançamento de comissão cadastrado para a origem informada.");
        }

        Long resolvedCategoryId = resolveCategoryId(request.getCategoryId(), request.getCatalogItemId(), companyId);

        findRuleIfPresent(request.getRuleId(), companyId);

        CommissionRuleSource resolvedRuleSource = request.getRuleSource() != null
                ? request.getRuleSource()
                : (request.getRuleId() == null ? CommissionRuleSource.MANUAL : entry.getRuleSource());

        BigDecimal baseAmount = request.getBaseAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal appliedPercentage = request.getAppliedPercentage().setScale(2, RoundingMode.HALF_UP);
        BigDecimal commissionAmount = calculateCommissionAmount(baseAmount, appliedPercentage, request.getCommissionAmount());

        entry.setCollaboratorId(collaborator.getId());
        entry.setCollaboratorName(collaborator.getName());
        entry.setSourceType(effectiveSourceType);
        entry.setSourceDocumentId(effectiveSourceDocumentId);
        entry.setSourceItemId(effectiveSourceItemId);
        entry.setCatalogItemId(request.getCatalogItemId());
        entry.setCategoryId(resolvedCategoryId);
        entry.setItemDescription(request.getItemDescription().trim());
        entry.setBaseAmount(baseAmount);
        entry.setAppliedPercentage(appliedPercentage);
        entry.setCommissionAmount(commissionAmount);
        entry.setRuleId(request.getRuleId());
        entry.setRuleSource(resolvedRuleSource);
        entry.setOccurredAt(request.getOccurredAt());

        CommissionEntryEntity saved = commissionEntryRepository.save(entry);
        CommissionEntryResponse response = CommissionEntryMapper.fromEntity(saved);

        log.info("updateEntry() - END - entryId={}, companyId={}, commissionAmount={}", entryId, companyId, response.getCommissionAmount());
        return response;
    }

    private CollaboratorResponse findCollaborator(Long collaboratorId, Long companyId) {
        return collaboratorService.findById(collaboratorId, companyId);
    }

    private CommissionEntryEntity findEntryByIdOrThrow(Long entryId, Long companyId) {
        return commissionEntryRepository.findByIdAndCompanyId(entryId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lançamento de comissão não encontrado com ID: " + entryId));
    }

    private void validateSourceFields(CommissionSourceType sourceType, Long sourceDocumentId, Long sourceItemId) {
        if (sourceType != CommissionSourceType.MANUAL && (sourceDocumentId == null || sourceItemId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Para a origem informada, os IDs do documento e do item de origem são obrigatórios.");
        }
    }

    private CommissionRuleEntity findRuleIfPresent(Long ruleId, Long companyId) {
        if (ruleId == null) {
            return null;
        }
        return commissionRuleRepository
                .findByIdAndCompanyIdAndStatusNot(ruleId, companyId, CommissionRuleStatus.DELETED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Regra de comissão não encontrada com ID: " + ruleId));
    }

    private CommissionRuleSource resolveRuleSource(CommissionRuleEntity rule) {
        if (rule.getCollaboratorId() != null && rule.getCatalogItemId() != null) {
            return CommissionRuleSource.COLLABORATOR_ITEM;
        }
        if (rule.getCollaboratorId() != null && rule.getCategoryId() != null) {
            return CommissionRuleSource.COLLABORATOR_CATEGORY;
        }
        if (rule.getCollaboratorId() != null) {
            return CommissionRuleSource.COLLABORATOR_DEFAULT;
        }
        if (rule.getCatalogItemId() != null) {
            return CommissionRuleSource.ITEM;
        }
        if (rule.getCategoryId() != null) {
            return CommissionRuleSource.CATEGORY;
        }
        return CommissionRuleSource.COMPANY_DEFAULT;
    }

    private BigDecimal calculateCommissionAmount(BigDecimal baseAmount, BigDecimal appliedPercentage, BigDecimal providedAmount) {
        return providedAmount != null
                ? providedAmount.setScale(2, RoundingMode.HALF_UP)
                : baseAmount.multiply(appliedPercentage).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private Long resolveCategoryId(Long categoryId, Long catalogItemId, Long companyId) {
        Long resolvedCategoryId = categoryId;

        if (resolvedCategoryId != null) {
            categoryService.findById(resolvedCategoryId, companyId);
        }

        if (catalogItemId != null) {

            CatalogItemResponse catalogItem = getCatalogItem(catalogItemId, companyId);

            if (resolvedCategoryId == null) {
                resolvedCategoryId = catalogItem.getCategoryId();
            }
        }

        return resolvedCategoryId;
    }

    @Transactional
    public void cancelEntry(Long entryId, Long companyId) {
        log.info("cancelEntry() - START - entryId={}, companyId={}", entryId, companyId);

        CommissionEntryEntity entry = findEntryByIdOrThrow(entryId, companyId);

        if (entry.getStatus() != CommissionEntryStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Somente lançamentos de comissão com status PENDING podem ser cancelados.");
        }

        entry.setStatus(CommissionEntryStatus.CANCELED);
        commissionEntryRepository.save(entry);
        log.info("cancelEntry() - END - entryId={}, companyId={}", entryId, companyId);
    }

    @Transactional(readOnly = true)
    public boolean hasNonPendingEntriesForOrder(Long orderId, Long companyId) {
        return commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceDocumentIdAndStatusNot(
                companyId,
                CommissionSourceType.ORDER_ITEM,
                orderId,
                CommissionEntryStatus.PENDING
        );
    }

    @Transactional
    public void deleteEntriesForOrder(Long orderId, Long companyId) {
        log.info("deleteEntriesForOrder() - START - orderId={}, companyId={}", orderId, companyId);

        List<CommissionEntryEntity> entries = commissionEntryRepository
                .findByCompanyIdAndSourceTypeAndSourceDocumentId(companyId, CommissionSourceType.ORDER_ITEM, orderId);

        List<CommissionEntryEntity> activeEntries = entries.stream()
                .filter(entry -> !CANCELED_STATUS.contains(entry.getStatus()))
                .toList();

        boolean hasNonPendingCommission = activeEntries.stream()
                .anyMatch(entry -> entry.getStatus() != CommissionEntryStatus.PENDING || entry.getStatementId() != null);

        if (hasNonPendingCommission) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não é possível excluir o pedido pois existem lançamentos de comissão que não estão pendentes.");
        }

        if (!activeEntries.isEmpty()) {
            activeEntries.forEach(entry -> entry.setStatus(CommissionEntryStatus.DELETED));
            commissionEntryRepository.saveAll(activeEntries);
        }

        log.info("deleteEntriesForOrder() - END - orderId={}, companyId={}, canceledCount={}",
                orderId, companyId, activeEntries.size());
    }

    @Transactional
    public CommissionStatementResponse createStatement(CommissionStatementCreateRequest request, Long companyId) {
        log.info("createStatement() - START - companyId={}, collaboratorId={}, period={}..{}", companyId, request.getCollaboratorId(), request.getPeriodStart(), request.getPeriodEnd());

        if (request.getPeriodStart().isAfter(request.getPeriodEnd())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data inicial do período não pode ser posterior à data final.");
        }

        CollaboratorResponse collaborator = findCollaborator(request.getCollaboratorId(), companyId);

        List<CommissionEntryEntity> selectedEntries = resolveEntriesToStatementCommission(request, companyId, collaborator);

        if (selectedEntries.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não há lançamentos de comissão pendentes para o colaborador e período informados.");
        }

        BigDecimal totalSales = selectedEntries.stream()
                .map(CommissionEntryEntity::getBaseAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalCommission = selectedEntries.stream()
                .map(CommissionEntryEntity::getCommissionAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        CommissionStatementEntity statement = CommissionStatementEntity.builder()
                .companyId(companyId)
                .collaboratorId(collaborator.getId())
                .collaboratorName(collaborator.getName())
                .periodStart(request.getPeriodStart())
                .periodEnd(request.getPeriodEnd())
                .dueDate(request.getDueDate())
                .totalSalesAmount(totalSales)
                .totalCommissionAmount(totalCommission)
                .status(CommissionStatementStatus.OPEN)
                .notes(request.getNotes())
                .build();

        CommissionStatementEntity savedStatement = commissionStatementRepository.save(statement);

        for (CommissionEntryEntity entry : selectedEntries) {
            entry.setStatementId(savedStatement.getId());
            entry.setStatus(CommissionEntryStatus.IN_STATEMENT);
        }

        List<CommissionEntryEntity> updatedEntries = commissionEntryRepository.saveAll(selectedEntries);

        CommissionStatementResponse response = CommissionStatementMapper.fromEntity(savedStatement, updatedEntries);
        log.info("createStatement() - END - statementId={}, totalCommission={}, entriesCount={}", response.getId(), totalCommission, updatedEntries.size());
        return response;
    }

    private List<CommissionEntryEntity> resolveEntriesToStatementCommission(CommissionStatementCreateRequest request, Long companyId, CollaboratorResponse collaborator) {

        if (request.getEntryIds() == null || request.getEntryIds().isEmpty()) {

            return commissionEntryRepository.findByCompanyIdAndCollaboratorIdAndStatusAndStatementIdIsNullAndOccurredAtBetweenOrderByOccurredAtAscIdAsc(
                    companyId,
                    collaborator.getId(),
                    CommissionEntryStatus.PENDING,
                    request.getPeriodStart().atStartOfDay(),
                    request.getPeriodEnd().atTime(LocalTime.MAX)
            );

        }

        var selectedEntries = commissionEntryRepository.findAllByIdInAndCompanyId(request.getEntryIds(), companyId);

        if (selectedEntries.size() != request.getEntryIds().size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Um ou mais lançamentos informados não foram encontrados.");
        }

        for (CommissionEntryEntity entry : selectedEntries) {
            if (!Objects.equals(entry.getCollaboratorId(), collaborator.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O lançamento " + entry.getId() + " não pertence ao colaborador informado.");
            }
            if (entry.getStatus() != CommissionEntryStatus.PENDING || entry.getStatementId() != null) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "O lançamento " + entry.getId() + " não está disponível (PENDING) para fechamento.");
            }
        }

        return selectedEntries;

    }

    @Transactional(readOnly = true)
    public Page<CommissionStatementSummaryResponse> listStatements(
            String search,
            Long collaboratorId,
            List<CommissionStatementStatus> statuses,
            LocalDate startDate,
            LocalDate endDate,
            Long companyId,
            Pageable pageable
    ) {
        log.info("listStatements() - START - companyId={}, collaboratorId={}, statuses={}", companyId, collaboratorId, statuses);

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data inicial não pode ser posterior à data final.");
        }

        String searchTerm = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        boolean hasStatuses = (statuses != null && !statuses.isEmpty());

        return commissionStatementRepository.searchStatements(
                companyId,
                searchTerm,
                collaboratorId,
                hasStatuses,
                statuses,
                startDate,
                endDate,
                pageable
        );
    }

    @Transactional(readOnly = true)
    public CommissionStatementResponse findStatementById(Long statementId, Long companyId) {
        CommissionStatementEntity statement = findStatement(statementId, companyId);
        List<CommissionEntryEntity> entries = getEntriesByStatement(companyId, statementId);
        return CommissionStatementMapper.fromEntity(statement, entries);
    }

    @Transactional
    public CommissionStatementResponse approveStatement(Long statementId, Long companyId) {
        log.info("approveStatement() - START - statementId={}, companyId={}", statementId, companyId);

        CommissionStatementEntity statement = findStatement(statementId, companyId);

        validateStatementToApprove(statement);

        PayableRequest payable = buildPayableToStatement(statement);

        PayableResponse savedPayable = payableService.createPayable(companyId, payable);

        statement.setPayableId(savedPayable.getId());
        statement.setStatus(CommissionStatementStatus.APPROVED);

        commissionStatementRepository.save(statement);

        List<CommissionEntryEntity> entries = getEntriesByStatement(companyId,statementId)
                .stream()
                .peek(entry -> entry.setStatus(CommissionEntryStatus.APPROVED))
                .toList();

        List<CommissionEntryEntity> updatedEntries = commissionEntryRepository.saveAll(entries);

        CommissionStatementResponse response = CommissionStatementMapper.fromEntity(statement, updatedEntries);
        log.info("approveStatement() - END - statementId={}, payableId={}", statementId, savedPayable.getId());
        return response;
    }

    private PayableRequest buildPayableToStatement(CommissionStatementEntity statement) {
        return PayableRequest.builder()
                .collaboratorId(statement.getCollaboratorId())
                .originType(PayableOriginType.COMMISSION_STATEMENT)
                .originId(statement.getId())
                .description(String.format("Comissão %s (%s a %s)", statement.getCollaboratorName(), statement.getPeriodStart(), statement.getPeriodEnd()))
                .installmentNumber(1)
                .dueDate(statement.getDueDate())
                .amount(statement.getTotalCommissionAmount())
                .notes(statement.getNotes())
                .build();
    }

    private void validateStatementToApprove(CommissionStatementEntity statement) {
        if (statement.getStatus() != CommissionStatementStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Somente fechamentos de comissão com status OPEN podem ser aprovados.");
        }

        if (statement.getTotalCommissionAmount() == null || statement.getTotalCommissionAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não é possível aprovar um fechamento com valor de comissão zerado.");
        }
    }

    @EventListener
    @Transactional
    public void syncCommissionStatementAsPaid(PayablePaidEvent event) {
        if (event == null || event.originType() != PayableOriginType.COMMISSION_STATEMENT) {
            return;
        }

        log.info("syncCommissionStatementAsPaid() - [START] - companyId: {}, payableId: {}", event.companyId(), event.payableId());

        CommissionStatementEntity statement = commissionStatementRepository.findByPayableIdAndCompanyId(event.payableId(), event.companyId())
                .orElse(null);

        if (statement == null) {
            return;
        }

        List<CommissionEntryEntity> entries = getEntriesByStatement(event.companyId(), statement.getId());

        statement.setStatus(CommissionStatementStatus.PAID);
        statement.setPaidAt(event.paidAt() != null ? event.paidAt() : LocalDateTime.now());
        commissionStatementRepository.save(statement);

        entries.forEach(entry -> entry.setStatus(CommissionEntryStatus.PAID));
        commissionEntryRepository.saveAll(entries);

        log.info("syncCommissionStatementAsPaid() - [END] - companyId: {}, payableId: {}", event.companyId(), event.payableId());
    }

    private List<CommissionEntryEntity> getEntriesByStatement(Long companyId, Long statementId) {
        return commissionEntryRepository
                .findByStatementIdAndCompanyIdOrderByOccurredAtDescIdDesc(statementId, companyId);
    }

    @Transactional
    public void cancelStatement(Long statementId, Long companyId) {
        log.info("cancelStatement() - START - statementId={}, companyId={}", statementId, companyId);

        CommissionStatementEntity statement = findStatement(statementId, companyId);

        validateStatementForCancel(statement);

        if (statement.getPayableId() != null) {
            payableService.cancelPayable(companyId, statement.getPayableId());
        }

        revertEntriesToPending(statementId, companyId);

        statement.setStatus(CommissionStatementStatus.CANCELED);
        commissionStatementRepository.save(statement);

        log.info("cancelStatement() - END - statementId={}, companyId={}", statementId, companyId);
    }

    private void validateStatementForCancel(CommissionStatementEntity statement) {
        if (statement.getStatus() == CommissionStatementStatus.PAID) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não é possível cancelar um fechamento de comissão já pago.");
        }
        if (statement.getStatus() == CommissionStatementStatus.CANCELED) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "O fechamento de comissão já está cancelado.");
        }
    }

    private void revertEntriesToPending(Long statementId, Long companyId) {

        List<CommissionEntryEntity> entries = getEntriesByStatement(companyId, statementId);

        for (CommissionEntryEntity entry : entries) {
            entry.setStatementId(null);
            entry.setStatus(CommissionEntryStatus.PENDING);
        }

        commissionEntryRepository.saveAll(entries);
    }

    private CommissionStatementEntity findStatement(Long statementId, Long companyId) {
        return commissionStatementRepository.findByIdAndCompanyId(statementId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fechamento de comissão não encontrado com ID: " + statementId));
    }

    private CommissionEntryEntity buildEntry(CommissionSourceItem item, List<CommissionRuleEntity> activeRules) {
        CollaboratorResponse collaborator = findCollaborator(item.collaboratorId(), item.companyId());

        Long categoryId = getCategoryId(item);

        LocalDateTime occurredAt = item.occurredAt() != null ? item.occurredAt() : LocalDateTime.now();
        ResolvedCommissionRule commissionRule = resolveRule(item, categoryId, occurredAt.toLocalDate(), activeRules);

        if (commissionRule == null) {
            return null;
        }

        BigDecimal safeBase = item.totalPrice() != null ? item.totalPrice().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal percentage = commissionRule.percentage() != null ? commissionRule.percentage() : BigDecimal.ZERO;
        BigDecimal commissionAmount = safeBase.multiply(percentage).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        return CommissionEntryEntity.builder()
                .companyId(item.companyId())
                .collaboratorId(collaborator.getId())
                .collaboratorName(collaborator.getName())
                .sourceType(item.sourceType())
                .sourceDocumentId(item.sourceDocumentId())
                .sourceItemId(item.itemId())
                .catalogItemId(item.catalogItemId())
                .categoryId(categoryId)
                .itemDescription(item.description())
                .baseAmount(safeBase)
                .appliedPercentage(percentage)
                .commissionAmount(commissionAmount)
                .ruleId(commissionRule.ruleId())
                .ruleSource(commissionRule.source())
                .status(CommissionEntryStatus.PENDING)
                .occurredAt(occurredAt)
                .build();
    }

    private Long getCategoryId(CommissionSourceItem item) {
        
        if (item.catalogItemId() == null) {
            return null;
        }
        
        var catalogItem = getCatalogItem(item.catalogItemId(), item.companyId());
        return catalogItem.getCategoryId();
    }

    private CatalogItemResponse getCatalogItem(Long itemId, Long companyId) {
        return catalogItemService.findById(itemId, companyId);
    }

    private ResolvedCommissionRule resolveRule(
            CommissionSourceItem item,
            Long categoryId,
            LocalDate occurredDate,
            List<CommissionRuleEntity> activeRules
    ) {
        List<CommissionRuleEntity> validRulesInOccurredDate = activeRules.stream()
                .filter(r -> isWithinValidity(r, occurredDate))
                .sorted(Comparator.comparing(CommissionRuleEntity::getId, Comparator.reverseOrder()))
                .toList();

        // 1. Collaborator + Item
        if (item.catalogItemId() != null) {
            Optional<CommissionRuleEntity> match = validRulesInOccurredDate.stream()
                    .filter(r -> Objects.equals(r.getCollaboratorId(), item.collaboratorId())
                            && Objects.equals(r.getCatalogItemId(), item.catalogItemId()))
                    .findFirst();
            if (match.isPresent()) {
                return new ResolvedCommissionRule(match.get().getId(), match.get().getCommissionPercentage(), CommissionRuleSource.COLLABORATOR_ITEM);
            }
        }

        // 2. Collaborator + Category
        if (categoryId != null) {
            Optional<CommissionRuleEntity> match = validRulesInOccurredDate.stream()
                    .filter(r -> Objects.equals(r.getCollaboratorId(), item.collaboratorId())
                            && Objects.equals(r.getCategoryId(), categoryId))
                    .findFirst();
            if (match.isPresent()) {
                return new ResolvedCommissionRule(match.get().getId(), match.get().getCommissionPercentage(), CommissionRuleSource.COLLABORATOR_CATEGORY);
            }
        }

        // 3. Collaborator general rule
        Optional<CommissionRuleEntity> collabDefault = validRulesInOccurredDate.stream()
                .filter(r -> Objects.equals(r.getCollaboratorId(), item.collaboratorId())
                        && r.getCatalogItemId() == null && r.getCategoryId() == null)
                .findFirst();

        if (collabDefault.isPresent()) {
            return new ResolvedCommissionRule(collabDefault.get().getId(), collabDefault.get().getCommissionPercentage(), CommissionRuleSource.COLLABORATOR_DEFAULT);
        }

        // 4. Global + Item
        if (item.catalogItemId() != null) {
            Optional<CommissionRuleEntity> match = validRulesInOccurredDate.stream()
                    .filter(r -> r.getCollaboratorId() == null && Objects.equals(r.getCatalogItemId(), item.catalogItemId()))
                    .findFirst();
            if (match.isPresent()) {
                return new ResolvedCommissionRule(match.get().getId(), match.get().getCommissionPercentage(), CommissionRuleSource.ITEM);
            }
        }

        // 5. Global + Category
        if (categoryId != null) {
            Optional<CommissionRuleEntity> match = validRulesInOccurredDate.stream()
                    .filter(r -> r.getCollaboratorId() == null && Objects.equals(r.getCategoryId(), categoryId))
                    .findFirst();
            if (match.isPresent()) {
                return new ResolvedCommissionRule(match.get().getId(), match.get().getCommissionPercentage(), CommissionRuleSource.CATEGORY);
            }
        }

        // 6. Company default rule
        Optional<CommissionRuleEntity> companyDefault = validRulesInOccurredDate.stream()
                .filter(r -> r.getCollaboratorId() == null && r.getCatalogItemId() == null && r.getCategoryId() == null)
                .findFirst();
        if (companyDefault.isPresent()) {
            return new ResolvedCommissionRule(companyDefault.get().getId(), companyDefault.get().getCommissionPercentage(), CommissionRuleSource.COMPANY_DEFAULT);
        }

        return null;
    }

    private boolean isWithinValidity(CommissionRuleEntity rule, LocalDate date) {
        if (rule.getValidFrom() != null && date.isBefore(rule.getValidFrom())) {
            return false;
        }
        if (rule.getValidUntil() != null && date.isAfter(rule.getValidUntil())) {
            return false;
        }
        return true;
    }

    private record CommissionSourceItem(
            Long itemId,
            Long companyId,
            Long collaboratorId,
            Long catalogItemId,
            String description,
            BigDecimal totalPrice,
            CommissionSourceType sourceType,
            Long sourceDocumentId,
            LocalDateTime occurredAt
    ) {
    }

    private record ResolvedCommissionRule(Long ruleId, BigDecimal percentage, CommissionRuleSource source) {
    }

    private void validateEntryEditable(CommissionEntryEntity entry) {
        if (entry.getStatus() != CommissionEntryStatus.PENDING || entry.getStatementId() != null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Somente lançamentos de comissão com status PENDING podem ser editados.");
        }
    }
}

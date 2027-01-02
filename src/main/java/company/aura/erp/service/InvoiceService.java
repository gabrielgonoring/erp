package company.aura.erp.service;

import company.aura.erp.dto.company.CompanyResponse;
import company.aura.erp.dto.invoice.InvoiceResponse;
import company.aura.erp.dto.invoice.ResolvedInvoicePartner;
import company.aura.erp.dto.partner.PartnerCreateRequest;
import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.InvoiceStatus;
import company.aura.erp.mapper.InvoiceMapper;
import company.aura.erp.mapper.PartnerMapper;
import company.aura.erp.modules.bucket.service.CloudflareR2Service;
import company.aura.erp.modules.invoice.domain.InvoiceIdentificationData;
import company.aura.erp.modules.invoice.domain.InvoicePartnerData;
import company.aura.erp.modules.invoice.domain.InvoiceTotalsData;
import company.aura.erp.modules.invoice.domain.ParsedInvoiceXml;
import company.aura.erp.modules.invoice.service.InvoiceXmlReaderService;
import company.aura.erp.repository.InvoiceRepository;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.specification.InvoiceSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static company.aura.erp.mapper.InvoiceMapper.buildInvoiceEntity;
import static company.aura.erp.util.InvoiceUtil.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final PartnerService partnerService;
    private final CompanyService companyService;
    private final CloudflareR2Service r2Service;
    private final InvoiceXmlReaderService invoiceXmlReaderService;

    @Transactional
    public InvoiceResponse createExternalInvoice(MultipartFile xmlFile, MultipartFile pdfFile, UserPrincipal currentUser) {
        log.info("createExternalInvoice() - START - companyId={}", currentUser.getCompanyId());

        validateExternalInvoiceInputs(xmlFile, pdfFile, currentUser);

        ParsedInvoiceXml parsedXml = parseInvoiceXml(xmlFile);
        String accessKey = extractAccessKey(parsedXml);

        validateUniqueAccessKey(accessKey, currentUser);

        ResolvedInvoicePartner invoicePartner = resolveInvoicePartner(parsedXml, currentUser);

        Long partnerId = resolveOrCreatePartnerId(invoicePartner, currentUser);

        UploadedInvoice uploadedInvoice = uploadInvoiceOnBucket(accessKey, xmlFile, pdfFile, currentUser);

        InvoiceEntity saved = saveInvoiceInDatabase(partnerId, invoicePartner, parsedXml, uploadedInvoice, currentUser);

        InvoiceResponse response = InvoiceMapper.fromEntity(saved);

        log.info("createExternalInvoice() - END - invoiceId={}, partnerId={}, accessKey={}, totalAmount={}", response.getId(), response.getPartnerId(), response.getAccessKey(), response.getTotalAmount());
        return response;
    }


    @Transactional(readOnly = true)
    public LoadedInvoiceXml loadAndParseXml(Long invoiceId, Long companyId) {
        log.info("loadAndParseXml() - START - invoiceId={}, companyId={}", invoiceId, companyId);

        InvoiceEntity invoice = getInvoice(invoiceId, companyId);
        String xmlUrl = invoice.getXmlUrl();
        if (StringUtils.isBlank(xmlUrl)) {
            log.warn("loadAndParseXml() - WARN - XML URL absent for invoiceId={}, companyId={}", invoiceId, companyId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo XML não encontrado para esta nota fiscal.");
        }

        String xmlKey = r2Service.extractKeyFromUrl(xmlUrl);
        byte[] xmlBytes = r2Service.download(xmlKey);
        ParsedInvoiceXml parsedXml = invoiceXmlReaderService.read(xmlBytes);

        log.info("loadAndParseXml() - END - invoiceId={}, companyId={}, itemsCount={}",
                invoiceId, companyId, parsedXml.getItems() != null ? parsedXml.getItems().size() : 0);
        return new LoadedInvoiceXml(invoice, parsedXml);
    }

    @Transactional(readOnly = true)
    public String getPdfUrl(Long invoiceId, UserPrincipal currentUser) {
        log.info("getPdfUrl() - START - invoiceId={}, companyId={}", invoiceId, currentUser.getCompanyId());

        InvoiceEntity invoice = getInvoice(invoiceId, currentUser.getCompanyId());

        String pdfUrl = invoice.getPdfUrl();
        if (pdfUrl == null || pdfUrl.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo PDF não encontrado para esta nota fiscal.");
        }

        String temporaryUrl = r2Service.generateTemporaryUrl(pdfUrl, Duration.ofMinutes(5));
        log.info("getPdfUrl() - END - invoiceId={}, temporaryUrl={}", invoiceId, temporaryUrl);
        return temporaryUrl;
    }

    @Transactional(readOnly = true)
    public String getXmlUrl(Long invoiceId, UserPrincipal currentUser) {
        log.info("getXmlUrl() - START - invoiceId={}, companyId={}", invoiceId, currentUser.getCompanyId());

        InvoiceEntity invoice = getInvoice(invoiceId, currentUser.getCompanyId());

        String xmlUrl = invoice.getXmlUrl();
        if (xmlUrl == null || xmlUrl.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo XML não encontrado para esta nota fiscal.");
        }

        String temporaryUrl = r2Service.generateTemporaryUrl(xmlUrl, Duration.ofMinutes(5));
        log.info("getXmlUrl() - END - invoiceId={}, temporaryUrl={}", invoiceId, temporaryUrl);
        return temporaryUrl;
    }

    @Transactional(readOnly = true)
    public InvoiceResponse findById(Long id, Long companyId) {
        log.info("findById() - START - id={}, companyId={}", id, companyId);

        InvoiceEntity invoice = getInvoice(id, companyId);

        InvoiceResponse response = InvoiceMapper.fromEntity(invoice);

        log.info("findById() - END - id={}, companyId={}", id, companyId);
        return response;
    }

    private InvoiceEntity getInvoice(Long id, Long companyId) {
        return invoiceRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nota fiscal não encontrada com ID: " + id));
    }

    public Page<InvoiceResponse> list(
            Long companyId,
            List<Long> partnerIds,
            String externalReference,
            Integer operationType,
            DocumentType documentType,
            String status,
            Pageable pageable
    ) {
        log.info("list() - START - companyId={}, partnerIds={}, externalReference={}, operationType={}, documentType={}, status={}, pageable={}",
                companyId, partnerIds, externalReference, operationType, documentType, status, pageable);

        if (companyId == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esse usuário não possui empresa vinculada.");
        }

        Specification<InvoiceEntity> spec = InvoiceSpecification.filter(
                companyId, partnerIds, externalReference, operationType, documentType, status
        );

        Page<InvoiceResponse> responses = invoiceRepository.findAll(spec, pageable)
                .map(InvoiceMapper::fromEntity);

        log.info("list() - END - companyId={}, totalInvoices={}, totalPages={}", companyId, responses.getTotalElements(), responses.getTotalPages());
        return responses;
    }


    private void validateExternalInvoiceInputs(MultipartFile xmlFile, MultipartFile danfePdf, UserPrincipal currentUser) {
        log.info("validateExternalInvoiceInputs() - START - companyId={}", currentUser != null ? currentUser.getCompanyId() : null);

        if (xmlFile == null || xmlFile.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo XML da nota fiscal é obrigatório.");
        }
        if (danfePdf == null || danfePdf.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo PDF da DANFE é obrigatório.");
        }

        log.info("validateExternalInvoiceInputs() - END - companyId={}", currentUser != null ? currentUser.getCompanyId() : null);
    }

    private Long resolveOrCreatePartnerId(ResolvedInvoicePartner resolved, UserPrincipal currentUser) {
        Long companyId = currentUser.getCompanyId();

        InvoicePartnerData partnerData = resolved.partnerData();
        boolean isInbound = resolved.inbound();

        if (partnerData == null || !PartnerMapper.hasValidDocument(partnerData.getDocument())) {
            log.warn("resolveOrCreatePartnerId() - WARN - Partner in XML cannot be identified - companyId={}, isInbound={}", companyId, isInbound);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não foi possível identificar o parceiro no XML da nota fiscal (CPF/CNPJ ausente ou inválido).");
        }

        String normalizedDoc = PartnerMapper.normalizeDocument(partnerData.getDocument());
        Optional<PartnerResponse> existingPartner = partnerService.findByDocumentAndCompanyId(normalizedDoc, companyId);
        if (existingPartner.isPresent()) {
            PartnerResponse partner = existingPartner.get();
            ensurePartnerRoles(isInbound, partner, companyId, normalizedDoc);
            return partner.id();
        }

        if (StringUtils.isBlank(partnerData.getName())) {
            log.warn("resolveOrCreatePartnerId() - WARN - Partner name missing in XML - document={}, companyId={}", normalizedDoc, companyId);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não foi possível cadastrar o parceiro a partir do XML da nota fiscal (nome ausente).");
        }

        PartnerCreateRequest partnerRequest = isInbound
                ? PartnerMapper.toSupplierCreateRequest(partnerData)
                : PartnerMapper.toCustomerCreateRequest(partnerData);

        PartnerResponse createdPartner = partnerService.save(partnerRequest, companyId);

        log.info("resolveOrCreatePartnerId() - Partner created - partnerId={}, isCustomer={}, isSupplier={}, document={}, companyId={}", createdPartner.id(), createdPartner.isCustomer(), createdPartner.isSupplier(), createdPartner.document(), companyId);
        return createdPartner.id();
    }

    private void ensurePartnerRoles(boolean isInbound, PartnerResponse partner, Long companyId, String normalizedDoc) {
        boolean missingRole = isInbound ? !Boolean.TRUE.equals(partner.isSupplier()) : !Boolean.TRUE.equals(partner.isCustomer());
        if (missingRole) {
            partnerService.ensureRole(partner.id(), companyId, !isInbound, isInbound);
        }
        log.info("resolveOrCreatePartnerId() - Partner found - partnerId={}, document={}, companyId={}, roleUpdated={}", partner.id(), normalizedDoc, companyId, missingRole);
    }

    private ResolvedInvoicePartner resolveInvoicePartner(ParsedInvoiceXml parsedXml, UserPrincipal currentUser) {
        if (parsedXml == null) {
            return new ResolvedInvoicePartner(null, false);
        }

        Integer operationType = parsedXml.getIdentification() != null
                ? parsedXml.getIdentification().getOperationType()
                : null;
        boolean operationInbound = Integer.valueOf(0).equals(operationType);

        InvoicePartnerData emitter = parsedXml.getEmitter();
        InvoicePartnerData recipient = parsedXml.getRecipient();
        String ownCompanyCnpj = PartnerMapper.normalizeDocument(resolveOwnCompanyCnpj(currentUser));
        String emitterDoc = emitter != null ? PartnerMapper.normalizeDocument(emitter.getDocument()) : null;
        String recipientDoc = recipient != null ? PartnerMapper.normalizeDocument(recipient.getDocument()) : null;

        if (StringUtils.isNotBlank(ownCompanyCnpj)) {
            boolean emitterIsOwnCompany = emitter != null && ownCompanyCnpj.equals(emitterDoc);
            boolean recipientIsOwnCompany = recipient != null && ownCompanyCnpj.equals(recipientDoc);

            if (emitterIsOwnCompany && !recipientIsOwnCompany) {
                return new ResolvedInvoicePartner(recipient, false);
            }
            if (recipientIsOwnCompany && !emitterIsOwnCompany) {
                return new ResolvedInvoicePartner(emitter, true);
            }
            if (emitterIsOwnCompany) {
                InvoicePartnerData partnerData = operationInbound ? emitter : recipient;
                return new ResolvedInvoicePartner(partnerData, operationInbound);
            }
        }

        if (emitter == null && recipient == null) {
            return new ResolvedInvoicePartner(parsedXml.getPartner(), operationInbound);
        }

        InvoicePartnerData partnerData = operationInbound
                ? (emitter != null ? emitter : recipient)
                : (recipient != null ? recipient : emitter);
        return new ResolvedInvoicePartner(partnerData, operationInbound);
    }

    private String resolveOwnCompanyCnpj(UserPrincipal currentUser) {
        if (currentUser == null || currentUser.getCompanyId() == null) {
            return null;
        }
        try {
            CompanyResponse company = companyService.findById(currentUser);
            return company != null ? company.cnpj() : null;
        } catch (ResponseStatusException ex) {
            log.warn("resolveOwnCompanyCnpj() - WARN - Could not load company CNPJ for companyId={}, error={}",
                    currentUser.getCompanyId(), ex.getReason());
            return null;
        }
    }

    private ParsedInvoiceXml parseInvoiceXml(MultipartFile xmlFile) {
        log.info("parseInvoiceXml() - START - fileName={}", xmlFile.getOriginalFilename());
        ParsedInvoiceXml parsedXml = invoiceXmlReaderService.read(xmlFile);

        InvoiceIdentificationData id = parsedXml.getIdentification();
        InvoiceTotalsData totals = parsedXml.getTotals();

        log.info("parseInvoiceXml() - END - accessKey={}, documentType={}, invoiceNumber={}, totalAmount={}",
                id != null ? id.getAccessKey() : null,
                id != null ? id.getDocumentType() : null,
                id != null ? id.getInvoiceNumber() : null,
                totals != null ? totals.getTotalAmount() : null);
        return parsedXml;
    }

    private void validateUniqueAccessKey(String accessKey, UserPrincipal currentUser) {
        if (StringUtils.isBlank(accessKey)) {
            log.warn("validateUniqueAccessKey() - WARN - Access key absent in XML for companyId={}", currentUser.getCompanyId());
            return;
        }
        String trimmedKey = accessKey.trim();
        if (invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(currentUser.getCompanyId(), trimmedKey, List.of(InvoiceStatus.DELETED.toString()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe uma nota fiscal cadastrada com a chave de acesso: " + trimmedKey);
        }
    }

    private String extractAccessKey(ParsedInvoiceXml parsedXml) {
        if (parsedXml == null || parsedXml.getIdentification() == null) {
            return null;
        }
        String accessKey = parsedXml.getIdentification().getAccessKey();
        return StringUtils.isNotBlank(accessKey) ? accessKey.trim() : null;
    }

    private UploadedInvoice uploadInvoiceOnBucket(String accessKey, MultipartFile xmlFile, MultipartFile pdfFile, UserPrincipal currentUser) {
        log.info("uploadInvoiceOnBucket() - START - accessKey={}, companyId={}", accessKey, currentUser.getCompanyId());
        String baseFolder = buildCompanyFolderName(currentUser);
        String invoiceIdentifier = buildInvoiceIdentifier(accessKey);

        String xmlOriginalName = buildXmlOriginalFileName(xmlFile);
        String xmlKey = buildXmlBucketKey(baseFolder, invoiceIdentifier, xmlOriginalName);

        String pdfOriginalName = buildPdfOriginalName(pdfFile);
        String pdfKey = buildPdfBucketKey(baseFolder, invoiceIdentifier, pdfOriginalName);

        String xmlContentType = buildXmlContentType(xmlFile);
        String pdfContentType = buildPdfContentType(pdfFile);

        try {
            String xmlUrl = uploadFileInBucket(xmlFile, xmlKey, xmlContentType);
            String pdfUrl = uploadFileInBucket(pdfFile, pdfKey, pdfContentType);
            log.info("uploadInvoiceOnBucket() - END - xmlKey={}, pdfKey={}", xmlKey, pdfKey);
            return new UploadedInvoice(xmlUrl, pdfUrl);
        } catch (Exception e) {
            log.error("uploadInvoiceOnBucket() - ERROR - Error when upload invoice in bucket - error: {}", e.getMessage());
            deleteFileOnBucket(xmlKey);
            deleteFileOnBucket(pdfKey);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível fazer o upload do arquivo", e);
        }
    }

    @Transactional
    public void deleteInvoice(Long id, UserPrincipal userPrincipal) {
        log.info("deleteInvoice() - START - id={}, companyId={}", id, userPrincipal.getCompanyId());
        InvoiceEntity invoice = getInvoice(id, userPrincipal.getCompanyId());

        if (invoiceRepository.isLinkedToOrder(id)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não é permitido apagar uma nota fiscal que esteja vinculada a um pedido");
        }

        invoice.setStatus(InvoiceStatus.DELETED.name());

        r2Service.deleteByUrl(invoice.getXmlUrl());
        r2Service.deleteByUrl(invoice.getPdfUrl());

        invoiceRepository.save(invoice);
        log.info("deleteInvoice() - END - id={}, companyId={}", id, userPrincipal.getCompanyId());
    }




    public record LoadedInvoiceXml(InvoiceEntity invoice, ParsedInvoiceXml parsedXml) {
    }

    private record UploadedInvoice(String xmlUrl, String pdfUrl) {
    }


    private InvoiceEntity saveInvoiceInDatabase(
            Long partnerId,
            ResolvedInvoicePartner invoicePartner,
            ParsedInvoiceXml parsedXml,
            UploadedInvoice uploadedInvoice,
            UserPrincipal currentUser
    ) {
        log.info("saveInvoiceInDatabase() - START - partnerId={}, companyId={}", partnerId, currentUser.getCompanyId());
        InvoiceEntity entity = buildInvoiceEntity(currentUser, partnerId, invoicePartner, parsedXml, uploadedInvoice.xmlUrl(), uploadedInvoice.pdfUrl());
        InvoiceEntity saved = invoiceRepository.save(entity);
        log.info("saveInvoiceInDatabase() - END - invoiceId={}", saved.getId());
        return saved;
    }

    private String uploadFileInBucket(MultipartFile file, String fileKey, String contentType) throws IOException {
        r2Service.upload(fileKey, file.getInputStream(), file.getSize(), contentType);
        return r2Service.getFileUrl(fileKey);
    }

    private void deleteFileOnBucket(String key) {
        try {
            r2Service.delete(key);
        } catch (Exception ex) {
            log.warn("deleteFileOnBucket() - ERROR - Error when delete file in bucket - key: {}, error: {}", key, ex.getMessage());
        }
    }
}

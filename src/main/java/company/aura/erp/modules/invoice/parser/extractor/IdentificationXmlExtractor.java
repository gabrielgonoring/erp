package company.aura.erp.modules.invoice.parser.extractor;

import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.EnvironmentType;
import company.aura.erp.modules.invoice.domain.InvoiceIdentificationData;
import company.aura.erp.modules.invoice.parser.InvoiceXmlContext;
import company.aura.erp.modules.invoice.parser.InvoiceXmlSectionExtractor;
import company.aura.erp.modules.invoice.parser.XmlElementReader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Slf4j
@Component
public class IdentificationXmlExtractor implements InvoiceXmlSectionExtractor<InvoiceIdentificationData> {

    @Override
    public InvoiceIdentificationData extract(InvoiceXmlContext context) {
        log.info("extract() - START - Extracting invoice identification");
        if (context.isNfse()) {
            return extractNfse(context);
        }
        return extractNfe(context);
    }

    private InvoiceIdentificationData extractNfe(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNFe = context.getInfNFeElement();
        Element ide = reader.findChild(infNFe, "ide").orElse(null);

        String accessKey = resolveAccessKey(context, reader, infNFe);
        if (ide == null) {
            log.warn("extract() - WARN - Tag <ide> not found in <infNFe>");
            return InvoiceIdentificationData.builder()
                    .accessKey(accessKey)
                    .build();
        }

        String modelCode = reader.getText(ide, "mod");
        DocumentType documentType = resolveDocumentType(modelCode);
        EnvironmentType environment = resolveEnvironment(reader.getInteger(ide, "tpAmb"));
        LocalDateTime issuedAt = resolveIssuedAt(reader, ide);
        LocalDateTime exitOrEntryAt = reader.getLocalDateTime(ide, "dhSaiEnt");
        List<String> referencedKeys = extractReferencedAccessKeys(reader, ide);

        InvoiceIdentificationData data = InvoiceIdentificationData.builder()
                .accessKey(accessKey)
                .modelCode(modelCode)
                .documentType(documentType)
                .environment(environment)
                .invoiceNumber(reader.getInteger(ide, "nNF"))
                .series(reader.getInteger(ide, "serie"))
                .numericCode(reader.getText(ide, "cNF"))
                .operationType(reader.getInteger(ide, "tpNF"))
                .operationNature(reader.getText(ide, "natOp"))
                .destinationIndicator(reader.getInteger(ide, "idDest"))
                .purposeCode(reader.getInteger(ide, "finNFe"))
                .finalConsumerIndicator(reader.getInteger(ide, "indFinal"))
                .presenceIndicator(reader.getInteger(ide, "indPres"))
                .emissionType(reader.getInteger(ide, "tpEmis"))
                .printFormat(reader.getInteger(ide, "tpImp"))
                .issuingCityIbgeCode(reader.getText(ide, "cMunFG"))
                .issuedAt(issuedAt)
                .exitOrEntryAt(exitOrEntryAt)
                .referencedAccessKeys(referencedKeys)
                .build();

        log.info("extract() - END - accessKey={}, documentType={}, invoiceNumber={}, series={}",
                data.getAccessKey(), data.getDocumentType(), data.getInvoiceNumber(), data.getSeries());
        return data;
    }

    private InvoiceIdentificationData extractNfse(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element declaracao = context.getDeclaracaoElement();
        String accessKey = resolveNfseAccessKey(context, reader, infNfse, declaracao);

        if (context.isNacionalNfse()) {
            Integer tpAmb = reader.getInteger(infNfse, "ambGer");
            if (tpAmb == null && declaracao != null) {
                tpAmb = reader.getInteger(declaracao, "tpAmb");
            }
            EnvironmentType environment = tpAmb != null ? resolveEnvironment(tpAmb) : EnvironmentType.PRD;

            LocalDateTime issuedAt = reader.getLocalDateTime(infNfse, "dhProc");
            if (issuedAt == null && declaracao != null) {
                issuedAt = reader.getLocalDateTime(declaracao, "dhEmi");
                if (issuedAt == null) {
                    issuedAt = reader.getLocalDateTime(declaracao, "dCompet");
                }
            }

            InvoiceIdentificationData data = InvoiceIdentificationData.builder()
                    .accessKey(accessKey)
                    .modelCode("NFSE")
                    .documentType(DocumentType.NFSE)
                    .environment(environment)
                    .invoiceNumber(reader.getInteger(infNfse, "nNFSe"))
                    .series(declaracao != null ? reader.getInteger(declaracao, "serie") : null)
                    .operationType(1)
                    .operationNature(reader.getFirstText(infNfse, "xTribNac", "xTribMun"))
                    .emissionType(reader.getInteger(infNfse, "tpEmis"))
                    .issuingCityIbgeCode(reader.digitsOnly(reader.getText(infNfse, "cLocIncid")))
                    .issuedAt(issuedAt)
                    .build();

            log.info("extract() - END - accessKey={}, documentType={}, invoiceNumber={}, series={}",
                    data.getAccessKey(), data.getDocumentType(), data.getInvoiceNumber(), data.getSeries());
            return data;
        }

        Element identRps = findIdentificacaoRps(reader, infNfse, declaracao);
        Integer invoiceNumber = reader.getInteger(infNfse, "Numero");
        if (invoiceNumber == null && identRps != null) {
            invoiceNumber = reader.getInteger(identRps, "Numero");
        }
        Integer series = identRps != null ? reader.getInteger(identRps, "Serie") : null;

        LocalDateTime issuedAt = reader.getLocalDateTime(infNfse, "DataEmissao");
        if (issuedAt == null) {
            issuedAt = reader.getLocalDateTime(infNfse, "Competencia");
        }
        if (issuedAt == null && declaracao != null) {
            issuedAt = reader.getLocalDateTime(declaracao, "Competencia");
        }

        String cityIbge = reader.findChild(infNfse, "OrgaoGerador")
                .map(orgao -> reader.digitsOnly(reader.getText(orgao, "CodigoMunicipio")))
                .orElse(null);

        String operationNature = reader.getText(infNfse, "NaturezaOperacao");
        if (operationNature == null && declaracao != null) {
            operationNature = reader.getText(declaracao, "NaturezaOperacao");
        }

        InvoiceIdentificationData data = InvoiceIdentificationData.builder()
                .accessKey(accessKey)
                .modelCode("NFSE")
                .documentType(DocumentType.NFSE)
                .environment(EnvironmentType.PRD)
                .invoiceNumber(invoiceNumber)
                .series(series)
                .operationType(1)
                .operationNature(operationNature)
                .issuingCityIbgeCode(cityIbge)
                .issuedAt(issuedAt)
                .build();

        log.info("extract() - END - accessKey={}, documentType={}, invoiceNumber={}, series={}",
                data.getAccessKey(), data.getDocumentType(), data.getInvoiceNumber(), data.getSeries());
        return data;
    }

    private String resolveNfseAccessKey(
            InvoiceXmlContext context,
            XmlElementReader reader,
            Element infNfse,
            Element declaracao
    ) {
        String explicitKey = reader.getFirstText(infNfse, "chNFSe", "chAcesso", "ChaveAcesso", "ChaveNFe");
        if (StringUtils.isBlank(explicitKey) && declaracao != null) {
            explicitKey = reader.getFirstText(declaracao, "chNFSe", "chAcesso", "ChaveAcesso", "ChaveNFe");
        }
        if (StringUtils.isNotBlank(explicitKey)) {
            return normalizeNfseAccessKey(reader, explicitKey);
        }

        if (context.isNacionalNfse()) {
            String rawId = reader.getAttribute(infNfse, "Id");
            if (StringUtils.isNotBlank(rawId)) {
                String digits = reader.digitsOnly(rawId);
                return StringUtils.isNotBlank(digits) ? digits : rawId.trim();
            }
            return null;
        }

        return reader.getText(infNfse, "CodigoVerificacao");
    }

    private String normalizeNfseAccessKey(XmlElementReader reader, String rawKey) {
        String trimmed = rawKey.trim();
        if (trimmed.regionMatches(true, 0, "NFS", 0, 3)) {
            String digits = reader.digitsOnly(trimmed);
            if (StringUtils.isNotBlank(digits)) {
                return digits;
            }
        }
        return trimmed;
    }

    private Element findIdentificacaoRps(XmlElementReader reader, Element infNfse, Element declaracao) {
        if (declaracao != null) {
            Element rps = reader.findChild(declaracao, "Rps").orElse(null);
            if (rps != null) {
                Element ident = reader.findChild(rps, "IdentificacaoRps").orElse(null);
                if (ident != null) {
                    return ident;
                }
            }
            Element directIdent = reader.findChild(declaracao, "IdentificacaoRps").orElse(null);
            if (directIdent != null) {
                return directIdent;
            }
        }
        if (infNfse != null) {
            return reader.findChild(infNfse, "IdentificacaoRps").orElse(null);
        }
        return null;
    }

    private String resolveAccessKey(InvoiceXmlContext context, XmlElementReader reader, Element infNFe) {
        String rawId = reader.getAttribute(infNFe, "Id");
        if (StringUtils.isNotBlank(rawId)) {
            String digits = reader.digitsOnly(rawId);
            if (StringUtils.isNotBlank(digits)) {
                return digits;
            }
        }
        if (context.getProtNFeElement() != null) {
            return reader.findChild(context.getProtNFeElement(), "infProt")
                    .map(infProt -> reader.digitsOnly(reader.getText(infProt, "chNFe")))
                    .orElse(null);
        }
        return null;
    }

    private DocumentType resolveDocumentType(String modelCode) {
        if ("65".equals(modelCode)) {
            return DocumentType.NFCE;
        }
        if ("55".equals(modelCode)) {
            return DocumentType.NFE;
        }
        return DocumentType.NFE;
    }

    private EnvironmentType resolveEnvironment(Integer tpAmb) {
        if (tpAmb == null) {
            return null;
        }
        return tpAmb == 1 ? EnvironmentType.PRD : EnvironmentType.STG;
    }

    private LocalDateTime resolveIssuedAt(XmlElementReader reader, Element ide) {
        LocalDateTime dhEmi = reader.getLocalDateTime(ide, "dhEmi");
        if (dhEmi != null) {
            return dhEmi;
        }
        return reader.getLocalDateTime(ide, "dEmi");
    }

    private List<String> extractReferencedAccessKeys(XmlElementReader reader, Element ide) {
        return reader.findChildren(ide, "NFref").stream()
                .map(nfRef -> reader.digitsOnly(reader.getText(nfRef, "refNFe")))
                .filter(Objects::nonNull)
                .toList();
    }
}

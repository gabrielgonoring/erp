package company.aura.erp.modules.invoice.parser.extractor;

import company.aura.erp.enums.EnvironmentType;
import company.aura.erp.modules.invoice.domain.InvoiceProtocolData;
import company.aura.erp.modules.invoice.parser.InvoiceXmlContext;
import company.aura.erp.modules.invoice.parser.InvoiceXmlSectionExtractor;
import company.aura.erp.modules.invoice.parser.XmlElementReader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.util.Set;

@Slf4j
@Component
public class ProtocolXmlExtractor implements InvoiceXmlSectionExtractor<InvoiceProtocolData> {

    private static final Set<String> AUTHORIZED_STATUS_CODES = Set.of("100", "150");

    @Override
    public InvoiceProtocolData extract(InvoiceXmlContext context) {
        log.info("extract() - START - Extracting authorization protocol");
        if (context.isNfse()) {
            return extractNfse(context);
        }
        return extractNfe(context);
    }

    private InvoiceProtocolData extractNfe(InvoiceXmlContext context) {
        if (context.getProtNFeElement() == null) {
            log.info("extract() - END - Tag <protNFe> absent, returning null protocol");
            return null;
        }

        XmlElementReader reader = context.getReader();
        Element infProt = reader.findChild(context.getProtNFeElement(), "infProt").orElse(null);
        if (infProt == null) {
            log.warn("extract() - WARN - Tag <infProt> not found inside <protNFe>");
            return null;
        }

        Integer tpAmb = reader.getInteger(infProt, "tpAmb");
        String statusCode = reader.getText(infProt, "cStat");

        InvoiceProtocolData protocol = InvoiceProtocolData.builder()
                .environment(tpAmb != null ? (tpAmb == 1 ? EnvironmentType.PRD : EnvironmentType.STG) : null)
                .applicationVersion(reader.getText(infProt, "verAplic"))
                .accessKey(reader.digitsOnly(reader.getText(infProt, "chNFe")))
                .authorizedAt(reader.getLocalDateTime(infProt, "dhRecbto"))
                .authorizationProtocol(reader.getText(infProt, "nProt"))
                .digestValue(reader.getText(infProt, "digVal"))
                .statusCode(statusCode)
                .statusReason(reader.getText(infProt, "xMotivo"))
                .authorized(statusCode != null && AUTHORIZED_STATUS_CODES.contains(statusCode))
                .build();

        log.info("extract() - END - protocol={}, statusCode={}, authorized={}",
                protocol.getAuthorizationProtocol(), protocol.getStatusCode(), protocol.isAuthorized());
        return protocol;
    }

    private InvoiceProtocolData extractNfse(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        if (infNfse == null) {
            return null;
        }

        if (context.isNacionalNfse()) {
            String protocolCode = reader.getText(infNfse, "nDFSe");
            if (StringUtils.isBlank(protocolCode)) {
                protocolCode = reader.getAttribute(infNfse, "Id");
            }
            String statusCode = reader.getText(infNfse, "cStat");
            Integer tpAmb = reader.getInteger(infNfse, "ambGer");
            if (tpAmb == null && context.getDeclaracaoElement() != null) {
                tpAmb = reader.getInteger(context.getDeclaracaoElement(), "tpAmb");
            }
            if (StringUtils.isBlank(protocolCode) && StringUtils.isBlank(statusCode)) {
                return null;
            }

            InvoiceProtocolData protocol = InvoiceProtocolData.builder()
                    .environment(tpAmb != null ? (tpAmb == 1 ? EnvironmentType.PRD : EnvironmentType.STG) : EnvironmentType.PRD)
                    .applicationVersion(reader.getText(infNfse, "verAplic"))
                    .authorizedAt(reader.getLocalDateTime(infNfse, "dhProc"))
                    .authorizationProtocol(protocolCode)
                    .statusCode(statusCode)
                    .authorized(AUTHORIZED_STATUS_CODES.contains(statusCode) || StringUtils.isNotBlank(protocolCode))
                    .build();

            log.info("extract() - END - nfseNacional protocol={}, statusCode={}, authorized={}",
                    protocol.getAuthorizationProtocol(), protocol.getStatusCode(), protocol.isAuthorized());
            return protocol;
        }

        String codigoVerificacao = reader.getText(infNfse, "CodigoVerificacao");
        if (StringUtils.isBlank(codigoVerificacao)) {
            log.info("extract() - END - ABRASF <CodigoVerificacao> absent, returning null protocol");
            return null;
        }

        InvoiceProtocolData protocol = InvoiceProtocolData.builder()
                .environment(EnvironmentType.PRD)
                .authorizedAt(reader.getLocalDateTime(infNfse, "DataEmissao"))
                .authorizationProtocol(codigoVerificacao)
                .authorized(true)
                .build();

        log.info("extract() - END - nfseAbrasf protocol={}, authorized={}",
                protocol.getAuthorizationProtocol(), protocol.isAuthorized());
        return protocol;
    }
}

package company.aura.erp.modules.invoice.parser.extractor;

import company.aura.erp.modules.invoice.domain.InvoiceItemData;
import company.aura.erp.modules.invoice.domain.InvoiceItemTaxData;
import company.aura.erp.modules.invoice.parser.InvoiceXmlContext;
import company.aura.erp.modules.invoice.parser.InvoiceXmlSectionExtractor;
import company.aura.erp.modules.invoice.parser.XmlElementReader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class ItemXmlExtractor implements InvoiceXmlSectionExtractor<List<InvoiceItemData>> {

    private static final String DEFAULT_SERVICE_UNIT = "UN";

    @Override
    public List<InvoiceItemData> extract(InvoiceXmlContext context) {
        log.info("extract() - START - Extracting invoice items");
        if (context.isNfse()) {
            return extractNfseItems(context);
        }

        XmlElementReader reader = context.getReader();
        List<Element> detElements = reader.findChildren(context.getInfNFeElement(), "det");

        List<InvoiceItemData> items = detElements.stream()
                .map(det -> extractSingleItem(reader, det))
                .toList();

        log.info("extract() - END - totalItems={}", items.size());
        return items;
    }

    private List<InvoiceItemData> extractNfseItems(InvoiceXmlContext context) {
        if (context.isNacionalNfse()) {
            return extractNacionalNfseItems(context);
        }
        return extractAbrasfNfseItems(context);
    }

    private List<InvoiceItemData> extractNacionalNfseItems(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element infDps = context.getDeclaracaoElement();

        Element serv = infDps != null ? reader.findChild(infDps, "serv").orElse(null) : null;
        Element cServ = serv != null ? reader.findChild(serv, "cServ").orElse(null) : null;
        Element valoresDps = infDps != null ? reader.findChild(infDps, "valores").orElse(null) : null;
        Element vServPrest = valoresDps != null ? reader.findChild(valoresDps, "vServPrest").orElse(null) : null;
        Element vDescCondIncond = valoresDps != null ? reader.findChild(valoresDps, "vDescCondIncond").orElse(null) : null;
        Element trib = valoresDps != null ? reader.findChild(valoresDps, "trib").orElse(null) : null;
        Element tribMun = trib != null ? reader.findChild(trib, "tribMun").orElse(null) : null;
        Element tribFed = trib != null ? reader.findChild(trib, "tribFed").orElse(null) : null;
        Element pisCofins = tribFed != null ? reader.findChild(tribFed, "piscofins").orElse(null) : null;
        Element totTrib = trib != null ? reader.findChild(trib, "totTrib").orElse(null) : null;
        Element valoresNfse = reader.findChild(infNfse, "valores").orElse(null);

        String lc116Code = cServ != null ? reader.getText(cServ, "cTribNac") : null;
        String cityTaxCode = cServ != null ? reader.getText(cServ, "cTribMun") : null;
        String internalContributorCode = firstNonBlank(
                cServ != null ? reader.getText(cServ, "cIntContrib") : null,
                serv != null ? reader.getText(serv, "cIntContrib") : null
        );
        String description = firstNonBlank(
                cServ != null ? reader.getText(cServ, "xDescServ") : null,
                reader.getText(infNfse, "xTribNac")
        );

        BigDecimal totalPrice = vServPrest != null ? reader.getBigDecimalOrZero(vServPrest, "vServ") : BigDecimal.ZERO;
        if (totalPrice.compareTo(BigDecimal.ZERO) <= 0 && valoresNfse != null) {
            totalPrice = reader.getBigDecimalOrZero(valoresNfse, "vLiq");
        }
        BigDecimal discountAmount = vDescCondIncond != null
                ? reader.getBigDecimalOrZero(vDescCondIncond, "vDescIncond")
                : BigDecimal.ZERO;
        BigDecimal netTotalPrice = totalPrice.subtract(discountAmount);
        if (netTotalPrice.compareTo(BigDecimal.ZERO) < 0) {
            netTotalPrice = BigDecimal.ZERO;
        }

        BigDecimal issRate = tribMun != null ? reader.getBigDecimal(tribMun, "pAliq") : null;
        if (issRate == null && valoresNfse != null) {
            issRate = reader.getBigDecimal(valoresNfse, "pAliqAplic");
        }
        if (issRate == null) {
            issRate = BigDecimal.ZERO;
        }

        String tpRetIssqn = tribMun != null ? reader.getText(tribMun, "tpRetISSQN") : null;
        boolean issWithheld = "2".equals(tpRetIssqn) || "3".equals(tpRetIssqn);

        if (StringUtils.isBlank(description) && StringUtils.isBlank(internalContributorCode) && totalPrice.compareTo(BigDecimal.ZERO) <= 0) {
            log.info("extractNacionalNfseItems() - END - No service item data found");
            return List.of();
        }

        InvoiceItemTaxData taxes = InvoiceItemTaxData.builder()
                .totalTaxesAmount(firstNonZero(
                        totTrib != null ? reader.getBigDecimalOrZero(totTrib, "vTotTrib") : BigDecimal.ZERO,
                        valoresNfse != null ? reader.getBigDecimalOrZero(valoresNfse, "vISSQN") : BigDecimal.ZERO
                ))
                .pisCst(pisCofins != null ? reader.getText(pisCofins, "CST") : null)
                .pisBaseAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vBCPisCofins") : BigDecimal.ZERO)
                .pisRate(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "pAliqPis") : BigDecimal.ZERO)
                .pisAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vPis") : BigDecimal.ZERO)
                .cofinsCst(pisCofins != null ? reader.getText(pisCofins, "CST") : null)
                .cofinsBaseAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vBCPisCofins") : BigDecimal.ZERO)
                .cofinsRate(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "pAliqCofins") : BigDecimal.ZERO)
                .cofinsAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vCofins") : BigDecimal.ZERO)
                .build();

        InvoiceItemData item = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode(internalContributorCode)
                .internalContributorCode(internalContributorCode)
                .description(description)
                .lc116ServiceCode(lc116Code)
                .cityTaxCode(cityTaxCode)
                .issRate(issRate)
                .issWithheld(issWithheld)
                .unitOfMeasure(DEFAULT_SERVICE_UNIT)
                .quantity(BigDecimal.ONE)
                .unitPrice(totalPrice)
                .totalPrice(totalPrice)
                .discountAmount(discountAmount)
                .netTotalPrice(netTotalPrice)
                .taxes(taxes)
                .build();

        log.info("extractNacionalNfseItems() - END - totalItems=1, cIntContrib={}", internalContributorCode);
        return List.of(item);
    }

    private List<InvoiceItemData> extractAbrasfNfseItems(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element declaracao = context.getDeclaracaoElement();
        Element valoresNfse = reader.findChild(infNfse, "ValoresNfse").orElse(null);

        List<Element> servicos = new ArrayList<>();
        servicos.addAll(reader.findChildren(infNfse, "Servico"));
        if (servicos.isEmpty() && declaracao != null) {
            servicos.addAll(reader.findChildren(declaracao, "Servico"));
        }

        List<InvoiceItemData> items = new ArrayList<>();
        int index = 1;
        for (Element servico : servicos) {
            items.add(extractSingleAbrasfService(reader, servico, valoresNfse, index++));
        }

        log.info("extractAbrasfNfseItems() - END - totalItems={}", items.size());
        return items;
    }

    private InvoiceItemData extractSingleAbrasfService(
            XmlElementReader reader,
            Element servico,
            Element valoresNfse,
            int itemNumber
    ) {
        Element valores = reader.findChild(servico, "Valores").orElse(null);

        String lc116Code = reader.getText(servico, "ItemListaServico");
        String cityTaxCode = reader.getText(servico, "CodigoTributacaoMunicipio");
        String internalContributorCode = reader.getText(servico, "cIntContrib");
        String description = reader.getText(servico, "Discriminacao");

        BigDecimal totalPrice = valores != null ? reader.getBigDecimalOrZero(valores, "ValorServicos") : BigDecimal.ZERO;
        if (totalPrice.compareTo(BigDecimal.ZERO) <= 0 && valoresNfse != null) {
            totalPrice = reader.getBigDecimalOrZero(valoresNfse, "ValorLiquidoNfse");
        }

        BigDecimal discountAmount = valores != null
                ? reader.getBigDecimalOrZero(valores, "DescontoIncondicionado")
                : BigDecimal.ZERO;
        BigDecimal netTotalPrice = totalPrice.subtract(discountAmount);
        if (netTotalPrice.compareTo(BigDecimal.ZERO) < 0) {
            netTotalPrice = BigDecimal.ZERO;
        }

        BigDecimal issRate = valores != null ? reader.getBigDecimal(valores, "Aliquota") : null;
        if (issRate == null && valoresNfse != null) {
            issRate = reader.getBigDecimal(valoresNfse, "Aliquota");
        }
        if (issRate == null) {
            issRate = BigDecimal.ZERO;
        }

        String rawIssRetido = valores != null ? reader.getText(valores, "IssRetido") : null;
        boolean issWithheld = "1".equals(rawIssRetido)
                || "S".equalsIgnoreCase(rawIssRetido)
                || "true".equalsIgnoreCase(rawIssRetido);

        BigDecimal issAmount = firstNonZero(
                valores != null ? reader.getBigDecimalOrZero(valores, "ValorIss") : BigDecimal.ZERO,
                valoresNfse != null ? reader.getBigDecimalOrZero(valoresNfse, "ValorIss") : BigDecimal.ZERO
        );

        InvoiceItemTaxData taxes = InvoiceItemTaxData.builder()
                .totalTaxesAmount(issAmount)
                .pisAmount(valores != null ? reader.getBigDecimalOrZero(valores, "ValorPis") : BigDecimal.ZERO)
                .cofinsAmount(valores != null ? reader.getBigDecimalOrZero(valores, "ValorCofins") : BigDecimal.ZERO)
                .build();

        return InvoiceItemData.builder()
                .itemNumber(itemNumber)
                .serviceItem(true)
                .productCode(internalContributorCode)
                .internalContributorCode(internalContributorCode)
                .description(description)
                .lc116ServiceCode(lc116Code)
                .cityTaxCode(cityTaxCode)
                .issRate(issRate)
                .issWithheld(issWithheld)
                .unitOfMeasure(DEFAULT_SERVICE_UNIT)
                .quantity(BigDecimal.ONE)
                .unitPrice(totalPrice)
                .totalPrice(totalPrice)
                .discountAmount(discountAmount)
                .netTotalPrice(netTotalPrice)
                .taxes(taxes)
                .build();
    }

    private InvoiceItemData extractSingleItem(XmlElementReader reader, Element det) {
        Integer itemNumber = parseItemNumber(reader.getAttribute(det, "nItem"));
        Element prod = reader.findChild(det, "prod").orElse(null);
        Element imposto = reader.findChild(det, "imposto").orElse(null);

        if (prod == null) {
            log.warn("extractSingleItem() - WARN - Tag <prod> not found for itemNumber={}", itemNumber);
            return InvoiceItemData.builder()
                    .itemNumber(itemNumber)
                    .additionalInfo(reader.getText(det, "infAdProd"))
                    .build();
        }

        BigDecimal totalPrice = reader.getBigDecimalOrZero(prod, "vProd");
        BigDecimal freightAmount = reader.getBigDecimalOrZero(prod, "vFrete");
        BigDecimal insuranceAmount = reader.getBigDecimalOrZero(prod, "vSeg");
        BigDecimal discountAmount = reader.getBigDecimalOrZero(prod, "vDesc");
        BigDecimal otherExpensesAmount = reader.getBigDecimalOrZero(prod, "vOutro");

        BigDecimal netTotalPrice = totalPrice
                .subtract(discountAmount)
                .add(freightAmount)
                .add(insuranceAmount)
                .add(otherExpensesAmount);

        return InvoiceItemData.builder()
                .itemNumber(itemNumber)
                .productCode(reader.getText(prod, "cProd"))
                .gtinEan(reader.getText(prod, "cEAN"))
                .taxableGtinEan(reader.getText(prod, "cEANTrib"))
                .description(reader.getText(prod, "xProd"))
                .ncm(reader.getText(prod, "NCM"))
                .cest(reader.getText(prod, "CEST"))
                .cfop(reader.getText(prod, "CFOP"))
                .unitOfMeasure(reader.getText(prod, "uCom"))
                .quantity(reader.getBigDecimalOrZero(prod, "qCom"))
                .unitPrice(reader.getBigDecimalOrZero(prod, "vUnCom"))
                .totalPrice(totalPrice)
                .taxableUnitOfMeasure(reader.getText(prod, "uTrib"))
                .taxableQuantity(reader.getBigDecimalOrZero(prod, "qTrib"))
                .taxableUnitPrice(reader.getBigDecimalOrZero(prod, "vUnTrib"))
                .freightAmount(freightAmount)
                .insuranceAmount(insuranceAmount)
                .discountAmount(discountAmount)
                .otherExpensesAmount(otherExpensesAmount)
                .netTotalPrice(netTotalPrice)
                .totalIndicator(reader.getInteger(prod, "indTot"))
                .purchaseOrderNumber(reader.getText(prod, "xPed"))
                .purchaseOrderItemNumber(reader.getInteger(prod, "nItemPed"))
                .additionalInfo(reader.getText(det, "infAdProd"))
                .taxes(extractTaxes(reader, imposto))
                .build();
    }

    private InvoiceItemTaxData extractTaxes(XmlElementReader reader, Element imposto) {
        if (imposto == null) {
            return InvoiceItemTaxData.builder().build();
        }

        InvoiceItemTaxData.InvoiceItemTaxDataBuilder taxBuilder = InvoiceItemTaxData.builder()
                .totalTaxesAmount(reader.getBigDecimalOrZero(imposto, "vTotTrib"));

        populateIcms(reader, imposto, taxBuilder);
        populateIpi(reader, imposto, taxBuilder);
        populatePis(reader, imposto, taxBuilder);
        populateCofins(reader, imposto, taxBuilder);

        return taxBuilder.build();
    }

    private void populateIcms(XmlElementReader reader, Element imposto, InvoiceItemTaxData.InvoiceItemTaxDataBuilder builder) {
        Element icmsGroup = reader.findChild(imposto, "ICMS").orElse(null);
        Element icmsDetail = icmsGroup != null ? reader.findFirstChildElement(icmsGroup).orElse(null) : null;
        if (icmsDetail == null) {
            return;
        }

        String csosn = reader.getText(icmsDetail, "CSOSN");
        String cst = reader.getText(icmsDetail, "CST");

        builder.origin(reader.getInteger(icmsDetail, "orig"))
                .icmsCstOrCsosn(csosn != null ? csosn : cst)
                .icmsBaseAmount(reader.getBigDecimalOrZero(icmsDetail, "vBC"))
                .icmsRate(reader.getBigDecimalOrZero(icmsDetail, "pICMS"))
                .icmsAmount(reader.getBigDecimalOrZero(icmsDetail, "vICMS"))
                .icmsCreditRate(reader.getBigDecimalOrZero(icmsDetail, "pCredSN"))
                .icmsCreditAmount(reader.getBigDecimalOrZero(icmsDetail, "vCredICMSSN"))
                .icmsStBaseAmount(reader.getBigDecimalOrZero(icmsDetail, "vBCST"))
                .icmsStAmount(reader.getBigDecimalOrZero(icmsDetail, "vICMSST"));
    }

    private void populateIpi(XmlElementReader reader, Element imposto, InvoiceItemTaxData.InvoiceItemTaxDataBuilder builder) {
        Element ipiGroup = reader.findChild(imposto, "IPI").orElse(null);
        if (ipiGroup == null) {
            return;
        }
        Element ipiDetail = reader.findChild(ipiGroup, "IPITrib")
                .or(() -> reader.findChild(ipiGroup, "IPINT"))
                .orElse(null);
        if (ipiDetail == null) {
            return;
        }

        builder.ipiCst(reader.getText(ipiDetail, "CST"))
                .ipiBaseAmount(reader.getBigDecimalOrZero(ipiDetail, "vBC"))
                .ipiRate(reader.getBigDecimalOrZero(ipiDetail, "pIPI"))
                .ipiAmount(reader.getBigDecimalOrZero(ipiDetail, "vIPI"));
    }

    private void populatePis(XmlElementReader reader, Element imposto, InvoiceItemTaxData.InvoiceItemTaxDataBuilder builder) {
        Element pisGroup = reader.findChild(imposto, "PIS").orElse(null);
        Element pisDetail = pisGroup != null ? reader.findFirstChildElement(pisGroup).orElse(null) : null;
        if (pisDetail == null) {
            return;
        }

        builder.pisCst(reader.getText(pisDetail, "CST"))
                .pisBaseAmount(reader.getBigDecimalOrZero(pisDetail, "vBC"))
                .pisRate(reader.getBigDecimalOrZero(pisDetail, "pPIS"))
                .pisAmount(reader.getBigDecimalOrZero(pisDetail, "vPIS"));
    }

    private void populateCofins(XmlElementReader reader, Element imposto, InvoiceItemTaxData.InvoiceItemTaxDataBuilder builder) {
        Element cofinsGroup = reader.findChild(imposto, "COFINS").orElse(null);
        Element cofinsDetail = cofinsGroup != null ? reader.findFirstChildElement(cofinsGroup).orElse(null) : null;
        if (cofinsDetail == null) {
            return;
        }

        builder.cofinsCst(reader.getText(cofinsDetail, "CST"))
                .cofinsBaseAmount(reader.getBigDecimalOrZero(cofinsDetail, "vBC"))
                .cofinsRate(reader.getBigDecimalOrZero(cofinsDetail, "pCOFINS"))
                .cofinsAmount(reader.getBigDecimalOrZero(cofinsDetail, "vCOFINS"));
    }

    private Integer parseItemNumber(String rawItemNumber) {
        if (rawItemNumber == null) {
            return null;
        }
        try {
            return Integer.valueOf(rawItemNumber);
        } catch (NumberFormatException ex) {
            log.warn("parseItemNumber() - WARN - Invalid nItem attribute value={}", rawItemNumber);
            return null;
        }
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private BigDecimal firstNonZero(BigDecimal first, BigDecimal second) {
        if (first != null && first.compareTo(BigDecimal.ZERO) > 0) {
            return first;
        }
        return second != null ? second : BigDecimal.ZERO;
    }
}

package company.aura.erp.modules.invoice.parser.extractor;

import company.aura.erp.modules.invoice.domain.InvoiceTotalsData;
import company.aura.erp.modules.invoice.parser.InvoiceXmlContext;
import company.aura.erp.modules.invoice.parser.InvoiceXmlSectionExtractor;
import company.aura.erp.modules.invoice.parser.XmlElementReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class TotalsXmlExtractor implements InvoiceXmlSectionExtractor<InvoiceTotalsData> {

    @Override
    public InvoiceTotalsData extract(InvoiceXmlContext context) {
        log.info("extract() - START - Extracting invoice totals");
        if (context.isNfse()) {
            return extractNfseTotals(context);
        }

        XmlElementReader reader = context.getReader();
        Element totalElement = reader.findChild(context.getInfNFeElement(), "total").orElse(null);
        Element icmsTot = totalElement != null ? reader.findChild(totalElement, "ICMSTot").orElse(null) : null;

        if (icmsTot == null) {
            log.warn("extract() - WARN - Tag <ICMSTot> not found in <total>, returning zeroed totals");
            return InvoiceTotalsData.builder().build();
        }

        InvoiceTotalsData totals = InvoiceTotalsData.builder()
                .icmsBaseAmount(reader.getBigDecimalOrZero(icmsTot, "vBC"))
                .icmsAmount(reader.getBigDecimalOrZero(icmsTot, "vICMS"))
                .icmsExemptAmount(reader.getBigDecimalOrZero(icmsTot, "vICMSDeson"))
                .fcpAmount(reader.getBigDecimalOrZero(icmsTot, "vFCP"))
                .icmsStBaseAmount(reader.getBigDecimalOrZero(icmsTot, "vBCST"))
                .icmsStAmount(reader.getBigDecimalOrZero(icmsTot, "vST"))
                .productsAmount(reader.getBigDecimalOrZero(icmsTot, "vProd"))
                .freightAmount(reader.getBigDecimalOrZero(icmsTot, "vFrete"))
                .insuranceAmount(reader.getBigDecimalOrZero(icmsTot, "vSeg"))
                .discountAmount(reader.getBigDecimalOrZero(icmsTot, "vDesc"))
                .importTaxAmount(reader.getBigDecimalOrZero(icmsTot, "vII"))
                .ipiAmount(reader.getBigDecimalOrZero(icmsTot, "vIPI"))
                .ipiReturnedAmount(reader.getBigDecimalOrZero(icmsTot, "vIPIDevol"))
                .pisAmount(reader.getBigDecimalOrZero(icmsTot, "vPIS"))
                .cofinsAmount(reader.getBigDecimalOrZero(icmsTot, "vCOFINS"))
                .additionalExpenses(reader.getBigDecimalOrZero(icmsTot, "vOutro"))
                .totalAmount(reader.getBigDecimalOrZero(icmsTot, "vNF"))
                .totalTaxesAmount(reader.getBigDecimalOrZero(icmsTot, "vTotTrib"))
                .build();

        log.info("extract() - END - productsAmount={}, freightAmount={}, discountAmount={}, totalAmount={}",
                totals.getProductsAmount(), totals.getFreightAmount(), totals.getDiscountAmount(), totals.getTotalAmount());
        return totals;
    }

    private InvoiceTotalsData extractNfseTotals(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element declaracao = context.getDeclaracaoElement();

        if (context.isNacionalNfse()) {
            Element valoresNfse = reader.findChild(infNfse, "valores").orElse(null);
            Element valoresDps = declaracao != null ? reader.findChild(declaracao, "valores").orElse(null) : null;
            Element vServPrest = valoresDps != null ? reader.findChild(valoresDps, "vServPrest").orElse(null) : null;
            Element vDescCondIncond = valoresDps != null ? reader.findChild(valoresDps, "vDescCondIncond").orElse(null) : null;
            Element trib = valoresDps != null ? reader.findChild(valoresDps, "trib").orElse(null) : null;
            Element tribFed = trib != null ? reader.findChild(trib, "tribFed").orElse(null) : null;
            Element pisCofins = tribFed != null ? reader.findChild(tribFed, "piscofins").orElse(null) : null;
            Element totTrib = trib != null ? reader.findChild(trib, "totTrib").orElse(null) : null;

            BigDecimal vServ = vServPrest != null ? reader.getBigDecimalOrZero(vServPrest, "vServ") : BigDecimal.ZERO;
            BigDecimal discount = vDescCondIncond != null
                    ? reader.getBigDecimalOrZero(vDescCondIncond, "vDescIncond")
                    : BigDecimal.ZERO;
            BigDecimal vLiq = valoresNfse != null ? reader.getBigDecimalOrZero(valoresNfse, "vLiq") : BigDecimal.ZERO;
            BigDecimal totalAmount = vLiq.compareTo(BigDecimal.ZERO) > 0
                    ? vLiq
                    : vServ.subtract(discount).max(BigDecimal.ZERO);

            BigDecimal totalTaxes = firstPositiveOrZero(
                    totTrib != null ? reader.getBigDecimalOrZero(totTrib, "vTotTrib") : BigDecimal.ZERO,
                    valoresNfse != null ? reader.getBigDecimalOrZero(valoresNfse, "vISSQN") : BigDecimal.ZERO
            );

            InvoiceTotalsData totals = InvoiceTotalsData.builder()
                    .discountAmount(discount)
                    .pisAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vPis") : BigDecimal.ZERO)
                    .cofinsAmount(pisCofins != null ? reader.getBigDecimalOrZero(pisCofins, "vCofins") : BigDecimal.ZERO)
                    .totalAmount(totalAmount)
                    .totalTaxesAmount(totalTaxes)
                    .build();

            log.info("extractNfseTotals() - END - nfseNacional totalAmount={}, discountAmount={}",
                    totals.getTotalAmount(), totals.getDiscountAmount());
            return totals;
        }

        Element valoresNfse = reader.findChild(infNfse, "ValoresNfse").orElse(null);
        List<Element> servicos = new ArrayList<>();
        servicos.addAll(reader.findChildren(infNfse, "Servico"));
        if (servicos.isEmpty() && declaracao != null) {
            servicos.addAll(reader.findChildren(declaracao, "Servico"));
        }

        BigDecimal valorServicos = BigDecimal.ZERO;
        BigDecimal discountAmount = BigDecimal.ZERO;
        BigDecimal pisAmount = BigDecimal.ZERO;
        BigDecimal cofinsAmount = BigDecimal.ZERO;
        BigDecimal issAmount = BigDecimal.ZERO;
        BigDecimal valorLiquidoServico = BigDecimal.ZERO;

        for (Element servico : servicos) {
            Element valores = reader.findChild(servico, "Valores").orElse(null);
            if (valores == null) {
                continue;
            }
            valorServicos = valorServicos.add(reader.getBigDecimalOrZero(valores, "ValorServicos"));
            discountAmount = discountAmount.add(reader.getBigDecimalOrZero(valores, "DescontoIncondicionado"));
            pisAmount = pisAmount.add(reader.getBigDecimalOrZero(valores, "ValorPis"));
            cofinsAmount = cofinsAmount.add(reader.getBigDecimalOrZero(valores, "ValorCofins"));
            issAmount = issAmount.add(reader.getBigDecimalOrZero(valores, "ValorIss"));
            valorLiquidoServico = valorLiquidoServico.add(reader.getBigDecimalOrZero(valores, "ValorLiquidoNfse"));
        }

        if (issAmount.compareTo(BigDecimal.ZERO) <= 0 && valoresNfse != null) {
            issAmount = reader.getBigDecimalOrZero(valoresNfse, "ValorIss");
        }

        BigDecimal valorLiquidoNfse = valoresNfse != null
                ? reader.getBigDecimalOrZero(valoresNfse, "ValorLiquidoNfse")
                : BigDecimal.ZERO;

        BigDecimal totalAmount = firstPositiveOrZero(valorLiquidoNfse, valorLiquidoServico);
        if (totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            totalAmount = valorServicos.subtract(discountAmount).max(BigDecimal.ZERO);
        }

        InvoiceTotalsData totals = InvoiceTotalsData.builder()
                .discountAmount(discountAmount)
                .pisAmount(pisAmount)
                .cofinsAmount(cofinsAmount)
                .totalAmount(totalAmount)
                .totalTaxesAmount(issAmount)
                .build();

        log.info("extractNfseTotals() - END - nfseAbrasf totalAmount={}, discountAmount={}",
                totals.getTotalAmount(), totals.getDiscountAmount());
        return totals;
    }

    private BigDecimal firstPositiveOrZero(BigDecimal first, BigDecimal second) {
        if (first != null && first.compareTo(BigDecimal.ZERO) > 0) {
            return first;
        }
        return second != null ? second : BigDecimal.ZERO;
    }
}

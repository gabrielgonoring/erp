package company.aura.erp.modules.invoice.parser;

import company.aura.erp.enums.DocumentType;
import lombok.Builder;
import lombok.Getter;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

@Getter
@Builder
public class InvoiceXmlContext {
    private final Document document;
    private final DocumentType documentType;
    private final Element nfeElement;
    private final Element infNFeElement;
    private final Element protNFeElement;
    private final Element nfseElement;
    private final Element infNfseElement;
    private final Element declaracaoElement;
    private final boolean nacionalNfse;
    private final XmlElementReader reader;

    public boolean isNfse() {
        return documentType == DocumentType.NFSE || infNfseElement != null;
    }
}

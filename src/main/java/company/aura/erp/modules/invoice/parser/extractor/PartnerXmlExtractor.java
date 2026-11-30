package company.aura.erp.modules.invoice.parser.extractor;

import company.aura.erp.enums.PersonType;
import company.aura.erp.modules.invoice.domain.InvoiceAddressData;
import company.aura.erp.modules.invoice.domain.InvoicePartnerData;
import company.aura.erp.modules.invoice.parser.InvoiceXmlContext;
import company.aura.erp.modules.invoice.parser.XmlElementReader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

@Slf4j
@Component
public class PartnerXmlExtractor {

    private static final int NON_TAXPAYER_IE_INDICATOR = 9;
    private static final int TAXPAYER_IE_INDICATOR = 1;

    public InvoicePartnerData extractEmitter(InvoiceXmlContext context) {
        log.info("extractEmitter() - START - Extracting emitter data");
        if (context.isNfse()) {
            return extractNfseEmitter(context);
        }

        XmlElementReader reader = context.getReader();
        Element emit = reader.findChild(context.getInfNFeElement(), "emit").orElse(null);
        if (emit == null) {
            log.warn("extractEmitter() - WARN - Tag <emit> not found in <infNFe>");
            return null;
        }

        InvoiceAddressData address = extractNfeAddress(reader, emit, "enderEmit");
        String stateRegistration = reader.getText(emit, "IE");

        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .personType(resolvePersonType(reader, emit))
                .document(resolveDocument(reader, emit))
                .name(reader.getText(emit, "xNome"))
                .tradeName(reader.getText(emit, "xFant"))
                .indicatorIe(StringUtils.isNotBlank(stateRegistration) ? TAXPAYER_IE_INDICATOR : NON_TAXPAYER_IE_INDICATOR)
                .stateRegistration(stateRegistration)
                .municipalRegistration(reader.getText(emit, "IM"))
                .cnae(reader.getText(emit, "CNAE"))
                .taxRegime(reader.getInteger(emit, "CRT"))
                .phone(address != null ? address.getPhone() : null)
                .address(address)
                .build();

        log.info("extractEmitter() - END - document={}, name={}", emitter.getDocument(), emitter.getName());
        return emitter;
    }

    public InvoicePartnerData extractRecipient(InvoiceXmlContext context) {
        log.info("extractRecipient() - START - Extracting recipient data");
        if (context.isNfse()) {
            return extractNfseRecipient(context);
        }

        XmlElementReader reader = context.getReader();
        Element dest = reader.findChild(context.getInfNFeElement(), "dest").orElse(null);
        if (dest == null) {
            log.warn("extractRecipient() - WARN - Tag <dest> not found in <infNFe>");
            return null;
        }

        InvoiceAddressData address = extractNfeAddress(reader, dest, "enderDest");
        Integer indicatorIe = reader.getInteger(dest, "indIEDest");

        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .personType(resolvePersonType(reader, dest))
                .document(resolveDocument(reader, dest))
                .foreignId(reader.getText(dest, "idEstrangeiro"))
                .name(reader.getText(dest, "xNome"))
                .indicatorIe(indicatorIe != null ? indicatorIe : NON_TAXPAYER_IE_INDICATOR)
                .stateRegistration(reader.getText(dest, "IE"))
                .municipalRegistration(reader.getText(dest, "IM"))
                .email(reader.getText(dest, "email"))
                .phone(address != null ? address.getPhone() : null)
                .address(address)
                .build();

        log.info("extractRecipient() - END - document={}, name={}", recipient.getDocument(), recipient.getName());
        return recipient;
    }

    public InvoicePartnerData resolvePrimaryPartner(InvoicePartnerData emitter, InvoicePartnerData recipient, Integer operationType) {
        log.info("resolvePrimaryPartner() - START - operationType={}, hasEmitter={}, hasRecipient={}",
                operationType, emitter != null, recipient != null);

        InvoicePartnerData resolved;
        if (Integer.valueOf(0).equals(operationType)) {
            resolved = emitter != null ? emitter : recipient;
        } else {
            resolved = recipient != null ? recipient : emitter;
        }

        log.info("resolvePrimaryPartner() - END - resolvedDocument={}", resolved != null ? resolved.getDocument() : null);
        return resolved;
    }

    private InvoicePartnerData extractNfseEmitter(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element declaracao = context.getDeclaracaoElement();

        if (context.isNacionalNfse()) {
            Element emit = reader.findChild(infNfse, "emit").orElse(null);
            Element prest = declaracao != null ? reader.findChild(declaracao, "prest").orElse(null) : null;
            if (emit == null && prest == null) {
                log.warn("extractNfseEmitter() - WARN - Neither <emit> nor <prest> found in NFSe Nacional");
                return null;
            }
            InvoicePartnerData partner = extractNacionalPartner(reader, emit, prest);
            log.info("extractNfseEmitter() - END - document={}, name={}", partner.getDocument(), partner.getName());
            return partner;
        }

        Element prestadorServico = reader.findChild(infNfse, "PrestadorServico").orElse(null);
        Element prestadorDecl = declaracao != null
                ? reader.findChildAny(declaracao, "Prestador", "PrestadorServico").orElse(null)
                : null;
        if (prestadorServico == null && prestadorDecl == null) {
            log.warn("extractNfseEmitter() - WARN - Tag <PrestadorServico>/<Prestador> not found in ABRASF NFS-e");
            return null;
        }

        InvoicePartnerData partner = extractAbrasfPartner(reader, prestadorServico, prestadorDecl, "IdentificacaoPrestador");
        log.info("extractNfseEmitter() - END - document={}, name={}", partner.getDocument(), partner.getName());
        return partner;
    }

    private InvoicePartnerData extractNfseRecipient(InvoiceXmlContext context) {
        XmlElementReader reader = context.getReader();
        Element infNfse = context.getInfNfseElement();
        Element declaracao = context.getDeclaracaoElement();

        if (context.isNacionalNfse()) {
            Element toma = declaracao != null ? reader.findChild(declaracao, "toma").orElse(null) : null;
            if (toma == null) {
                toma = reader.findChild(infNfse, "toma").orElse(null);
            }
            if (toma == null) {
                log.warn("extractNfseRecipient() - WARN - Tag <toma> not found in NFSe Nacional");
                return null;
            }
            InvoicePartnerData partner = extractNacionalPartner(reader, toma, null);
            log.info("extractNfseRecipient() - END - document={}, name={}", partner.getDocument(), partner.getName());
            return partner;
        }

        Element tomadorNfse = reader.findChildAny(infNfse, "TomadorServico", "Tomador").orElse(null);
        Element tomadorDecl = declaracao != null
                ? reader.findChildAny(declaracao, "TomadorServico", "Tomador").orElse(null)
                : null;
        if (tomadorNfse == null && tomadorDecl == null) {
            log.warn("extractNfseRecipient() - WARN - Tag <TomadorServico>/<Tomador> not found in ABRASF NFS-e");
            return null;
        }

        InvoicePartnerData partner = extractAbrasfPartner(reader, tomadorNfse, tomadorDecl, "IdentificacaoTomador");
        log.info("extractNfseRecipient() - END - document={}, name={}", partner.getDocument(), partner.getName());
        return partner;
    }

    private InvoicePartnerData extractNacionalPartner(XmlElementReader reader, Element primary, Element secondary) {
        String document = firstNonBlank(resolveDocument(reader, primary), resolveDocument(reader, secondary));
        PersonType personType = resolvePersonTypeFromDocOrTags(reader, primary, secondary, document);
        String name = firstNonBlank(reader.getText(primary, "xNome"), reader.getText(secondary, "xNome"));
        String tradeName = firstNonBlank(reader.getText(primary, "xFant"), reader.getText(secondary, "xFant"));
        String municipalReg = firstNonBlank(reader.getText(primary, "IM"), reader.getText(secondary, "IM"));
        String foreignId = firstNonBlank(reader.getText(primary, "NIF"), reader.getText(secondary, "NIF"));
        String phone = firstNonBlank(
                reader.digitsOnly(reader.getText(primary, "fone")),
                reader.digitsOnly(reader.getText(secondary, "fone"))
        );
        String email = firstNonBlank(reader.getText(primary, "email"), reader.getText(secondary, "email"));

        InvoiceAddressData address = extractNacionalAddress(reader, primary);
        if (address == null && secondary != null) {
            address = extractNacionalAddress(reader, secondary);
        }

        return InvoicePartnerData.builder()
                .personType(personType)
                .document(document)
                .foreignId(foreignId)
                .name(name)
                .tradeName(tradeName)
                .indicatorIe(NON_TAXPAYER_IE_INDICATOR)
                .municipalRegistration(municipalReg)
                .email(email)
                .phone(phone)
                .address(address)
                .build();
    }

    private InvoiceAddressData extractNacionalAddress(XmlElementReader reader, Element partnerElement) {
        if (partnerElement == null) {
            return null;
        }
        Element addr = reader.findChildAny(partnerElement, "enderNac", "end").orElse(null);
        if (addr == null) {
            return null;
        }
        Element endNac = reader.findChild(addr, "endNac").orElse(null);
        Element endExt = reader.findChild(addr, "endExt").orElse(null);

        String ibge = firstNonBlank(
                reader.digitsOnly(reader.getText(addr, "cMun")),
                endNac != null ? reader.digitsOnly(reader.getText(endNac, "cMun")) : null
        );
        String zipCode = firstNonBlank(
                reader.digitsOnly(reader.getText(addr, "CEP")),
                endNac != null ? reader.digitsOnly(reader.getText(endNac, "CEP")) : null
        );

        return InvoiceAddressData.builder()
                .street(reader.getText(addr, "xLgr"))
                .number(reader.getText(addr, "nro"))
                .complement(reader.getText(addr, "xCpl"))
                .neighborhood(reader.getText(addr, "xBairro"))
                .ibgeCityCode(ibge)
                .city(firstNonBlank(reader.getText(addr, "xMun"), endExt != null ? reader.getText(endExt, "xCidade") : null))
                .state(firstNonBlank(reader.getText(addr, "UF"), endNac != null ? reader.getText(endNac, "UF") : null))
                .zipCode(zipCode)
                .countryCode(firstNonBlank(reader.getText(addr, "cPais"), endExt != null ? reader.getText(endExt, "cPais") : null))
                .countryName(reader.getText(addr, "xPais"))
                .build();
    }

    private InvoicePartnerData extractAbrasfPartner(
            XmlElementReader reader,
            Element primary,
            Element secondary,
            String idTagName
    ) {
        String document = firstNonBlank(
                extractAbrasfDocument(reader, primary, idTagName),
                extractAbrasfDocument(reader, secondary, idTagName)
        );
        PersonType personType = resolvePersonTypeFromDocument(document);
        String municipalReg = firstNonBlank(
                extractAbrasfText(reader, primary, idTagName, "InscricaoMunicipal"),
                extractAbrasfText(reader, secondary, idTagName, "InscricaoMunicipal")
        );
        String name = firstNonBlank(
                reader.getText(primary, "RazaoSocial"),
                reader.getText(secondary, "RazaoSocial"),
                reader.getText(primary, "NomeFantasia"),
                reader.getText(secondary, "NomeFantasia")
        );
        String tradeName = firstNonBlank(
                reader.getText(primary, "NomeFantasia"),
                reader.getText(secondary, "NomeFantasia")
        );

        Element contactPrimary = primary != null ? reader.findChild(primary, "Contato").orElse(null) : null;
        Element contactSecondary = secondary != null ? reader.findChild(secondary, "Contato").orElse(null) : null;
        String phone = firstNonBlank(
                contactPrimary != null ? reader.digitsOnly(reader.getText(contactPrimary, "Telefone")) : null,
                contactSecondary != null ? reader.digitsOnly(reader.getText(contactSecondary, "Telefone")) : null
        );
        String email = firstNonBlank(
                contactPrimary != null ? reader.getText(contactPrimary, "Email") : null,
                contactSecondary != null ? reader.getText(contactSecondary, "Email") : null
        );

        InvoiceAddressData address = extractAbrasfAddress(reader, primary);
        if (address == null) {
            address = extractAbrasfAddress(reader, secondary);
        }

        return InvoicePartnerData.builder()
                .personType(personType)
                .document(document)
                .name(name)
                .tradeName(tradeName)
                .indicatorIe(NON_TAXPAYER_IE_INDICATOR)
                .municipalRegistration(municipalReg)
                .email(email)
                .phone(phone)
                .address(address)
                .build();
    }

    private String extractAbrasfDocument(XmlElementReader reader, Element partnerElement, String idTagName) {
        if (partnerElement == null) {
            return null;
        }
        Element idElement = reader.findChild(partnerElement, idTagName).orElse(null);
        String fromId = extractCpfCnpj(reader, idElement);
        if (fromId != null) {
            return fromId;
        }
        return extractCpfCnpj(reader, partnerElement);
    }

    private String extractCpfCnpj(XmlElementReader reader, Element element) {
        if (element == null) {
            return null;
        }
        Element cpfCnpj = reader.findChild(element, "CpfCnpj").orElse(element);
        String cnpj = reader.digitsOnly(reader.getFirstText(cpfCnpj, "Cnpj", "CNPJ"));
        if (cnpj != null) {
            return cnpj;
        }
        return reader.digitsOnly(reader.getFirstText(cpfCnpj, "Cpf", "CPF"));
    }

    private String extractAbrasfText(XmlElementReader reader, Element partnerElement, String idTagName, String tagName) {
        if (partnerElement == null) {
            return null;
        }
        String fromId = reader.findChild(partnerElement, idTagName)
                .map(id -> reader.getText(id, tagName))
                .orElse(null);
        return fromId != null ? fromId : reader.getText(partnerElement, tagName);
    }

    private InvoiceAddressData extractAbrasfAddress(XmlElementReader reader, Element partnerElement) {
        if (partnerElement == null) {
            return null;
        }
        Element addr = reader.findChild(partnerElement, "Endereco").orElse(null);
        if (addr == null) {
            return null;
        }
        return InvoiceAddressData.builder()
                .street(reader.getText(addr, "Endereco"))
                .number(reader.getText(addr, "Numero"))
                .complement(reader.getText(addr, "Complemento"))
                .neighborhood(reader.getText(addr, "Bairro"))
                .ibgeCityCode(reader.digitsOnly(reader.getText(addr, "CodigoMunicipio")))
                .city(reader.getFirstText(addr, "Cidade", "xMun"))
                .state(reader.getText(addr, "Uf"))
                .zipCode(reader.digitsOnly(reader.getText(addr, "Cep")))
                .countryCode(reader.getText(addr, "CodigoPais"))
                .build();
    }

    private PersonType resolvePersonType(XmlElementReader reader, Element partnerElement) {
        if (partnerElement != null) {
            if (StringUtils.isNotBlank(reader.getText(partnerElement, "CNPJ"))) {
                return PersonType.PJ;
            }
            if (StringUtils.isNotBlank(reader.getText(partnerElement, "CPF"))) {
                return PersonType.PF;
            }
        }
        return PersonType.PJ;
    }

    private PersonType resolvePersonTypeFromDocOrTags(
            XmlElementReader reader,
            Element primary,
            Element secondary,
            String document
    ) {
        if (primary != null) {
            if (StringUtils.isNotBlank(reader.getText(primary, "CNPJ"))) {
                return PersonType.PJ;
            }
            if (StringUtils.isNotBlank(reader.getText(primary, "CPF"))) {
                return PersonType.PF;
            }
        }
        if (secondary != null) {
            if (StringUtils.isNotBlank(reader.getText(secondary, "CNPJ"))) {
                return PersonType.PJ;
            }
            if (StringUtils.isNotBlank(reader.getText(secondary, "CPF"))) {
                return PersonType.PF;
            }
        }
        return resolvePersonTypeFromDocument(document);
    }

    private PersonType resolvePersonTypeFromDocument(String document) {
        if (document != null && document.length() == 11) {
            return PersonType.PF;
        }
        return PersonType.PJ;
    }

    private String resolveDocument(XmlElementReader reader, Element partnerElement) {
        if (partnerElement == null) {
            return null;
        }
        String cnpj = reader.digitsOnly(reader.getText(partnerElement, "CNPJ"));
        if (cnpj != null) {
            return cnpj;
        }
        return reader.digitsOnly(reader.getText(partnerElement, "CPF"));
    }

    private InvoiceAddressData extractNfeAddress(XmlElementReader reader, Element partnerElement, String addressTag) {
        Element addr = reader.findChild(partnerElement, addressTag).orElse(null);
        if (addr == null) {
            return null;
        }
        return InvoiceAddressData.builder()
                .street(reader.getText(addr, "xLgr"))
                .number(reader.getText(addr, "nro"))
                .complement(reader.getText(addr, "xCpl"))
                .neighborhood(reader.getText(addr, "xBairro"))
                .ibgeCityCode(reader.digitsOnly(reader.getText(addr, "cMun")))
                .city(reader.getText(addr, "xMun"))
                .state(reader.getText(addr, "UF"))
                .zipCode(reader.digitsOnly(reader.getText(addr, "CEP")))
                .countryCode(reader.getText(addr, "cPais"))
                .countryName(reader.getText(addr, "xPais"))
                .phone(reader.digitsOnly(reader.getText(addr, "fone")))
                .build();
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
}

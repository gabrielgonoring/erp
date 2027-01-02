package company.aura.erp.security;

import company.aura.erp.exception.ErrorResponse;
import company.aura.erp.exception.GlobalExceptionHandler;
import company.aura.erp.modules.bucket.config.CloudflareR2Properties;
import company.aura.erp.modules.bucket.service.CloudflareR2Service;
import company.aura.erp.modules.email.domain.template.Company;
import company.aura.erp.modules.email.domain.template.Customer;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.domain.template.Payload;
import company.aura.erp.modules.email.enumerate.NotificationType;
import company.aura.erp.repository.CompanyTermRepository;
import company.aura.erp.repository.InvoiceRepository;
import company.aura.erp.service.CompanyTermService;
import company.aura.erp.service.InvoiceService;
import company.aura.erp.specification.InvoiceSpecification;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityFixesTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Presigner s3Presigner;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private CompanyTermRepository companyTermRepository;

    @Test
    @DisplayName("[A-01] InvoiceSpecification deve retornar disjunction quando companyId for null")
    void shouldReturnDisjunctionWhenCompanyIdIsNullInInvoiceSpecification() {
        var spec = InvoiceSpecification.filter(null, null, null, null, null, null);
        Root root = mock(Root.class);
        CriteriaQuery query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Predicate disjunction = mock(Predicate.class);
        when(cb.disjunction()).thenReturn(disjunction);

        Predicate result = spec.toPredicate(root, query, cb);

        assertSame(disjunction, result);
        verify(cb).disjunction();
        verifyNoMoreInteractions(cb);
    }

    @Test
    @DisplayName("[A-01/A-02] InvoiceService.list e CompanyTermService devem rejeitar companyId null")
    void shouldRejectNullCompanyIdInInvoiceAndCompanyTermServices() {
        InvoiceService invoiceService = new InvoiceService(invoiceRepository, null, null, null, null);
        ResponseStatusException invoiceEx = assertThrows(
                ResponseStatusException.class,
                () -> invoiceService.list(null, null, null, null, null, null, PageRequest.of(0, 20))
        );
        assertEquals(HttpStatus.CONFLICT, invoiceEx.getStatusCode());

        CompanyTermService termService = new CompanyTermService(companyTermRepository);
        ResponseStatusException termEx = assertThrows(
                ResponseStatusException.class,
                () -> termService.listSummarized(null, null, null, PageRequest.of(0, 20))
        );
        assertEquals(HttpStatus.CONFLICT, termEx.getStatusCode());
    }

    @Test
    @DisplayName("[A-11] buildHtmlReplacer deve escapar HTML e bloquear URL javascript:, mantendo buildReplacer limpo")
    void shouldEscapeHtmlInEmailHtmlReplacersAndKeepTextClean() {
        NotificationRequest request = new NotificationRequest();
        Customer customer = new Customer();
        customer.setName("<script>alert(1)</script>");
        request.setCustomer(customer);

        Company company = new Company();
        company.setName("Aura <b>ERP</b>");
        request.setCompany(company);

        Payload payload = new Payload();
        payload.setQuoteNotes("<img src=x onerror=alert(1)>");
        payload.setResetPasswordUrl("javascript:alert(1)");
        request.setPayload(payload);

        Map<String, String> htmlMap = NotificationType.QUOTE_SENT.buildHtmlReplacer(request);
        assertEquals("&lt;script&gt;alert(1)&lt;/script&gt;", htmlMap.get("customerName"));
        assertEquals("Aura &lt;b&gt;ERP&lt;/b&gt;", htmlMap.get("companyName"));
        assertEquals("&lt;img src=x onerror=alert(1)&gt;", htmlMap.get("quoteNotes"));

        Map<String, String> forgotHtmlMap = NotificationType.FORGOT_PASSWORD.buildHtmlReplacer(request);
        assertEquals("", forgotHtmlMap.get("changePasswordUrl"));

        Map<String, String> textMap = NotificationType.QUOTE_SENT.buildReplacer(request);
        assertEquals("<script>alert(1)</script>", textMap.get("customerName"));
    }

    @Test
    @DisplayName("[A-12] CloudflareR2Service deve bloquear extensões/MIMEs perigosos e aceitar formatos permitidos")
    void shouldEnforceAllowlistOnR2Upload() {
        CloudflareR2Properties props = new CloudflareR2Properties();
        props.setBucketName("erp-bucket");
        CloudflareR2Service r2Service = new CloudflareR2Service(s3Client, s3Presigner, props);

        MockMultipartFile htmlFile = new MockMultipartFile(
                "file", "payload.html", "text/html", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        ResponseStatusException htmlEx = assertThrows(
                ResponseStatusException.class,
                () -> r2Service.upload(htmlFile, "anexos")
        );
        assertEquals(HttpStatus.BAD_REQUEST, htmlEx.getStatusCode());

        MockMultipartFile svgFile = new MockMultipartFile(
                "file", "icon.svg", "image/svg+xml", "<svg></svg>".getBytes(StandardCharsets.UTF_8)
        );
        ResponseStatusException svgEx = assertThrows(
                ResponseStatusException.class,
                () -> r2Service.upload(svgFile, "anexos")
        );
        assertEquals(HttpStatus.BAD_REQUEST, svgEx.getStatusCode());

        MockMultipartFile pdfFile = new MockMultipartFile(
                "file", "nota.pdf", "application/pdf", new byte[]{1, 2, 3}
        );
        String key = r2Service.upload(pdfFile, "anexos");
        assertTrue(key.startsWith("anexos/"));
        assertTrue(key.endsWith("-nota.pdf"));
        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    @DisplayName("[A-13] GlobalExceptionHandler não deve vazar detalhes de SQL ou exceções internas")
    void shouldNotLeakInternalExceptionMessages() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ErrorResponse> dbResp = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("could not execute statement [Duplicate entry 'x' for key 'users.uk_email']")
        );
        assertEquals(HttpStatus.CONFLICT, dbResp.getStatusCode());
        assertFalse(dbResp.getBody().description().contains("users.uk_email"));

        ResponseEntity<ErrorResponse> jsonResp = handler.handleHttpMessageNotReadable(
                new HttpMessageNotReadableException("JSON parse error: internal class com.aura.Secret", new MockHttpInputMessage(new byte[0]))
        );
        assertEquals(HttpStatus.BAD_REQUEST, jsonResp.getStatusCode());
        assertEquals("Corpo da requisição ausente ou mal formatado.", jsonResp.getBody().description());

        ResponseEntity<ErrorResponse> errResp = handler.handleGeneralException(
                new RuntimeException("NullPointerException at company.aura.erp.InternalService:42")
        );
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, errResp.getStatusCode());
        assertEquals("Ocorreu um erro interno inesperado no servidor.", errResp.getBody().description());
    }
}

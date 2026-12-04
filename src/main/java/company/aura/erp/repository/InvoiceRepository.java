package company.aura.erp.repository;

import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.enums.DocumentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<InvoiceEntity, Long>, JpaSpecificationExecutor<InvoiceEntity> {

    List<InvoiceEntity> findByCompanyId(Long companyId);

    Optional<InvoiceEntity> findByIdAndCompanyId(Long id, Long companyId);

    List<InvoiceEntity> findByCompanyIdAndStatus(Long companyId, String status);

    List<InvoiceEntity> findByCompanyIdAndDocumentType(Long companyId, DocumentType documentType);

    boolean existsByCompanyIdAndAccessKey(Long companyId, String accessKey);

    @Query("SELECT CASE WHEN COUNT(oi) > 0 THEN true ELSE false END FROM OrderInvoiceEntity oi WHERE oi.invoiceId = :invoiceId")
    boolean isLinkedToOrder(@Param("invoiceId") Long invoiceId);
}

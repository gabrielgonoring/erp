package company.aura.erp.repository;

import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.InvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<InvoiceEntity, Long>, JpaSpecificationExecutor<InvoiceEntity> {


    Optional<InvoiceEntity> findByIdAndCompanyId(Long id, Long companyId);

    boolean existsByCompanyIdAndAccessKeyAndStatusNotIn(Long companyId, String accessKey, List<String> statuses);

    @Query("SELECT CASE WHEN COUNT(oi) > 0 THEN true ELSE false END FROM OrderInvoiceEntity oi WHERE oi.invoiceId = :invoiceId")
    boolean isLinkedToOrder(@Param("invoiceId") Long invoiceId);
}

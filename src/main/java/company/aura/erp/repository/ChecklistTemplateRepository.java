package company.aura.erp.repository;

import company.aura.erp.dto.checklist.ChecklistTemplateSummaryResponse;
import company.aura.erp.entity.ChecklistTemplateEntity;
import company.aura.erp.enums.ChecklistTemplateStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChecklistTemplateRepository extends JpaRepository<ChecklistTemplateEntity, Long> {

    Optional<ChecklistTemplateEntity> findByIdAndCompanyIdAndStatusNot(
            Long id,
            Long companyId,
            ChecklistTemplateStatus status
    );

    @Query(
            value = "SELECT new company.aura.erp.dto.checklist.ChecklistTemplateSummaryResponse(" +
                    "t.id, " +
                    "t.name, " +
                    "t.description, " +
                    "t.status, " +
                    "(SELECT COUNT(s) FROM ChecklistTemplateStageEntity s WHERE s.templateId = t.id), " +
                    "(SELECT COUNT(i) FROM ChecklistTemplateItemEntity i WHERE i.stageId IN " +
                    "(SELECT s2.id FROM ChecklistTemplateStageEntity s2 WHERE s2.templateId = t.id)), " +
                    "t.createdAt) " +
                    "FROM ChecklistTemplateEntity t " +
                    "WHERE t.companyId = :companyId " +
                    "AND t.status <> :deletedStatus " +
                    "AND (:search IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :search, '%'))) " +
                    "AND (:hasStatuses = false OR t.status IN :statuses)",
            countQuery = "SELECT count(t) " +
                    "FROM ChecklistTemplateEntity t " +
                    "WHERE t.companyId = :companyId " +
                    "AND t.status <> :deletedStatus " +
                    "AND (:search IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :search, '%'))) " +
                    "AND (:hasStatuses = false OR t.status IN :statuses)"
    )
    Page<ChecklistTemplateSummaryResponse> searchSummarized(
            @Param("companyId") Long companyId,
            @Param("deletedStatus") ChecklistTemplateStatus deletedStatus,
            @Param("search") String search,
            @Param("hasStatuses") boolean hasStatuses,
            @Param("statuses") List<ChecklistTemplateStatus> statuses,
            Pageable pageable
    );
}

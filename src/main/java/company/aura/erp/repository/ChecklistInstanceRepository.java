package company.aura.erp.repository;

import company.aura.erp.entity.ChecklistInstanceEntity;
import company.aura.erp.enums.ChecklistInstanceStatus;
import company.aura.erp.enums.ChecklistTargetType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChecklistInstanceRepository extends JpaRepository<ChecklistInstanceEntity, Long> {

    Optional<ChecklistInstanceEntity> findByIdAndCompanyIdAndTargetTypeAndTargetIdAndStatus(
            Long id,
            Long companyId,
            ChecklistTargetType targetType,
            Long targetId,
            ChecklistInstanceStatus status
    );

    List<ChecklistInstanceEntity> findByCompanyIdAndTargetTypeAndTargetIdAndStatusOrderByCreatedAtAscIdAsc(
            Long companyId,
            ChecklistTargetType targetType,
            Long targetId,
            ChecklistInstanceStatus status
    );

    boolean existsByCompanyIdAndTargetTypeAndTargetIdAndTemplateIdAndStatus(
            Long companyId,
            ChecklistTargetType targetType,
            Long targetId,
            Long templateId,
            ChecklistInstanceStatus status
    );
}

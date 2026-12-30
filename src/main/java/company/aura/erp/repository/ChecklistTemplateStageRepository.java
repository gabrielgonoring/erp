package company.aura.erp.repository;

import company.aura.erp.entity.ChecklistTemplateStageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChecklistTemplateStageRepository extends JpaRepository<ChecklistTemplateStageEntity, Long> {

    List<ChecklistTemplateStageEntity> findByTemplateIdOrderByDisplayOrderAscIdAsc(Long templateId);

    void deleteByTemplateId(Long templateId);
}

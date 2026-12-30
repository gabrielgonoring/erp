package company.aura.erp.repository;

import company.aura.erp.entity.ChecklistTemplateItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChecklistTemplateItemRepository extends JpaRepository<ChecklistTemplateItemEntity, Long> {

    List<ChecklistTemplateItemEntity> findByStageIdInOrderByDisplayOrderAscIdAsc(List<Long> stageIds);

    void deleteByStageIdIn(List<Long> stageIds);
}

package company.aura.erp.repository;

import company.aura.erp.entity.ChecklistInstanceItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChecklistInstanceItemRepository extends JpaRepository<ChecklistInstanceItemEntity, Long> {

    List<ChecklistInstanceItemEntity> findByStageIdInOrderByDisplayOrderAscIdAsc(List<Long> stageIds);
}

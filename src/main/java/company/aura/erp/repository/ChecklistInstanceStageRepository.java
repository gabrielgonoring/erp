package company.aura.erp.repository;

import company.aura.erp.entity.ChecklistInstanceStageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChecklistInstanceStageRepository extends JpaRepository<ChecklistInstanceStageEntity, Long> {

    List<ChecklistInstanceStageEntity> findByInstanceIdInOrderByDisplayOrderAscIdAsc(List<Long> instanceIds);
}

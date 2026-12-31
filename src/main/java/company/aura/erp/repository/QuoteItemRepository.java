package company.aura.erp.repository;

import company.aura.erp.entity.QuoteItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuoteItemRepository extends JpaRepository<QuoteItemEntity, Long> {

    List<QuoteItemEntity> findByQuoteIdOrderByIdAsc(Long quoteId);

    Optional<QuoteItemEntity> findByIdAndQuoteId(Long id, Long quoteId);
}

package ma.s7hab.backend.searchalert;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import ma.s7hab.backend.listing.Listing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SearchAlertRepository extends JpaRepository<SearchAlert, UUID> {
    Page<SearchAlert> findByUser_Id(UUID user, Pageable page);
    Optional<SearchAlert> findByIdAndUser_Id(UUID id, UUID user);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from SearchAlert a where a.id = :id and a.user.id = :user")
    Optional<SearchAlert> lockOwned(UUID id, UUID user);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from SearchAlert a
            where a.active = true and a.id > :cursor and a.user.id <> :owner
              and (a.city is null or a.city = :city)
              and (a.listingType is null or a.listingType = :type)
              and (a.minBudget is null or a.minBudget <= :budget)
              and (a.maxBudget is null or a.maxBudget >= :budget)
              and (a.moveInDate is null or a.moveInDate >= :availableFrom)
              and not exists (select d from SearchAlertDelivery d where d.id.alertId = a.id and d.id.listingId = :listingId)
            order by a.id
            """)
    List<SearchAlert> match(UUID cursor, UUID owner, String city, Listing.Type type, BigDecimal budget,
                            LocalDate availableFrom, UUID listingId, Pageable limit);
}

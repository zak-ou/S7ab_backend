package ma.s7hab.backend.expense;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SharedHouseholdRepository extends JpaRepository<SharedHousehold, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from SharedHousehold h where h.id = :id")
    Optional<SharedHousehold> findByIdForUpdate(UUID id);
}

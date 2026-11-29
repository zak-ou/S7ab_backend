package ma.s7hab.backend.listing;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface ListingFavoriteRepository extends JpaRepository<ListingFavorite, UUID> {
    Page<ListingFavorite> findByUserId(UUID userId, Pageable page);
    List<ListingFavorite> findByUserIdAndListingIdIn(UUID userId, Collection<UUID> ids);
    boolean existsByUserIdAndListingId(UUID userId, UUID listingId);
    void deleteByUserIdAndListingId(UUID userId, UUID listingId);
}

package ma.s7hab.backend.listing;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ListingImageRepository extends JpaRepository<ListingImage, UUID> {

    List<ListingImage> findByListing_IdOrderByDisplayOrderAsc(UUID listingId);

    List<ListingImage> findByListing_IdInOrderByDisplayOrderAsc(Collection<UUID> listingIds);

    Optional<ListingImage> findByIdAndListing_Id(UUID imageId, UUID listingId);
}

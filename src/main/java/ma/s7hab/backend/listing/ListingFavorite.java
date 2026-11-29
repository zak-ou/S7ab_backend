package ma.s7hab.backend.listing;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "listing_favorites")
class ListingFavorite {
    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private UUID listingId;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(nullable = false)
    private LocalDateTime savedAt;

    protected ListingFavorite() {
    }

    ListingFavorite(UUID userId, UUID listingId, String title, LocalDateTime savedAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.listingId = listingId;
        this.title = title;
        this.savedAt = savedAt;
    }

    UUID listingId() { return listingId; }
    String title() { return title; }
}

package ma.s7hab.backend.listing;

import java.util.List;

import ma.s7hab.backend.common.util.ApiPaths;

final class ListingMapper {

    private ListingMapper() {
    }

    static ListingDtos.ListingResponse response(Listing listing, List<ListingImage> images) {
        return new ListingDtos.ListingResponse(listing.getId(), listing.getOwner().getId(), listing.getTitle(),
                listing.getDescription(), listing.getType(), listing.getCity(), listing.getNeighborhood(),
                listing.getMonthlyBudget(), listing.getGenderPreference(), listing.getLifestylePreferences(),
                listing.getLifestyle(), listing.isPetsAllowed(), listing.getAvailableFrom(), listing.getStatus(),
                listing.getCreatedAt(), listing.getUpdatedAt(), images.stream().map(ListingMapper::image).toList());
    }

    static ListingDtos.ImageResponse image(ListingImage image) {
        return new ListingDtos.ImageResponse(image.getId(), image.getDisplayOrder(), image.getCreatedAt(),
                ApiPaths.LISTINGS + "/" + image.getListing().getId() + "/images/" + image.getId());
    }
}

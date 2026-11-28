package ma.s7hab.backend.listing;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class ListingController {

    private final ListingService listings;

    ListingController(ListingService listings) {
        this.listings = listings;
    }

    @PostMapping(ApiPaths.LISTINGS)
    ResponseEntity<ListingDtos.ListingResponse> create(@AuthenticationPrincipal Jwt principal,
                                                       @Valid @RequestBody ListingDtos.WriteRequest request) {
        var listing = listings.create(principal, request);
        return ResponseEntity.created(URI.create(ApiPaths.LISTINGS + "/" + listing.id()))
                .cacheControl(CacheControl.noStore()).body(listing);
    }

    @GetMapping({ApiPaths.LISTINGS, ApiPaths.LISTING_SEARCH})
    ResponseEntity<ListingDtos.ListingPage> search(@AuthenticationPrincipal Jwt principal,
                                                   @Valid @ModelAttribute ListingDtos.SearchQuery query) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(listings.search(principal, query));
    }

    @GetMapping(ApiPaths.MY_LISTINGS)
    ListingDtos.ListingPage owned(@AuthenticationPrincipal Jwt principal,
                                  @Valid @ModelAttribute ListingDtos.PageQuery page) {
        return listings.owned(principal, page);
    }

    @GetMapping(ApiPaths.LISTING)
    ResponseEntity<ListingDtos.ListingResponse> detail(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(listings.detail(principal, id));
    }

    @PutMapping(ApiPaths.LISTING)
    ListingDtos.ListingResponse update(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                       @Valid @RequestBody ListingDtos.WriteRequest request) {
        return listings.update(principal, id, request);
    }

    @PatchMapping(ApiPaths.LISTING + "/status")
    ListingDtos.ListingResponse status(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                       @Valid @RequestBody ListingDtos.StatusRequest request) {
        return listings.changeStatus(principal, id, Listing.Status.valueOf(request.status()));
    }

    @DeleteMapping(ApiPaths.LISTING)
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        listings.delete(principal, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = ApiPaths.LISTING_IMAGES, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ListingDtos.ImageResponse> upload(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                     @RequestPart("file") MultipartFile upload) {
        var image = listings.uploadImage(principal, id, upload);
        return ResponseEntity.created(URI.create(image.url())).cacheControl(CacheControl.noStore()).body(image);
    }

    @GetMapping(ApiPaths.LISTING_IMAGE)
    ResponseEntity<Resource> image(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                   @PathVariable UUID imageId) {
        var image = listings.image(principal, id, imageId);
        return ResponseEntity.ok().contentType(image.mediaType()).cacheControl(CacheControl.noStore()).body(image.content());
    }

    @DeleteMapping(ApiPaths.LISTING_IMAGE)
    ResponseEntity<Void> deleteImage(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                     @PathVariable UUID imageId) {
        listings.deleteImage(principal, id, imageId);
        return ResponseEntity.noContent().build();
    }
}

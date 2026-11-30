package ma.s7hab.backend.listing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class ListingService {

    private static final Logger log = LoggerFactory.getLogger(ListingService.class);

    private final UserRepository users;
    private final ListingRepository listings;
    private final ListingImageRepository images;
    private final ListingImageStorage storage;
    private final ListingImageDecoder decoder;
    private final int maxImages;
    private final ApplicationEventPublisher events;

    ListingService(UserRepository users, ListingRepository listings, ListingImageRepository images,
                   ListingImageStorage storage, ListingImageDecoder decoder,
                   @Value("${app.listings.max-images}") int maxImages, ApplicationEventPublisher events) {
        this.users = users;
        this.listings = listings;
        this.images = images;
        this.storage = storage;
        this.decoder = decoder;
        if (maxImages < 1 || maxImages > 50) {
            throw new IllegalArgumentException("Listing image count must be between 1 and 50.");
        }
        this.maxImages = maxImages;
        this.events = events;
    }

    @Transactional
    public ListingDtos.ListingResponse create(Jwt principal, ListingDtos.WriteRequest request) {
        var listing = new Listing(activeAccount(principal), request.title().strip(), request.description().strip(),
                Listing.Type.valueOf(request.listingType()), request.city().strip(), stripped(request.neighborhood()),
                request.monthlyBudget(), Listing.GenderPreference.valueOf(request.genderPreference()),
                request.lifestylePreferences(), Boolean.TRUE.equals(request.petsAllowed()), request.availableFrom());
        listing.setLifestyle(lifestyle(request.lifestyle()));
        return ListingMapper.response(listings.saveAndFlush(listing), List.of());
    }

    public ListingDtos.ListingPage search(Jwt principal, ListingDtos.SearchQuery query) {
        Listing.Status status = query.status() == null ? Listing.Status.ACTIVE : Listing.Status.valueOf(query.status());
        UUID ownerId = status == Listing.Status.ACTIVE ? null : activeAccount(principal).getId();
        return withImages(listings.findAll(ListingSpecifications.search(query, status, ownerId),
                pageable(query.pagination())));
    }

    public ListingDtos.ListingPage owned(Jwt principal, ListingDtos.PageQuery page) {
        return withImages(listings.findByOwner_Id(activeAccount(principal).getId(), pageable(page)));
    }

    public ListingDtos.ListingResponse detail(Jwt principal, UUID id) {
        Listing listing = requireVisible(principal, id);
        return ListingMapper.response(listing, images.findByListing_IdOrderByDisplayOrderAsc(id));
    }

    @Transactional
    public ListingDtos.ListingResponse update(Jwt principal, UUID id, ListingDtos.WriteRequest request) {
        Listing listing = requireOwnedForUpdate(principal, id);
        listing.update(request.title().strip(), request.description().strip(), Listing.Type.valueOf(request.listingType()),
                request.city().strip(), stripped(request.neighborhood()), request.monthlyBudget(),
                Listing.GenderPreference.valueOf(request.genderPreference()), request.lifestylePreferences(),
                Boolean.TRUE.equals(request.petsAllowed()), request.availableFrom());
        listing.setLifestyle(lifestyle(request.lifestyle()));
        listings.flush();
        return ListingMapper.response(listing, images.findByListing_IdOrderByDisplayOrderAsc(id));
    }

    @Transactional
    public ListingDtos.ListingResponse changeStatus(Jwt principal, UUID id, Listing.Status next) {
        Listing listing = requireOwnedForUpdate(principal, id);
        boolean wasActive = listing.getStatus() == Listing.Status.ACTIVE;
        if (!listing.changeStatus(next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This listing status transition is not allowed.");
        }
        listings.flush();
        if (!wasActive && next == Listing.Status.ACTIVE) events.publishEvent(new ListingPublishedEvent(id));
        return ListingMapper.response(listing, images.findByListing_IdOrderByDisplayOrderAsc(id));
    }

    @Transactional
    public void delete(Jwt principal, UUID id) {
        Listing listing = requireOwnedForUpdate(principal, id);
        List<ListingImage> attached = images.findByListing_IdOrderByDisplayOrderAsc(id);
        images.deleteAll(attached);
        images.flush();
        listings.delete(listing);
        try {
            listings.flush();
        } catch (DataIntegrityViolationException conflict) {
            if (conflict.getCause() instanceof ConstraintViolationException violation
                    && violation.getConstraintName() != null
                    && violation.getConstraintName().toUpperCase(Locale.ROOT).contains("FK_CONVERSATIONS_LISTING")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "An announcement with conversations cannot be deleted. Close the listing instead.");
            }
            throw conflict;
        }
        removeAfterCommit(attached.stream().map(ListingImage::getStorageKey).toList());
    }

    @Transactional
    public ListingDtos.ImageResponse uploadImage(Jwt principal, UUID id, MultipartFile upload) {
        Listing listing = requireOwnedForUpdate(principal, id);
        List<ListingImage> ordered = images.findByListing_IdOrderByDisplayOrderAsc(id);
        if (ordered.size() >= maxImages) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The listing has reached its image limit.");
        }
        var decoded = decoder.decode(upload);
        String key = UUID.randomUUID() + "." + decoded.extension();
        try {
            storage.store(key, decoded.content());
        } catch (IOException failure) {
            throw new UncheckedIOException("Could not write the listing image.", failure);
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    removeFile(key);
                }
            }
        });
        int position = ordered.isEmpty() ? 0 : Math.addExact(ordered.getLast().getDisplayOrder(), 1);
        return ListingMapper.image(images.saveAndFlush(new ListingImage(listing, key, position)));
    }

    public ServedImage image(Jwt principal, UUID id, UUID imageId) {
        requireVisible(principal, id);
        String key = requireImage(id, imageId).getStorageKey();
        Resource resource = storage.find(key).orElseThrow(ListingService::imageNotFound);
        return new ServedImage(resource, key.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG);
    }

    @Transactional
    public void deleteImage(Jwt principal, UUID id, UUID imageId) {
        requireOwnedForUpdate(principal, id);
        ListingImage image = requireImage(id, imageId);
        images.delete(image);
        removeAfterCommit(List.of(image.getStorageKey()));
    }

    private ListingDtos.ListingPage withImages(Page<Listing> page) {
        List<UUID> ids = page.getContent().stream().map(Listing::getId).toList();
        Map<UUID, List<ListingImage>> byListing = ids.isEmpty() ? Map.of()
                : images.findByListing_IdInOrderByDisplayOrderAsc(ids).stream()
                        .collect(Collectors.groupingBy(image -> image.getListing().getId()));
        var items = page.getContent().stream()
                .map(listing -> ListingMapper.response(listing, byListing.getOrDefault(listing.getId(), List.of())))
                .toList();
        return new ListingDtos.ListingPage(items, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private User activeAccount(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        return users.findById(UUID.fromString(principal.getSubject()))
                .filter(user -> user.getStatus() == User.Status.ACTIVE)
                .orElseThrow(ListingService::unauthorized);
    }

    private Listing requireOwnedForUpdate(Jwt principal, UUID id) {
        UUID ownerId = activeAccount(principal).getId();
        return listings.findOwnedForUpdate(id, ownerId).orElseThrow(ListingService::listingNotFound);
    }

    private Listing requireVisible(Jwt principal, UUID id) {
        return listings.findById(id).filter(listing -> listing.getOwner().getStatus() == User.Status.ACTIVE
                        && (listing.getStatus() == Listing.Status.ACTIVE || principal != null
                        && listing.getOwner().getId().toString().equals(principal.getSubject())))
                .orElseThrow(ListingService::listingNotFound);
    }

    private ListingImage requireImage(UUID listingId, UUID imageId) {
        return images.findByIdAndListing_Id(imageId, listingId).orElseThrow(ListingService::imageNotFound);
    }

    private void removeAfterCommit(List<String> keys) {
        if (!keys.isEmpty()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    keys.forEach(ListingService.this::removeFile);
                }
            });
        }
    }

    private void removeFile(String key) {
        try {
            storage.delete(key);
        } catch (IOException failure) {
            log.warn("Could not remove a listing image from storage.", failure);
        }
    }

    private static Pageable pageable(ListingDtos.PageQuery query) {
        int page = query.page() == null ? 0 : query.page();
        int size = query.size() == null ? 20 : query.size();
        String[] order = query.sort() == null ? new String[] {"createdAt", "desc"} : query.sort().split(",", 2);
        return PageRequest.of(page, size, Sort.by(Sort.Direction.fromString(order[1]), order[0]).and(Sort.by("id")));
    }

    private static Listing.Lifestyle lifestyle(String value) {
        return value == null ? null : Listing.Lifestyle.valueOf(value);
    }

    private static String stripped(String value) {
        return value == null ? null : value.strip();
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static ResponseStatusException listingNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found.");
    }

    private static ResponseStatusException imageNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing image not found.");
    }

    record ServedImage(Resource content, MediaType mediaType) {
    }
}

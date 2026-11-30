package ma.s7hab.backend.searchalert;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class SearchAlertService {
    private final SearchAlertRepository alerts;
    private final UserRepository users;
    private final Clock clock;

    SearchAlertService(SearchAlertRepository alerts, UserRepository users, Clock clock) {
        this.alerts = alerts;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public SearchAlertDtos.Item create(Jwt principal, SearchAlertDtos.Write input) {
        return alerts.save(new SearchAlert(user(principal), input, LocalDateTime.now(clock))).view();
    }

    public SearchAlertDtos.PageView list(Jwt principal, int index, int size) {
        if (index < 0 || index > 1000000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination.");
        }
        var page = alerts.findByUser_Id(user(principal).getId(), PageRequest.of(index, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
        return new SearchAlertDtos.PageView(page.map(SearchAlert::view).getContent(), index, size,
                page.getTotalElements(), page.getTotalPages());
    }

    public SearchAlertDtos.Item get(Jwt principal, UUID id) {
        return alerts.findByIdAndUser_Id(id, user(principal).getId()).orElseThrow(SearchAlertService::missing).view();
    }

    @Transactional
    public SearchAlertDtos.Item update(Jwt principal, UUID id, SearchAlertDtos.Write input) {
        var alert = lock(principal, id);
        alert.update(input, LocalDateTime.now(clock));
        return alert.view();
    }

    @Transactional
    public SearchAlertDtos.Item status(Jwt principal, UUID id, boolean active) {
        var alert = lock(principal, id);
        alert.setActive(active, LocalDateTime.now(clock));
        return alert.view();
    }

    @Transactional
    public void delete(Jwt principal, UUID id) {
        alerts.delete(lock(principal, id));
    }

    private SearchAlert lock(Jwt principal, UUID id) {
        return alerts.lockOwned(id, user(principal).getId()).orElseThrow(SearchAlertService::missing);
    }

    private User user(Jwt principal) {
        if (principal == null) throw unauthorized();
        return users.findById(UUID.fromString(principal.getSubject()))
                .filter(value -> value.getStatus() == User.Status.ACTIVE).orElseThrow(SearchAlertService::unauthorized);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Search alert not found.");
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}

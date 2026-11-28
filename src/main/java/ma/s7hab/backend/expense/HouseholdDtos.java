package ma.s7hab.backend.expense;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.expense.HouseholdMember.HouseholdRole;
import ma.s7hab.backend.expense.HouseholdMember.MembershipStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class HouseholdDtos {

    private HouseholdDtos() {
    }

    record CreateHousehold(@NotBlank @Size(max = 120) String name) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown household field.");
        }
    }

    record AddMember(@NotNull UUID userId, @Pattern(regexp = "ADMIN|MEMBER") String role) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown membership field.");
        }
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size) {

        PageRequest pageable(Sort sort) {
            return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size, sort);
        }
    }

    record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

        static <T> PageView<T> from(Page<T> page) {
            return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    record HouseholdView(UUID id, String name, UUID createdBy, HouseholdRole myRole,
                         LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record MemberView(UUID id, UUID userId, HouseholdRole role, MembershipStatus status, LocalDateTime joinedAt) {
    }

    static HouseholdView household(SharedHousehold household, HouseholdRole role) {
        return new HouseholdView(household.id(), household.name(), household.creatorId(), role,
                household.createdAt(), household.updatedAt());
    }

    static MemberView member(HouseholdMember member) {
        return new MemberView(member.id(), member.user().getId(), member.role(), member.status(), member.joinedAt());
    }
}

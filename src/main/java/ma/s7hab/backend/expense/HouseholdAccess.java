package ma.s7hab.backend.expense;

import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import static ma.s7hab.backend.expense.HouseholdMember.HouseholdRole.ADMIN;
import static ma.s7hab.backend.expense.HouseholdMember.MembershipStatus.ACTIVE;

@Component
class HouseholdAccess {

    private final UserRepository users;
    private final SharedHouseholdRepository households;
    private final HouseholdMemberRepository members;

    HouseholdAccess(UserRepository users, SharedHouseholdRepository households, HouseholdMemberRepository members) {
        this.users = users;
        this.households = households;
        this.members = members;
    }

    User actor(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        return users.findById(UUID.fromString(principal.getSubject()))
                .filter(user -> user.getStatus() == User.Status.ACTIVE)
                .orElseThrow(HouseholdAccess::unauthorized);
    }

    HouseholdMember member(UUID householdId, User user) {
        return members.findByHousehold_IdAndUser_IdAndStatus(householdId, user.getId(), ACTIVE)
                .orElseThrow(HouseholdAccess::notFound);
    }

    HouseholdMember lockForWrite(UUID householdId, User user) {
        if (!members.existsByHousehold_IdAndUser_IdAndStatus(householdId, user.getId(), ACTIVE)) {
            throw notFound();
        }
        // One lock protects the roster, expense shares and repayment ledger for the household.
        households.findByIdForUpdate(householdId).orElseThrow(HouseholdAccess::notFound);
        return member(householdId, user);
    }

    HouseholdMember lockAsAdmin(UUID householdId, User user) {
        HouseholdMember member = lockForWrite(householdId, user);
        if (member.role() != ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Household administrator access is required.");
        }
        return member;
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found.");
    }
}

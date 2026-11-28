package ma.s7hab.backend.expense;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import ma.s7hab.backend.expense.HouseholdMember.HouseholdRole;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static ma.s7hab.backend.expense.HouseholdMember.HouseholdRole.ADMIN;
import static ma.s7hab.backend.expense.HouseholdMember.HouseholdRole.MEMBER;
import static ma.s7hab.backend.expense.HouseholdMember.MembershipStatus.ACTIVE;

@Service
@Transactional(readOnly = true)
class HouseholdService {

    private final HouseholdAccess access;
    private final UserRepository users;
    private final SharedHouseholdRepository households;
    private final HouseholdMemberRepository members;
    private final ExpenseShareRepository shares;
    private final Clock clock;

    HouseholdService(HouseholdAccess access, UserRepository users, SharedHouseholdRepository households,
                     HouseholdMemberRepository members, ExpenseShareRepository shares, Clock clock) {
        this.access = access;
        this.users = users;
        this.households = households;
        this.members = members;
        this.shares = shares;
        this.clock = clock;
    }

    @Transactional
    public HouseholdDtos.HouseholdView create(Jwt principal, HouseholdDtos.CreateHousehold request) {
        User user = access.actor(principal);
        LocalDateTime now = LocalDateTime.now(clock);
        SharedHousehold household = households.save(new SharedHousehold(request.name().strip(), user, now));
        members.save(new HouseholdMember(household, user, ADMIN, now));
        return HouseholdDtos.household(household, ADMIN);
    }

    public HouseholdDtos.PageView<HouseholdDtos.HouseholdView> mine(Jwt principal, HouseholdDtos.PageQuery query) {
        var pageable = query.pageable(Sort.by(Sort.Order.desc("joinedAt"), Sort.Order.asc("id")));
        return HouseholdDtos.PageView.from(members.findByUser_IdAndStatus(access.actor(principal).getId(), ACTIVE, pageable)
                .map(member -> HouseholdDtos.household(member.household(), member.role())));
    }

    public HouseholdDtos.PageView<HouseholdDtos.MemberView> members(Jwt principal, UUID householdId,
                                                                   HouseholdDtos.PageQuery query) {
        access.member(householdId, access.actor(principal));
        var pageable = query.pageable(Sort.by("joinedAt", "id"));
        return HouseholdDtos.PageView.from(members.findByHousehold_Id(householdId, pageable).map(HouseholdDtos::member));
    }

    @Transactional
    public HouseholdDtos.MemberView add(Jwt principal, UUID householdId, HouseholdDtos.AddMember request) {
        HouseholdMember admin = access.lockAsAdmin(householdId, access.actor(principal));
        if (members.existsByHousehold_IdAndUser_Id(householdId, request.userId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This user already has a membership record.");
        }
        User added = users.findById(request.userId()).filter(user -> user.getStatus() == User.Status.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        HouseholdRole role = request.role() == null ? MEMBER : HouseholdRole.valueOf(request.role());
        LocalDateTime now = LocalDateTime.now(clock);
        admin.household().markUpdated(now);
        return HouseholdDtos.member(members.save(new HouseholdMember(admin.household(), added, role, now)));
    }

    @Transactional
    public void remove(Jwt principal, UUID householdId, UUID memberId) {
        access.lockAsAdmin(householdId, access.actor(principal));
        HouseholdMember member = members.findByIdAndHousehold_IdAndStatus(memberId, householdId, ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active membership not found."));
        endMembership(householdId, member);
    }

    @Transactional
    public void leave(Jwt principal, UUID householdId) {
        endMembership(householdId, access.lockForWrite(householdId, access.actor(principal)));
    }

    private void endMembership(UUID householdId, HouseholdMember member) {
        if (member.role() == ADMIN && member.user().getStatus() == User.Status.ACTIVE
                && members.countByHousehold_IdAndRoleAndStatusAndUser_Status(householdId, ADMIN, ACTIVE,
                        User.Status.ACTIVE) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The household must retain an active administrator.");
        }
        if (shares.hasOutstandingAmount(householdId, member.id(), member.user().getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Settle outstanding household debts before leaving.");
        }
        member.leave();
        member.household().markUpdated(LocalDateTime.now(clock));
    }
}

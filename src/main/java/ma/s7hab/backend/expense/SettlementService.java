package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static ma.s7hab.backend.expense.HouseholdMember.MembershipStatus.ACTIVE;

@Service
@Transactional(readOnly = true)
class SettlementService {

    private final ApplicationEventPublisher events;
    private final HouseholdAccess access;
    private final HouseholdMemberRepository members;
    private final ExpenseShareRepository shares;
    private final SettlementRepository settlements;
    private final Clock clock;

    SettlementService(HouseholdAccess access, HouseholdMemberRepository members, ExpenseShareRepository shares,
                      SettlementRepository settlements, Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.access = access;
        this.members = members;
        this.shares = shares;
        this.settlements = settlements;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExpenseDtos.HouseholdBalances balances(Jwt principal, UUID householdId) {
        access.member(householdId, access.actor(principal));
        return ExpenseDtos.balances(householdId, settlements.balanceTotals(householdId));
    }

    public HouseholdDtos.PageView<ExpenseDtos.SettlementView> list(Jwt principal, UUID householdId,
                                                                 HouseholdDtos.PageQuery query) {
        access.member(householdId, access.actor(principal));
        var pageable = query.pageable(
                Sort.by(Sort.Order.desc("settlementDate"), Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return HouseholdDtos.PageView.from(settlements.findByHousehold_Id(householdId, pageable)
                .map(settlement -> ExpenseDtos.settlement(householdId, settlement)));
    }

    @Transactional
    public ExpenseDtos.SettlementView record(Jwt principal, UUID householdId, ExpenseDtos.RecordSettlement request) {
        User actor = access.actor(principal);
        HouseholdMember payer = access.lockForWrite(householdId, actor);
        if (actor.getId().equals(request.receiverId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The payer and receiver must be different.");
        }
        ExpenseService.requireRecordedDate(request.settlementDate(), clock);
        User receiver = members.findByHousehold_IdAndUser_IdAndStatus(householdId, request.receiverId(), ACTIVE)
                .map(HouseholdMember::user).filter(user -> user.getStatus() == User.Status.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active receiver not found."));
        List<ExpenseShare> outstanding = shares.findOutstanding(householdId, payer.id(), request.receiverId(),
                request.settlementDate());
        BigDecimal amount = request.amount().setScale(2);
        BigDecimal total = outstanding.stream().map(ExpenseShare::outstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(total) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Repayment exceeds the eligible debt to this receiver.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal remaining = amount;
        for (ExpenseShare share : outstanding) {
            remaining = share.applySettlement(remaining, now);
            if (remaining.signum() == 0) {
                break;
            }
        }
        String description = request.description();
        Settlement settlement = settlements.save(new Settlement(payer.household(), actor, receiver, amount,
                request.settlementDate(), description == null || description.isBlank() ? null : description.strip(),
                now));
        events.publishEvent(new ExpenseSettlementEvent(householdId, receiver.getId()));
        return ExpenseDtos.settlement(householdId, settlement);
    }
}

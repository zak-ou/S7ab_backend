package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import ma.s7hab.backend.expense.Expense.ExpenseCategory;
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
class ExpenseService {

    private final ApplicationEventPublisher events;
    private final HouseholdAccess access;
    private final HouseholdMemberRepository members;
    private final ExpenseRepository expenses;
    private final ExpenseShareRepository shares;
    private final Clock clock;

    ExpenseService(HouseholdAccess access, HouseholdMemberRepository members, ExpenseRepository expenses,
                   ExpenseShareRepository shares, Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.access = access;
        this.members = members;
        this.expenses = expenses;
        this.shares = shares;
        this.clock = clock;
    }

    public HouseholdDtos.PageView<ExpenseDtos.ExpenseSummary> list(Jwt principal, UUID householdId,
                                                                  HouseholdDtos.PageQuery query) {
        access.member(householdId, access.actor(principal));
        var pageable = query.pageable(
                Sort.by(Sort.Order.desc("expenseDate"), Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        return HouseholdDtos.PageView.from(expenses.findByHousehold_Id(householdId, pageable).map(ExpenseDtos::summary));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExpenseDtos.ExpenseDetails detail(Jwt principal, UUID id) {
        User actor = access.actor(principal);
        UUID householdId = householdOf(id, actor.getId());
        return ExpenseDtos.details(load(id, householdId), shares.findDetails(id));
    }

    @Transactional
    public ExpenseDtos.ExpenseDetails create(Jwt principal, UUID householdId, ExpenseDtos.WriteExpense request) {
        User actor = access.actor(principal);
        HouseholdMember payer = access.lockForWrite(householdId, actor);
        requireRecordedDate(request.expenseDate(), clock);
        var allocation = allocations(householdId, request);
        LocalDateTime now = LocalDateTime.now(clock);
        Expense expense = expenses.save(new Expense(payer.household(), actor, request.title().strip(),
                ExpenseCategory.valueOf(request.category()), request.amount().setScale(2), request.expenseDate(), now));
        var result = ExpenseDtos.details(expense, saveShares(expense, allocation, now));
        var recipients = result.shares().stream()
                .filter(share -> !actor.getId().equals(share.userId()) && share.shareAmount().signum() > 0)
                .map(ExpenseDtos.ShareView::userId)
                .collect(java.util.stream.Collectors.toSet());
        if (!recipients.isEmpty()) {
            events.publishEvent(new ExpenseCreatedEvent(householdId, recipients));
        }
        return result;
    }

    @Transactional
    public ExpenseDtos.ExpenseDetails update(Jwt principal, UUID id, ExpenseDtos.WriteExpense request) {
        Expense expense = lockEditable(principal, id);
        requireRecordedDate(request.expenseDate(), clock);
        var allocation = allocations(expense.household().id(), request);
        LocalDateTime now = LocalDateTime.now(clock);
        expense.update(request.title().strip(), ExpenseCategory.valueOf(request.category()),
                request.amount().setScale(2), request.expenseDate(), now);
        shares.deleteForExpense(id);
        return ExpenseDtos.details(expense, saveShares(expense, allocation, now));
    }

    @Transactional
    public void delete(Jwt principal, UUID id) {
        Expense expense = lockEditable(principal, id);
        shares.deleteForExpense(id);
        expenses.delete(expense);
    }

    private Expense lockEditable(Jwt principal, UUID id) {
        User actor = access.actor(principal);
        UUID householdId = householdOf(id, actor.getId());
        access.lockForWrite(householdId, actor);
        Expense expense = load(id, householdId);
        if (!expense.payerId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the expense payer can edit or delete it.");
        }
        if (shares.hasRepayment(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An expense with a recorded repayment cannot change.");
        }
        return expense;
    }

    private List<MemberAllocation> allocations(UUID householdId, ExpenseDtos.WriteExpense request) {
        List<ExpenseSplit.Allocation> allocation = ExpenseSplit.allocate(request);
        List<UUID> ids = allocation.stream().map(ExpenseSplit.Allocation::memberId).toList();
        var activeMembers = members.findByHousehold_IdAndIdInAndStatusAndUser_Status(
                        householdId, ids, ACTIVE, User.Status.ACTIVE).stream()
                .collect(Collectors.toMap(HouseholdMember::id, Function.identity()));
        if (activeMembers.size() != allocation.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Every share must reference an active member of this household.");
        }
        return allocation.stream().map(item -> new MemberAllocation(activeMembers.get(item.memberId()), item.amount()))
                .toList();
    }

    private List<ExpenseShare> saveShares(Expense expense, List<MemberAllocation> allocation, LocalDateTime now) {
        return shares.saveAll(allocation.stream()
                .map(item -> new ExpenseShare(expense, item.member(), item.amount(), now)).toList());
    }

    private UUID householdOf(UUID expenseId, UUID userId) {
        return expenses.findHouseholdIdForMember(expenseId, userId, ACTIVE).orElseThrow(ExpenseService::notFound);
    }

    private Expense load(UUID expenseId, UUID householdId) {
        return expenses.findByIdAndHousehold_Id(expenseId, householdId).orElseThrow(ExpenseService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Expense not found.");
    }

    static void requireRecordedDate(LocalDate date, Clock clock) {
        if (date.getYear() < 1 || date.isAfter(LocalDate.now(clock))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a date on or before today in UTC.");
        }
    }

    private record MemberAllocation(HouseholdMember member, BigDecimal amount) {
    }
}

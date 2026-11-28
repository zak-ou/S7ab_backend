package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.expense.Expense.ExpenseCategory;
import ma.s7hab.backend.expense.HouseholdMember.MembershipStatus;

final class ExpenseDtos {

    private static final String CURRENCY = "MAD";

    private ExpenseDtos() {
    }

    record WriteExpense(@NotBlank @Size(max = 160) String title,
                        @NotNull @Pattern(regexp = "RENT|ELECTRICITY|WATER|INTERNET|GROCERIES|OTHER") String category,
                        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
                        @NotNull LocalDate expenseDate,
                        @NotNull @Pattern(regexp = "EQUAL|CUSTOM") String splitType,
                        @Size(max = 100) List<@NotNull UUID> memberIds,
                        @Size(max = 100) List<@NotNull @Valid CustomShare> shares) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown expense field.");
        }
    }

    record CustomShare(@NotNull UUID memberId,
                       @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal amount) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown share field.");
        }
    }

    record RecordSettlement(@NotNull UUID receiverId,
                            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
                            @NotNull LocalDate settlementDate, @Size(max = 500) String description) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown settlement field.");
        }
    }

    record ExpenseSummary(UUID id, UUID householdId, UUID paidBy, String title, ExpenseCategory category,
                          BigDecimal amount, String currency, LocalDate expenseDate, LocalDateTime createdAt,
                          LocalDateTime updatedAt) {
    }

    record ExpenseDetails(UUID id, UUID householdId, UUID paidBy, String title, ExpenseCategory category,
                          BigDecimal amount, String currency, LocalDate expenseDate, LocalDateTime createdAt,
                          LocalDateTime updatedAt, List<ShareView> shares) {
    }

    record ShareView(UUID id, UUID memberId, UUID userId, BigDecimal shareAmount, BigDecimal settledAmount,
                     LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record SettlementView(UUID id, UUID householdId, UUID payerId, UUID receiverId, BigDecimal amount, String currency,
                          LocalDate settlementDate, String description, LocalDateTime createdAt) {
    }

    record HouseholdBalances(UUID householdId, String currency, List<MemberBalance> balances) {
    }

    record MemberBalance(UUID userId, MembershipStatus status, BigDecimal expensesPaid, BigDecimal sharesOwed,
                         BigDecimal repaymentsPaid, BigDecimal repaymentsReceived, BigDecimal netBalance) {
    }

    static ExpenseSummary summary(Expense expense) {
        return new ExpenseSummary(expense.id(), expense.household().id(), expense.payerId(), expense.title(),
                expense.category(), expense.amount(), CURRENCY, expense.expenseDate(), expense.createdAt(),
                expense.updatedAt());
    }

    static ExpenseDetails details(Expense expense, List<ExpenseShare> shares) {
        return new ExpenseDetails(expense.id(), expense.household().id(), expense.payerId(), expense.title(),
                expense.category(), expense.amount(), CURRENCY, expense.expenseDate(), expense.createdAt(),
                expense.updatedAt(), shares.stream().map(ExpenseDtos::share).toList());
    }

    static SettlementView settlement(UUID householdId, Settlement settlement) {
        return new SettlementView(settlement.id(), householdId, settlement.payerId(), settlement.receiverId(),
                settlement.amount(), CURRENCY, settlement.settlementDate(), settlement.description(),
                settlement.createdAt());
    }

    static HouseholdBalances balances(UUID householdId, List<SettlementRepository.BalanceTotals> totals) {
        return new HouseholdBalances(householdId, CURRENCY, totals.stream().map(ExpenseDtos::balance).toList());
    }

    private static ShareView share(ExpenseShare share) {
        HouseholdMember member = share.member();
        return new ShareView(share.id(), member.id(), member.user().getId(), share.shareAmount(), share.settledAmount(),
                share.createdAt(), share.updatedAt());
    }

    private static MemberBalance balance(SettlementRepository.BalanceTotals totals) {
        BigDecimal paid = totals.getExpensesPaid().setScale(2);
        BigDecimal owes = totals.getSharesOwed().setScale(2);
        BigDecimal repaid = totals.getRepaymentsPaid().setScale(2);
        BigDecimal received = totals.getRepaymentsReceived().setScale(2);
        return new MemberBalance(UUID.fromString(totals.getUserId()), MembershipStatus.valueOf(totals.getStatus()),
                paid, owes, repaid, received, paid.subtract(owes).add(repaid).subtract(received));
    }
}

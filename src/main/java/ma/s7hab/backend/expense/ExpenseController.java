package ma.s7hab.backend.expense;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ExpenseController {

    private final ExpenseService expenses;
    private final SettlementService settlements;

    ExpenseController(ExpenseService expenses, SettlementService settlements) {
        this.expenses = expenses;
        this.settlements = settlements;
    }

    @GetMapping(ApiPaths.HOUSEHOLD_EXPENSES)
    ResponseEntity<HouseholdDtos.PageView<ExpenseDtos.ExpenseSummary>> list(@AuthenticationPrincipal Jwt principal,
                                                                           @PathVariable UUID id,
                                                                           @Valid @ModelAttribute HouseholdDtos.PageQuery query) {
        return noStore(expenses.list(principal, id, query));
    }

    @PostMapping(ApiPaths.HOUSEHOLD_EXPENSES)
    ResponseEntity<ExpenseDtos.ExpenseDetails> create(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                       @Valid @RequestBody ExpenseDtos.WriteExpense request) {
        ExpenseDtos.ExpenseDetails expense = expenses.create(principal, id, request);
        return ResponseEntity.created(URI.create(ApiPaths.EXPENSES + "/" + expense.id()))
                .cacheControl(CacheControl.noStore()).body(expense);
    }

    @GetMapping(ApiPaths.EXPENSE)
    ResponseEntity<ExpenseDtos.ExpenseDetails> detail(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(expenses.detail(principal, id));
    }

    @PutMapping(ApiPaths.EXPENSE)
    ResponseEntity<ExpenseDtos.ExpenseDetails> update(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                       @Valid @RequestBody ExpenseDtos.WriteExpense request) {
        return noStore(expenses.update(principal, id, request));
    }

    @DeleteMapping(ApiPaths.EXPENSE)
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        expenses.delete(principal, id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping(ApiPaths.HOUSEHOLD + "/balances")
    ResponseEntity<ExpenseDtos.HouseholdBalances> balances(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(settlements.balances(principal, id));
    }

    @PostMapping(ApiPaths.HOUSEHOLD_SETTLEMENTS)
    ResponseEntity<ExpenseDtos.SettlementView> settle(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                      @Valid @RequestBody ExpenseDtos.RecordSettlement request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(settlements.record(principal, id, request));
    }

    @GetMapping(ApiPaths.HOUSEHOLD_SETTLEMENTS)
    ResponseEntity<HouseholdDtos.PageView<ExpenseDtos.SettlementView>> history(
            @AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
            @Valid @ModelAttribute HouseholdDtos.PageQuery query) {
        return noStore(settlements.list(principal, id, query));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}

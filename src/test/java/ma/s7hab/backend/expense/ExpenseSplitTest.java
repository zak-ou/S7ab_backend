package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpenseSplitTest {

    @Test
    void allocatesTheSmallestExpenseWithoutLosingACent() {
        var first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        var request = new ExpenseDtos.WriteExpense("Internet", "INTERNET", new BigDecimal("0.01"), LocalDate.EPOCH,
                "EQUAL", List.of(second, first), null);

        assertEquals(List.of(new ExpenseSplit.Allocation(first, new BigDecimal("0.01")),
                new ExpenseSplit.Allocation(second, new BigDecimal("0.00"))), ExpenseSplit.allocate(request));
    }

    @Test
    void rejectsDuplicateMembersEvenIfTheAmountsMatch() {
        var member = UUID.randomUUID();
        var split = new ExpenseDtos.CustomShare(member, new BigDecimal("12.50"));
        var request = new ExpenseDtos.WriteExpense("Internet", "INTERNET", new BigDecimal("25.00"), LocalDate.EPOCH,
                "CUSTOM", null, List.of(split, split));

        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> ExpenseSplit.allocate(request)).getStatusCode());
    }
}

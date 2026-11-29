package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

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

    @Test
    void equalSplitPreservesTheMaximumAmountAcrossOneHundredParticipants() {
        var members = IntStream.rangeClosed(1, 100).mapToObj(index -> new UUID(0, index)).toList().reversed();
        var total = new BigDecimal("9999999999.99");
        var request = new ExpenseDtos.WriteExpense("Loyer", "RENT", total, LocalDate.EPOCH,
                "EQUAL", members, null);

        var shares = ExpenseSplit.allocate(request);

        assertEquals(100, shares.size());
        assertEquals(total, shares.stream().map(ExpenseSplit.Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new ExpenseSplit.Allocation(new UUID(0, 1), new BigDecimal("100000000.00")), shares.getFirst());
        assertEquals(new ExpenseSplit.Allocation(new UUID(0, 100), new BigDecimal("99999999.99")), shares.getLast());
    }
}

package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class ExpenseSplit {

    private ExpenseSplit() {
    }

    static List<Allocation> allocate(ExpenseDtos.WriteExpense request) {
        if ("EQUAL".equals(request.splitType())) {
            if (request.memberIds() == null || request.memberIds().isEmpty() || request.shares() != null) {
                throw invalid("Equal splits require memberIds and do not accept custom shares.");
            }
            return equal(request.amount(), request.memberIds());
        }
        if (request.shares() == null || request.shares().isEmpty() || request.memberIds() != null) {
            throw invalid("Custom splits require shares and do not accept memberIds.");
        }
        return custom(request.amount(), request.shares());
    }

    private static List<Allocation> equal(BigDecimal amount, List<UUID> memberIds) {
        requireDistinct(memberIds);
        List<UUID> sortedIds = memberIds.stream().sorted(Comparator.comparing(UUID::toString)).toList();
        BigDecimal cents = amount.movePointRight(2);
        BigDecimal[] division = cents.divideAndRemainder(BigDecimal.valueOf(sortedIds.size()));
        BigDecimal quotient = division[0].movePointLeft(2).setScale(2);
        int remainder = division[1].intValueExact();
        List<Allocation> allocations = new ArrayList<>(sortedIds.size());
        for (int i = 0; i < sortedIds.size(); i++) {
            BigDecimal share = i < remainder ? quotient.add(new BigDecimal("0.01")) : quotient;
            allocations.add(new Allocation(sortedIds.get(i), share));
        }
        return allocations;
    }

    private static List<Allocation> custom(BigDecimal amount, List<ExpenseDtos.CustomShare> shares) {
        requireDistinct(shares.stream().map(ExpenseDtos.CustomShare::memberId).toList());
        BigDecimal total = shares.stream().map(ExpenseDtos.CustomShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(amount) != 0) {
            throw invalid("Custom shares must add up to the expense amount.");
        }
        return shares.stream().map(share -> new Allocation(share.memberId(), share.amount().setScale(2))).toList();
    }

    private static void requireDistinct(List<UUID> ids) {
        if (new HashSet<>(ids).size() != ids.size()) {
            throw invalid("Each member can appear once per expense.");
        }
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    record Allocation(UUID memberId, BigDecimal amount) {
    }
}

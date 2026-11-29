package ma.s7hab.backend.expense;

import java.util.UUID;

public record ExpenseSettlementEvent(UUID householdId, UUID receiverId) {
}

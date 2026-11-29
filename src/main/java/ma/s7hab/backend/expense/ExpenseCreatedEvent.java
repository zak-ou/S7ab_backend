package ma.s7hab.backend.expense;

import java.util.Set;
import java.util.UUID;

public record ExpenseCreatedEvent(UUID householdId, Set<UUID> recipientIds) {
    public ExpenseCreatedEvent {
        recipientIds = Set.copyOf(recipientIds);
    }
}
